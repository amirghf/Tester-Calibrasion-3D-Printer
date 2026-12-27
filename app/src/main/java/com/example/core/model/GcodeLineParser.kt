package com.example.core.model

import kotlin.math.abs

object GcodeLineParser {

    private val paramRegex = Regex("""([A-Za-z])(-?\d+(?:\.\d+)?)""")
    private val resendRegex = Regex("""(?i)(?:resend|rs)[:\s]+(\d+)""")
    private val tempRegex = Regex("""(?i)\b(T\d*|B)\s*:\s*(-?\d+(?:\.\d+)?)\s*/\s*(-?\d+(?:\.\d+)?)""")

    fun isOk(line: String): Boolean {
        val trimmed = line.trim().lowercase()
        return trimmed == "ok" || trimmed.startsWith("ok ") || trimmed.startsWith("ok\t")
    }

    fun isBusy(line: String): Boolean {
        val trimmed = line.trim().lowercase()
        return trimmed.contains("echo:busy") || trimmed.startsWith("busy:")
    }

    fun isError(line: String): Boolean {
        val trimmed = line.trim().lowercase()
        return trimmed.startsWith("error:") ||
            trimmed.startsWith("!!") ||
            trimmed.contains("kill()") ||
            trimmed.contains("thermal runaway") ||
            trimmed.contains("mintemp") ||
            trimmed.contains("maxtemp") ||
            trimmed.contains("heating failed") ||
            trimmed.contains("unknown command")
    }

