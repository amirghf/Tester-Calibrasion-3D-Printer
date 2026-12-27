package com.example

import com.example.core.model.GcodeLineParser
import com.example.core.model.LogDirection
import com.example.core.model.TransportKind
import com.example.core.serial.SerialCommandQueue
import com.example.core.serial.SerialTransport
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTransport(
    private val responder: suspend (String, MutableSharedFlow<String>) -> Unit
) : SerialTransport {
    override val kind: TransportKind = TransportKind.SIMULATOR
    override val deviceLabel: String = "Fake"
    override val driverName: String = "Fake"
    override val baudRate: Int = 115200

    private val incoming = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val disconnects = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val sentLines = mutableListOf<String>()

    override val incomingLines: Flow<String> = incoming
    override val disconnectEvents: Flow<String> = disconnects

    override suspend fun writeLine(line: String) {
        sentLines.add(line)
        responder(line, incoming)
    }

    override suspend fun close() {}
}

class SerialEngineTest {

    @Test
    fun parseM503AndCompareDiffs() {
        val sample = listOf(
            "echo:  M92 X80.00 Y80.00 Z400.00 E93.00",
            "echo:  M203 X300.00 Y300.00 Z5.00 E25.00",
            "echo:  M201 X1000.00 Y1000.00 Z100.00 E5000.00",
            "echo:  M851 X-30.00 Y39.00 Z-1.45",
            "ok"
        )
        val parsed = GcodeLineParser.parseM503Settings(sample)
        assertEquals(80.0, parsed.stepsPerMm.x ?: 0.0, 0.001)
        assertEquals(-30.0, parsed.probeOffset.x ?: 0.0, 0.001)
        assertEquals(39.0, parsed.probeOffset.y ?: 0.0, 0.001)
        assertEquals(-1.45, parsed.probeOffset.z ?: 0.0, 0.001)

        val shifted = parsed.copy(probeOffset = parsed.probeOffset.copy(z = -1.60))
        val diffs = GcodeLineParser.compareSettings(parsed, shifted)
        assertEquals(1, diffs.size)
        assertEquals("M851 Z", diffs.first().code)
    }

    @Test
    fun parseM115AndTemperatures() {
        val info = GcodeLineParser.parseFirmwareInfo(
            "FIRMWARE_NAME:Marlin 2.1.2 PROTOCOL_VERSION:1.0 MACHINE_TYPE:MW-X1 EXTRUDER_COUNT:1 UUID:ABC-123"
        )
        assertNotNull(info)
        assertEquals("Marlin 2.1.2", info?.firmwareName)
        assertEquals("MW-X1", info?.machineType)

        val temps = GcodeLineParser.parseTemperatures("ok T:205.5 /210.0 B:59.8 /60.0 @:64 B@:0")
        assertNotNull(temps)
        assertEquals(205.5, temps?.hotendCurrent ?: 0.0, 0.01)
        assertEquals(60.0, temps?.bedTarget ?: 0.0, 0.01)
    }

    @Test
    fun parseM114Position() {
        val pos = GcodeLineParser.parsePosition("X:45.50 Y:120.00 Z:10.25 E:0.00 Count X:3640 Y:9600 Z:4100")
        assertNotNull(pos)
        assertEquals(45.5, pos?.first ?: 0.0, 0.01)
        assertEquals(120.0, pos?.second ?: 0.0, 0.01)
        assertEquals(10.25, pos?.third ?: 0.0, 0.01)
    }

    @Test
    fun queueRetriesOnResendAndSucceeds() = runTest {
        var calls = 0
        val transport = FakeTransport { line, incoming ->
            calls++
            if (calls == 1) {
                incoming.tryEmit("Resend: 1")
            } else {
                incoming.tryEmit("ok")
            }
        }
        val logs = mutableListOf<Pair<LogDirection, String>>()
        val queue = SerialCommandQueue(
            scope = this,
            onLog = { d, m, _ -> logs.add(d to m) },
            onLineReceived = {},
            onTransportLost = {},
            defaultTimeoutMs = 2000L
        )
        queue.attach(transport)

        val res = queue.enqueue("M115")
        assertTrue(res.succeeded)
        assertEquals(2, transport.sentLines.size)
        assertTrue(transport.sentLines[1].startsWith("N1 M115*"))
        queue.detach(false)
    }

    @Test
    fun emergencyStopBypassesQueueAndPurgesPending() = runTest {
        val transport = FakeTransport { line, incoming ->
            if (line.contains("M112")) {
                incoming.tryEmit("Error:Printer halted. kill() called!")
            }
        }
        val queue = SerialCommandQueue(
            scope = this,
            onLog = { _, _, _ -> },
            onLineReceived = {},
            onTransportLost = {},
            defaultTimeoutMs = 5000L
        )
        queue.attach(transport)

        val first = async { queue.enqueue("G28") }
        val second = async { queue.enqueue("M503") }
        delay(50)
        val sent = queue.sendEmergencyStop("M112")
        assertTrue(sent)

        val r1 = first.await()
        val r2 = second.await()
        assertFalse(r1.succeeded)
        assertFalse(r2.succeeded)
        assertEquals("M112", transport.sentLines.last())
        queue.detach(false)
    }
}
