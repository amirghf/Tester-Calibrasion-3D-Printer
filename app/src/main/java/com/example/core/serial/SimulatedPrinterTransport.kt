package com.example.core.serial

import com.example.core.model.GcodeLineParser
import com.example.core.model.TransportKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Internal MW-X1 (STM32F407) printer simulator allowing every screen and serial queue edge case
 * (ok, busy, Resend, Error, Timeout, M112 bypass, M500/M501/M502/M503) to be tested without hardware.
 */
class SimulatedPrinterTransport(
    private val scope: CoroutineScope,
    override val baudRate: Int = 115200
) : SerialTransport {

    override val kind: TransportKind = TransportKind.SIMULATOR
    override val deviceLabel: String = "MW-X1 Simulator (STM32F407)"
    override val driverName: String = "Virtual CDC"

    private val _incomingLines = MutableSharedFlow<String>(extraBufferCapacity = 256)
    override val incomingLines: Flow<String> = _incomingLines.asSharedFlow()

    private val _disconnectEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val disconnectEvents: Flow<String> = _disconnectEvents.asSharedFlow()

    private var closed = false
    private var killed = false
    private var relativeMode = false
    private var homedX = false
    private var homedY = false
    private var homedZ = false

    private var posX = 0.0
    private var posY = 0.0
    private var posZ = 10.0

    private var hotendTemp = 26.4
    private var hotendTarget = 0.0
    private var bedTemp = 25.1
    private var bedTarget = 0.0

    // Working RAM values
    private data class SimParams(
        var stepsX: Double = 80.0,
        var stepsY: Double = 80.0,
        var stepsZ: Double = 400.0,
        var stepsE: Double = 93.0,
        var feedX: Double = 300.0,
        var feedY: Double = 300.0,
        var feedZ: Double = 5.0,
        var feedE: Double = 25.0,
        var accelX: Double = 1000.0,
        var accelY: Double = 1000.0,
        var accelZ: Double = 100.0,
        var accelE: Double = 5000.0,
        var printAccel: Double = 600.0,
        var retractAccel: Double = 1000.0,
        var travelAccel: Double = 800.0,
        var jerkX: Double = 8.0,
        var jerkY: Double = 8.0,
        var jerkZ: Double = 0.4,
        var jerkE: Double = 5.0,
        var probeX: Double = -30.0,
        var probeY: Double = 39.0,
        var probeZ: Double = -1.45,
        var pidHotP: Double = 22.2,
        var pidHotI: Double = 1.08,
        var pidHotD: Double = 114.0,
        var pidBedP: Double = 68.4,
        var pidBedI: Double = 10.2,
        var pidBedD: Double = 115.0
    )

    private var ram = SimParams()
    private var eeprom = ram.copy()
    private val factory = SimParams()

    @Volatile
    private var injectedResendOnce = false

    @Volatile
    var simulateEepromMismatchOnNextSave = false

    init {
        scope.launch {
            delay(180)
            emitLine("start")
            emitLine("echo:MW-X1 Virtual Controller Ready (STM32F407 / Cartesian)")
            emitLine("echo:SD init fail")
        }
    }

    override suspend fun writeLine(line: String) {
        if (closed) throw IllegalStateException("شبیه‌ساز بسته شده است")
        val stripped = stripChecksumAndLineNumber(line).trim()
        val upper = stripped.uppercase(Locale.US)

        if (upper.startsWith("M112")) {
            killed = true
            hotendTarget = 0.0
            bedTarget = 0.0
            emitLine("Error:Printer halted. kill() called! (M112 Emergency Stop)")
            return
        }

        if (killed) {
            emitLine("Error:Printer halted. Please reset or reconnect.")
            return
        }

        // Queue verification helpers (usable directly in Log console)
        when (upper) {
            "SIM_BUSY" -> {
                scope.launch {
                    emitLine("echo:busy: processing")
                    delay(900)
                    emitLine("echo:busy: processing")
                    delay(900)
                    emitLine("ok")
                }
                return
            }
            "SIM_RESEND" -> {
                val n = extractLineNumber(line) ?: 1
                if (!injectedResendOnce) {
                    injectedResendOnce = true
                    scope.launch {
                        delay(150)
                        emitLine("Error:Line Number is not Last Line Number+1, Last Line: ${n - 1}")
                        emitLine("Resend: $n")
                    }
                } else {
                    injectedResendOnce = false
                    scope.launch {
                        delay(150)
                        emitLine("echo:Resend recovered successfully")
                        emitLine("ok")
                    }
                }
                return
            }
            "SIM_ERR" -> {
                scope.launch {
                    delay(120)
                    emitLine("Error:Unknown command: \"SIM_ERR\"")
                }
                return
            }
            "SIM_TIMEOUT" -> {
                // Intentionally send nothing to verify timeout handling.
                return
            }
        }

        scope.launch {
            delay(140)
            handleCommand(stripped, upper)
        }
    }

    override suspend fun close() {
        closed = true
    }

    private suspend fun handleCommand(raw: String, upper: String) {
        val code = upper.substringBefore(' ').trim()
        val params = GcodeLineParser.parseParams(upper)

        when (code) {
            "M115" -> {
                emitLine("FIRMWARE_NAME:Marlin 2.1.2-MWX1-Sim PROTOCOL_VERSION:1.0 MACHINE_TYPE:MW-X1 Cartesian EXTRUDER_COUNT:1 UUID:MWX1-SIM-F407-0001")
                emitLine("Cap:SERIAL_XON_XOFF:0")
                emitLine("Cap:EEPROM:1")
                emitLine("Cap:AUTOLEVEL:1")
                emitLine("Cap:Z_PROBE:1")
                emitLine("Cap:PID:1")
                emitLine("ok")
            }
            "M503" -> {
                emitLine("echo:  G21    ; Units in mm (mm)")
                emitLine(String.format(Locale.US, "echo:  M92 X%.2f Y%.2f Z%.2f E%.2f", ram.stepsX, ram.stepsY, ram.stepsZ, ram.stepsE))
                emitLine(String.format(Locale.US, "echo:  M203 X%.2f Y%.2f Z%.2f E%.2f", ram.feedX, ram.feedY, ram.feedZ, ram.feedE))
                emitLine(String.format(Locale.US, "echo:  M201 X%.2f Y%.2f Z%.2f E%.2f", ram.accelX, ram.accelY, ram.accelZ, ram.accelE))
                emitLine(String.format(Locale.US, "echo:  M204 P%.2f R%.2f T%.2f", ram.printAccel, ram.retractAccel, ram.travelAccel))
                emitLine(String.format(Locale.US, "echo:  M205 B20000.00 S0.00 T0.00 X%.2f Y%.2f Z%.2f E%.2f", ram.jerkX, ram.jerkY, ram.jerkZ, ram.jerkE))
                emitLine(String.format(Locale.US, "echo:  M851 X%.2f Y%.2f Z%.2f ; (mm)", ram.probeX, ram.probeY, ram.probeZ))
                emitLine(String.format(Locale.US, "echo:  M301 P%.2f I%.2f D%.2f", ram.pidHotP, ram.pidHotI, ram.pidHotD))
                emitLine(String.format(Locale.US, "echo:  M304 P%.2f I%.2f D%.2f", ram.pidBedP, ram.pidBedI, ram.pidBedD))
                emitLine("ok")
            }
            "M500" -> {
                eeprom = ram.copy()
                if (simulateEepromMismatchOnNextSave) {
                    // Intentionally shift one value slightly to test post-save mismatch detection.
                    eeprom = eeprom.copy(probeZ = eeprom.probeZ - 0.15)
                    simulateEepromMismatchOnNextSave = false
                }
                emitLine("echo:Settings Stored (simulated EEPROM MW-X1)")
                emitLine("ok")
            }
            "M501" -> {
                ram = eeprom.copy()
                emitLine("echo:V88 stored settings retrieved (simulated)")
                emitLine("ok")
            }
            "M502" -> {
                ram = factory.copy()
                emitLine("echo:Hardcoded Default Settings Loaded")
                emitLine("ok")
            }
            "M92" -> {
                params['X']?.let { ram.stepsX = it }
                params['Y']?.let { ram.stepsY = it }
                params['Z']?.let { ram.stepsZ = it }
                params['E']?.let { ram.stepsE = it }
                emitLine("ok")
            }
            "M201" -> {
                params['X']?.let { ram.accelX = it }
                params['Y']?.let { ram.accelY = it }
                params['Z']?.let { ram.accelZ = it }
                params['E']?.let { ram.accelE = it }
                emitLine("ok")
            }
            "M203" -> {
                params['X']?.let { ram.feedX = it }
                params['Y']?.let { ram.feedY = it }
                params['Z']?.let { ram.feedZ = it }
                params['E']?.let { ram.feedE = it }
                emitLine("ok")
            }
            "M204" -> {
                params['P']?.let { ram.printAccel = it }
                params['R']?.let { ram.retractAccel = it }
                params['T']?.let { ram.travelAccel = it }
                emitLine("ok")
            }
            "M205" -> {
                params['X']?.let { ram.jerkX = it }
                params['Y']?.let { ram.jerkY = it }
                params['Z']?.let { ram.jerkZ = it }
                params['E']?.let { ram.jerkE = it }
                emitLine("ok")
            }
            "M851" -> {
                params['X']?.let { ram.probeX = it }
                params['Y']?.let { ram.probeY = it }
                params['Z']?.let { ram.probeZ = it }
                emitLine(String.format(Locale.US, "echo:Probe Offset X%.2f Y%.2f Z%.2f", ram.probeX, ram.probeY, ram.probeZ))
                emitLine("ok")
            }
            "M105" -> {
                emitLine(
                    String.format(
                        Locale.US,
                        "ok T:%.2f /%.2f B:%.2f /%.2f @:0 B@:0",
                        hotendTemp, hotendTarget, bedTemp, bedTarget
                    )
                )
            }
            "M114" -> {
                emitLine(String.format(Locale.US, "X:%.2f Y:%.2f Z:%.2f E:0.00 Count X:0 Y:0 Z:0", posX, posY, posZ))
                emitLine("ok")
            }
            "M119" -> {
                emitLine("Reporting endstop status")
                emitLine("x_min: ${if (homedX && posX <= 0.01) "TRIGGERED" else "open"}")
                emitLine("y_min: ${if (homedY && posY <= 0.01) "TRIGGERED" else "open"}")
                emitLine("z_probe: open")
                emitLine("ok")
            }
            "G90" -> {
                relativeMode = false
                emitLine("ok")
            }
            "G91" -> {
                relativeMode = true
                emitLine("ok")
            }
            "G28" -> {
                emitLine("echo:busy: processing")
                delay(450)
                val specific = params.keys.any { it in listOf('X', 'Y', 'Z') }
                if (!specific || 'X' in params) { homedX = true; posX = 0.0 }
                if (!specific || 'Y' in params) { homedY = true; posY = 0.0 }
                if (!specific || 'Z' in params) { homedZ = true; posZ = 10.0 }
                emitLine(String.format(Locale.US, "X:%.2f Y:%.2f Z:%.2f E:0.00", posX, posY, posZ))
                emitLine("ok")
            }
            "G0", "G1" -> {
                params['X']?.let { posX = if (relativeMode) posX + it else it }
                params['Y']?.let { posY = if (relativeMode) posY + it else it }
                params['Z']?.let { posZ = if (relativeMode) posZ + it else it }
                emitLine("ok")
            }
            "M84", "M18" -> {
                homedX = false
                homedY = false
                homedZ = false
                emitLine("ok")
            }
            "M48" -> {
                emitLine("M48 Z-Probe Repeatability Test")
                emitLine("echo:busy: processing")
                delay(500)
                emitLine("Finished!")
                emitLine("Mean: -0.004000 Min: -0.008 Max: 0.000 Range: 0.008")
                emitLine("Standard Deviation: 0.002828")
                emitLine("ok")
            }
            else -> {
                if (raw.startsWith("N") || upper.startsWith("M") || upper.startsWith("G")) {
                    emitLine("echo:Unknown command (simulated): \"$raw\"")
                    emitLine("ok")
                } else {
                    emitLine("Error:Unknown command: \"$raw\"")
                }
            }
        }
    }

    private fun stripChecksumAndLineNumber(raw: String): String {
        val noChecksum = raw.substringBefore('*').trim()
        return if (noChecksum.startsWith("N") && noChecksum.contains(' ')) {
            val head = noChecksum.substringBefore(' ')
            if (head.drop(1).all { it.isDigit() }) noChecksum.substringAfter(' ').trim() else noChecksum
        } else noChecksum
    }

    private fun extractLineNumber(raw: String): Int? {
        if (!raw.startsWith("N")) return null
        return raw.substringBefore(' ').drop(1).toIntOrNull()
    }

    private fun emitLine(line: String) {
        if (!closed) {
            _incomingLines.tryEmit(line)
        }
    }
}
