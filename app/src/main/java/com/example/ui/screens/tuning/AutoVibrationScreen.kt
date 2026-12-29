package com.example.ui.screens.tuning

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.*
import com.example.ui.state.*
import java.util.Locale

@Composable
fun AutoVibration(
    engine: VibrationEngine,
    connected: Boolean,
    blocked: Boolean,
    onEmergency: () -> Unit,
    modifier: Modifier
) {
    val s by engine.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val recorder = remember { AccelRecorder(context) }
    val wave by recorder.live.collectAsStateWithLifecycle()
    val view = LocalView.current
    val running = s.phase == VibPhase.RUNNING
    DisposableEffect(Unit) { onDispose { engine.stop() } }
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(connected) { if (!connected) engine.stop() }

    LcdScreen(modifier) {
        LcdPanel {
            HelpCard("گوشی را محکم به قطعه متحرک بچسبان: برای X و Z روی کله، برای Y روی صفحه. قبل از شروع هد و صفحه را وسط ببر (برای Z حداقل ۶ سانتی‌متر بالای هد خالی باشد)، شیشه خالی باشد، کابل گیر نکند و کنار دستگاه بمان. سرعت و شتاب تا حد فرمویر بالا می‌رود.")
            if (!connected) Text(stringResource(R.string.cal_connect))
            if (!recorder.available) Text(stringResource(R.string.vib_no_sensor))
            listOf('X', 'Y', 'Z').forEach { axis ->
                Button(
                    onClick = { engine.start(axis, recorder) },
                    enabled = connected && !blocked && recorder.available && s.phase == VibPhase.IDLE,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) { Text("لرزش‌گیری خودکار $axis") }
            }
        }
    }

    if (s.phase == VibPhase.IDLE) return
    val line = MaterialTheme.colorScheme.primary
    AlertDialog(
        onDismissRequest = {},
        title = { Text("محور ${s.axis} — تست ${s.number} از ${s.total}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(
                    progress = { (s.number.toFloat() / s.total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    when (s.phase) {
                        VibPhase.DONE -> "تمام شد"
                        VibPhase.STOPPED -> "متوقف شد. تنظیمات قبلی برگشت."
                        VibPhase.FAILED -> "خطا: ${s.error}"
                        else -> s.action
                    }
                )
                Text("لرزش زنده گوشی", style = MaterialTheme.typography.labelMedium)
                Canvas(Modifier.fillMaxWidth().height(60.dp)) {
                    val top = maxOf(1f, wave.maxOfOrNull { kotlin.math.abs(it) } ?: 1f)
                    val step = size.width / 79f
                    for (i in 1 until wave.size) {
                        drawLine(
                            line,
                            Offset((i - 1) * step, size.height / 2 - wave[i - 1] / top * size.height / 2),
                            Offset(i * step, size.height / 2 - wave[i] / top * size.height / 2),
                            2.dp.toPx()
                        )
                    }
                }
                Text("نتیجه تست‌ها (کوتاه‌تر = لرزش کمتر)", style = MaterialTheme.typography.labelMedium)
                Canvas(Modifier.fillMaxWidth().height(60.dp)) {
                    val top = s.history.maxOrNull()?.takeIf { it > 0 } ?: 1.0
                    val w = size.width / 30
                    s.history.forEachIndexed { i, v ->
                        val h = (v / top).toFloat() * size.height
                        drawRect(line, Offset(i * w, size.height - h), Size(w * 0.7f, h))
                    }
                }
                LtrText(text = String.format(Locale.US, "noise %.3f\nstart %.3f\nnow %.3f", s.noise, s.first, s.score))
                s.changes.forEach { Text(it) }
                if (s.saved) Text(stringResource(R.string.tune_saved))
                if (s.phase == VibPhase.DONE && s.error.isNotEmpty()) Text("خطا: ${s.error}")
                Button(
                    onClick = { engine.stop(); onEmergency() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("توقف اضطراری") }
                if (s.phase == VibPhase.DONE) {
                    OutlinedButton(
                        onClick = { engine.start(s.axis, recorder, keepRam = true) },
                        enabled = connected,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("تست دوباره از این مقدارها") }
                    OutlinedButton(onClick = { engine.revert() }, modifier = Modifier.fillMaxWidth()) {
                        Text("برگشت به تنظیمات قبلی")
                    }
                }
            }
        },
        confirmButton = {
            if (s.phase == VibPhase.DONE && !s.saved) {
                Button(onClick = { engine.save() }) { Text(stringResource(R.string.tune_save)) }
            }
        },
        dismissButton = {
            if (running) TextButton(onClick = { engine.stop() }) { Text("توقف و برگشت") }
            else TextButton(onClick = { engine.close() }) { Text(stringResource(R.string.vib_close)) }
        }
    )
}
