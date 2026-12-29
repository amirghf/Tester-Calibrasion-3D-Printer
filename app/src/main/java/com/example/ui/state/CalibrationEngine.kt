package com.example.ui.state

import android.util.Log
import com.example.BuildConfig
import com.example.core.model.GcodeLineParser
import com.example.core.serial.CommandExecutionResult
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

enum class CalPhase { IDLE, READY, MOVED, DONE }
enum class CalError { NONE, COMMAND, BAD_VALUE, POSITION, HEAT_TIMEOUT, VERIFY, LIMIT }

data class CalState(
    val axis: Char? = null,
    val phase: CalPhase = CalPhase.IDLE,
    val busy: Boolean = false,
    val round: Int = 1,
    val steps: Double = 0.0,
    val oldZ: Double = 0.0,
    val logicalZ: Double = 6.0,
    val temp: Double? = null,
    val error: CalError = CalError.NONE,
    val samples: List<Pair<Double, Double>> = emptyList(),
    val report: String = "",
    val detail: String = ""
)

object CalMath {
    fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun newSteps(old: Double, commanded: Double, measured: Double): Double? {
        if (old <= 0.0 || measured < commanded * 0.5 || measured > commanded * 1.5) return null
        val result = round2(old * commanded / measured)
        return if (result in 1.0..10000.0) result else null
    }

    fun nozzleOffset(oldZ: Double, logicalZ: Double): Double = round2(oldZ + (logicalZ - 5.0))
}

private class CalFail(val error: CalError, val detail: String) : Exception()

