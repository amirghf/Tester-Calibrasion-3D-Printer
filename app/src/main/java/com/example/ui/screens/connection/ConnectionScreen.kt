package com.example.ui.screens.connection

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.model.ConnectionState
import com.example.core.model.MachineConfig
import com.example.ui.components.LtrText
import com.example.ui.state.PrinterUiState

private fun dbg(number: String, message: String) {
    if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_$number $message")
}

private data class Option(val label: String, val selected: Boolean, val onClick: () -> Unit)

@Composable
fun ConnectionScreen(
    uiState: PrinterUiState,
    onRefreshUsb: () -> Unit,
    onSelectUsbDevice: (Int) -> Unit,
    onSelectBaudRate: (Int) -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onConnectUsb: () -> Unit,
    onDisconnect: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onSaveWifi: (String, String, Boolean) -> Unit,
    onConnectWifi: () -> Unit,
    onScanWifi: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by rememberSaveable { mutableStateOf("cable") }
    val cfg = uiState.machineConfig
    var ip by rememberSaveable(cfg.wifiHost) { mutableStateOf(cfg.wifiHost) }
    var port by rememberSaveable(cfg.wifiPort) { mutableStateOf(if (cfg.wifiPort > 0) cfg.wifiPort.toString() else "") }
    val wifiAuto = cfg.wifiAutoConnect
    val state = uiState.connectionState
    val connecting = state is ConnectionState.Connecting ||
        state is ConnectionState.RequestingPermission

    LaunchedEffect(Unit) {
        dbg("01", "screen=connection")
        onRefreshUsb()
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Row(Modifier.fillMaxWidth().padding(4.dp)) {
                    ModeTab(stringResource(R.string.conn_mode_cable), Icons.Rounded.Usb,
                        mode == "cable", Modifier.weight(1f)) { mode = "cable"; dbg("02", "mode=cable") }
                    ModeTab(stringResource(R.string.conn_mode_wifi), Icons.Rounded.Wifi,
                        mode == "wifi", Modifier.weight(1f)) { mode = "wifi"; dbg("02", "mode=wifi") }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (mode == "cable") {
                        SelectField(
                            label = stringResource(R.string.conn_baud),
                            value = uiState.selectedBaudRate.toString(),
                            icon = Icons.Rounded.Speed,
                            enabled = !uiState.isConnected && !connecting,
                            tag = "baud_dropdown",
                            options = MachineConfig.SUPPORTED_BAUD_RATES.map { baud ->
                                Option(baud.toString(), baud == uiState.selectedBaudRate) {
                                    onSelectBaudRate(baud); dbg("03", "baud=$baud")
                                }
                            }
                        )
                    } else {
                        com.example.ui.components.AppNotice(
                            com.example.ui.components.MessageLevel.WARNING,
                            stringResource(R.string.conn_wifi_unsupported)
                        )
                        OutlinedTextField(
                            value = ip,
                            onValueChange = { ip = it.trim(); dbg("09", "ip=$ip") },
                            label = { Text(stringResource(R.string.conn_ip_label)) },
                            leadingIcon = { Icon(Icons.Rounded.Lan, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().testTag("wifi_ip")
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = { new ->
                                port = new.filter { it.isDigit() }.take(5); dbg("09", "port=$port")
                            },
                            label = { Text(stringResource(R.string.conn_port_label)) },
                            leadingIcon = { Icon(Icons.Rounded.Tag, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("wifi_port")
                        )
                        OutlinedButton(
                            onClick = { onScanWifi(port) },
                            enabled = !uiState.isConnected && !connecting,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Search, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.conn_scan))
                        }
                    }

                    SelectField(
                        label = stringResource(R.string.firmware_label),
                        value = uiState.activeProfile?.displayName ?: "-",
                        icon = Icons.Rounded.DeveloperBoard,
                        enabled = !connecting,
                        tag = "firmware_dropdown",
                        options = uiState.firmwareProfiles.map { profile ->
                            Option(profile.displayName, profile.id == uiState.activeProfile?.id) {
                                onSelectProfile(profile.id); dbg("05", "firmware=${profile.id}")
                            }
                        }
                    )

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(
                                if (mode == "cable") R.string.auto_connect_label else R.string.conn_auto_wifi
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = if (mode == "cable") uiState.machineConfig.autoConnectUsb else wifiAuto,
                            onCheckedChange = {
                                if (mode == "cable") {
                                    onToggleAutoConnect(it); dbg("06", "auto=$it")
                                } else {
                                    onSaveWifi(ip, port, it); dbg("10", "wifiAuto=$it")
                                }
                            },
                            modifier = Modifier.testTag("auto_connect_switch")
                        )
                    }
                }
            }

            val cableConnected = uiState.isConnected
            Button(
                onClick = {
                    if (uiState.isConnected) {
                        dbg("08", "disconnect"); onDisconnect()
                    } else {
                        dbg("07", "connect")
                        if (mode == "cable") {
                            onRefreshUsb(); onConnectUsb()
                        } else {
                            onSaveWifi(ip, port, wifiAuto); onConnectWifi()
                        }
                    }
                },
                enabled = !connecting,
                shape = RoundedCornerShape(18.dp),
                colors = if (cableConnected) ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ) else ButtonDefaults.buttonColors(),
                modifier = Modifier.fillMaxWidth().height(56.dp).testTag("connect_usb_button")
            ) {
                if (connecting) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(if (cableConnected) Icons.Rounded.LinkOff else Icons.Rounded.Link, null)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        when {
                            connecting -> R.string.btn_connecting
                            cableConnected -> R.string.btn_disconnect
                            else -> R.string.btn_connect
                        }
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (state is ConnectionState.Error) {
                Text(state.messageFa, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ModeTab(
    text: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun SelectField(
    label: String,
    value: String,
    icon: ImageVector,
    enabled: Boolean,
    tag: String,
    options: List<Option>
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expanded = true; dbg("04", "menu=$tag") },
            enabled = enabled,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.fillMaxWidth().testTag(tag)
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LtrText(text = value, style = MaterialTheme.typography.titleSmall)
                }
                Icon(Icons.Rounded.ExpandMore, null)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { LtrText(text = option.label, style = MaterialTheme.typography.bodyLarge) },
                    trailingIcon = { if (option.selected) Icon(Icons.Rounded.Check, null) },
                    onClick = { expanded = false; option.onClick() }
                )
            }
        }
    }
}
