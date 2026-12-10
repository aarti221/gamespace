package com.nexos.app

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import java.io.File
import java.util.Locale

/** Real device telemetry sampler. Unsupported values remain null; nothing is fabricated. */
internal data class RealtimeSnapshot(
    val timestamp: Long,
    val ramUsedBytes: Long?,
    val ramTotalBytes: Long?,
    val ramAvailableBytes: Long?,
    val batteryPercent: Int?,
    val batteryTemperatureC: Float?,
    val charging: Boolean?,
    val thermalStatus: Int?,
    val thermalLabel: String,
    val refreshRateHz: Float?,
    val cpuUtilizationPercent: Float?,
    val fps: Float?,
    val frameTimeMs: Float?,
    val fpsSource: String?
)

internal class RealtimeMonitor(private val context: Context) {
    private var previousCpu: Pair<Long, Long>? = null

    fun sample(gamePackage: String? = null, fpsEnabled: Boolean = false): RealtimeSnapshot {
        val memory = ActivityManager.MemoryInfo().also {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it)
        }
        val used = (memory.totalMem - memory.availMem).coerceAtLeast(0L)
        val battery = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)?.takeIf { it >= 0 }
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1)?.takeIf { it > 0 }
        val batteryPercent = if (level != null && scale != null) (level * 100 / scale).coerceIn(0, 100) else null
        val tempTenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val batteryTemp = tempTenths?.takeIf { it != Int.MIN_VALUE && it >= 0 }?.div(10f)
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status?.let { it == BatteryManager.BATTERY_STATUS_CHARGING || it == BatteryManager.BATTERY_STATUS_FULL }

        val thermalStatus = if (Build.VERSION.SDK_INT >= 29) {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus
        } else null
        val thermalLabel = thermalLabel(thermalStatus)

        val display = if (Build.VERSION.SDK_INT >= 30) context.display
        else (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
        val refresh = display?.refreshRate?.takeIf { it > 0f }

        val cpu = readCpuUtilization()
        val fpsResult = if (fpsEnabled && !gamePackage.isNullOrBlank()) {
            RealtimeFpsProvider.read(context, gamePackage)
        } else null
        val fps = fpsResult?.fps
        val frameTime = fps?.takeIf { it > 0f }?.let { 1000f / it }

        return RealtimeSnapshot(
            timestamp = System.currentTimeMillis(),
            ramUsedBytes = used,
            ramTotalBytes = memory.totalMem,
            ramAvailableBytes = memory.availMem,
            batteryPercent = batteryPercent,
            batteryTemperatureC = batteryTemp,
            charging = charging,
            thermalStatus = thermalStatus,
            thermalLabel = thermalLabel,
            refreshRateHz = refresh,
            cpuUtilizationPercent = cpu,
            fps = fps,
            frameTimeMs = frameTime,
            fpsSource = fpsResult?.detail
        )
    }

    private fun readCpuUtilization(): Float? {
        val line = runCatching { File("/proc/stat").useLines { lines -> lines.firstOrNull { it.startsWith("cpu ") } } }.getOrNull() ?: return null
        val values = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (values.size < 4) return null
        val idle = values[3] + (values.getOrNull(4) ?: 0L)
        val total = values.sum()
        val previous = previousCpu
        previousCpu = total to idle
        if (previous == null) return null
        val totalDelta = total - previous.first
        val idleDelta = idle - previous.second
        if (totalDelta <= 0L) return null
        return (((totalDelta - idleDelta).toDouble() / totalDelta.toDouble()) * 100.0).toFloat().coerceIn(0f, 100f)
    }

    companion object {
        @Volatile
        private var sharedInstance: RealtimeMonitor? = null

        fun shared(context: Context): RealtimeMonitor = sharedInstance ?: synchronized(this) {
            sharedInstance ?: RealtimeMonitor(context.applicationContext).also { sharedInstance = it }
        }

        /** Placeholder shown before the first real sample; every value is explicitly unavailable. */
        fun unavailable(): RealtimeSnapshot = RealtimeSnapshot(
            timestamp = 0L,
            ramUsedBytes = null,
            ramTotalBytes = null,
            ramAvailableBytes = null,
            batteryPercent = null,
            batteryTemperatureC = null,
            charging = null,
            thermalStatus = null,
            thermalLabel = "Unavailable",
            refreshRateHz = null,
            cpuUtilizationPercent = null,
            fps = null,
            frameTimeMs = null,
            fpsSource = null
        )

        fun thermalLabel(status: Int?): String = when (status) {
            null -> "Unavailable"
            PowerManager.THERMAL_STATUS_NONE -> "Normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Light"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
            PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
            else -> "Unknown"
        }

        fun formatPercent(value: Float?): String = value?.let { String.format(Locale.US, "%.0f%%", it) } ?: "Unavailable"
    }
}
