package com.example.ui.screens.calibration

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.*
import java.util.Locale

private const val E_MARK_MM = 120.0

private fun dbg(number: String, message: String) {
    if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_$number $message")
}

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
    savedSteps: Double?,
    minExtrudeTempC: Int,
    modifier: Modifier = Modifier
) {
    val isE = axis == 'E'
    val distance = if (axis == 'Z') 50.0 else 100.0
    var step by rememberSaveable { mutableStateOf(0) }
    var round by rememberSaveable { mutableStateOf(1) }
    var stepsText by rememberSaveable { mutableStateOf("") }
    var measuredText by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { dbg("25", "screen=cal_$axis") }
    LaunchedEffect(savedSteps) {
        if (stepsText.isEmpty() && savedSteps != null) stepsText = fmt(savedSteps)
    }

    fun go(next: Int) {
        step = next
        error = false
        dbg("26", "axis=$axis step=$next round=$round")
    }

    LcdScreen(modifier) {
        LcdPanel {
            Text(stringResource(R.string.cal_preview), style = MaterialTheme.typography.bodySmall,
                color = LcdColors.target)
            Text(stringResource(R.string.cal_progress, step + 1, round),
                style = MaterialTheme.typography.titleSmall)
            LinearProgressIndicator(progress = { (step + 1) / 5f }, modifier = Modifier.fillMaxWidth())
            LcdValue(stringResource(R.string.cal_steps), stepsText.ifEmpty { "—" },
                LcdColors.value, Modifier.fillMaxWidth())
        }
        LcdPanel {
            when (step) {
                0 -> {
                    Text(stringResource(if (isE) R.string.cal_prepare_e else R.string.cal_prepare_axis,
                        if (isE) minExtrudeTempC.toString() else axis.toString()))
                    NumberField(stepsText, stringResource(R.string.cal_steps_input), "cal_steps") {
                        stepsText = it
                        error = false
                    }
                    MainButton(stringResource(R.string.cal_next)) {
                        if ((parseNumber(stepsText) ?: 0.0) > 0.0) go(1) else error = true
                    }
                }
                1 -> {
                    Text(stringResource(if (isE) R.string.cal_mark_e else R.string.cal_mark_axis))
                    MainButton(stringResource(R.string.cal_marked)) { go(2) }
                }
                2 -> {
                    Text(stringResource(R.string.cal_move_info, axis.toString(), distance.toInt()))
                    MainButton(stringResource(R.string.cal_move, distance.toInt())) { go(3) }
                }
                3 -> {
                    Text(stringResource(R.string.cal_question, distance.toInt()),
                        style = MaterialTheme.typography.titleMedium)
                    MainButton(stringResource(R.string.cal_yes)) { go(4) }
                    NumberField(
                        measuredText,
                        stringResource(if (isE) R.string.cal_remaining else R.string.cal_measured),
                        "cal_measured"
                    ) {
                        measuredText = it
                        error = false
                    }
                    OutlinedButton(
                        onClick = {
                            val input = parseNumber(measuredText)
                            val old = parseNumber(stepsText)
                            val moved = if (input == null) null else if (isE) E_MARK_MM - input else input
                            if (old != null && moved != null && moved >= distance * 0.5 && moved <= distance * 1.5) {
                                stepsText = fmt(old * distance / moved)
                                measuredText = ""
                                round += 1
                                go(1)
                            } else {
                                error = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("cal_no")
                    ) { Text(stringResource(R.string.cal_no)) }
                }
                else -> {
                    Text(stringResource(R.string.cal_done), style = MaterialTheme.typography.titleLarge,
                        color = LcdColors.value)
                    LtrText(text = "M92 $axis$stepsText\nM500")
                    Text(stringResource(R.string.cal_save_later))
                    MainButton(stringResource(R.string.cal_restart)) {
                        round = 1
                        measuredText = ""
                        go(0)
                    }
                }
            }
            if (error) {
                Text(stringResource(R.string.cal_invalid), color = MaterialTheme.colorScheme.error)
            }
            if (step in 1..3) {
                TextButton(onClick = { go(step - 1) }) { Text(stringResource(R.string.cal_back)) }
            }
        }
    }
}

@Composable
fun NozzleCalibrationScreen(modifier: Modifier = Modifier) {
    var step by rememberSaveable { mutableStateOf(0) }
    var currentText by rememberSaveable { mutableStateOf("0") }
    var delta by rememberSaveable { mutableStateOf(0.0) }
    var error by rememberSaveable { mutableStateOf(false) }
    val result = (parseNumber(currentText) ?: 0.0) + delta

    LaunchedEffect(Unit) { dbg("25", "screen=cal_nozzle") }

    LcdScreen(modifier) {
        LcdPanel {
            Text(stringResource(R.string.cal_preview), style = MaterialTheme.typography.bodySmall,
                color = LcdColors.target)
            LcdValue(stringResource(R.string.nozzle_offset), fmt(result), LcdColors.value,
                Modifier.fillMaxWidth())
        }
        LcdPanel {
            when (step) {
                0 -> {
                    Text(stringResource(R.string.nozzle_prepare))
                    NumberField(currentText, stringResource(R.string.nozzle_current), "nozzle_current") {
                        currentText = it
                        error = false
                    }
                    MainButton(stringResource(R.string.cal_next)) {
                        if (parseNumber(currentText) != null) {
                            step = 1
                            dbg("27", "step=1")
                        } else {
                            error = true
                        }
                    }
                }
                1 -> {
                    Text(stringResource(R.string.nozzle_paper))
                    listOf(0.05, 0.01).forEach { amount ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { delta -= amount; dbg("27", "delta=$delta") },
                                modifier = Modifier.weight(1f).height(56.dp)
                            ) { Text(stringResource(R.string.nozzle_down, fmt(amount))) }
                            FilledTonalButton(
                                onClick = { delta += amount; dbg("27", "delta=$delta") },
                                modifier = Modifier.weight(1f).height(56.dp)
                            ) { Text(stringResource(R.string.nozzle_up, fmt(amount))) }
                        }
                    }
                    MainButton(stringResource(R.string.nozzle_ok)) {
                        step = 2
                        dbg("27", "step=2 offset=${fmt((parseNumber(currentText) ?: 0.0) + delta)}")
                    }
                }
                else -> {
                    Text(stringResource(R.string.cal_done), style = MaterialTheme.typography.titleLarge,
                        color = LcdColors.value)
                    LtrText(text = "M851 Z${fmt(result)}\nM500")
                    Text(stringResource(R.string.cal_save_later))
                    MainButton(stringResource(R.string.cal_restart)) {
                        step = 0
                        delta = 0.0
                        dbg("27", "step=0")
                    }
                }
            }
            if (error) {
                Text(stringResource(R.string.cal_invalid), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun NumberField(value: String, label: String, tag: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

@Composable
private fun MainButton(text: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(text) }
}
