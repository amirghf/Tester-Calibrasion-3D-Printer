package com.example.ui.screens.thermal

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import kotlinx.coroutines.delay

@Composable
fun BedTestScreen(
    uiState: PrinterUiState,
    onRefreshTemp: () -> Unit,
    onSetBedTarget: (Double) -> Unit,
    onToggleBed60: () -> Unit,
    onOpenConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = LocalStatusColors.current
    val canHeat = uiState.isConnected && !uiState.isFirmwareCommandRunning &&
        !uiState.isThermistorError &&
        uiState.activeProfile?.isSupported(CommandKeys.SET_BED_TEMP) == true
    val sensor = uiState.temperatures.bedCurrent
    val target = uiState.bedCommandedTargetC ?: uiState.temperatures.bedTarget ?: 0.0

    LaunchedEffect(Unit) { lcdLog("21", "screen=bed") }
    LaunchedEffect(uiState.isConnected) {
        if (uiState.isConnected) {
            onRefreshTemp()
            while (true) {
                delay(2500L)
                if (!uiState.isFirmwareCommandRunning && !uiState.isEmergencyStopped) onRefreshTemp()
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
                    Color(0xFF4DE8F4), Modifier.weight(1f)
                )
                LcdValue(
                    stringResource(R.string.lcd_target_temp),
                    GcodeLineParser.formatNum(target) + "°C",
                    Color(0xFFFFB74D), Modifier.weight(1f)
                )
            }
            LcdHeaterButton(
                text = stringResource(if (target > 0) R.string.lcd_heater_off else R.string.lcd_heat_60),
                active = target > 0,
                enabled = canHeat,
                modifier = Modifier.testTag("bed_toggle_60_button")
            ) { lcdLog("22", "action=heater60"); onToggleBed60() }
        }
    }
}
