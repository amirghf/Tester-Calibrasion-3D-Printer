package com.example.core.serial

import com.example.core.model.TransportKind
import kotlinx.coroutines.flow.Flow

interface SerialTransport {
    val kind: TransportKind
    val deviceLabel: String
    val driverName: String
    val baudRate: Int
    val incomingLines: Flow<String>
    val disconnectEvents: Flow<String>

    suspend fun writeLine(line: String)
    suspend fun close()
}
