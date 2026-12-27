package com.example.ui.screens.sensors

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.*
import com.example.ui.state.PrinterUiState
import com.example.ui.state.ToolsEngine
import kotlinx.coroutines.delay

@Composable
fun SensorsScreen(
    uiState: PrinterUiState,
    engine: ToolsEngine,
    blocked: Boolean,
    modifier: Modifier = Modifier
) {
    val s by engine.state.collectAsStateWithLifecycle()
    val connected = uiState.isConnected
    LaunchedEffect(connected, blocked) {
        if (!connected) engine.reset()
        while (connected && !blocked) {
            engine.poll()
            delay(2000L)
        }
    }
    val temps = uiState.temperatures

    LcdScreen(modifier) {
        if (!connected) Text(stringResource(R.string.cal_connect))
        LcdPanel {
            Text(stringResource(R.string.sensor_limits))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Input("X", s.inputs["x_min"], Modifier.weight(1f))
                Input("Y", s.inputs["y_min"], Modifier.weight(1f))
                Input("Z", s.inputs["z_min"], Modifier.weight(1f))
            }
            Input(stringResource(R.string.lcd_filament_sensor), s.inputs["filament"], Modifier.fillMaxWidth())
        }
        LcdPanel {
            Text(stringResource(R.string.sensor_bltouch))
            Input(stringResource(R.string.sensor_bltouch_output), s.inputs["z_min"], Modifier.fillMaxWidth())
            Text(stringResource(R.string.bl_warn), style = MaterialTheme.typography.bodySmall)
            val free = connected && !blocked && !s.busy
            listOf(
                R.string.bl_down to "M401",
                R.string.bl_up to "M402",
                R.string.bl_selftest to "M280 P0 S120",
                R.string.bl_reset to "M280 P0 S160"
            ).forEach { (label, command) ->
                FilledTonalButton(
                    onClick = { engine.bltouch(command) },
                    enabled = free,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text(stringResource(label)) }
            }
            if (s.error.isNotEmpty()) LtrText(text = s.error)
        }
        LcdPanel {
            Text(stringResource(R.string.sensor_temps))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LcdValue(stringResource(R.string.sensor_nozzle),
                    "${temps.hotendCurrent ?: "—"} / ${temps.hotendTarget ?: "—"}",
                    LcdColors.value, Modifier.weight(1f))
                LcdValue(stringResource(R.string.sensor_bed),
                    "${temps.bedCurrent ?: "—"} / ${temps.bedTarget ?: "—"}",
                    LcdColors.value, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Input(label: String, triggered: Boolean?, modifier: Modifier) {
    val text = when (triggered) {
        true -> "TRIGGERED"
        false -> "open"
        null -> "—"
    }
    LcdValue(label, text, if (triggered == true) LcdColors.target else LcdColors.value, modifier)
}
