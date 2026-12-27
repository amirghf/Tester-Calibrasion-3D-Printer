package com.example.ui.screens.motion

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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.model.CommandKeys
import com.example.core.model.GcodeLineParser
import com.example.ui.components.LcdColors
import com.example.ui.components.LtrText
import com.example.ui.state.PrinterUiState
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoTextStyles

private val JOG_STEPS_MM = listOf(1.0, 5.0, 10.0, 50.0, 100.0, 200.0)

private fun dbg(number: String, message: String) {
    if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_$number $message")
}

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
    val profile = uiState.activeProfile
    val ready = uiState.isConnected && !uiState.isFirmwareCommandRunning
    val canMove = ready && profile?.isSupported(CommandKeys.MOVE_LINEAR) == true
    val canHome = ready && profile?.isSupported(CommandKeys.HOME) == true
    val canDisable = ready && profile?.isSupported(CommandKeys.DISABLE_STEPPERS) == true

    LaunchedEffect(Unit) { dbg("11", "screen=motion") }

    val zTarget = uiState.pendingZWarningTarget
    if (zTarget != null) {
        val step = uiState.pendingZWarningStep ?: uiState.selectedJogStepMm
        AlertDialog(
            onDismissRequest = onDismissZWarning,
            icon = { Icon(Icons.Rounded.Warning, null, tint = statusColors.warning) },
            title = { Text(stringResource(R.string.motion_z_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.motion_z_body,
                        GcodeLineParser.formatNum(step),
                        GcodeLineParser.formatNum(zTarget)
                    )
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
                ) { Text(stringResource(R.string.motion_z_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissZWarning) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!uiState.isConnected) {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.motion_need_connect),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenConnection,
                            modifier = Modifier.testTag("motion_go_connect_button")
                        ) { Text(stringResource(R.string.nav_connection)) }
                    }
                }
            } else if (profile?.isSupported(CommandKeys.MOVE_LINEAR) != true) {
                Panel {
                    Text(
                        stringResource(R.string.motion_unsupported),
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColors.warning
                    )
                }
            }

            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Readout("X", uiState.posX, uiState.homedX, Modifier.weight(1f))
                            Readout("Y", uiState.posY, uiState.homedY, Modifier.weight(1f))
                            Readout("Z", uiState.posZ, uiState.homedZ, Modifier.weight(1f))
                        }
                    }
                    IconButton(
                        onClick = { dbg("16", "refresh"); onRefreshPosition() },
                        enabled = ready,
                        modifier = Modifier.testTag("motion_refresh_pos_button")
                    ) { Icon(Icons.Rounded.Refresh, stringResource(R.string.cd_refresh)) }
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Panel {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        JOG_STEPS_MM.forEach { step ->
                            val selected = uiState.selectedJogStepMm == step
                            Surface(
                                onClick = { dbg("12", "step=$step"); onSelectStep(step) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("jog_step_${step.toInt()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    LtrText(
                                        text = GcodeLineParser.formatNum(step),
                                        style = MonoTextStyles.codeMedium
                                    )
                                }
                            }
                        }
                    }
                }

                Panel {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val dial = minOf(maxWidth - 84.dp, 260.dp)
                        val key = dial * 0.31f
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(dial)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            ) {
                                Key("Y+", Icons.Rounded.KeyboardArrowUp, canMove, key,
                                    Modifier.align(Alignment.TopCenter).testTag("jog_y_plus")) {
                                    dbg("13", "jog=Y+"); onJog('Y', +1)
                                }
                                Key("Y-", Icons.Rounded.KeyboardArrowDown, canMove, key,
                                    Modifier.align(Alignment.BottomCenter).testTag("jog_y_minus")) {
                                    dbg("13", "jog=Y-"); onJog('Y', -1)
                                }
                                Key("X-", Icons.Rounded.KeyboardArrowLeft, canMove, key,
                                    Modifier.align(Alignment.CenterStart).testTag("jog_x_minus")) {
                                    dbg("13", "jog=X-"); onJog('X', -1)
                                }
                                Key("X+", Icons.Rounded.KeyboardArrowRight, canMove, key,
                                    Modifier.align(Alignment.CenterEnd).testTag("jog_x_plus")) {
                                    dbg("13", "jog=X+"); onJog('X', +1)
                                }
                                Key("XYZ", Icons.Rounded.Home, canHome, key,
                                    Modifier.align(Alignment.Center).testTag("jog_center_home_all")) {
                                    dbg("14", "home=all"); onHomeAxis(null)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .width(72.dp)
                                    .height(dial)
                                    .clip(RoundedCornerShape(36.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Key("Z+", Icons.Rounded.KeyboardArrowUp, canMove, 72.dp,
                                    Modifier.testTag("jog_z_plus")) {
                                    dbg("13", "jog=Z+"); onJog('Z', +1)
                                }
                                Text("Z", style = MaterialTheme.typography.titleLarge)
                                Key("Z-", Icons.Rounded.KeyboardArrowDown, canMove, 72.dp,
                                    Modifier.testTag("jog_z_minus")) {
                                    dbg("13", "jog=Z-"); onJog('Z', -1)
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf('X', 'Y', 'Z').forEach { axis ->
                        Tile("Home $axis", Icons.Rounded.Home, canHome,
                            Modifier.weight(1f).testTag("home_${axis.lowercaseChar()}_button")) {
                            dbg("14", "home=$axis"); onHomeAxis(axis)
                        }
                    }
                }
            }

            Tile(
                stringResource(R.string.motion_motors_off),
                Icons.Rounded.PowerSettingsNew,
                canDisable,
                Modifier.fillMaxWidth().testTag("disable_steppers_button")
            ) { dbg("15", "motors_off"); onDisableSteppers() }
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(10.dp), content = content)
    }
}

@Composable
private fun Readout(axis: String, value: Double, homed: Boolean, modifier: Modifier) {
    val statusColors = LocalStatusColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(LcdColors.background)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (homed) statusColors.ok else statusColors.warning)
            )
            Spacer(Modifier.width(4.dp))
            LtrText(text = axis, style = MonoTextStyles.codeSmall, color = LcdColors.label)
        }
        LtrText(
            text = GcodeLineParser.formatNum(value),
            style = MonoTextStyles.numericTelemetry,
            color = LcdColors.value
        )
    }
}

@Composable
private fun Key(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    size: Dp,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(size).padding(3.dp).alpha(if (enabled) 1f else 0.4f)
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, label, Modifier.size(28.dp))
            LtrText(text = label, style = MonoTextStyles.codeSmall)
        }
    }
}

@Composable
private fun Tile(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.height(56.dp).alpha(if (enabled) 1f else 0.4f)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.titleSmall)
        }
    }
}