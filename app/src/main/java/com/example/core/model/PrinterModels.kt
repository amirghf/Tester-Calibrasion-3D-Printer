package com.example.core.model

enum class TransportKind(val labelFa: String) {
    NONE("نامشخص"),
    USB("USB OTG"),
    SIMULATOR("شبیه‌ساز داخلی")
}

sealed class ConnectionState {
    data object Disconnected : ConnectionState()
    data class RequestingPermission(val deviceName: String) : ConnectionState()
    data class Connecting(val deviceName: String, val transport: TransportKind) : ConnectionState()
    data class Connected(
        val deviceName: String,
        val transport: TransportKind,
        val baudRate: Int,
        val chipDriverName: String
    ) : ConnectionState()
    data class EmergencyStopped(val reason: String, val transport: TransportKind) : ConnectionState()
    data class Error(val messageFa: String) : ConnectionState()
}

data class UsbDeviceDescriptorInfo(
    val deviceId: Int,
    val deviceName: String,
    val productName: String,
    val manufacturerName: String,
    val vendorId: Int,
    val productId: Int,
    val driverType: String,
    val hasPermission: Boolean
) {
    val hexIds: String
        get() = "VID:${vendorId.toString(16).uppercase().padStart(4, '0')} PID:${productId.toString(16).uppercase().padStart(4, '0')}"
}

enum class LogDirection(val tag: String, val labelFa: String) {
    TX("TX", "ارسالی"),
    RX("RX", "دریافتی"),
    ERROR("ERR", "خطا"),
    WARN("WRN", "هشدار"),
    SYSTEM("SYS", "سیستم")
}

data class LogEntry(
    val id: Long,
    val timestampMillis: Long,
    val direction: LogDirection,
    val message: String,
    val isPriority: Boolean = false
)

enum class LogFilter(val labelFa: String) {
    ALL("همه"),
    TX("ارسالی"),
    RX("دریافتی"),
    ERRORS("خطا و هشدار"),
    SYSTEM("سیستم")
}

data class QueueMetrics(
    val pendingCount: Int = 0,
    val inFlightCommand: String? = null,
    val isBusy: Boolean = false,
    val resendCount: Int = 0,
    val timeoutCount: Int = 0,
    val errorCount: Int = 0
)

data class FirmwareInfo(
    val firmwareName: String = "",
    val protocolVersion: String = "",
    val machineType: String = "",
    val extruderCount: String = "",
    val uuid: String = "",
    val rawLine: String = ""
)

data class AxisQuad(
    val x: Double? = null,
    val y: Double? = null,
    val z: Double? = null,
    val e: Double? = null
)

data class ProbeOffsetValues(
    val x: Double? = null,
    val y: Double? = null,
    val z: Double? = null
)

data class PidValues(
    val p: Double? = null,
    val i: Double? = null,
    val d: Double? = null
)

data class EepromSettings(
    val stepsPerMm: AxisQuad = AxisQuad(),
    val maxFeedrate: AxisQuad = AxisQuad(),
    val maxAccel: AxisQuad = AxisQuad(),
    val printAccel: Double? = null,
    val retractAccel: Double? = null,
    val travelAccel: Double? = null,
    val jerkX: Double? = null,
    val jerkY: Double? = null,
    val jerkZ: Double? = null,
    val jerkE: Double? = null,
    val junctionDeviation: Double? = null,
    val probeOffset: ProbeOffsetValues = ProbeOffsetValues(),
    val hotendPid: PidValues = PidValues(),
    val bedPid: PidValues = PidValues(),
    val rawLines: List<String> = emptyList(),
    val lastReadAtMillis: Long? = null
)

data class EepromDiff(
    val fieldLabelFa: String,
    val code: String,
    val expected: String,
    val actual: String
)

data class PrinterTemperatures(
    val hotendCurrent: Double? = null,
    val hotendTarget: Double? = null,
    val bedCurrent: Double? = null,
    val bedTarget: Double? = null
)
