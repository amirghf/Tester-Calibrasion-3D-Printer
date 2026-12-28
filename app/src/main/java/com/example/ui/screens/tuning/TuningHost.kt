package com.example.ui.screens.tuning

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.*
import com.example.ui.state.*
import java.util.Locale

@Composable
fun TuningHost(
    tools: ToolsEngine,
    vibration: VibrationEngine,
    connected: Boolean,
    blocked: Boolean
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.vib_manual)) })
            Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.vib_auto)) })
        }
        if (tab == 0) {
            MotionTuningScreen(tools, connected, blocked, Modifier.weight(1f))
        } else {
            AutoVibration(vibration, connected, blocked, Modifier.weight(1f))
        }
    }
}

@Composable
private fun AutoVibration(engine: VibrationEngine, connected: Boolean, blocked: Boolean, modifier: Modifier) {
    val s by engine.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val recorder = remember { AccelRecorder(context) }
    DisposableEffect(Unit) { onDispose { engine.stop() } }
    LaunchedEffect(connected) { if (!connected) engine.stop() }
    val free = connected && !blocked && recorder.available && s.phase == VibPhase.IDLE

    LcdScreen(modifier) {
        LcdPanel {
            HelpCard("گوشی را محکم به قطعه متحرک بچسبان: برای X و Z روی کله، برای Y روی صفحه. کابل گیر نکند و شیشه خالی باشد. اپ تنظیمات را یکی‌یکی تغییر می‌دهد و اندازه می‌گیرد. هر ۲۰ تست می‌پرسد ادامه بدهد یا نه. در پایان «ذخیره» را بزن.")
            if (!connected) Text(stringResource(R.string.cal_connect))
            if (!recorder.available) Text(stringResource(R.string.vib_no_sensor))
            listOf('X', 'Y', 'Z').forEach { axis ->
                Button(
                    onClick = { engine.start(axis, recorder) },
                    enabled = free,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) { Text("لرزش‌گیری خودکار $axis") }
            }
        }
    }

    if (s.phase == VibPhase.IDLE) return
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.vib_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    when (s.phase) {
                        VibPhase.DONE -> "تمام شد"
                        VibPhase.STOPPED -> "متوقف شد. تنظیمات قبلی برگشت."
                        VibPhase.FAILED -> "خطا: " + s.error
                        else -> s.status
                    }
                )
                Text("تعداد تست: ${s.trials}")
                LtrText(text = String.format(Locale.US, "noise %.3f\nstart %.3f\nnow %.3f", s.noise, s.first, s.score))
                s.changes.forEach { Text(it) }
                if (s.saved) Text(stringResource(R.string.tune_saved))
            }
        },
        confirmButton = {
            when {
                s.phase == VibPhase.ASK -> Button(onClick = { engine.proceed() }) { Text("ادامه") }
                s.phase == VibPhase.DONE && !s.saved ->
                    Button(onClick = { engine.save() }) { Text(stringResource(R.string.tune_save)) }
            }
        },
        dismissButton = {
            Row {
                if (s.phase == VibPhase.ASK) TextButton(onClick = { engine.finish() }) { Text("کافی است") }
                if (s.phase == VibPhase.RUNNING || s.phase == VibPhase.ASK) {
                    TextButton(onClick = { engine.stop() }) { Text("توقف و برگشت") }
                } else {
                    TextButton(onClick = { engine.close() }) { Text(stringResource(R.string.vib_close)) }
                }
            }
        }
    )
}
