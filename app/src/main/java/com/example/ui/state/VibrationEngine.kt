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
    private val _live = MutableStateFlow<List<Float>>(emptyList())
    val live: StateFlow<List<Float>> = _live.asStateFlow()
    private var gravity = 0f
    private var count = 0
    val available: Boolean get() = sensor != null

    fun start() {
        synchronized(samples) { samples.clear() }
        manager.registerListener(this, sensor, 5_000)
    }

    fun stop(): List<FloatArray> {
        manager.unregisterListener(this)
        return synchronized(samples) { samples.toList() }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values.copyOf(3)
        synchronized(samples) { samples.add(v) }
        val m = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        gravity = if (gravity == 0f) m else gravity * 0.98f + m * 0.02f
        if (count++ % 4 == 0) _live.value = (_live.value + (m - gravity)).takeLast(80)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

object VibrationMath {
    fun rms(samples: List<FloatArray>): Double {
        if (samples.size < 10) return -1.0
        var sum = 0.0
        for (axis in 0..2) {
            val mean = samples.sumOf { it[axis].toDouble() } / samples.size
            sum += samples.sumOf { (it[axis] - mean) * (it[axis] - mean) } / samples.size
        }
        return sqrt(sum)
    }

    fun best(results: List<Pair<Int, Double>>): Int {
        val off = results.firstOrNull { it.first == 0 }?.second ?: return 0
        val top = results.filter { it.first != 0 }.minByOrNull { it.second } ?: return 0
        return if (top.second < off * 0.85) top.first else 0
    }
}

enum class VibPhase { IDLE, RUNNING, ASK, DONE, FAILED, STOPPED }

data class VibState(
    val phase: VibPhase = VibPhase.IDLE,
    val axis: Char = 'X',
    val number: Int = 0,
    val total: Int = 0,
    val action: String = "",
    val noise: Double = 0.0,
    val first: Double = 0.0,
    val score: Double = 0.0,
    val history: List<Double> = emptyList(),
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
    private var original = DoubleArray(14)
    private var current = DoubleArray(14)
    private var hasAccel = false
    private var atHigh = false
    private var positioned = false
    @Volatile private var stopRequested = false

    fun stop() { stopRequested = true }

    fun close() {
        if (_state.value.phase != VibPhase.RUNNING) _state.value = VibState()
    }

    fun start(axis: Char, recorder: AccelRecorder, keepRam: Boolean = false) {
        if (_state.value.phase == VibPhase.RUNNING) return
        stopRequested = false
        positioned = false
        _state.value = VibState(phase = VibPhase.RUNNING, axis = axis, total = if (axis == 'Z') 27 else 74,
            action = "آماده‌سازی و Home")
        scope.launch {
            var keep = false
            var loaded = false
            try {
                if (!keepRam) send("M501", 15_000L)
                current = read()
                original = current.copyOf()
                loaded = true
                run(axis, recorder)
                keep = !stopRequested
            } catch (e: IllegalStateException) {
                log(35, "error=${e.message}")
                _state.update { it.copy(error = e.message.orEmpty()) }
            } finally {
                recorder.stop()
                withContext(NonCancellable) {
                    send("M400", 120_000L)
                    if (loaded && !keep) writeAll(original)
                    if (positioned) {
                        if (axis == 'Z') {
                            send("G1 Z10 F600", 60_000L)
                        } else {
                            send("G1 X100 Y100 F1200", 60_000L)
                            send("G1 Z0 F600", 60_000L)
                        }
                        send("M400", 90_000L)
                    }
                }
                _state.update {
                    it.copy(phase = when {
                        keep -> VibPhase.DONE
                        it.error.isNotEmpty() -> VibPhase.FAILED
                        else -> VibPhase.STOPPED
                    })
                }
            }
        }
    }

    fun save() {
        val chosen = current.copyOf()
        scope.launch {
            send("M501", 15_000L)
            val ok = writeAll(chosen) && send("M500", 15_000L).succeeded
            _state.update { if (ok) it.copy(saved = true) else it.copy(error = "M500") }
        }
    }

    fun revert() {
        scope.launch {
            val ok = writeAll(original)
            _state.update { if (ok) VibState() else it.copy(error = "برگشت تنظیمات ناموفق") }
        }
    }

    private suspend fun read(): DoubleArray {
        val lines = cmd("M503")
        val values = checkNotNull(ToolsMath.parseTuning(lines)) { "M503" }
        val accel = ToolsMath.parseAccel(lines)
        hasAccel = accel.size == 3
        val sCurve = if (lines.any { it.contains("M205") && it.contains("C1") }) 1.0 else 0.0
        return (values + ToolsMath.parseZeta(lines) + (if (hasAccel) accel else listOf(0.0, 0.0, 0.0)) + sCurve)
            .toDoubleArray()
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

    private suspend fun apply(vararg indices: Int): Boolean {
        var ok = true
        indices.forEach {
            if ((it !in 10..12 || hasAccel) && !send(command(it, current), 15_000L).succeeded) ok = false
        }
        return ok
    }

    private suspend fun test(label: String, pattern: Char, recorder: AccelRecorder): Double {
        _state.update { it.copy(number = it.number + 1, action = label) }
        val value = measure(pattern, recorder)
        log(32, "n=${_state.value.number} $label rms=$value")
        _state.update { it.copy(score = value, history = (it.history + value).takeLast(30)) }
        return value
    }

    private fun skip(count: Int) = _state.update { it.copy(total = it.total - count) }

    private suspend fun run(axis: Char, recorder: AccelRecorder) {
        val z = axis == 'Z'
        cmd("G90")
        cmd("M211 S1")
        if (z) {
            cmd("G92 Z10")
        } else {
            cmd("G92 X100 Y100 Z0")
            cmd("G1 Z10 F600", 60_000L)
            cmd("G1 X20 Y20 F1200", 60_000L)
        }
        positioned = true
        cmd("M400", 90_000L)
        atHigh = false
        recorder.start()
        delay(1_000L)
        val noise = VibrationMath.rms(recorder.stop())
        check(noise >= 0.0) { "sensor" }
        val first = test("اندازه‌گیری تنظیمات فعلی", axis, recorder)
        _state.update { it.copy(noise = noise, first = first) }

        val fi = if (axis == 'X') 6 else 7
        val di = fi + 2
        if (!z) {
            tuneShaper(axis, fi, di, recorder)
            tuneCorner(recorder)
        }
        if (stopRequested) return

        val base = test("مرجع قبل از افزایش شتاب", axis, recorder)
        val limit = maxOf(base * 1.2, noise * 2.0)
        val accelIndex = when (axis) { 'X' -> 10; 'Y' -> 11; else -> 12 }
        val main = if (hasAccel) accelIndex else 4
        if (!z || hasAccel) ladder(axis, main, 1.25, limit, recorder) else skip(12)
        if (stopRequested) return
        ladder(axis, when (axis) { 'X' -> 0; 'Y' -> 1; else -> 2 }, 1.2, limit, recorder)

        if (!z) combine(axis, fi, di, recorder)
        if (stopRequested) return

        current[3] = minOf(current[3], current[4])
        val tuned = current.copyOf()
        current = original.copyOf()
        check(writeAll(current)) { "نوشتن تنظیمات قبلی" }
        val before = test("مقایسه نهایی: تنظیمات قبلی", axis, recorder)
        current = tuned
        check(writeAll(current)) { "نوشتن تنظیمات جدید" }
        val after = test("مقایسه نهایی: تنظیمات جدید", axis, recorder)
        if (after > maxOf(before * 1.2, noise * 2.0)) {
            current = original.copyOf()
            check(writeAll(current)) { "برگشت تنظیمات" }
            _state.update { it.copy(score = before) }
        }
        val changes = current.indices.filter { current[it] != original[it] }
            .map { "${names[it]}: ${f(original[it])} ← ${f(current[it])}" }
        _state.update { it.copy(changes = changes, action = "پایان تست‌ها") }
    }

    private suspend fun tuneShaper(axis: Char, fi: Int, di: Int, recorder: AccelRecorder) {
        var bestF = current[fi]
        var bestScore = Double.MAX_VALUE
        suspend fun tryF(value: Double) {
            if (stopRequested) return
            current[fi] = value
            if (!apply(fi)) { skip(1); return }
            val r = test("${names[fi]} = ${f(value)} هرتز", axis, recorder)
            if (r < bestScore) { bestScore = r; bestF = value }
        }
        for (v in listOf(0) + (15..70 step 5)) tryF(v.toDouble())
        if (bestF > 0.0) {
            val coarse = bestF
            tryF(coarse - 2); tryF(coarse + 2)
            val mid = bestF
            tryF(mid - 1); tryF(mid + 1)
        } else skip(4)
        current[fi] = bestF
        apply(fi)
        if (bestF == 0.0) { skip(5); return }
        var bestD = current[di]
        for (d in listOf(0.05, 0.1, 0.15, 0.2, 0.3)) {
            if (stopRequested) break
            current[di] = d
            if (!apply(di)) { skip(1); continue }
            val r = test("${names[di]} = ${f(d)}", axis, recorder)
            if (r < bestScore) { bestScore = r; bestD = d }
        }
        current[di] = bestD
        apply(di)
    }

    private suspend fun tuneCorner(recorder: AccelRecorder) {
        var bestS = current[13]
        var sScore = Double.MAX_VALUE
        for (s in listOf(0.0, 1.0)) {
            if (stopRequested) return
            current[13] = s
            if (!apply(13)) { skip(1); continue }
            val r = test(if (s > 0) "S-Curve روشن" else "S-Curve خاموش", 'S', recorder)
            if (r < sScore) { sScore = r; bestS = s }
        }
        current[13] = bestS
        apply(13)
        val start = current[5]
        val results = mutableListOf<Pair<Double, Double>>()
        for (k in listOf(0.5, 0.7, 1.0, 1.4, 2.0)) {
            if (stopRequested) break
            current[5] = start * k
            if (!apply(5)) { skip(1); continue }
            results.add(current[5] to test("Junction = ${String.format(Locale.US, "%.3f", current[5])}", 'S', recorder))
        }
        val low = results.minOfOrNull { it.second }
        current[5] = if (low == null) start else results.filter { it.second <= low * 1.1 }.maxOf { it.first }
        apply(5)
    }

    private suspend fun ladder(axis: Char, index: Int, factor: Double, limit: Double, recorder: AccelRecorder) {
        val speed = index <= 2
        val distance = if (axis == 'Z') 50.0 else 160.0
        var accepted = current[index]
        var used = 0
        var reason = "steps"
        val originalTravel = current[4]
        while (used < 12 && !stopRequested) {
            val next = accepted * factor
            val accel = if (hasAccel) {
                val max = current[when (axis) { 'X' -> 10; 'Y' -> 11; else -> 12 }]
                if (axis == 'Z') max else minOf(max, current[4])
            } else current[4]
            if (speed && next * next / accel > distance) { reason = "distance"; break }
            current[index] = next
            if (!speed && axis != 'Z') current[4] = maxOf(originalTravel, next)
            if (!(apply(index) && (speed || apply(4)))) { reason = "rejected"; break }
            val actual = read()[index]
            val clamped = actual < next * 0.99
            current[index] = actual
            used++
            val r = test("${names[index]} = ${f(actual)}", axis, recorder)
            if (r > limit) { reason = "vibration"; break }
            accepted = maxOf(accepted, actual)
            if (clamped) { reason = "firmware"; break }
        }
        skip(12 - used)
        current[index] = accepted
        if (!speed && axis != 'Z') current[4] = maxOf(originalTravel, accepted)
        apply(index)
        if (!speed) apply(4)
        log(35, "p=$index accepted=$accepted stop=$reason")
    }

    private suspend fun combine(axis: Char, fi: Int, di: Int, recorder: AccelRecorder) {
        val f0 = current[fi]
        val d0 = current[di]
        if (f0 == 0.0) { skip(18); return }
        var best = current.copyOf()
        var bestScore = Double.MAX_VALUE
        for (fr in listOf(f0 - 1, f0, f0 + 1)) for (dr in listOf(d0 - 0.03, d0, d0 + 0.03)) for (s in listOf(0.0, 1.0)) {
            if (stopRequested) return
            current[fi] = fr
            current[di] = dr.coerceIn(0.01, 0.9)
            current[13] = s
            if (!apply(fi, 13)) { skip(1); continue }
            val r = test("ترکیبی: ${f(fr)} هرتز، میرایی ${f(current[di])}، S=${s.toInt()}", axis, recorder)
            if (r < bestScore) { bestScore = r; best = current.copyOf() }
        }
        current = best
        apply(fi, 13)
    }

    private suspend fun measure(pattern: Char, recorder: AccelRecorder): Double {
        val results = mutableListOf<Double>()
        repeat(3) {
            recorder.start()
            if (pattern == 'S') {
                listOf("X100 Y60", "X100 Y100", "X60 Y100", "X60 Y60").forEach { cmd("G1 $it F60000", 60_000L) }
            } else {
                val low = if (pattern == 'Z') 10 else 20
                val high = if (pattern == 'Z') 60 else 180
                cmd("G1 $pattern${if (atHigh) low else high} F60000", 90_000L)
                atHigh = !atHigh
            }
            cmd("M400", 90_000L)
            delay(400L)
            val samples = recorder.stop()
            val value = VibrationMath.rms(if (pattern == 'S') samples else samples.takeLast(60))
            check(value >= 0.0) { "sensor" }
            results.add(value)
        }
        if (pattern == 'S') {
            cmd("G1 X20 Y20 F3000", 60_000L)
            atHigh = false
        }
        return results.sorted()[1]
    }

    private suspend fun cmd(command: String, timeoutMs: Long = 15_000L): List<String> {
        val result = send(command, timeoutMs)
        check(result.succeeded) { "$command ${result.errorReason.orEmpty()}" }
        return result.responseLines
    }

    private fun f(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun log(number: Int, message: String) {
        if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_$number $message")
    }
}
