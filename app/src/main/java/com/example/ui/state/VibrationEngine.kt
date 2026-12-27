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

enum class VibPhase { IDLE, RUNNING, DONE, WEAK, FAILED, STOPPED }

data class VibState(
    val phase: VibPhase = VibPhase.IDLE,
    val frequency: Int = 0,
    val step: Int = 0,
    val results: List<Pair<Int, Double>> = emptyList(),
    val wave: List<Float> = emptyList(),
    val best: Int = 0,
    val saved: Boolean = false,
    val error: String = ""
)

class VibrationEngine(
    private val scope: CoroutineScope,
    private val send: suspend (String, Long) -> CommandExecutionResult
) {
    val candidates = listOf(0, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70)
    private val _state = MutableStateFlow(VibState())
    val state: StateFlow<VibState> = _state.asStateFlow()

    @Volatile
    private var stopRequested = false

    fun stop() {
        stopRequested = true
    }

    fun close() {
        if (_state.value.phase != VibPhase.RUNNING) _state.value = VibState()
    }

    fun start(axis: Char, recorder: AccelRecorder) {
        if (_state.value.phase == VibPhase.RUNNING) return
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

    private var lastAxis = 'X'
    private var lastZeta = 0.1

    fun save() {
        val best = _state.value.best
        scope.launch {
            send("M501", 15_000L)
            var result = send("M593 $lastAxis F${f(best.toDouble())} D${f(lastZeta)}", 15_000L)
            if (result.succeeded) result = send("M500", 15_000L)
            _state.update {
                if (result.succeeded) it.copy(saved = true)
                else it.copy(error = result.errorReason.orEmpty())
            }
        }
    }

    private suspend fun run(axis: Char, recorder: AccelRecorder) {
        send("M501", 15_000L)
        val lines = cmd("M503")
        val values = checkNotNull(ToolsMath.parseTuning(lines)) { "M503" }
        val zeta = ToolsMath.parseZeta(lines)[if (axis == 'X') 0 else 1]
        val oldFrequency = values[if (axis == 'X') 6 else 7]
        val oldTravel = values[4]
        lastAxis = axis
        lastZeta = zeta
        var chosen: Double? = null
        try {
            cmd("G28", 120_000L)
            cmd("G90")
            cmd("G1 Z20 F600", 60_000L)
            cmd("G1 X80 Y80 F1200", 60_000L)
            cmd("M400", 90_000L)
            cmd("M204 T800")

            recorder.start()
            delay(1_000L)
            val noise = VibrationMath.rms(recorder.stop())
            check(noise >= 0.0) { "sensor" }

            val results = mutableListOf<Pair<Int, Double>>()
            candidates.forEachIndexed { index, frequency ->
                if (stopRequested) return@forEachIndexed
                _state.update { it.copy(frequency = frequency, step = index + 1) }
                cmd("M593 $axis F$frequency D${f(zeta)}")
                var total = 0.0
                var count = 0
                for (move in 0 until 6) {
                    if (stopRequested) break
                    val target = if (move % 2 == 0) 120 else 80
                    recorder.start()
                    cmd("G1 $axis$target F6000", 60_000L)
                    cmd("M400", 60_000L)
                    delay(400L)
                    val samples = recorder.stop().takeLast(100)
                    val value = VibrationMath.rms(samples)
                    check(value >= 0.0) { "sensor" }
                    total += value
                    count++
                    _state.update { s -> s.copy(wave = samples.map { it[0] + it[1] + it[2] }) }
                }
                if (count == 6) {
                    results.add(frequency to total / count)
                    log("axis=$axis f=$frequency rms=${total / count}")
                    _state.update { it.copy(results = results.toList()) }
                }
            }

            if (stopRequested) {
                _state.update { it.copy(phase = VibPhase.STOPPED) }
            } else if (results.first().second < noise * 1.5) {
                _state.update { it.copy(phase = VibPhase.WEAK) }
            } else {
                val best = VibrationMath.best(results)
                chosen = best.toDouble()
                _state.update { it.copy(best = best) }
            }
        } finally {
            withContext(NonCancellable) {
                send("M400", 60_000L)
                send("M204 T${f(oldTravel)}", 15_000L)
                val frequency = chosen ?: oldFrequency
                val restored = send("M593 $axis F${f(frequency)} D${f(zeta)}", 15_000L)
                if (chosen != null) {
                    _state.update {
                        if (restored.succeeded) it.copy(phase = VibPhase.DONE)
                        else it.copy(phase = VibPhase.FAILED, error = restored.errorReason.orEmpty())
                    }
                }
            }
        }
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
