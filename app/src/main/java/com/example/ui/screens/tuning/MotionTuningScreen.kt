package com.example.ui.screens.tuning

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.*
import com.example.ui.state.ToolsEngine
import com.example.ui.state.ToolsMath

@Composable
fun MotionTuningScreen(
    engine: ToolsEngine,
    connected: Boolean,
    blocked: Boolean,
    modifier: Modifier = Modifier
) {
    val s by engine.state.collectAsStateWithLifecycle()
    LaunchedEffect(connected) { if (!connected) engine.reset() }
    var texts by remember(s.revision) { mutableStateOf(s.values.map { it.toString() }) }
    var sCurve by remember(s.revision) { mutableStateOf(s.sCurve) }
    val free = connected && !blocked && !s.busy
    val labels = listOf(
        R.string.tune_feed_x, R.string.tune_feed_y, R.string.tune_feed_z, R.string.tune_acc_print,
        R.string.tune_acc_travel, R.string.tune_jd, R.string.tune_shaper_x, R.string.tune_shaper_y
    )
    val numbers = texts.map { it.trim().toDoubleOrNull() }
    val valid = numbers.size == 8 &&
        numbers.indices.all { i -> numbers[i]?.let { ToolsMath.isValid(i, it) } == true }
    val changed = numbers != s.values || sCurve != s.sCurve

    LcdScreen(modifier) {
        LcdPanel {
            if (!connected) Text(stringResource(R.string.cal_connect))
            if (blocked) Text(stringResource(R.string.cal_other))
            if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (s.error.isNotEmpty()) {
                Text(stringResource(R.string.cal_err_command), color = MaterialTheme.colorScheme.error)
                LtrText(text = s.error)
            }
            Action(R.string.tune_load, free) { engine.load() }
        }
        if (texts.size == 8) {
            LcdPanel {
                texts.forEachIndexed { i, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { new -> texts = texts.toMutableList().also { it[i] = new } },
                        label = { Text(stringResource(labels[i])) },
                        singleLine = true,
                        isError = numbers[i]?.let { ToolsMath.isValid(i, it) } != true,
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.tune_scurve), Modifier.weight(1f))
                    Switch(checked = sCurve, onCheckedChange = { sCurve = it })
                }
                Action(R.string.tune_apply, free && valid) {
                    engine.apply(numbers.filterNotNull(), sCurve)
                }
            }
            LcdPanel {
                Text(stringResource(R.string.tune_warn))
                Action(R.string.tune_test_x, free && !changed) { engine.testMove('X') }
                Action(R.string.tune_test_y, free && !changed) { engine.testMove('Y') }
                Action(R.string.tune_save, free && s.applied && !changed) { engine.save() }
                Action(R.string.tune_revert, free) { engine.load() }
                if (s.saved) Text(stringResource(R.string.tune_saved), color = LcdColors.value)
            }
        }
    }
}

@Composable
private fun Action(label: Int, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Text(stringResource(label))
    }
}
