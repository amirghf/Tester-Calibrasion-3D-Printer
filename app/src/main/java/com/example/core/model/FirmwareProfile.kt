package com.example.core.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class FirmwareCommandSpec(
    val labelFa: String,
    val category: String,
    val template: String?,
    val verified: Boolean,
    val noteFa: String
)

@JsonClass(generateAdapter = true)
data class FirmwareProfile(
    val id: String,
    val displayName: String,
    val description: String,
    val sourceAttached: Boolean,
    val commands: Map<String, FirmwareCommandSpec>
) {
    fun commandFor(key: String): FirmwareCommandSpec? = commands[key]

    fun isSupported(key: String): Boolean {
        val spec = commands[key] ?: return false
        return spec.verified && !spec.template.isNullOrBlank()
    }

    fun unsupportedCommands(): List<Pair<String, FirmwareCommandSpec>> =
        commands.entries
            .filter { !it.value.verified || it.value.template.isNullOrBlank() }
            .map { it.key to it.value }
}

object CommandKeys {
    const val EMERGENCY_STOP = "emergency_stop"
    const val FIRMWARE_INFO = "firmware_info"
    const val REPORT_SETTINGS = "report_settings"
    const val SAVE_EEPROM = "save_eeprom"
    const val LOAD_EEPROM = "load_eeprom"
    const val FACTORY_RESET = "factory_reset"
    const val HOME = "home"
    const val MOVE_LINEAR = "move_linear"
    const val DISABLE_STEPPERS = "disable_steppers"
    const val ENDSTOP_STATUS = "endstop_status"
    const val PROBE_REPEATABILITY = "probe_repeatability"
    const val SET_PROBE_OFFSET = "set_probe_offset"
    const val SET_STEPS_PER_MM = "set_steps_per_mm"
    const val SET_MAX_FEEDRATE = "set_max_feedrate"
    const val SET_MAX_ACCEL = "set_max_accel"
    const val SET_JERK_JD = "set_jerk_jd"
    const val STEPPER_CURRENT = "stepper_current"
    const val Z_ALIGN = "z_align"
    const val REPORT_TEMP = "report_temp"
    const val PID_AUTOTUNE = "pid_autotune"
    const val SET_HOTEND_TEMP = "set_hotend_temp"
    const val SET_BED_TEMP = "set_bed_temp"
    const val ALLOW_COLD_EXTRUSION = "allow_cold_extrusion"
}
