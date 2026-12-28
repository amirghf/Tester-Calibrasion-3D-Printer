package com.example.ui.screens.calibration

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.*
import com.example.ui.state.*
import java.util.Locale

private const val E_MARK_MM = 120.0

private fun fmt(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun parseNumber(text: String): Double? = text.trim().map { c ->
    when (c) {
        in '۰'..'۹' -> '0' + (c - '۰')
        in '٠'..'٩' -> '0' + (c - '٠')
        '٫', ',' -> '.'
        else -> c
    }
}.joinToString("").toDoubleOrNull()

@Composable
fun AxisCalibrationScreen(
    axis: Char,
    engine: CalibrationEngine,
    connected: Boolean,
    modifier: Modifier = Modifier
) {
    val s by engine.state.collectAsStateWithLifecycle()
    var measured by rememberSaveable { mutableStateOf("") }
    var inputError by rememberSaveable { mutableStateOf(false) }
    val isE = axis == 'E'
    val distance = engine.distance(axis).toInt()

    LaunchedEffect(connected) { if (!connected) engine.reset() }
    DisposableEffect(Unit) { onDispose { if (isE) engine.leaveExtruder() } }

    CalFrame(modifier, s, axis, connected, engine) {
        HelpCard(HelpTexts.cal(axis))
        if (!isE) CalResults(s, axis, engine, connected && !s.busy)
        LcdValue(stringResource(R.string.cal_steps), if (s.axis == axis) fmt(s.steps) else "—",
            LcdColors.value, Modifier.fillMaxWidth())
        if (isE && s.temp != null) {
            LcdValue(stringResource(R.string.lcd_sensor_temp), fmt(s.temp ?: 0.0),
                LcdColors.target, Modifier.fillMaxWidth())
        }
        val phase = if (s.axis == axis) s.phase else CalPhase.IDLE
        val free = connected && !s.busy
        when (phase) {
            CalPhase.IDLE -> {
                Text(stringResource(if (isE) R.string.cal_warn_e else R.string.cal_warn_axis))
                BigButton(stringResource(R.string.cal_begin), free) { engine.start(axis) }
            }
            CalPhase.READY -> {
                Text(stringResource(if (isE) R.string.cal_mark_e else R.string.cal_mark_axis))
                BigButton(stringResource(R.string.cal_move, distance), free) {
                    measured = ""
                    inputError = false
                    engine.move()
                }
            }
            CalPhase.MOVED -> {
                Text(stringResource(R.string.cal_question, distance),
                    style = MaterialTheme.typography.titleMedium)
                if (isE) {
                    BigButton(stringResource(R.string.cal_yes_save), free) { engine.answerYes() }
                } else {
                    BigButton("دقیقاً درست بود", free) { engine.answerNo(engine.distance(axis)) }
                }
                OutlinedTextField(
                    value = measured,
                    onValueChange = { measured = it; inputError = false },
                    label = { Text(stringResource(if (isE) R.string.cal_remaining else R.string.cal_measured)) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                    modifier = Modifier.fillMaxWidth()
                )
                BigButton(stringResource(R.string.cal_no), free) {
                    val input = parseNumber(measured)
                    val real = if (input == null) null else if (isE) E_MARK_MM - input else input
                    if (real == null || CalMath.newSteps(s.steps, distance.toDouble(), real) == null) {
                        inputError = true
                    } else {
                        engine.answerNo(real)
                    }
                }
                if (inputError) {
                    Text(stringResource(R.string.cal_invalid), color = MaterialTheme.colorScheme.error)
                }
            }
            CalPhase.DONE -> {
                Text(stringResource(R.string.cal_done_saved), style = MaterialTheme.typography.titleLarge,
                    color = LcdColors.value)
                BigButton(stringResource(R.string.cal_restart), free) { engine.start(axis) }
            }
        }
    }
}

@Composable
fun NozzleCalibrationScreen(
    engine: CalibrationEngine,
    connected: Boolean,
    modifier: Modifier = Modifier
) {
    val s by engine.state.collectAsStateWithLifecycle()
    LaunchedEffect(connected) { if (!connected) engine.reset() }

    CalFrame(modifier, s, 'N', connected, engine) {
        HelpCard(HelpTexts.cal('N'))
        val phase = if (s.axis == 'N') s.phase else CalPhase.IDLE
        val free = connected && !s.busy
        LcdValue(stringResource(R.string.nozzle_offset),
            if (s.axis == 'N') fmt(CalMath.nozzleOffset(s.oldZ, s.logicalZ)) else "—",
            LcdColors.value, Modifier.fillMaxWidth())
        when (phase) {
            CalPhase.IDLE -> {
                Text(stringResource(R.string.cal_warn_nozzle))
                BigButton(stringResource(R.string.cal_begin), free) { engine.startNozzle() }
            }
            CalPhase.READY, CalPhase.MOVED -> {
                Text(stringResource(R.string.nozzle_paper))
                listOf(0.1, 0.05, 0.01).forEach { amount ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { engine.nudge(-amount) },
                            enabled = free,
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) { Text(stringResource(R.string.nozzle_down, fmt(amount))) }
                        FilledTonalButton(
                            onClick = { engine.nudge(amount) },
                            enabled = free,
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) { Text(stringResource(R.string.nozzle_up, fmt(amount))) }
                    }
                }
                BigButton(stringResource(R.string.nozzle_save), free) { engine.saveNozzle() }
            }
            CalPhase.DONE -> {
                Text(stringResource(R.string.cal_done_saved), style = MaterialTheme.typography.titleLarge,
                    color = LcdColors.value)
                BigButton(stringResource(R.string.cal_restart), free) { engine.startNozzle() }
            }
        }
    }
}

