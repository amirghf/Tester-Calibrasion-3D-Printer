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

    fun isValid(index: Int, value: Double): Boolean =
        value in ranges[index] || (index >= 6 && value == 0.0)

    fun parseInputs(lines: List<String>): Map<String, Boolean> =
        lines.mapNotNull { line ->
            val parts = line.trim().split(": ")
            if (parts.size == 2 && (parts[1] == "open" || parts[1] == "TRIGGERED")) {
                parts[0] to (parts[1] == "TRIGGERED")
            } else null
        }.toMap()

    private fun find(lines: List<String>, start: String, letter: String): Double? {
        val line = lines.map { it.trim() }.firstOrNull { it.startsWith(start) } ?: return null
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

    fun apply(v: List<Double>, sCurve: Boolean) = task {
        if (v.size != 8 || v.indices.any { !ToolsMath.isValid(it, v[it]) }) error("value")
        val zeta = _state.value.zeta
        cmd("M400", 90_000L)
        cmd("M203 X${f(v[0])} Y${f(v[1])} Z${f(v[2])}")
        cmd("M204 P${f(v[3])} T${f(v[4])}")
        cmd("M205 J${String.format(Locale.US, "%.3f", v[5])} C${if (sCurve) 1 else 0}")
        cmd("M593 X F${f(v[6])} D${f(zeta[0])}")
        cmd("M593 Y F${f(v[7])} D${f(zeta[1])}")
        read()
        val now = _state.value.values
        if (now.indices.any { abs(now[it] - v[it]) > 0.06 }) error("verify")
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
        val v = _state.value.values
        val zeta = _state.value.zeta
        val sCurve = _state.value.sCurve
        if (v.size != 8) error("value")
        send("M501", 15_000L) // restore everything a test may have changed
        cmd("M203 X${f(v[0])} Y${f(v[1])} Z${f(v[2])}")
        cmd("M204 P${f(v[3])} T${f(v[4])}")
        cmd("M205 J${String.format(Locale.US, "%.3f", v[5])} C${if (sCurve) 1 else 0}")
        cmd("M593 X F${f(v[6])} D${f(zeta[0])}")
        cmd("M593 Y F${f(v[7])} D${f(zeta[1])}")
        cmd("M500")
        read()
        val now = _state.value.values
        if (now.indices.any { abs(now[it] - v[it]) > 0.06 }) error("verify")
        _state.update { it.copy(applied = false, saved = true) }
    }

    fun reset() {
        _state.value = ToolsState()
    }

    private suspend fun read() {
        val lines = cmd("M503")
        val values = ToolsMath.parseTuning(lines) ?: error("M503")
        val sCurve = lines.any { it.startsWith("M205") && it.contains("C1") }
        _state.update {
            it.copy(values = values, zeta = ToolsMath.parseZeta(lines), sCurve = sCurve,
                revision = it.revision + 1)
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