    fun parseResendLineNumber(line: String): Int? {
        val match = resendRegex.find(line) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    fun parseFirmwareInfo(line: String): FirmwareInfo? {
        if (!line.contains("FIRMWARE_NAME:", ignoreCase = true)) return null
        val keys = listOf("FIRMWARE_NAME", "PROTOCOL_VERSION", "MACHINE_TYPE", "EXTRUDER_COUNT", "UUID")
        fun extract(key: String): String {
            val regex = Regex("""$key:\s*(.*?)(?=\s+(?:${keys.joinToString("|")}):|$)""", RegexOption.IGNORE_CASE)
            return regex.find(line)?.groupValues?.get(1)?.trim().orEmpty()
        }
        return FirmwareInfo(
            firmwareName = extract("FIRMWARE_NAME"),
            protocolVersion = extract("PROTOCOL_VERSION"),
            machineType = extract("MACHINE_TYPE"),
            extruderCount = extract("EXTRUDER_COUNT"),
            uuid = extract("UUID"),
            rawLine = line.trim()
        )
    }

    fun parseTemperatures(line: String): PrinterTemperatures? {
        val matches = tempRegex.findAll(line).toList()
        if (matches.isEmpty()) return null
        var hCur: Double? = null
        var hTgt: Double? = null
        var bCur: Double? = null
        var bTgt: Double? = null
        for (m in matches) {
            val label = m.groupValues[1].uppercase()
            val cur = m.groupValues[2].toDoubleOrNull()
            val tgt = m.groupValues[3].toDoubleOrNull()
            if (label.startsWith("T")) {
                hCur = cur
                hTgt = tgt
            } else if (label == "B") {
                bCur = cur
                bTgt = tgt
            }
        }
        return PrinterTemperatures(hCur, hTgt, bCur, bTgt)
    }

    private val posRegex = Regex("""\b([XYZ])\s*:\s*(-?\d+(?:\.\d+)?)""")

    fun parsePosition(line: String): Triple<Double?, Double?, Double?>? {
        if (!line.contains("X:") || !line.contains("Y:") || !line.contains("Z:")) return null
        if (line.contains("Count", ignoreCase = true).not() && !line.trimStart().startsWith("X:")) {
            if (!Regex("""^X:-?\d""").containsMatchIn(line.trim())) return null
        }
        var x: Double? = null
        var y: Double? = null
        var z: Double? = null
        for (m in posRegex.findAll(line.substringBefore("Count"))) {
            when (m.groupValues[1]) {
                "X" -> x = m.groupValues[2].toDoubleOrNull()
                "Y" -> y = m.groupValues[2].toDoubleOrNull()
                "Z" -> z = m.groupValues[2].toDoubleOrNull()
            }
        }
        return if (x != null || y != null || z != null) Triple(x, y, z) else null
    }

    fun parseM503Settings(lines: List<String>, timestampMillis: Long = System.currentTimeMillis()): EepromSettings {
        var settings = EepromSettings(rawLines = lines, lastReadAtMillis = timestampMillis)
        for (raw in lines) {
            val cleaned = raw.substringAfter("echo:", raw).trim()
            val params = parseParams(cleaned)
            when {
                cleaned.startsWith("M92 ") -> {
                    settings = settings.copy(
                        stepsPerMm = AxisQuad(
                            x = params['X'] ?: settings.stepsPerMm.x,
                            y = params['Y'] ?: settings.stepsPerMm.y,
                            z = params['Z'] ?: settings.stepsPerMm.z,
                            e = params['E'] ?: settings.stepsPerMm.e
                        )
                    )
                }
                cleaned.startsWith("M203 ") -> {
                    settings = settings.copy(
                        maxFeedrate = AxisQuad(
                            x = params['X'] ?: settings.maxFeedrate.x,
                            y = params['Y'] ?: settings.maxFeedrate.y,
                            z = params['Z'] ?: settings.maxFeedrate.z,
                            e = params['E'] ?: settings.maxFeedrate.e
                        )
                    )
                }
                cleaned.startsWith("M201 ") -> {
                    settings = settings.copy(
                        maxAccel = AxisQuad(
                            x = params['X'] ?: settings.maxAccel.x,
                            y = params['Y'] ?: settings.maxAccel.y,
                            z = params['Z'] ?: settings.maxAccel.z,
                            e = params['E'] ?: settings.maxAccel.e
                        )
                    )
                }
                cleaned.startsWith("M204 ") -> {
                    settings = settings.copy(
                        printAccel = params['P'] ?: settings.printAccel,
                        retractAccel = params['R'] ?: settings.retractAccel,
                        travelAccel = params['T'] ?: settings.travelAccel
                    )
                }
                cleaned.startsWith("M205 ") -> {
                    settings = settings.copy(
                        jerkX = params['X'] ?: settings.jerkX,
                        jerkY = params['Y'] ?: settings.jerkY,
                        jerkZ = params['Z'] ?: settings.jerkZ,
                        jerkE = params['E'] ?: settings.jerkE,
                        junctionDeviation = params['J'] ?: settings.junctionDeviation
                    )
                }
                cleaned.startsWith("M851 ") -> {
                    settings = settings.copy(
                        probeOffset = ProbeOffsetValues(
                            x = params['X'] ?: settings.probeOffset.x,
                            y = params['Y'] ?: settings.probeOffset.y,
                            z = params['Z'] ?: settings.probeOffset.z
                        )
                    )
                }
                cleaned.startsWith("M301 ") -> {
                    settings = settings.copy(
                        hotendPid = PidValues(
                            p = params['P'] ?: settings.hotendPid.p,
                            i = params['I'] ?: settings.hotendPid.i,
                            d = params['D'] ?: settings.hotendPid.d
                        )
                    )
                }
                cleaned.startsWith("M304 ") -> {
                    settings = settings.copy(
                        bedPid = PidValues(
                            p = params['P'] ?: settings.bedPid.p,
                            i = params['I'] ?: settings.bedPid.i,
                            d = params['D'] ?: settings.bedPid.d
                        )
                    )
                }
            }
        }
        return settings
    }

    fun compareSettings(expected: EepromSettings, actual: EepromSettings, tolerance: Double = 0.005): List<EepromDiff> {
        val diffs = mutableListOf<EepromDiff>()
        fun check(label: String, code: String, e: Double?, a: Double?) {
            if (e == null && a == null) return
            if (e == null || a == null || abs(e - a) > tolerance) {
                diffs += EepromDiff(
                    fieldLabelFa = label,
                    code = code,
                    expected = e?.let { formatNum(it) } ?: "—",
                    actual = a?.let { formatNum(it) } ?: "—"
                )
            }
        }
        check("Steps/mm محور X", "M92 X", expected.stepsPerMm.x, actual.stepsPerMm.x)
        check("Steps/mm محور Y", "M92 Y", expected.stepsPerMm.y, actual.stepsPerMm.y)
        check("Steps/mm محور Z", "M92 Z", expected.stepsPerMm.z, actual.stepsPerMm.z)
        check("Steps/mm اکسترودر E", "M92 E", expected.stepsPerMm.e, actual.stepsPerMm.e)
        check("بیشینه سرعت X", "M203 X", expected.maxFeedrate.x, actual.maxFeedrate.x)
        check("بیشینه سرعت Y", "M203 Y", expected.maxFeedrate.y, actual.maxFeedrate.y)
        check("بیشینه شتاب X", "M201 X", expected.maxAccel.x, actual.maxAccel.x)
        check("بیشینه شتاب Y", "M201 Y", expected.maxAccel.y, actual.maxAccel.y)
        check("افست X پروب", "M851 X", expected.probeOffset.x, actual.probeOffset.x)
        check("افست Y پروب", "M851 Y", expected.probeOffset.y, actual.probeOffset.y)
        check("افست Z پروب", "M851 Z", expected.probeOffset.z, actual.probeOffset.z)
        check("PID هات‌اند P", "M301 P", expected.hotendPid.p, actual.hotendPid.p)
        check("PID صفحه P", "M304 P", expected.bedPid.p, actual.bedPid.p)
        return diffs
    }

    fun formatNum(value: Double): String {
        return if (abs(value % 1.0) < 0.0001) {
            value.toInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
        }
    }

    fun parseParams(commandLine: String): Map<Char, Double> {
        val map = mutableMapOf<Char, Double>()
        for (m in paramRegex.findAll(commandLine)) {
            val key = m.groupValues[1].uppercase()[0]
            val value = m.groupValues[2].toDoubleOrNull() ?: continue
            map[key] = value
        }
        return map
    }

    /** Formats a numbered G-code line with XOR checksum when needed for Resend safety. */
    fun formatWithChecksum(lineNumber: Int, command: String): String {
        val payload = "N$lineNumber ${command.trim()}"
        var checksum = 0
        for (ch in payload) {
            checksum = checksum xor ch.code
        }
        return "$payload*$checksum"
    }
}
