package com.example.ui.screens.thermal

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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

@Composable
fun BedTestScreen(
    uiState: PrinterUiState,
    onRefreshTemp: () -> Unit,
    onSetBedTarget: (Double) -> Unit,
    onToggleBed60: () -> Unit,
    onOpenConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalStatusColors.current
    val connected = uiState.isConnected
    val profile = uiState.activeProfile
    val canSetBed = profile?.isSupported(CommandKeys.SET_BED_TEMP) == true
    val busy = uiState.isFirmwareCommandRunning

    val sensorTemp = uiState.temperatures.bedCurrent
    val commandedTarget = uiState.bedCommandedTargetC ?: uiState.temperatures.bedTarget ?: 0.0
    val isHeaterActive = commandedTarget > 0.0
    val maxSafeTemp = uiState.machineConfig.bedMaxTempC

    var customTempInput by remember(uiState.bedPresetInputC) {
        mutableStateOf(GcodeLineParser.formatNum(uiState.bedPresetInputC))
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
                                text = "برای تست صفحه داغ و خواندن دمای سنسور ابتدا به پرینتر متصل شوید.",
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
                                text = "خطای ترمیستور شناسایی شده است! گرمایش صفحه داغ متوقف گردید.",
                                style = MaterialTheme.typography.labelMedium,
                                color = statusColors.emergency
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(
                    title = "دمای سنسور و دمای تنظیمی صفحه داغ",
                    icon = Icons.Rounded.GridOn,
                    trailing = {
                        IconButton(
                            onClick = onRefreshTemp,
                            enabled = connected && !busy,
                            modifier = Modifier.testTag("bed_refresh_temp_button")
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
                            label = "دمای سنسور صفحه داغ",
                            valueLtr = if (sensorTemp != null) "${GcodeLineParser.formatNum(sensorTemp)} °C" else "— °C",
                            modifier = Modifier.weight(1f),
                            accent = if ((sensorTemp ?: 0.0) >= 45.0) statusColors.warning else MaterialTheme.colorScheme.primary
                        )
                        TelemetryTile(
                            label = "دمای تنظیمی (هدف)",
                            valueLtr = "${GcodeLineParser.formatNum(commandedTarget)} °C",
                            modifier = Modifier.weight(1f),
                            accent = if (isHeaterActive) statusColors.emergency else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Primary 60°C Heated Bed Toggle Button
                    Button(
                        onClick = onToggleBed60,
                        enabled = connected && canSetBed && !busy && !uiState.isThermistorError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("bed_toggle_60_button"),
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
                                "غیرفعال کردن هیتر صفحه داغ (M140 S0)"
                            } else {
                                "فعال کردن هیتر صفحه داغ تا 60°C"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    // Custom target temperature input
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
                                    .testTag("bed_custom_temp_input")
                            )
                        }
                        Button(
                            onClick = {
                                val target = customTempInput.toDoubleOrNull()
                                if (target != null) {
                                    onSetBedTarget(target)
                                }
                            },
                            enabled = connected && canSetBed && !busy && !uiState.isThermistorError && customTempInput.toDoubleOrNull() != null,
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("bed_apply_temp_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("اعمال")
                        }
                    }

                    Text(
                        text = "نکته ایمنی: پیش از پایان کار یا خروج، از خاموش شدن هیتر صفحه داغ (0°C) اطمینان حاصل کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
