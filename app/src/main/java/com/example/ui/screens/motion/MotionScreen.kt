package com.example.ui.screens.motion

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.CommandKeys
import com.example.core.model.GcodeLineParser
import com.example.ui.components.LtrText
import com.example.ui.components.SectionCard
import com.example.ui.state.PrinterUiState
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoTextStyles

private val JOG_STEPS_MM = listOf(1.0, 5.0, 10.0, 50.0, 100.0, 200.0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MotionScreen(
    uiState: PrinterUiState,
    onSelectStep: (Double) -> Unit,
    onJog: (axis: Char, sign: Int) -> Unit,
    onHomeAxis: (Char?) -> Unit,
    onDisableSteppers: () -> Unit,
    onRefreshPosition: () -> Unit,
    onConfirmZWarning: () -> Unit,
    onDismissZWarning: () -> Unit,
    onOpenConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalStatusColors.current
    val activeProfile = uiState.activeProfile
    val connected = uiState.isConnected
    val moveSupported = activeProfile?.isSupported(CommandKeys.MOVE_LINEAR) == true
    val homeSupported = activeProfile?.isSupported(CommandKeys.HOME) == true
    val disableSupported = activeProfile?.isSupported(CommandKeys.DISABLE_STEPPERS) == true
    val busy = uiState.isFirmwareCommandRunning

    val pendingZTarget = uiState.pendingZWarningTarget
    if (pendingZTarget != null) {
        AlertDialog(
            onDismissRequest = onDismissZWarning,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = statusColors.warning
                )
            },
            title = { Text("هشدار ایمنی حرکت محور Z") },
            text = {
                Text(
                    text = "شما قصد دارید محور Z را به اندازه ${GcodeLineParser.formatNum(uiState.pendingZWarningStep ?: uiState.selectedJogStepMm)} mm پایین بیاورید (موقعیت هدف: ${GcodeLineParser.formatNum(pendingZTarget)} mm). از باز بودن فاصله نازل تا شیشه بستر مطمئن شوید.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmZWarning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = statusColors.warning,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.testTag("confirm_z_down_button")
                ) {
                    Text("تأیید و حرکت")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissZWarning) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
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
                                text = "برای حرکت محورها ابتدا به پرینتر متصل شوید.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onOpenConnection,
                                modifier = Modifier.testTag("motion_go_connect_button")
                            ) {
                                Text("صفحه اتصال")
                            }
                        }
                    }
                }
            } else if (!moveSupported || !homeSupported) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, statusColors.warning)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = statusColors.warning)
                            Text(
                                text = "پروفایل فعال (${activeProfile?.displayName ?: "-"}) دستورات حرکت را تأیید نکرده است. برای حرکت در صفحه اتصال، Maker Core firmware یا Marlin را انتخاب کنید.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // 1. Live Position & Homed Status
            item {
                SectionCard(
                    title = "موقعیت فعلی و وضعیت هوم",
                    icon = Icons.Rounded.Straighten,
                    trailing = {
                        IconButton(
                            onClick = onRefreshPosition,
                            enabled = connected && !busy,
                            modifier = Modifier.testTag("motion_refresh_pos_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "به‌روزرسانی موقعیت M114")
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AxisCoordTile("X", uiState.posX, uiState.homedX, Modifier.weight(1f))
                        AxisCoordTile("Y", uiState.posY, uiState.homedY, Modifier.weight(1f))
                        AxisCoordTile("Z", uiState.posZ, uiState.homedZ, Modifier.weight(1f))
                    }
                }
            }

            // 2. Step Size Selector (1, 5, 10, 50, 100, 200 mm)
            item {
                SectionCard(
                    title = "میزان حرکت (میلی‌متر)",
                    icon = Icons.Rounded.Straighten
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JOG_STEPS_MM.forEach { step ->
                            val selected = uiState.selectedJogStepMm == step
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectStep(step) },
                                label = {
                                    LtrText(
                                        text = "${GcodeLineParser.formatNum(step)} mm",
                                        style = MonoTextStyles.codeMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("jog_step_${step.toInt()}")
                            )
                        }
                    }
                }
            }

            // 3. Directional Jog Pad (X Left/Right, Y Front/Back, Z Up/Down)
            item {
                SectionCard(
                    title = "کنترل دستی محورها",
                    icon = Icons.Rounded.Gamepad
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // XY Pad
                            Column(
                                modifier = Modifier.weight(1.45f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Y+ (Back / جلو-عقب)
                                JogAxisButton(
                                    label = "Y+",
                                    subLabel = "جلو",
                                    icon = Icons.Rounded.ArrowUpward,
                                    enabled = connected && moveSupported && !busy,
                                    isHomed = uiState.homedY,
                                    onClick = { onJog('Y', +1) },
                                    modifier = Modifier
                                        .widthIn(min = 92.dp)
                                        .testTag("jog_y_plus")
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // X- (Left)
                                    JogAxisButton(
                                        label = "X-",
                                        subLabel = "چپ",
                                        icon = Icons.Rounded.ArrowBack,
                                        enabled = connected && moveSupported && !busy,
                                        isHomed = uiState.homedX,
                                        onClick = { onJog('X', -1) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("jog_x_minus")
                                    )
                                    // Center Home All button
                                    Button(
                                        onClick = { onHomeAxis(null) },
                                        enabled = connected && homeSupported && !busy,
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier
                                            .size(64.dp)
                                            .testTag("jog_center_home_all")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Home,
                                            contentDescription = "هوم همه محورها",
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    // X+ (Right)
                                    JogAxisButton(
                                        label = "X+",
                                        subLabel = "راست",
                                        icon = Icons.Rounded.ArrowForward,
                                        enabled = connected && moveSupported && !busy,
                                        isHomed = uiState.homedX,
                                        onClick = { onJog('X', +1) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("jog_x_plus")
                                    )
                                }
                                // Y-
                                JogAxisButton(
                                    label = "Y-",
                                    subLabel = "عقب",
                                    icon = Icons.Rounded.ArrowDownward,
                                    enabled = connected && moveSupported && !busy,
                                    isHomed = uiState.homedY,
                                    onClick = { onJog('Y', -1) },
                                    modifier = Modifier
                                        .widthIn(min = 92.dp)
                                        .testTag("jog_y_minus")
                                )
                            }

                            // Z Column (Up / Down)
                            Column(
                                modifier = Modifier.weight(0.75f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "محور Z",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                JogAxisButton(
                                    label = "Z+",
                                    subLabel = "بالا",
                                    icon = Icons.Rounded.ArrowUpward,
                                    enabled = connected && moveSupported && !busy,
                                    isHomed = uiState.homedZ,
                                    accent = MaterialTheme.colorScheme.tertiary,
                                    onClick = { onJog('Z', +1) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("jog_z_plus")
                                )
                                JogAxisButton(
                                    label = "Z-",
                                    subLabel = "پایین",
                                    icon = Icons.Rounded.ArrowDownward,
                                    enabled = connected && moveSupported && !busy,
                                    isHomed = uiState.homedZ,
                                    accent = MaterialTheme.colorScheme.tertiary,
                                    onClick = { onJog('Z', -1) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("jog_z_minus")
                                )
                            }
                        }
                    }
                }
            }

            // 4. Individual & All Homing Buttons
            item {
                SectionCard(
                    title = "هومینگ محورها",
                    icon = Icons.Rounded.Home
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeAxisButton(
                            axisLabel = "هوم X",
                            code = "G28 X",
                            enabled = connected && homeSupported && !busy,
                            isHomed = uiState.homedX,
                            onClick = { onHomeAxis('X') },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_x_button")
                        )
                        HomeAxisButton(
                            axisLabel = "هوم Y",
                            code = "G28 Y",
                            enabled = connected && homeSupported && !busy,
                            isHomed = uiState.homedY,
                            onClick = { onHomeAxis('Y') },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_y_button")
                        )
                        HomeAxisButton(
                            axisLabel = "هوم Z",
                            code = "G28 Z",
                            enabled = connected && homeSupported && !busy,
                            isHomed = uiState.homedZ,
                            onClick = { onHomeAxis('Z') },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_z_button")
                        )
                    }
                    Button(
                        onClick = { onHomeAxis(null) },
                        enabled = connected && homeSupported && !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("home_all_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("هوم کردن همه محورها (G28)")
                    }
                }
            }

            // 5. Disable All Active Motor Drivers (M84)
            item {
                OutlinedButton(
                    onClick = onDisableSteppers,
                    enabled = connected && disableSupported && !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("disable_steppers_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (connected && disableSupported) statusColors.warning
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = BorderStroke(
                        1.5.dp,
                        if (connected && disableSupported) statusColors.warning.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.motion_disable_steppers),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AxisCoordTile(
    axis: String,
    value: Double,
    isHomed: Boolean,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalStatusColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (isHomed) statusColors.ok.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isHomed) statusColors.ok else statusColors.warning)
                )
                Text(
                    text = if (isHomed) "محور $axis (هوم)" else "محور $axis",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LtrText(
                text = "${GcodeLineParser.formatNum(value)} mm",
                style = MonoTextStyles.numericTelemetry,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun JogAxisButton(
    label: String,
    subLabel: String,
    icon: ImageVector,
    enabled: Boolean,
    isHomed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (isHomed) accent.copy(alpha = 0.16f)
            else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (isHomed) accent else MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = modifier.heightIn(min = 64.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(imageVector = icon, contentDescription = "$subLabel $label", modifier = Modifier.size(20.dp))
            LtrText(
                text = label,
                style = MonoTextStyles.codeSmall.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun HomeAxisButton(
    axisLabel: String,
    code: String,
    enabled: Boolean,
    isHomed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalStatusColors.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        border = BorderStroke(
            1.dp,
            if (isHomed) statusColors.ok.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = axisLabel, style = MaterialTheme.typography.labelLarge)
            LtrText(
                text = code,
                style = MonoTextStyles.codeSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
