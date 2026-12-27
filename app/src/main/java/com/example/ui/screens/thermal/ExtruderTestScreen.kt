package com.example.ui.screens.thermal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.model.CommandKeys
import com.example.core.model.GcodeLineParser
import com.example.ui.components.SectionCard
import com.example.ui.components.TelemetryTile
import com.example.ui.state.PrinterUiState
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoTextStyles
import kotlinx.coroutines.delay

private val FILAMENT_STEPS_MM = listOf(5.0, 10.0, 20.0, 50.0)

@OptIn(ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier
) {
    val statusColors = LocalStatusColors.current
    val connected = uiState.isConnected
    val profile = uiState.activeProfile
    val canSetTemp = profile?.isSupported(CommandKeys.SET_HOTEND_TEMP) == true
    val canToggleCold = profile?.isSupported(CommandKeys.ALLOW_COLD_EXTRUSION) == true
    val canMove = profile?.isSupported(CommandKeys.MOVE_LINEAR) == true
    val busy = uiState.isFirmwareCommandRunning

    val sensorTemp = uiState.temperatures.hotendCurrent
    val commandedTarget = uiState.hotendCommandedTargetC ?: uiState.temperatures.hotendTarget ?: 0.0
    val isHeaterActive = commandedTarget > 0.0
    val minSafeTemp = uiState.machineConfig.minExtrudeTempC
    val maxSafeTemp = uiState.machineConfig.hotendMaxTempC

    var customTempInput by remember(uiState.hotendPresetInputC) {
        mutableStateOf(GcodeLineParser.formatNum(uiState.hotendPresetInputC))
    }

    // Periodic live temperature polling while on this screen
    LaunchedEffect(connected) {
        if (connected) {
            onRefreshTemp()
            while (true) {
                delay(2500L)
                if (!uiState.isFirmwareCommandRunning && !uiState.isEmergencyStopped) {
                    onRefreshTemp()
                }
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!connected) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "برای تست اکسترودر و خواندن دمای سنسور ابتدا به پرینتر متصل شوید.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onOpenConnection) {
                                Text("صفحه اتصال")
                            }
                        }
                    }
                }
            }

            if (uiState.isThermistorError) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = statusColors.emergencyContainer,
                        border = BorderStroke(1.dp, statusColors.emergency)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = statusColors.emergency)
                            Text(
                                text = "خطای ترمیستور شناسایی شده است! گرمایش متوقف گردید.",
                                style = MaterialTheme.typography.labelMedium,
                                color = statusColors.emergency
                            )
                        }
                    }
                }
            }

            // 1. Sensor Temp & Commanded Target Temp
            item {
                SectionCard(
                    title = "دمای سنسور و دمای تنظیمی اکسترودر",
                    icon = Icons.Rounded.Thermostat,
                    trailing = {
                        IconButton(
                            onClick = onRefreshTemp,
                            enabled = connected && !busy,
                            modifier = Modifier.testTag("extruder_refresh_temp_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "خواندن دما M105")
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryTile(
                            label = "دمای سنسور (واقعی)",
                            valueLtr = if (sensorTemp != null) "${GcodeLineParser.formatNum(sensorTemp)} °C" else "— °C",
                            modifier = Modifier.weight(1f),
                            accent = if ((sensorTemp ?: 0.0) >= minSafeTemp) statusColors.warning else MaterialTheme.colorScheme.primary
                        )
                        TelemetryTile(
                            label = "دمای دستوری کاربر",
                            valueLtr = "${GcodeLineParser.formatNum(commandedTarget)} °C",
                            modifier = Modifier.weight(1f),
                            accent = if (isHeaterActive) statusColors.emergency else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Primary 200°C Heater Toggle Button
                    Button(
                        onClick = onToggleHotend200,
                        enabled = connected && canSetTemp && !busy && !uiState.isThermistorError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("hotend_toggle_200_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isHeaterActive) statusColors.emergency else MaterialTheme.colorScheme.primary,
                            contentColor = if (isHeaterActive) statusColors.onEmergency else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = if (isHeaterActive) Icons.Rounded.PowerSettingsNew else Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isHeaterActive) {
                                "غیرفعال کردن گرم کردن اکسترودر (M104 S0)"
                            } else {
                                "فعال کردن گرم کردن اکسترودر تا 200°C"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    // Optional custom target input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = customTempInput,
                                onValueChange = { customTempInput = it },
                                label = { Text("دمای دلخواه (°C — سقف $maxSafeTemp)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MonoTextStyles.codeLarge,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hotend_custom_temp_input")
                            )
                        }
                        Button(
                            onClick = {
                                val target = customTempInput.toDoubleOrNull()
                                if (target != null) {
                                    onSetHotendTarget(target)
                                }
                            },
                            enabled = connected && canSetTemp && !busy && !uiState.isThermistorError && customTempInput.toDoubleOrNull() != null,
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("hotend_apply_temp_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("اعمال")
                        }
                    }
                }
            }

            // 2. Disable Cold Extrusion Prevention (M302)
            item {
                SectionCard(
                    title = "قانون سرد نبودن اکسترودر (M302)",
                    icon = Icons.Rounded.Security
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = connected && canToggleCold && !busy) {
                                onToggleColdExtrusion(!uiState.allowColdExtrusion)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "خاموش کردن قانون سرد نبودن اکسترودر",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (uiState.allowColdExtrusion) {
                                    "فعال (M302 P1) — حرکت موتور اکسترودر حتی زیر ${minSafeTemp}°C مجاز است"
                                } else {
                                    "قفل ایمنی روشن است — حرکت فیلامنت فقط بالای ${minSafeTemp}°C"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.allowColdExtrusion) statusColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.allowColdExtrusion,
                            onCheckedChange = onToggleColdExtrusion,
                            enabled = connected && canToggleCold && !busy,
                            modifier = Modifier.testTag("cold_extrusion_bypass_switch")
                        )
                    }

                    AnimatedVisibility(visible = uiState.allowColdExtrusion) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, statusColors.warning)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = statusColors.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "هشدار: فقط در صورت خالی بودن فیلامنت یا تست جهت چرخش موتور، اکسترود سرد را فعال نگه دارید.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // 3. Filament Up (Retract) & Down (Extrude)
            item {
                val tempReady = uiState.allowColdExtrusion || (sensorTemp != null && sensorTemp >= minSafeTemp)
                SectionCard(
                    title = "بالا و پایین کردن فیلامنت",
                    icon = Icons.Rounded.ArrowDownward
                ) {
                    Text(
                        text = "مقدار حرکت فیلامنت (میلی‌متر)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FILAMENT_STEPS_MM.forEach { step ->
                            val selected = uiState.extrudeStepMm == step
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectExtrudeStep(step) },
                                label = { Text("${GcodeLineParser.formatNum(step)} mm", style = MonoTextStyles.codeSmall) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("extrude_step_${step.toInt()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onMoveFilament(-1) },
                            enabled = connected && canMove && !busy && tempReady,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .testTag("filament_retract_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            )
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("بالا (Retract)", style = MaterialTheme.typography.labelLarge)
                                Text("-${GcodeLineParser.formatNum(uiState.extrudeStepMm)} mm", style = MonoTextStyles.codeSmall)
                            }
                        }

                        Button(
                            onClick = { onMoveFilament(+1) },
                            enabled = connected && canMove && !busy && tempReady,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .testTag("filament_extrude_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("پایین (Extrude)", style = MaterialTheme.typography.labelLarge)
                                Text("+${GcodeLineParser.formatNum(uiState.extrudeStepMm)} mm", style = MonoTextStyles.codeSmall)
                            }
                        }
                    }

                    if (connected && !tempReady) {
                        Text(
                            text = "برای فعال شدن حرکت فیلامنت، دمای نازل را به حداقل ${minSafeTemp}°C برسانید یا گزینه «خاموش کردن قانون سرد نبودن» را فعال کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColors.warning
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
