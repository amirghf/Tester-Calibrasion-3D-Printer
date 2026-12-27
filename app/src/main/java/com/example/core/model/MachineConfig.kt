package com.example.core.model

import com.example.ui.theme.ThemeMode
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class MachineConfig(
    val boardName: String = "MW-X1",
    val mcuName: String = "STM32F407",
    val kinematics: String = "Cartesian",
    val yDriveType: String = "تسمه‌ای",
    val glassBedWidthMm: Double = 200.0,
    val glassBedDepthMm: Double = 200.0,
    val travelMaxXMm: Double = 200.0,
    val travelMaxYMm: Double = 200.0,
    val travelMaxZMm: Double = 200.0,
    val probeName: String = "BLTouch",
    val probeOffsetXMm: Double = -30.0,
    val probeOffsetYMm: Double = 39.0,
    val hasDualZMotors: Boolean = false,
    val hotendMaxTempC: Int = 260,
    val bedMaxTempC: Int = 100,
    val minExtrudeTempC: Int = 170,
    val defaultBaudRate: Int = 115200,
    val autoConnectUsb: Boolean = true,
    val wifiHost: String = "",
    val wifiPort: Int = 0,
    val wifiAutoConnect: Boolean = false,
    val activeFirmwareProfileId: String = "makercore",
    val themeModeName: String = ThemeMode.DARK.name
) {
    val themeMode: ThemeMode
        get() = ThemeMode.entries.firstOrNull { it.name == themeModeName } ?: ThemeMode.DARK

    companion object {
        val SUPPORTED_BAUD_RATES = listOf(115200, 250000, 230400, 57600, 38400, 19200, 9600)
        val KINEMATICS_OPTIONS = listOf("Cartesian", "CoreXY", "Delta")
        val Y_DRIVE_OPTIONS = listOf("تسمه‌ای", "بال‌اسکرو", "لیداسکرو")
    }
}
