package com.nexos.app

/** Local, read-only diagnostics. No settings are changed and no privileged commands are run. */
internal data class DiagnosticInput(
    val batteryPercent: Int?,
    val charging: Boolean?,
    val availableMemoryBytes: Long?,
    val lowMemory: Boolean?,
    val thermalStatus: Int?,
    val thermalSupported: Boolean,
    val availableStorageBytes: Long?,
    val totalStorageBytes: Long?,
    val refreshRateHz: Float?
)

internal data class DiagnosticFinding(
    val title: String,
    val status: String,
    val detail: String,
    val severity: DiagnosticSeverity
)

internal enum class DiagnosticSeverity { GOOD, INFO, WARNING, CRITICAL, UNKNOWN }

internal object DeviceDiagnostics {
    fun evaluate(input: DiagnosticInput): List<DiagnosticFinding> = listOf(
        battery(input), memory(input), thermal(input), storage(input), display(input)
    )

    private fun battery(i: DiagnosticInput): DiagnosticFinding {
        val level = i.batteryPercent ?: return finding("Battery", "UNKNOWN", "Battery level is not exposed by Android on this device.", DiagnosticSeverity.UNKNOWN)
        return when {
            level <= 10 && i.charging == false -> finding("Battery", "CRITICAL", "Battery is at $level% and not charging. Consider ending the session and charging safely.", DiagnosticSeverity.CRITICAL)
            level <= 20 && i.charging == false -> finding("Battery", "WARNING", "Battery is at $level%. Balanced is a sensible saved profile for a shorter-power session.", DiagnosticSeverity.WARNING)
            i.charging == null -> finding("Battery", "LIMITED", "Battery is at $level%; Android did not expose the charging state.", DiagnosticSeverity.INFO)
            else -> finding("Battery", "OK", "$level%${if (i.charging == true) " • charging" else " • not charging"}.", DiagnosticSeverity.GOOD)
        }
    }

    private fun memory(i: DiagnosticInput): DiagnosticFinding {
        if (i.availableMemoryBytes == null || i.lowMemory == null) return finding("Memory", "UNKNOWN", "Memory pressure information is unavailable.", DiagnosticSeverity.UNKNOWN)
        return if (i.lowMemory) {
            finding("Memory", "WARNING", "Android reports low-memory pressure. Use normal Android app controls to close apps you no longer need.", DiagnosticSeverity.WARNING)
        } else {
            finding("Memory", "OK", "${formatDiagnosticBytes(i.availableMemoryBytes)} available; Android is not reporting low-memory pressure.", DiagnosticSeverity.GOOD)
        }
    }

    private fun thermal(i: DiagnosticInput): DiagnosticFinding {
        if (!i.thermalSupported || i.thermalStatus == null) return finding("Thermal", "LIMITED", "Thermal status is not available through this Android version or device implementation.", DiagnosticSeverity.UNKNOWN)
        return when (i.thermalStatus) {
            in 4..6 -> finding("Thermal", "CRITICAL", "Android reports a critical thermal condition. Stop demanding play and allow the device to cool naturally.", DiagnosticSeverity.CRITICAL)
            3 -> finding("Thermal", "WARNING", "Android reports severe thermal pressure. Reduce demanding workloads and allow cooling.", DiagnosticSeverity.WARNING)
            2 -> finding("Thermal", "NOTICE", "Android reports moderate thermal pressure. Avoid extended high-load sessions.", DiagnosticSeverity.WARNING)
            1 -> finding("Thermal", "NOTICE", "Android reports light thermal pressure.", DiagnosticSeverity.INFO)
            else -> finding("Thermal", "OK", "Android reports no current thermal pressure.", DiagnosticSeverity.GOOD)
        }
    }

    private fun storage(i: DiagnosticInput): DiagnosticFinding {
        val available = i.availableStorageBytes ?: return finding("Storage", "UNKNOWN", "Available storage could not be read.", DiagnosticSeverity.UNKNOWN)
        val total = i.totalStorageBytes ?: return finding("Storage", "UNKNOWN", "Total storage could not be read.", DiagnosticSeverity.UNKNOWN)
        if (total <= 0L) return finding("Storage", "UNKNOWN", "Storage capacity is unavailable.", DiagnosticSeverity.UNKNOWN)
        val ratio = available.toDouble() / total.toDouble()
        return when {
            ratio < .05 -> finding("Storage", "WARNING", "Less than 5% of the measured app-accessible storage area is free.", DiagnosticSeverity.WARNING)
            ratio < .15 -> finding("Storage", "NOTICE", "Storage space is getting limited in the measured app-accessible area.", DiagnosticSeverity.INFO)
            else -> finding("Storage", "OK", "${formatDiagnosticBytes(available)} free in the measured app-accessible storage area.", DiagnosticSeverity.GOOD)
        }
    }

    private fun display(i: DiagnosticInput): DiagnosticFinding {
        val hz = i.refreshRateHz?.takeIf { it.isFinite() && it > 0f }
            ?: return finding("Display", "UNKNOWN", "Refresh-rate information is unavailable.", DiagnosticSeverity.UNKNOWN)
        return finding("Display", "INFO", "Android reports a current display mode of approximately ${hz.toInt()} Hz. Nexos does not force a refresh-rate change.", DiagnosticSeverity.INFO)
    }

    private fun finding(title: String, status: String, detail: String, severity: DiagnosticSeverity) =
        DiagnosticFinding(title, status, detail, severity)
}

private fun formatDiagnosticBytes(bytes: Long): String {
    if (bytes < 0L) return "Unavailable"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) { value /= 1024.0; unit++ }
    return String.format(java.util.Locale.US, "%.1f %s", value, units[unit])
}
