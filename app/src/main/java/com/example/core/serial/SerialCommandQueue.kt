package com.example.core.serial

import com.example.core.model.GcodeLineParser
import com.example.core.model.LogDirection
import com.example.core.model.QueueMetrics
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class CommandExecutionResult(
    val command: String,
    val succeeded: Boolean,
    val responseLines: List<String>,
    val errorReason: String? = null
)

private data class QueuedCommand(
    val lineNumber: Int,
    val rawCommand: String,
    val timeoutMs: Long,
    val useLineNumber: Boolean,
    val deferred: CompletableDeferred<CommandExecutionResult>
)

/**
 * Thread-safe G-code serial command queue:
 * - Strictly sends the next command only after receiving `ok` (or terminal error/timeout).
 * - Handles `echo:busy`, `Error:`, `Resend: <N>`, and per-command timeouts.
 * - `sendEmergencyStop()` bypasses the queue immediately with highest priority and purges pending items.
 */
class SerialCommandQueue(
    private val scope: CoroutineScope,
    private val onLog: (direction: LogDirection, message: String, isPriority: Boolean) -> Unit,
    private val onLineReceived: (line: String) -> Unit,
    private val onTransportLost: (reason: String) -> Unit,
    private val defaultTimeoutMs: Long = 12_000L,
    private val busyExtraWaitMs: Long = 8_000L,
    private val maxResendAttempts: Int = 3
) {
    private val _metrics = MutableStateFlow(QueueMetrics())
    val metrics: StateFlow<QueueMetrics> = _metrics.asStateFlow()

    private var transport: SerialTransport? = null
    private var readerJob: Job? = null
    private var disconnectJob: Job? = null
    private var workerJob: Job? = null

    @Volatile
    private var activeItem: QueuedCommand? = null

    private var queueChannel = Channel<QueuedCommand>(Channel.UNLIMITED)
    private val lineCounter = AtomicInteger(1)
    private val sentHistory = ConcurrentHashMap<Int, String>()

    @Volatile
    private var activeAck: CompletableDeferred<Unit>? = null

    @Volatile
    private var activeLines: MutableList<String>? = null

    @Volatile
    private var activeError: String? = null

    @Volatile
    private var activeResendTarget: Int? = null

    @Volatile
    private var activeBusySignal: Long = 0L

    @Volatile
    private var pendingCountInternal = AtomicInteger(0)

    fun attach(newTransport: SerialTransport) {
        detach(logMessage = false)
        transport = newTransport
        lineCounter.set(1)
        sentHistory.clear()
        queueChannel = Channel(Channel.UNLIMITED)
        pendingCountInternal.set(0)
        _metrics.value = QueueMetrics()

        readerJob = scope.launch {
            newTransport.incomingLines.collect { line ->
                handleIncomingLine(line)
            }
        }
        disconnectJob = scope.launch {
            newTransport.disconnectEvents.collect { reason ->
                onLog(LogDirection.WARN, "قطع ارتباط: $reason", false)
                detach(logMessage = false)
                onTransportLost(reason)
            }
        }
        workerJob = scope.launch {
            processLoop()
        }
    }

    fun detach(logMessage: Boolean = true) {
        val hadTransport = transport != null
        transport = null
        readerJob?.cancel()
        disconnectJob?.cancel()
        workerJob?.cancel()
        readerJob = null
        disconnectJob = null
        workerJob = null

        activeItem?.let { item ->
            item.deferred.complete(
                CommandExecutionResult(item.rawCommand, false, emptyList(), "ارتباط سریال قطع شد")
            )
        }
        activeItem = null

        purgeQueue("ارتباط سریال قطع شد")
        activeError = "ارتباط سریال قطع شد"
        activeAck?.complete(Unit)
        _metrics.update { it.copy(pendingCount = 0, inFlightCommand = null, isBusy = false) }
        if (logMessage && hadTransport) {
            onLog(LogDirection.SYSTEM, "صف سریال متوقف و پاک‌سازی شد", false)
        }
    }

    suspend fun enqueue(
        command: String,
        timeoutMs: Long = defaultTimeoutMs,
        useLineNumber: Boolean = false
    ): CommandExecutionResult {
        val clean = command.trim()
        if (clean.isEmpty()) {
            return CommandExecutionResult(clean, false, emptyList(), "دستور خالی است")
        }
        if (transport == null) {
            return CommandExecutionResult(clean, false, emptyList(), "اتصال فعال نیست")
        }
        if (clean.uppercase().startsWith("M112")) {
            val sent = sendEmergencyStop(clean)
            return CommandExecutionResult(clean, sent, emptyList(), if (sent) null else "خطا در ارسال توقف اضطراری")
        }

        val deferred = CompletableDeferred<CommandExecutionResult>()
        val item = QueuedCommand(
            lineNumber = lineCounter.getAndIncrement(),
            rawCommand = clean,
            timeoutMs = timeoutMs,
            useLineNumber = useLineNumber,
            deferred = deferred
        )
        val count = pendingCountInternal.incrementAndGet()
        _metrics.update { it.copy(pendingCount = count) }
        queueChannel.trySend(item)
        return deferred.await()
    }

    /** Highest priority bypass: sends M112 immediately outside the queue and cancels queued commands. */
    suspend fun sendEmergencyStop(command: String = "M112"): Boolean {
        val currentTransport = transport
        purgeQueue("لغو به دلیل توقف اضطراری (M112)")
        activeError = "توقف اضطراری فعال شد"
        activeAck?.complete(Unit)
        _metrics.update { it.copy(pendingCount = 0, inFlightCommand = null, isBusy = false) }

        if (currentTransport == null) {
            onLog(LogDirection.ERROR, "توقف اضطراری درخواست شد اما اتصالی برقرار نیست ($command)", true)
            return false
        }
        return runCatching {
            onLog(LogDirection.TX, "$command  [اولویت اضطراری]", true)
            currentTransport.writeLine(command)
            true
        }.getOrElse { ex ->
            onLog(LogDirection.ERROR, "خطا در ارسال M112: ${ex.message}", true)
            false
        }
    }

    private fun purgeQueue(reason: String) {
        while (true) {
            val dropped = queueChannel.tryReceive().getOrNull() ?: break
            dropped.deferred.complete(
                CommandExecutionResult(dropped.rawCommand, false, emptyList(), reason)
            )
        }
        pendingCountInternal.set(0)
    }

    private suspend fun processLoop() {
        for (item in queueChannel) {
            val remaining = (pendingCountInternal.decrementAndGet()).coerceAtLeast(0)
            val currentTransport = transport
            if (currentTransport == null) {
                item.deferred.complete(
                    CommandExecutionResult(item.rawCommand, false, emptyList(), "اتصال قطع شده است")
                )
                continue
            }

            _metrics.update { it.copy(pendingCount = remaining, inFlightCommand = item.rawCommand, isBusy = false) }

            activeItem = item
            val result = executeWithRetry(currentTransport, item)
            activeItem = null
            _metrics.update { it.copy(inFlightCommand = null, isBusy = false) }
            item.deferred.complete(result)
        }
    }

    private suspend fun executeWithRetry(
        currentTransport: SerialTransport,
        item: QueuedCommand
    ): CommandExecutionResult {
        var attempt = 0
        var lastLines = emptyList<String>()

        while (attempt <= maxResendAttempts) {
            val wireLine = if (item.useLineNumber || attempt > 0) {
                GcodeLineParser.formatWithChecksum(item.lineNumber, item.rawCommand)
            } else {
                item.rawCommand
            }
            sentHistory[item.lineNumber] = wireLine

            val ack = CompletableDeferred<Unit>()
            val collected = mutableListOf<String>()
            activeLines = collected
            activeError = null
            activeResendTarget = null
            activeBusySignal = 0L
            activeAck = ack

            val sentOk = runCatching {
                onLog(LogDirection.TX, wireLine, false)
                currentTransport.writeLine(wireLine)
                true
            }.getOrElse { ex ->
                onLog(LogDirection.ERROR, "خطای ارسال: ${ex.message}", false)
                false
            }

            if (!sentOk) {
                _metrics.update { it.copy(errorCount = it.errorCount + 1) }
                return CommandExecutionResult(item.rawCommand, false, collected.toList(), "خطای ارسال سریال")
            }

            val completed = awaitAckWithBusyExtension(ack, item.timeoutMs)
            lastLines = collected.toList()

            if (!completed) {
                _metrics.update { it.copy(timeoutCount = it.timeoutCount + 1, errorCount = it.errorCount + 1) }
                onLog(LogDirection.ERROR, "پایان زمان انتظار (Timeout) برای دستور: ${item.rawCommand}", false)
                return CommandExecutionResult(item.rawCommand, false, lastLines, "پایان زمان انتظار (Timeout)")
            }

            val resendLine = activeResendTarget
            if (resendLine != null && attempt < maxResendAttempts) {
                attempt++
                _metrics.update { it.copy(resendCount = it.resendCount + 1) }
                onLog(LogDirection.WARN, "درخواست ارسال مجدد (Resend:$resendLine) — تلاش $attempt/$maxResendAttempts", false)
                continue
            }

            val err = activeError
            if (err != null) {
                return CommandExecutionResult(item.rawCommand, false, lastLines, err)
            }

            return CommandExecutionResult(item.rawCommand, true, lastLines)
        }

        return CommandExecutionResult(item.rawCommand, false, lastLines, "تعداد تلاش‌های ارسال مجدد به پایان رسید")
    }

    private suspend fun awaitAckWithBusyExtension(ack: CompletableDeferred<Unit>, baseTimeoutMs: Long): Boolean {
        var elapsed = 0L
        var limit = baseTimeoutMs
        val slice = 250L
        while (elapsed < limit) {
            val done = withTimeoutOrNull(slice) { ack.await(); true } ?: false
            if (done) return true
            elapsed += slice
            val busyAt = activeBusySignal
            if (busyAt > 0L) {
                activeBusySignal = 0L
                limit = (elapsed + busyExtraWaitMs).coerceAtLeast(limit)
            }
        }
        return ack.isCompleted
    }

    private fun handleIncomingLine(raw: String) {
        val line = raw.trim()
        if (line.isEmpty()) return

        onLineReceived(line)

        when {
            GcodeLineParser.isBusy(line) -> {
                activeBusySignal = System.currentTimeMillis()
                _metrics.update { it.copy(isBusy = true) }
                onLog(LogDirection.WARN, line, false)
                activeLines?.add(line)
            }
            GcodeLineParser.parseResendLineNumber(line) != null -> {
                val target = GcodeLineParser.parseResendLineNumber(line)
                activeResendTarget = target
                onLog(LogDirection.WARN, line, false)
                activeLines?.add(line)
                activeAck?.complete(Unit)
            }
            GcodeLineParser.isError(line) -> {
                activeError = line
                _metrics.update { it.copy(errorCount = it.errorCount + 1) }
                onLog(LogDirection.ERROR, line, false)
                activeLines?.add(line)
                if (!line.lowercase().contains("resend")) {
                    val ack = activeAck
                    scope.launch {
                        delay(700L)
                        ack?.complete(Unit)
                    }
                }
            }
            GcodeLineParser.isOk(line) -> {
                onLog(LogDirection.RX, line, false)
                activeLines?.add(line)
                _metrics.update { it.copy(isBusy = false) }
                activeAck?.complete(Unit)
            }
            else -> {
                onLog(LogDirection.RX, line, false)
                activeLines?.add(line)
            }
        }
    }
}