class CalibrationEngine(
    private val scope: CoroutineScope,
    private val send: suspend (String, Long) -> CommandExecutionResult
) {
    private val _state = MutableStateFlow(CalState())
    val state: StateFlow<CalState> = _state.asStateFlow()

    var isBlocked: () -> Boolean = { false }
    private var job: Job? = null
    private var meshWasOn = false
    private var softWasOn = true

    fun distance(axis: Char): Double {
        val sizes = when (axis) {
            'X' -> listOf(40.0, 60.0, 80.0, 100.0, 120.0)
            'Y' -> listOf(20.0, 40.0, 60.0, 80.0, 100.0)
            'Z' -> listOf(10.0, 20.0, 30.0, 40.0, 50.0)
            else -> return 100.0
        }
        return sizes[_state.value.samples.size % sizes.size]
    }

    fun start(axis: Char) = launchTask {
        _state.value = CalState(axis = axis, busy = true)
        if (isBlocked()) throw CalFail(CalError.COMMAND, "busy")
        val lines = prepareSettings()
        val saved = GcodeLineParser.parseM503Settings(lines).stepsPerMm
        val steps = when (axis) {
            'X' -> saved.x
            'Y' -> saved.y
            'Z' -> saved.z
            else -> saved.e
        } ?: throw CalFail(CalError.BAD_VALUE, "M92")
        _state.update { it.copy(steps = steps) }
        goToStart(axis)
        setPhase(CalPhase.READY)
    }

    fun move() = launchTask {
        val axis = _state.value.axis ?: return@launchTask
        val distance = distance(axis)
        if (axis == 'E') {
            heat()
            cmd("M83")
            cmd("G1 E${f(distance)} F120", 90_000L)
            cmd("M400", 90_000L)
            cmd("M82")
        } else {
            val before = position(axis)
            val target = before + distance
            cmd("G90")
            cmd("G1 $axis${f(target)} F${if (axis == 'Z') 600 else 1200}", 90_000L)
            cmd("M400", 90_000L)
            if (abs(position(axis) - target) > 0.05) {
                setPhase(CalPhase.IDLE)
                throw CalFail(CalError.POSITION, axis.toString())
            }
        }
        setPhase(CalPhase.MOVED)
    }

    /** measured = real travelled distance in mm */
    fun answerNo(measured: Double) = launchTask {
        val axis = _state.value.axis ?: return@launchTask
        val commanded = distance(axis)
        val next = CalMath.newSteps(_state.value.steps, commanded, measured)
            ?: throw CalFail(CalError.BAD_VALUE, f(measured))
        if (axis == 'E') {
            cmd("M92 E${f(next)}")
            verifySteps(axis, next)
            _state.update { it.copy(steps = next, round = it.round + 1) }
        } else {
            _state.update { it.copy(samples = it.samples + (commanded to measured), round = it.round + 1) }
            log("38", "axis=$axis commanded=$commanded measured=$measured steps=$next")
        }
        goToStart(axis, first = false)
        setPhase(CalPhase.READY)
    }

    fun average(): Double {
        val s = _state.value
        if (s.samples.isEmpty()) return s.steps
        return CalMath.round2(s.samples.map { s.steps * it.first / it.second }.average())
    }

    fun saveAverage() = launchTask {
        val s = _state.value
        val axis = s.axis ?: return@launchTask
        if (s.samples.size < 5) return@launchTask
        val each = s.samples.map { s.steps * it.first / it.second }
        val avg = average()
        cmd("M92 $axis${f(avg)}")
        verifySteps(axis, avg)
        save()
        val date = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(java.util.Date())
        val rows = s.samples.mapIndexed { i, p -> "${i + 1}) ${f(p.first)} → ${f(p.second)} | ${f(each[i])}" }
        val report = "$date  $axis\nold ${f(s.steps)}\n" + rows.joinToString("\n") +
            "\naverage ${f(avg)}  spread ${f(each.max() - each.min())}"
        _state.update { it.copy(report = report, steps = avg) }
        setPhase(CalPhase.DONE)
    }

    fun answerYes() = launchTask {
        val axis = _state.value.axis ?: return@launchTask
        save()
        verifySteps(axis, _state.value.steps)
        if (axis == 'E') cmd("M104 S0")
        setPhase(CalPhase.DONE)
    }

    fun startNozzle() = launchTask {
        _state.value = CalState(axis = 'N', busy = true)
        if (isBlocked()) throw CalFail(CalError.COMMAND, "busy")
        val lines = prepareSettings()
        val oldZ = probeZ(lines) ?: throw CalFail(CalError.BAD_VALUE, "Probe Offset")
        cmd("M420 S0")
        cmd("G28", 120_000L)
        cmd("G90")
        cmd("G1 Z10 F600", 60_000L)
        cmd("G1 X100 Y100 F1200", 60_000L)
        cmd("G1 Z5 F600", 60_000L)
        cmd("M400", 90_000L)
        cmd("G92 Z10")
        cmd("G1 Z6 F300", 60_000L)
        cmd("M400", 60_000L)
        _state.update { it.copy(oldZ = oldZ, logicalZ = 6.0) }
        setPhase(CalPhase.READY)
    }

    fun nudge(delta: Double) = launchTask {
        val next = CalMath.round2(_state.value.logicalZ + delta)
        if (next < 3.0 || next > 10.0) throw CalFail(CalError.LIMIT, f(next))
        cmd("G90")
        cmd("G1 Z${f(next)} F300")
        cmd("M400")
        _state.update { it.copy(logicalZ = next) }
    }

    fun saveNozzle() = launchTask {
        val offset = CalMath.nozzleOffset(_state.value.oldZ, _state.value.logicalZ)
        cmd("M851 Z${f(offset)}")
        save()
        val saved = probeZ(cmd("M503"))
        if (saved == null || abs(saved - offset) > 0.006) throw CalFail(CalError.VERIFY, "M851")
        cmd("G28", 120_000L)
        setPhase(CalPhase.DONE)
    }

    fun cancel() {
        val axis = _state.value.axis
        job?.cancel()
        _state.update { it.copy(busy = false) }
        launchTask {
            if (axis == 'E') cmd("M104 S0")
            send("M501", 15_000L)
            if (axis == 'N') cmd("G28", 120_000L)
            _state.value = CalState(busy = true)
        }
    }

    fun leaveExtruder() {
        val s = _state.value
        if (s.axis != 'E' || s.phase == CalPhase.DONE) return
        job?.cancel()
        _state.update { it.copy(busy = false) }
        scope.launch { send("M104 S0", 10_000L) }
    }

    /** Local reset only (printer disconnected). */
    fun reset() {
        job?.cancel()
        _state.value = CalState()
    }

    private fun launchTask(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = CalError.NONE, detail = "") }
        val task = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } catch (e: CalFail) {
                log("28", "error=${e.error} detail=${e.detail}")
                _state.update { it.copy(error = e.error, detail = e.detail) }
                if (_state.value.axis == 'E') send("M104 S0", 10_000L)
            } finally {
                if (job === coroutineContext[Job]) _state.update { it.copy(busy = false) }
            }
        }
        job = task
        task.start()
    }

    private suspend fun cmd(command: String, timeoutMs: Long = 15_000L): List<String> {
        log("28", "cmd=$command")
        val result = send(command, timeoutMs)
        if (!result.succeeded) throw CalFail(CalError.COMMAND, "$command ${result.errorReason.orEmpty()}")
        return result.responseLines
    }

    /** Reload saved settings so M500 stores only the calibration change. */
    private suspend fun prepareSettings(): List<String> {
        send("M501", 15_000L) // fails on an empty EEPROM, which is acceptable
        val lines = cmd("M503")
        meshWasOn = lines.any { it.contains("M420 S1") }
        softWasOn = lines.any { it.contains("M211 S1") }
        cmd("M211 S1")
        return lines
    }

    private suspend fun save() {
        cmd(if (meshWasOn) "M420 S1" else "M420 S0")
        cmd(if (softWasOn) "M211 S1" else "M211 S0")
        cmd("M500")
    }

    private suspend fun goToStart(axis: Char, first: Boolean = true) {
        if (axis == 'E') {
            cmd("M302 P0")
            heat()
            return
        }
        cmd("M420 S0")
        cmd("G90")
        if (first) cmd(if (axis == 'Z') "G92 Z20" else "G92 X20 Y20 Z10")
        cmd("G1 Z20 F600", 60_000L)
        if (axis != 'Z') cmd("G1 X20 Y20 F1200", 60_000L)
        cmd("M400", 90_000L)
    }

    private suspend fun heat() {
        cmd("M104 S200")
        repeat(150) {
            val current = cmd("M105").firstNotNullOfOrNull { line ->
                GcodeLineParser.parseTemperatures(line)?.hotendCurrent
            }
            _state.update { it.copy(temp = current) }
            if (current != null && current >= 195.0) return
            delay(2_000L)
        }
        throw CalFail(CalError.HEAT_TIMEOUT, "M104")
    }

    private suspend fun position(axis: Char): Double {
        val regex = Regex("$axis:(-?\\d+(\\.\\d+)?)")
        return cmd("M114").firstNotNullOfOrNull { regex.find(it)?.groupValues?.get(1)?.toDouble() }
            ?: throw CalFail(CalError.POSITION, "M114")
    }

    private suspend fun verifySteps(axis: Char, expected: Double) {
        val saved = GcodeLineParser.parseM503Settings(cmd("M503")).stepsPerMm
        val value = when (axis) {
            'X' -> saved.x
            'Y' -> saved.y
            'Z' -> saved.z
            else -> saved.e
        }
        if (value == null || abs(value - expected) > 0.006) throw CalFail(CalError.VERIFY, "M92 $axis")
    }

    private fun probeZ(lines: List<String>): Double? {
        val regex = Regex("Probe Offset.*Z:(-?\\d+(\\.\\d+)?)")
        return lines.firstNotNullOfOrNull { regex.find(it)?.groupValues?.get(1)?.toDouble() }
    }

    private fun setPhase(phase: CalPhase) {
        _state.update { it.copy(phase = phase) }
        log("29", "axis=${_state.value.axis} phase=$phase round=${_state.value.round}")
    }

    private fun f(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun log(number: String, message: String) {
        if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_$number $message")
    }
}
