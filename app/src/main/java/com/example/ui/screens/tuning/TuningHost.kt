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
private fun AutoVibration(
    engine: VibrationEngine,
    connected: Boolean,
    blocked: Boolean,
    modifier: Modifier
) {
    val s by engine.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val recorder = remember { AccelRecorder(context) }
    DisposableEffect(Unit) { onDispose { engine.stop() } }
    LaunchedEffect(connected) { if (!connected) engine.stop() }
    val free = connected && !blocked && recorder.available && s.phase != VibPhase.RUNNING

    LcdScreen(modifier) {
        LcdPanel {
            Text(stringResource(R.string.vib_help))
            if (!connected) Text(stringResource(R.string.cal_connect))
            if (!recorder.available) Text(stringResource(R.string.vib_no_sensor))
            listOf('X', 'Y').forEach { axis ->
                Button(
                    onClick = { engine.start(axis, recorder) },
                    enabled = free,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) { Text(stringResource(R.string.vib_start, axis.toString())) }
            }
        }
    }

    if (s.phase != VibPhase.IDLE) {
        VibrationDialog(s, engine)
    }
}

@Composable
private fun VibrationDialog(s: VibState, engine: VibrationEngine) {
    val color = LcdColors.value
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.vib_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val status = when (s.phase) {
                    VibPhase.RUNNING -> R.string.cal_busy
                    VibPhase.DONE -> if (s.best == 0) R.string.vib_keep_off else R.string.vib_done
                    VibPhase.WEAK -> R.string.vib_weak
                    VibPhase.STOPPED -> R.string.vib_stopped
                    else -> R.string.cal_err_command
                }
                Text(stringResource(status))
                LtrText(text = "F=${s.frequency} Hz  ${s.step}/${engine.candidates.size}")
                Canvas(Modifier.fillMaxWidth().height(90.dp)) {
                    val wave = s.wave
                    if (wave.size > 1) {
                        val mean = wave.average().toFloat()
                        val peak = wave.maxOf { kotlin.math.abs(it - mean) }.coerceAtLeast(0.5f)
                        fun point(i: Int) = Offset(
                            size.width * i / (wave.size - 1),
                            size.height / 2 - (wave[i] - mean) / peak * size.height / 2
                        )
                        for (i in 1 until wave.size) drawLine(color, point(i - 1), point(i), 2f)
                    }
                }
                val max = s.results.maxOfOrNull { it.second } ?: 1.0
                s.results.forEach { (frequency, rms) ->
                    LtrText(text = "$frequency Hz   ${String.format(Locale.US, "%.3f", rms)}")
                    LinearProgressIndicator(
                        progress = { (rms / max).toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (s.phase == VibPhase.DONE && s.best != 0) LtrText(text = "Best: ${s.best} Hz")
                if (s.error.isNotEmpty()) LtrText(text = s.error)
                if (s.saved) Text(stringResource(R.string.tune_saved))
            }
        },
        confirmButton = {
            if (s.phase == VibPhase.RUNNING) {
                Button(onClick = { engine.stop() }) { Text(stringResource(R.string.vib_stop)) }
            } else if (s.phase == VibPhase.DONE && !s.saved) {
                Button(onClick = { engine.save() }) { Text(stringResource(R.string.tune_save)) }
            }
        },
        dismissButton = {
            if (s.phase != VibPhase.RUNNING) {
                TextButton(onClick = { engine.close() }) { Text(stringResource(R.string.vib_close)) }
            }
        }
    )
}
