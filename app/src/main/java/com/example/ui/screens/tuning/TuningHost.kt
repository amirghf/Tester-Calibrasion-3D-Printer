package com.example.ui.screens.tuning

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.ui.state.*

@Composable
fun TuningHost(
    tools: ToolsEngine,
    vibration: VibrationEngine,
    connected: Boolean,
    blocked: Boolean,
    onEmergency: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.vib_manual)) })
            Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.vib_auto)) })
        }
        if (tab == 0) {
            MotionTuningScreen(tools, connected, blocked, Modifier.weight(1f))
        } else {
            AutoVibration(vibration, connected, blocked, onEmergency, Modifier.weight(1f))
        }
    }
}
