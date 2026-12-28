package com.example.ui.state

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import com.example.BuildConfig
import com.example.core.serial.CommandExecutionResult
import java.util.Locale
import kotlin.math.sqrt
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.CompletableDeferred

class AccelRecorder(context: Context) : SensorEventListener {
    private val manager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val samples = mutableListOf<FloatArray>()
    val available: Boolean get() = sensor != null

    fun start() {
        synchronized(samples) { samples.clear() }
        manager.registerListener(this, sensor, 5_000) // 200 Hz
    }

    fun stop(): List<FloatArray> {
        manager.unregisterListener(this)
        return synchronized(samples) { samples.toList() }
    }

    override fun onSensorChanged(event: SensorEvent) {
        synchronized(samples) { samples.add(event.values.copyOf(3)) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

object VibrationMath {
    /** RMS of the signal around its mean, all three axes together. */
    fun rms(samples: List<FloatArray>): Double {
        if (samples.size < 10) return -1.0
        var sum = 0.0
        for (axis in 0..2) {
            val mean = samples.sumOf { it[axis].toDouble() } / samples.size
            sum += samples.sumOf { (it[axis] - mean) * (it[axis] - mean) } / samples.size
        }
        return sqrt(sum)
    }

    /** Returns the best frequency, or 0 when shaping is not at least 15% better than off. */
    fun best(results: List<Pair<Int, Double>>): Int {
        val off = results.firstOrNull { it.first == 0 }?.second ?: return 0
        val top = results.filter { it.first != 0 }.minByOrNull { it.second } ?: return 0
        return if (top.second < off * 0.85) top.first else 0
    }
}

enum class VibPhase { IDLE, RUNNING, ASK, DONE, FAILED, STOPPED }

data class VibState(
    val phase: VibPhase = VibPhase.IDLE,
    val trials: Int = 0,
    val status: String = "",
    val noise: Double = 0.0,
    val first: Double = 0.0,
    val score: Double = 0.0,
    val changes: List<String> = emptyList(),
    val saved: Boolean = false,
    val error: String = ""
)

class VibrationEngine(
    private val scope: CoroutineScope,
    private val send: suspend (String, Long) -> CommandExecutionResult
) {
    private val _state = MutableStateFlow(VibState())
    val state: StateFlow<VibState> = _state.asStateFlow()
    private val names = listOf("سرعت X", "سرعت Y", "سرعت Z", "شتاب چاپ", "شتاب حرکت", "Junction",
        "Shaper X", "Shaper Y", "میرایی X", "میرایی Y", "سقف شتاب X", "سقف شتاب Y", "سقف شتاب Z", "S-Curve")
    private var chosen = DoubleArray(14)
    private var hasAccel = false
    private var answer: CompletableDeferred<Boolean>? = null
    @Volatile private var stopRequested = false

    fun stop() {
        stopRequested = true
        answer?.complete(false)
    }
    fun proceed() { answer?.complete(true) }
    fun finish() { answer?.complete(false) }
    fun close() {
        if (_state.value.phase != VibPhase.RUNNING && _state.value.phase != VibPhase.ASK) _state.value = VibState()
    }

    fun start(axis: Char, recorder: AccelRecorder) {
        if (_state.value.phase == VibPhase.RUNNING || _state.value.phase == VibPhase.ASK) return
        stopRequested = false
        _state.value = VibState(phase = VibPhase.RUNNING)
        scope.launch {
            try {
                run(axis, recorder)
            } catch (e: IllegalStateException) {
                log("error=${e.message}")
                _state.update { it.copy(phase = VibPhase.FAILED, error = e.message.orEmpty()) }
            } finally {
                recorder.stop()
            }
        }
    }

    fun save() {
        scope.launch {
            send("M501", 15_000L)
            var ok = writeAll(chosen)
            if (ok) ok = send("M500", 15_000L).succeeded
            _state.update { if (ok) it.copy(saved = true) else it.copy(error = "M500") }
        }
    }

    private fun command(i: Int, v: DoubleArray): String = when (i) {
        0, 1, 2 -> "M203 X${f(v[0])} Y${f(v[1])} Z${f(v[2])}"
        3, 4 -> "M204 P${f(v[3])} T${f(v[4])}"
        5, 13 -> "M205 J${String.format(Locale.US, "%.3f", v[5])} C${v[13].toInt()}"
        6, 8 -> "M593 X F${f(v[6])} D${f(v[8])}"
        7, 9 -> "M593 Y F${f(v[7])} D${f(v[9])}"
        else -> "M201 X${f(v[10])} Y${f(v[11])} Z${f(v[12])}"
    }

    private suspend fun writeAll(v: DoubleArray): Boolean {
        val list = listOf(0, 4, 5, 6, 7) + if (hasAccel) listOf(10) else emptyList()
        var ok = true
        list.forEach { if (!send(command(it, v), 15_000L).succeeded) ok = false }
        return ok
    }

    private suspend fun run(axis: Char, recorder: AccelRecorder) {
        send("M501", 15_000L)
        val lines = cmd("M503")
        val values = checkNotNull(ToolsMath.parseTuning(lines)) { "M503" }
        val zeta = ToolsMath.parseZeta(lines)
        val accel = ToolsMath.parseAccel(lines)
        hasAccel = accel.size == 3
        val sCurve = if (lines.any { it.contains("M205") && it.contains("C1") }) 1.0 else 0.0
        val original = (values + zeta + (if (hasAccel) accel else listOf(0.0, 0.0, 0.0)) + sCurve).toDoubleArray()
        val current = original.copyOf()
        val params = when (axis) {
            'X' -> listOf(6, 8, 13, 10, 0, 4, 5)
            'Y' -> listOf(7, 9, 13, 11, 1, 4, 5)
            else -> listOf(2, 12)
        }.filter { hasAccel || it !in 10..12 }
        var keep = false
        try {
            cmd("G28", 120_000L)
            cmd("G90")
            cmd("M211 S1")
            cmd("G1 Z20 F600", 60_000L)
            cmd("G1 X60 Y60 F1200", 60_000L)
            cmd("M400", 90_000L)
            recorder.start()
            delay(1_000L)
            val noise = VibrationMath.rms(recorder.stop())
            check(noise >= 0.0) { "sensor" }
            var score = measure(axis, recorder)
            _state.update { it.copy(noise = noise, first = score, score = score) }
            var round = 1
            var trials = 0
            var finished = score <= noise * 1.5

            suspend fun ask(message: String) {
                answer = CompletableDeferred()
                _state.update { it.copy(phase = VibPhase.ASK, status = message) }
                if (answer?.await() != true) finished = true
                _state.update { it.copy(phase = VibPhase.RUNNING) }
            }

            while (!finished && !stopRequested) {
                var improved = false
                for (i in params) {
                    if (finished || stopRequested) break
                    val pattern = if (i == 5) 'S' else axis
                    val list = candidates(i, current[i], round)
                    if (list.isEmpty()) continue
                    _state.update { it.copy(status = "دور $round: ${names[i]}") }
                    val base = measure(pattern, recorder)
                    var best = current[i]
                    var bestScore = base
                    val limit = base * if (i in 5..9 || i == 13) 0.95 else 0.85
                    for (value in list) {
                        if (finished || stopRequested) break
                        current[i] = value
                        if (!send(command(i, current), 15_000L).succeeded) continue
                        val result = measure(pattern, recorder)
                        trials++
                        log("axis=$axis p=$i value=$value rms=$result")
                        if (result < limit && result < bestScore) {
                            best = value
                            bestScore = result
                        }
                        _state.update { it.copy(trials = trials) }
                        if (trials % 20 == 0 && !stopRequested) ask("تست‌ها طولانی شد. ادامه بدهم؟")
                    }
                    current[i] = best
                    cmd(command(i, current))
                    if (best != original[i]) improved = improved || bestScore < base
                    score = measure(axis, recorder)
                    val changes = current.indices.filter { current[it] != original[it] }
                        .map { "${names[it]}: ${f(original[it])} → ${f(current[it])}" }
                    _state.update { it.copy(score = score, changes = changes) }
                    if (score <= noise * 1.5) finished = true
                }
                if (!finished && !stopRequested && !improved) ask("در این دور بهتر نشد. باز هم تلاش کنم؟")
                round++
            }
            if (!stopRequested) {
                if (current[3] > current[4]) {
                    current[3] = current[4]
                    cmd(command(3, current))
                }
                chosen = current.copyOf()
                keep = true
            }
        } finally {
            withContext(NonCancellable) {
                send("M400", 120_000L)
                if (!keep) writeAll(original)
                answer = null
            }
        }
        _state.update { it.copy(phase = if (keep) VibPhase.DONE else VibPhase.STOPPED) }
    }

    private fun candidates(i: Int, c: Double, round: Int): List<Double> = when (i) {
        6, 7 -> if (round == 1) listOf(0, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70).map { it.toDouble() }
            else if (c > 0) (if (round == 2) 2.0 else 1.0).let { listOf(c - it, c + it) } else emptyList()
        8, 9 -> listOf(c - 0.05 / round, c + 0.05 / round).filter { it in 0.01..0.9 }
        13 -> if (round == 1) listOf(1.0 - c) else emptyList()
        5 -> listOf(c * 0.7, c * 1.3)
        else -> listOf(c * 0.85, c * 0.7)
    }.filter { it != c }

    private suspend fun measure(pattern: Char, recorder: AccelRecorder): Double {
        if (pattern == 'S') {
            recorder.start()
            listOf("X100 Y60", "X100 Y100", "X60 Y100", "X60 Y60").forEach { cmd("G1 $it F60000", 60_000L) }
            cmd("M400", 60_000L)
            delay(400L)
            val value = VibrationMath.rms(recorder.stop())
            check(value >= 0.0) { "sensor" }
            return value
        }
        var total = 0.0
        val ends = if (pattern == 'Z') listOf(30, 20, 30, 20) else listOf(100, 60, 100, 60)
        for (end in ends) {
            recorder.start()
            cmd("G1 $pattern$end F60000", 60_000L)
            cmd("M400", 60_000L)
            delay(400L)
            val value = VibrationMath.rms(recorder.stop().takeLast(80))
            check(value >= 0.0) { "sensor" }
            total += value
        }
        return total / ends.size
    }

    private suspend fun cmd(command: String, timeoutMs: Long = 15_000L): List<String> {
        val result = send(command, timeoutMs)
        check(result.succeeded) { "$command ${result.errorReason.orEmpty()}" }
        return result.responseLines
    }

    private fun f(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun log(message: String) {
        if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_32 $message")
    }
}
