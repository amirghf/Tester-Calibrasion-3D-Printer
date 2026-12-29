package com.example.ui.screens.tuning

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.*
import com.example.ui.state.ToolsEngine
import com.example.ui.state.ToolsMath

private fun parse(text: String): Double? = text.trim().map { c ->
    when (c) {
        in '۰'..'۹' -> '0' + (c - '۰')
        in '٠'..'٩' -> '0' + (c - '٠')
        '٫', ',' -> '.'
        else -> c
    }
}.joinToString("").toDoubleOrNull()

@Composable
fun MotionTuningScreen(
    engine: ToolsEngine,
    connected: Boolean,
    blocked: Boolean,
    modifier: Modifier = Modifier
) {
    val s by engine.state.collectAsStateWithLifecycle()
    LaunchedEffect(connected) { if (!connected) engine.reset() }
    val loaded = s.values.size == 8
    val hasAccel = s.accel.size == 3
    // indexes: 0..7 = values, 8..9 = damping, 10..12 = max acceleration
    val original: List<Double?> = List(13) { i ->
        when {
            i < 8 -> s.values.getOrNull(i)
            i < 10 -> if (loaded) s.zeta[i - 8] else null
            else -> s.accel.getOrNull(i - 10)
        }
    }
    var texts by remember(s.revision, loaded) { mutableStateOf(original.map { it?.toString() ?: "" }) }
    var sCurve by remember(s.revision) { mutableStateOf(s.sCurve) }
    val numbers = texts.map { parse(it) }

    fun fieldOk(i: Int): Boolean {
        val n = numbers[i] ?: return false
        return when {
            i < 8 -> ToolsMath.isValid(i, n)
            i < 10 -> ToolsMath.isValidZeta(n)
            else -> ToolsMath.isValidAccel(i - 10, n)
        }
    }

    val used = (0..9) + if (hasAccel) listOf(10, 11, 12) else emptyList()
    val valid = loaded && used.all { fieldOk(it) }
    val changed = used.any { numbers[it] != original[it] } || sCurve != s.sCurve
    val free = connected && !blocked && !s.busy

    val field: @Composable (Int, Int) -> Unit = { i, label ->
        val top = listOf(500f, 500f, 30f, 3000f, 3000f, 0.2f, 80f, 80f, 0.5f, 0.5f, 5000f, 5000f, 500f)[i]
        val steps = when (i) {
            0, 1 -> listOf(1.0, 5.0, 10.0)
            2 -> listOf(0.5, 1.0, 5.0)
            3, 4 -> listOf(10.0, 50.0, 100.0)
            5 -> listOf(0.001, 0.005, 0.01)
            6, 7 -> listOf(1.0, 5.0, 10.0)
            8, 9 -> listOf(0.01, 0.05, 0.1)
            12 -> listOf(5.0, 10.0, 50.0)
            else -> listOf(10.0, 100.0, 500.0)
        }
        var step by remember { mutableStateOf(steps[1]) }
        val format = if (i == 5) "%.3f" else "%.2f"
        val n = (numbers[i] ?: 0.0).toFloat().coerceAtLeast(0f)
        fun set(value: Double) {
            texts = texts.toMutableList().also {
                it[i] = String.format(java.util.Locale.US, format, value.coerceAtLeast(0.0))
            }
        }
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { set((numbers[i] ?: 0.0) - step) },
                            enabled = loaded && free
                        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
                        OutlinedTextField(
                            value = texts[i],
                            onValueChange = { new -> texts = texts.toMutableList().also { it[i] = new } },
                            enabled = loaded && free,
                            singleLine = true,
                            isError = loaded && !fieldOk(i),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = MaterialTheme.typography.titleLarge.copy(
                                textAlign = TextAlign.Center, textDirection = TextDirection.Ltr
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { set((numbers[i] ?: 0.0) + step) },
                            enabled = loaded && free
                        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                    }
                    Slider(
                        value = n,
                        onValueChange = { set(it.toDouble()) },
                        valueRange = 0f..maxOf(top, n),
                        enabled = loaded && free
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        steps.forEach { option ->
                            if (option == step) {
                                Button(onClick = {}) { Text("±$option") }
                            } else {
                                OutlinedButton(onClick = { step = option }) { Text("±$option") }
                            }
                        }
                    }
                }
                HelpCard(HelpTexts.tune[i])
            }
        }
    }

    LcdScreen(modifier) {
        if (!connected) AppNotice(MessageLevel.WARNING, stringResource(R.string.cal_connect))
        if (blocked) AppNotice(MessageLevel.WARNING, stringResource(R.string.cal_other))
        if (connected && !loaded) AppNotice(MessageLevel.INFO, stringResource(R.string.tune_info_load))
        if (s.error.isNotEmpty()) {
            AppNotice(MessageLevel.ERROR, stringResource(R.string.cal_err_command) + " " + s.error)
        }
        if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Action(R.string.tune_load, free) { engine.load() }

        LcdPanel {
            Text(stringResource(R.string.tune_group_speed), style = MaterialTheme.typography.titleSmall)
            field(0, R.string.tune_feed_x)
            field(1, R.string.tune_feed_y)
            field(2, R.string.tune_feed_z)
        }
        LcdPanel {
            Text(stringResource(R.string.tune_group_accel), style = MaterialTheme.typography.titleSmall)
            field(3, R.string.tune_acc_print)
            field(4, R.string.tune_acc_travel)
            if (!loaded || hasAccel) {
                field(10, R.string.tune_max_acc_x)
                field(11, R.string.tune_max_acc_y)
                field(12, R.string.tune_max_acc_z)
            } else {
                AppNotice(MessageLevel.INFO, stringResource(R.string.tune_no_m201))
            }
            if ((numbers[3] ?: 0.0) > 1500.0 || (numbers[4] ?: 0.0) > 1500.0) {
                AppNotice(MessageLevel.WARNING, stringResource(R.string.tune_high_accel))
            }
        }
        LcdPanel {
            Text(stringResource(R.string.tune_group_vib), style = MaterialTheme.typography.titleSmall)
            field(5, R.string.tune_jd)
            field(6, R.string.tune_shaper_x)
            field(8, R.string.tune_damp_x)
            field(7, R.string.tune_shaper_y)
            field(9, R.string.tune_damp_y)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tune_scurve), Modifier.weight(1f))
                Switch(checked = sCurve, onCheckedChange = { sCurve = it }, enabled = loaded && free)
            }
            HelpCard(HelpTexts.SCURVE)
            AppNotice(MessageLevel.INFO, stringResource(R.string.tune_hint))
        }
        LcdPanel {
            Action(R.string.tune_apply, free && valid) {
                engine.apply(
                    numbers.take(8).filterNotNull(),
                    listOfNotNull(numbers[8], numbers[9]),
                    if (hasAccel) numbers.drop(10).filterNotNull() else emptyList(),
                    sCurve
                )
            }
            AppNotice(MessageLevel.WARNING, stringResource(R.string.tune_warn))
            AppNotice(MessageLevel.WARNING, "قبل از تست، هد و صفحه را دستی به وسط ببر. Home انجام نمی‌شود.")
            Action(R.string.tune_test_x, free && loaded && !changed) { engine.testMove('X') }
            Action(R.string.tune_test_y, free && loaded && !changed) { engine.testMove('Y') }
            Action(R.string.tune_save, free && s.applied && !changed) { engine.save() }
            Action(R.string.tune_revert, free && loaded) { engine.load() }
            if (s.saved) AppNotice(MessageLevel.INFO, stringResource(R.string.tune_saved))
        }
    }
}

@Composable
private fun Action(label: Int, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Text(stringResource(label))
    }
}
