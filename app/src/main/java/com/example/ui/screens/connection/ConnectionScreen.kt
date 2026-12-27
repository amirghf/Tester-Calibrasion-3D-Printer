package com.example.ui.screens.connection

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.model.ConnectionState
import com.example.core.model.MachineConfig
import com.example.ui.components.LtrText
import com.example.ui.components.SectionCard
import com.example.ui.state.PrinterUiState

private fun dbg(number: String, message: String) {
    if (BuildConfig.DEBUG) Log.d("MT_DBG", "MT_DBG_$number $message")
}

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
    modifier: Modifier = Modifier
) {
    var mode by rememberSaveable { mutableStateOf("cable") }
    val connecting = uiState.connectionState is ConnectionState.Connecting ||
        uiState.connectionState is ConnectionState.RequestingPermission

    LaunchedEffect(Unit) {
        dbg("01", "screen=connection")
        onRefreshUsb()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionCard(
                title = stringResource(R.string.conn_title),
                icon = Icons.Rounded.Usb
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = mode == "cable",
                            onClick = {
                                mode = "cable"
                                dbg("02", "mode=$mode")
                            },
                            label = { Text(stringResource(R.string.conn_mode_cable)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_chip_cable")
                        )
                        FilterChip(
                            selected = mode == "wifi",
                            onClick = {
                                mode = "wifi"
                                dbg("02", "mode=$mode")
                            },
                            label = { Text(stringResource(R.string.conn_mode_wifi)) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_chip_wifi")
                        )
                    }

                    if (mode == "cable") {
                        val baudOptions = MachineConfig.SUPPORTED_BAUD_RATES.map { baud ->
                            Pair(baud.toString()) {
                                onSelectBaudRate(baud)
                                dbg("03", "baud=$baud")
                            }
                        }
                        DropdownField(
                            label = stringResource(R.string.baud_rate_label),
                            value = uiState.selectedBaudRate.toString(),
                            enabled = !uiState.isConnected && !connecting,
                            testTag = "baud_dropdown",
                            options = baudOptions
                        )

                        val activeProfile = uiState.firmwareProfiles.find {
                            it.id == uiState.machineConfig.activeFirmwareProfileId
                        }
                        val activeDisplayName = activeProfile?.displayName ?: "-"
                        val firmwareOptions = uiState.firmwareProfiles.map { profile ->
                            Pair(profile.displayName) {
                                onSelectProfile(profile.id)
                                dbg("05", "firmware=${profile.id}")
                            }
                        }
                        DropdownField(
                            label = stringResource(R.string.firmware_label),
                            value = activeDisplayName,
                            enabled = !connecting,
                            testTag = "firmware_dropdown",
                            options = firmwareOptions
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.auto_connect_label),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = uiState.machineConfig.autoConnectUsb,
                                onCheckedChange = { value ->
                                    onToggleAutoConnect(value)
                                    dbg("06", "auto=$value")
                                },
                                modifier = Modifier.testTag("auto_connect_switch")
                            )
                        }

                        if (uiState.isConnected) {
                            Button(
                                onClick = {
                                    dbg("08", "disconnect")
                                    onDisconnect()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("connect_usb_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.btn_disconnect),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        } else if (connecting) {
                            Button(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("connect_usb_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.btn_connecting),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        } else {
                            Button(
                                onClick = {
                                    dbg("07", "connect")
                                    onRefreshUsb()
                                    onConnectUsb()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("connect_usb_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.btn_connect),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }

                        val connState = uiState.connectionState
                        if (connState is ConnectionState.Error) {
                            Text(
                                text = connState.messageFa,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (mode == "wifi") {
                        Text(
                            text = stringResource(R.string.conn_wifi_pending),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("connect_wifi_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.btn_connect),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DropdownField(
    label: String,
    value: String,
    enabled: Boolean,
    testTag: String,
    options: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    if (enabled) {
                        expanded = true
                        dbg("04", "menu=$testTag")
                    }
                },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LtrText(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = null
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { (optionText, onSelect) ->
                    DropdownMenuItem(
                        text = {
                            LtrText(
                                text = optionText,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect()
                        }
                    )
                }
            }
        }
    }
}