@Composable
private fun CalFrame(
    modifier: Modifier,
    s: CalState,
    axis: Char,
    connected: Boolean,
    engine: CalibrationEngine,
    content: @Composable ColumnScope.() -> Unit
) {
    val other = s.axis != null && s.axis != axis &&
        (s.phase == CalPhase.READY || s.phase == CalPhase.MOVED || s.busy)
    LcdScreen(modifier) {
        LcdPanel {
            if (!connected) Text(stringResource(R.string.cal_connect))
            if (s.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.cal_busy))
            }
            if (s.axis == axis && s.error != CalError.NONE) {
                val res = when (s.error) {
                    CalError.COMMAND -> R.string.cal_err_command
                    CalError.BAD_VALUE -> R.string.cal_invalid
                    CalError.POSITION -> R.string.cal_err_position
                    CalError.HEAT_TIMEOUT -> R.string.cal_err_heat
                    CalError.VERIFY -> R.string.cal_err_verify
                    else -> R.string.cal_err_limit
                }
                Text(stringResource(res), color = MaterialTheme.colorScheme.error)
                LtrText(text = s.detail)
            }
            if (s.axis == axis) Text(stringResource(R.string.cal_round, s.round))
            if (other) Text(stringResource(R.string.cal_other)) else content()
            if (other || (s.axis == axis && s.phase != CalPhase.DONE)) {
                OutlinedButton(
                    onClick = { engine.cancel() },
                    enabled = connected,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.cal_cancel)) }
            }
        }
    }
}

@Composable
private fun BigButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(56.dp)) {
        Text(text)
    }
}

@Composable
private fun CalResults(s: CalState, axis: Char, engine: CalibrationEngine, free: Boolean) {
    val prefs = LocalContext.current.getSharedPreferences("cal_history", 0)
    var history by remember(axis) { mutableStateOf(prefs.getString("h$axis", "").orEmpty()) }
    LaunchedEffect(s.report) {
        if (s.axis == axis && s.report.isNotEmpty() && !history.contains(s.report)) {
            history = (listOf(s.report) + history.split("\n\n").filter { it.isNotEmpty() })
                .take(10).joinToString("\n\n")
            prefs.edit().putString("h$axis", history).apply()
        }
    }
    if (s.axis == axis && s.samples.isNotEmpty()) {
        Text("تست‌ها: ${s.samples.size} از حداقل ۵")
        s.samples.forEachIndexed { i, p ->
            LtrText(text = "${i + 1}) ${fmt(p.first)} → ${fmt(p.second)} mm")
        }
        if (s.phase != CalPhase.DONE) LtrText(text = "Average: ${fmt(engine.average())}")
        if (s.samples.size >= 5 && s.phase == CalPhase.READY) {
            BigButton("ذخیره میانگین", free) { engine.saveAverage() }
        }
    }
    if (history.isNotEmpty()) {
        var show by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { show = !show }) { Text("سوابق کالیبراسیون") }
        if (show) LtrText(text = history)
    }
}
