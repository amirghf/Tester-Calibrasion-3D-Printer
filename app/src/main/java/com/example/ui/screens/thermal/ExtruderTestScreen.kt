package com.example.ui.screens.thermal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.CommandKeys
import com.example.core.model.GcodeLineParser
import com.example.ui.components.*
import com.example.ui.state.PrinterUiState
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoTextStyles
import kotlinx.coroutines.delay

@Composable
fun ExtruderTestScreen(
    uiState: PrinterUiState,
    onRefreshTemp: () -> Unit,
    onSetHotendTarget: (Double) -> Unit,
    onToggleHotend200: () -> Unit,
    onToggleColdExtrusion: (Boolean) -> Unit,
    onSelectExtrudeStep: (Double) -> Unit,
    onMoveFilament: (direction: Int) -> Unit,
    onOpenConnection: () -> Unit,
    filamentTriggered: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val status = LocalStatusColors.current
    val profile = uiState.activeProfile
    val ready = uiState.isConnected && !uiState.isFirmwareCommandRunning
    val heaterOn = (uiState.hotendCommandedTargetC ?: uiState.temperatures.hotendTarget ?: 0.0) > 0.0
    val canHeat = uiState.isConnected && (heaterOn || !uiState.isThermistorError) &&
        profile?.isSupported(CommandKeys.SET_HOTEND_TEMP) == true
    val canCold = ready && profile?.isSupported(CommandKeys.ALLOW_COLD_EXTRUSION) == true
    val sensor = uiState.temperatures.hotendCurrent
    val target = uiState.hotendCommandedTargetC ?: uiState.temperatures.hotendTarget ?: 0.0
    val minTemp = uiState.machineConfig.minExtrudeTempC
    val tempReady = uiState.allowColdExtrusion || (sensor != null && sensor >= minTemp)
    val canMove = ready && tempReady && profile?.isSupported(CommandKeys.MOVE_LINEAR) == true

    LaunchedEffect(Unit) { lcdLog("19", "screen=extruder") }
    LaunchedEffect(uiState.isConnected) {
        if (uiState.isConnected) {
            onRefreshTemp()
            while (true) {
                delay(2500L)
                onRefreshTemp()
            }
        }
    }

    LcdScreen(modifier) {
        if (!uiState.isConnected) {
            TextButton(onClick = onOpenConnection) { Text(stringResource(R.string.lcd_need_connect)) }
        }
        if (uiState.isThermistorError) {
            Text(stringResource(R.string.lcd_thermistor_error), color = status.emergency)
        }
        LcdPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LcdValue(
                    stringResource(R.string.lcd_sensor_temp),
                    if (sensor == null) "—" else GcodeLineParser.formatNum(sensor) + "°C",
                    LcdColors.value, Modifier.weight(1f)
                )
                LcdValue(
                    stringResource(R.string.lcd_target_temp),
                    GcodeLineParser.formatNum(target) + "°C",
                    LcdColors.target, Modifier.weight(1f)
                )
            }
            LcdHeaterButton(
                text = stringResource(if (target > 0) R.string.lcd_heater_off else R.string.lcd_heat_200),
                active = target > 0,
                enabled = canHeat,
                modifier = Modifier.testTag("hotend_toggle_200_button")
            ) { lcdLog("20", "action=heater200"); onToggleHotend200() }
        }
        LcdPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5.0, 10.0, 20.0, 50.0).forEach { step ->
                    FilterChip(
                        selected = uiState.extrudeStepMm == step,
                        onClick = { lcdLog("20", "action=step_$step"); onSelectExtrudeStep(step) },
                        label = { LtrText(GcodeLineParser.formatNum(step) + " mm", style = MonoTextStyles.codeSmall) },
                        modifier = Modifier.weight(1f).height(44.dp).testTag("extrude_step_${step.toInt()}")
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { lcdLog("20", "action=retract"); onMoveFilament(-1) },
                    enabled = canMove,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f).height(72.dp).testTag("filament_retract_button")
                ) {
                    Icon(Icons.Rounded.KeyboardArrowUp, null)
                    Text(stringResource(R.string.lcd_filament_up))
                }
                FilledTonalButton(
                    onClick = { lcdLog("20", "action=extrude"); onMoveFilament(1) },
                    enabled = canMove,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f).height(72.dp).testTag("filament_extrude_button")
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, null)
                    Text(stringResource(R.string.lcd_filament_down))
                }
            }
        }
        LcdPanel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.lcd_cold_rule), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(
                            if (uiState.allowColdExtrusion) R.string.lcd_cold_off else R.string.lcd_cold_on,
                            minTemp
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.allowColdExtrusion) status.warning
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = !uiState.allowColdExtrusion,
                    onCheckedChange = { ruleOn ->
                        lcdLog("20", "action=cold_rule_$ruleOn"); onToggleColdExtrusion(!ruleOn)
                    },
                    enabled = canCold,
                    modifier = Modifier.testTag("cold_extrusion_bypass_switch")
                )
            }
        }
        LcdPanel {
            LcdValue(
                stringResource(R.string.lcd_filament_sensor),
                when (filamentTriggered) {
                    true -> "TRIGGERED"
                    false -> "open"
                    null -> "—"
                },
                if (filamentTriggered == null) LcdColors.idle else LcdColors.value,
                Modifier.fillMaxWidth()
            )
        }
    }
}
