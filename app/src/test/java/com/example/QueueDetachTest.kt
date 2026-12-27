package com.example

import com.example.core.model.TransportKind
import com.example.core.serial.SerialCommandQueue
import com.example.core.serial.SerialTransport
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertFalse
import org.junit.Test

private class SilentTransport : SerialTransport {
    override val kind = TransportKind.USB
    override val deviceLabel = "test"
    override val driverName = "test"
    override val baudRate = 115200
    override val incomingLines: Flow<String> = emptyFlow()
    override val disconnectEvents: Flow<String> = emptyFlow()
    override suspend fun writeLine(line: String) = Unit
    override suspend fun close() = Unit
}

class QueueDetachTest {
    @Test
    fun detachReleasesRunningCommand() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val queue = SerialCommandQueue(scope, { _, _, _ -> }, { }, { })
        queue.attach(SilentTransport())
        val result = async(Dispatchers.Default) { queue.enqueue("M105", timeoutMs = 60_000L) }
        delay(300L)
        queue.detach()
        assertFalse(withTimeout(3_000L) { result.await() }.succeeded)
        scope.cancel()
    }
}
