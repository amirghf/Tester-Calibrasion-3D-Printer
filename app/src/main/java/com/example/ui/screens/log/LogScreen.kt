package com.example.ui.screens.log

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.LogDirection
import com.example.core.model.LogEntry
import com.example.core.model.LogFilter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LtrText
import com.example.ui.state.PrinterUiState
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoTextStyles
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogScreen(
    uiState: PrinterUiState,
    onSearchChange: (String) -> Unit,
    onFilterChange: (LogFilter) -> Unit,
    onToggleAutoScroll: () -> Unit,
    onSendManualCommand: (String) -> Unit,
    onClearLogs: () -> Unit,
    onShareLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var manualCommand by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }

    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    val filteredLogs by remember(uiState.logs, uiState.logSearchQuery, uiState.logFilter) {
        derivedStateOf {
            val q = uiState.logSearchQuery.trim().lowercase()
            uiState.logs.filter { entry ->
                val matchesFilter = when (uiState.logFilter) {
                    LogFilter.ALL -> true
                    LogFilter.TX -> entry.direction == LogDirection.TX
                    LogFilter.RX -> entry.direction == LogDirection.RX
                    LogFilter.ERRORS -> entry.direction == LogDirection.ERROR || entry.direction == LogDirection.WARN
                    LogFilter.SYSTEM -> entry.direction == LogDirection.SYSTEM
                }
                val matchesQuery = q.isEmpty() || entry.message.lowercase().contains(q) || entry.direction.tag.lowercase().contains(q)
                matchesFilter && matchesQuery
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(filteredLogs.size, uiState.logAutoScroll) {
        if (uiState.logAutoScroll && filteredLogs.isNotEmpty()) {
            listState.animateScrollToItem(filteredLogs.lastIndex)
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.log_clear_title)) },
            text = { Text(stringResource(R.string.log_clear_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearLogs()
                    },
                    modifier = Modifier.testTag("confirm_clear_log_button")
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Search & action toolbar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    value = uiState.logSearchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("log_search_input"),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.log_search_hint),
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (uiState.logSearchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_clear), modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodySmall
                )
                IconButton(
                    onClick = onToggleAutoScroll,
                    modifier = Modifier.testTag("log_autoscroll_button")
                ) {
                    Icon(
                        imageVector = if (uiState.logAutoScroll) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (uiState.logAutoScroll) R.string.cd_pause else R.string.cd_resume),
                        tint = if (uiState.logAutoScroll) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    )
                }
                IconButton(
                    onClick = onShareLogs,
                    enabled = uiState.logs.isNotEmpty(),
                    modifier = Modifier.testTag("log_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.cd_share)
                    )
                }
                IconButton(
                    onClick = { showClearDialog = true },
                    enabled = uiState.logs.isNotEmpty(),
                    modifier = Modifier.testTag("log_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear)
                    )
                }
            }

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LogFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = uiState.logFilter == filter,
                        onClick = { onFilterChange(filter) },
                        label = { Text(filter.labelFa) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("log_filter_${filter.name}")
                    )
                }
            }

            // Log viewport
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                if (filteredLogs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Rounded.Terminal,
                            title = stringResource(R.string.log_empty_title),
                            description = stringResource(R.string.log_empty_hint)
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("log_list"),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredLogs, key = { it.id }) { entry ->
                            LogRowItem(entry = entry, timeFormatter = timeFormatter)
                        }
                    }
                }
            }



            // Manual G-code send row (LTR input inside RTL shell)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = manualCommand,
                        onValueChange = { manualCommand = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_gcode_input"),
                        singleLine = true,
                        textStyle = MonoTextStyles.codeLarge,
                        placeholder = {
                            Text(
                                text = "M115 / M503 / G28",
                                style = MonoTextStyles.codeMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (manualCommand.isNotBlank()) {
                                    onSendManualCommand(manualCommand)
                                    manualCommand = ""
                                }
                            }
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                Button(
                    onClick = {
                        if (manualCommand.isNotBlank()) {
                            onSendManualCommand(manualCommand)
                            manualCommand = ""
                        }
                    },
                    enabled = uiState.isConnected && manualCommand.isNotBlank(),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("manual_gcode_send_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("ارسال")
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun LogRowItem(entry: LogEntry, timeFormatter: SimpleDateFormat) {
    val statusColors = LocalStatusColors.current
    val (badgeColor, textColor, rowBg) = when (entry.direction) {
        LogDirection.TX -> Triple(
            statusColors.tx,
            statusColors.tx,
            if (entry.isPriority) statusColors.emergencyContainer.copy(alpha = 0.6f) else Color.Transparent
        )
        LogDirection.RX -> Triple(
            statusColors.ok,
            statusColors.rx,
            Color.Transparent
        )
        LogDirection.ERROR -> Triple(
            statusColors.emergency,
            statusColors.emergency,
            statusColors.emergencyContainer.copy(alpha = 0.45f)
        )
        LogDirection.WARN -> Triple(
            statusColors.warning,
            statusColors.warning,
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
        )
        LogDirection.SYSTEM -> Triple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
        )
    }

    val isSystemPersian = entry.direction == LogDirection.SYSTEM
    val timeText = remember(entry.timestampMillis) { timeFormatter.format(Date(entry.timestampMillis)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LtrText(
            text = timeText,
            style = MonoTextStyles.codeSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = badgeColor.copy(alpha = 0.16f)
        ) {
            LtrText(
                text = entry.direction.tag,
                style = MonoTextStyles.codeSmall.copy(fontWeight = FontWeight.Bold),
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
        if (isSystemPersian) {
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodySmall,
                color = textColor,
                modifier = Modifier.weight(1f)
            )
        } else {
            LtrText(
                text = entry.message,
                style = MonoTextStyles.codeSmall,
                color = textColor,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
