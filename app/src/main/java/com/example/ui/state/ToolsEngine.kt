package com.example.ui.state

import android.util.Log
import com.example.BuildConfig
import com.example.core.serial.CommandExecutionResult
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ToolsState(
    val busy: Boolean = false,
    val error: String = "",
    val inputs: Map<String, Boolean> = emptyMap(),
    val values: List<Double> = emptyList(),
    val zeta: List<Double> = listOf(0.1, 0.1),
    val accel: List<Double> = emptyList(),
    val sCurve: Boolean = false,
    val revision: Int = 0,
    val applied: Boolean = false,
    val saved: Boolean = false
)

object ToolsMath {
    // order: feedX, feedY, feedZ, printAccel, travelAccel, junction, shaperX, shaperY
    private val ranges = listOf(
        1.0..300.0, 1.0..300.0, 1.0..30.0, 10.0..3000.0,
        10.0..3000.0, 0.005..0.5, 10.0..100.0, 10.0..100.0
    )
    private val accelRanges = listOf(10.0..3000.0, 10.0..3000.0, 10.0..500.0)

    fun isValid(index: Int, value: Double): Boolean =
        value in ranges[index] || (index >= 6 && value == 0.0)

    fun isValidZeta(value: Double): Boolean = value in 0.01..0.4

    fun isValidAccel(index: Int, value: Double): Boolean = value in accelRanges[index]

    fun parseInputs(lines: List<String>): Map<String, Boolean> =
        lines.mapNotNull { line ->
            val parts = line.trim().split(": ")
            if (parts.size == 2 && (parts[1] == "open" || parts[1] == "TRIGGERED")) {
                parts[0] to (parts[1] == "TRIGGERED")
            } else null
        }.toMap()

    private fun find(lines: List<String>, start: String, letter: String): Double? {
        val line = lines.map { it.substringAfter("echo:").trim() }
            .firstOrNull { it.startsWith(start) } ?: return null
        return Regex(" $letter(-?\\d+(\\.\\d+)?)").find(line)?.groupValues?.get(1)?.toDouble()
    }

    fun parseTuning(lines: List<String>): List<Double>? {
        val list = listOf(
            find(lines, "M203", "X"), find(lines, "M203", "Y"), find(lines, "M203", "Z"),
            find(lines, "M204", "P"), find(lines, "M204", "T"), find(lines, "M205", "J"),
            find(lines, "M593 X", "F"), find(lines, "M593 Y", "F")
        )
        return if (list.any { it == null }) null else list.filterNotNull()
    }

    fun parseZeta(lines: List<String>): List<Double> =
        listOf(find(lines, "M593 X", "D") ?: 0.1, find(lines, "M593 Y", "D") ?: 0.1)

    /** Empty when the firmware does not report M201. */
    fun parseAccel(lines: List<String>): List<Double> {
        val list = listOfNotNull(
            find(lines, "M201", "X"), find(lines, "M201", "Y"), find(lines, "M201", "Z")
        )
        return if (list.size == 3) list else emptyList()
    }
}

class ToolsEngine(
    private val scope: CoroutineScope,
    private val send: suspend (String, Long) -> CommandExecutionResult
) {
    private val _state = MutableStateFlow(ToolsState())
    val state: StateFlow<ToolsState> = _state.asStateFlow()

    suspend fun poll() {
        if (_state.value.busy) return
        val result = send("M119", 10_000L)
        if (result.succeeded) {
            val inputs = ToolsMath.parseInputs(result.responseLines)
            if (inputs != _state.value.inputs) log("31", "inputs=$inputs")
            _state.update { it.copy(inputs = inputs) }
        }
        send("M105", 10_000L)
    }

    fun bltouch(command: String) = task { cmd(command) }

    fun load() = task {
        send("M501", 15_000L) // fails on an empty EEPROM, which is acceptable
        read()
        _state.update { it.copy(applied = false, saved = false) }
    }

    fun apply(v: List<Double>, zeta: List<Double>, accel: List<Double>, sCurve: Boolean) = task {
        if (v.size != 8 || v.indices.any { !ToolsMath.isValid(it, v[it]) }) error("value")
        if (zeta.size != 2 || zeta.any { !ToolsMath.isValidZeta(it) }) error("value")
        if (accel.indices.any { !ToolsMath.isValidAccel(it, accel[it]) }) error("value")
        cmd("M400", 90_000L)
        write(v, zeta, accel, sCurve)
        read()
        verify(v, zeta, accel)
        _state.update { it.copy(applied = true, saved = false) }
    }

    fun testMove(axis: Char) = task {
        val values = _state.value.values
        val speed = if (axis == 'X') values[0] else values[1]
        val feed = f(speed * 60.0)
        cmd("G28", 120_000L)
        cmd("G90")
        cmd("G1 Z20 F600", 60_000L)
        cmd("G1 X20 Y20 F1200", 60_000L)
        repeat(5) {
            cmd("G1 ${axis}150 F$feed", 90_000L)
            cmd("G1 ${axis}20 F$feed", 90_000L)
        }
        cmd("M400", 120_000L)
    }

    fun save() = task {
        val current = _state.value
        if (current.values.size != 8) error("value")
        send("M501", 15_000L) // restore everything a test may have changed
        write(current.values, current.zeta, current.accel, current.sCurve)
        cmd("M500")
        read()
        verify(current.values, current.zeta, current.accel)
        _state.update { it.copy(applied = false, saved = true) }
    }

    fun reset() {
        _state.value = ToolsState()
    }

    private suspend fun write(v: List<Double>, zeta: List<Double>, accel: List<Double>, sCurve: Boolean) {
        cmd("M203 X${f(v[0])} Y${f(v[1])} Z${f(v[2])}")
        if (accel.size == 3) cmd("M201 X${f(accel[0])} Y${f(accel[1])} Z${f(accel[2])}")
        cmd("M204 P${f(v[3])} T${f(v[4])}")
        cmd("M205 J${String.format(Locale.US, "%.3f", v[5])} C${if (sCurve) 1 else 0}")
        cmd("M593 X F${f(v[6])} D${f(zeta[0])}")
        cmd("M593 Y F${f(v[7])} D${f(zeta[1])}")
    }

    private fun verify(v: List<Double>, zeta: List<Double>, accel: List<Double>) {
        val now = _state.value
        val wrong = now.values.indices.any { abs(now.values[it] - v[it]) > 0.06 } ||
            now.zeta.indices.any { abs(now.zeta[it] - zeta[it]) > 0.011 } ||
            now.accel.size != accel.size ||
            accel.indices.any { abs(now.accel[it] - accel[it]) > 0.06 }
        if (wrong) error("verify")
    }

    private suspend fun read() {
        val lines = cmd("M503")
        val values = ToolsMath.parseTuning(lines) ?: error("M503")
        val sCurve = lines.any { it.contains("M205") && it.contains("C1") }
        _state.update {
            it.copy(values = values, zeta = ToolsMath.parseZeta(lines),
                accel = ToolsMath.parseAccel(lines), sCurve = sCurve, revision = it.revision + 1)
        }
    }

    private fun task(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = "") }
        scope.launch {
            try {
                block()
            } catch (e: IllegalStateException) {
                _state.update { it.copy(error = e.message.orEmpty()) }
                log("30", "error=${e.message}")
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun cmd(command: String, timeoutMs: Long = 15_000L): List<String> {
        log("30", "cmd=$command")
        val result = send(command, timeoutMs)
        check(result.succeeded) { "$command ${result.errorReason.orEmpty()}" }
        return result.responseLines
    }

    private fun f(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun log(number: String, message: String) {
        if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_$number $message")
    }
}
