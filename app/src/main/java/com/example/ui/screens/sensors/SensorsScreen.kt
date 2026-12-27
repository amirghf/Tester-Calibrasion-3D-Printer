package com.example.ui.screens.sensors

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.model.GcodeLineParser
import com.example.ui.components.LcdColors
import com.example.ui.components.LtrText
import com.example.ui.state.PrinterUiState
import com.example.ui.theme.MonoTextStyles

private fun dbg(number: String, message: String) {
    if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_$number $message")
}

@Composable
fun SensorsScreen(uiState: PrinterUiState, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { dbg("17", "screen=sensors") }
    val temps = uiState.temperatures

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Panel(stringResource(R.string.sensor_limits)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Z", "Y", "X").forEach { axis ->
                        Lcd(axis, "—", Modifier.weight(1f), showDot = true)
                    }
                }
            }

            Panel(stringResource(R.string.lcd_filament_sensor)) {
                Lcd(
                    stringResource(R.string.lcd_filament_sensor), "—",
                    Modifier.fillMaxWidth(), showDot = true
                )
            }

            Panel(stringResource(R.string.sensor_bltouch)) {
                Lcd(
                    stringResource(R.string.sensor_bltouch_output), "—",
                    Modifier.fillMaxWidth(), showDot = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action(R.string.bl_down, Icons.Rounded.KeyboardArrowDown, "bl_deploy", "deploy", Modifier.weight(1f))
                    Action(R.string.bl_up, Icons.Rounded.KeyboardArrowUp, "bl_stow", "stow", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action(R.string.bl_selftest, Icons.Rounded.Autorenew, "bl_selftest", "selftest", Modifier.weight(1f))
                    Action(R.string.bl_reset, Icons.Rounded.RestartAlt, "bl_reset", "reset_alarm", Modifier.weight(1f))
                }
                Text(
                    stringResource(R.string.sensor_later),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Panel(stringResource(R.string.sensor_temps)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Lcd(
                        stringResource(R.string.sensor_nozzle),
                        temp(temps.hotendCurrent) + " / " + temp(temps.hotendTarget),
                        Modifier.weight(1f)
                    )
                    Lcd(
                        stringResource(R.string.sensor_bed),
                        temp(temps.bedCurrent) + " / " + temp(temps.bedTarget),
                        Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun temp(value: Double?): String =
    if (value == null) "—" else GcodeLineParser.formatNum(value) + "°"

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

@Composable
private fun Lcd(label: String, value: String, modifier: Modifier, showDot: Boolean = false) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(LcdColors.background)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showDot) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(LcdColors.idle))
                Spacer(Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = LcdColors.label)
        }
        LtrText(text = value, style = MonoTextStyles.numericTelemetry, color = LcdColors.value)
    }
}

@Composable
private fun Action(
    textRes: Int,
    icon: ImageVector,
    tag: String,
    log: String,
    modifier: Modifier
) {
    Surface(
        onClick = { dbg("18", "bltouch=$log") },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.height(64.dp).testTag(tag)
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(textRes), style = MaterialTheme.typography.labelMedium)
        }
    }
}
