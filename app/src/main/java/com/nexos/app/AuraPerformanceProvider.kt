package com.nexos.app

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.view.WindowManager
import java.io.RandomAccessFile
import kotlin.math.max

internal data class AuraPerformanceSnapshot(
    val ramUsedBytes: Long?,
    val ramTotalBytes: Long?,
    val batteryPercent: Int?,
    val batteryTemperatureC: Float?,
    val thermalStatus: Int?,
    val refreshRateHz: Float?,
    val processPssMb: Int?,
    val systemCpuPercent: Float?,
    val cpuAvailable: Boolean,
    val fps: Float? = null
)

internal object AuraPerformanceProvider {
    private var previousCpu: CpuSample? = null

    fun collect(context: Context): AuraPerformanceSnapshot {
        val app = context.applicationContext
        val memory = runCatching {
            val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        }.getOrNull()

        val battery = runCatching {
            app.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1

        val thermal = if (Build.VERSION.SDK_INT >= 29) runCatching {
            (app.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus
        }.getOrNull() else null

        val refresh = runCatching {
            if (Build.VERSION.SDK_INT >= 30) {
                app.getSystemService(WindowManager::class.java)?.defaultDisplay?.refreshRate
            } else {
                @Suppress("DEPRECATION")
                (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.refreshRate
            }
        }.getOrNull()?.takeIf { it.isFinite() && it > 0f }

        val pss = runCatching {
            val info = Debug.MemoryInfo()
            Debug.getMemoryInfo(info)
            info.totalPss
        }.getOrNull()?.takeIf { it >= 0 }

        val cpu = readSystemCpuPercent()

        return AuraPerformanceSnapshot(
            ramUsedBytes = memory?.let { max(0L, it.totalMem - it.availMem) },
            ramTotalBytes = memory?.totalMem,
            batteryPercent = if (level >= 0 && scale > 0) (level * 100f / scale).toInt().coerceIn(0, 100) else null,
            batteryTemperatureC = temp.takeIf { it >= 0 }?.div(10f),
            thermalStatus = thermal,
            refreshRateHz = refresh,
            processPssMb = pss?.div(1024),
            systemCpuPercent = cpu,
            cpuAvailable = cpu != null,
            fps = null
        )
    }

    private fun readSystemCpuPercent(): Float? {
        return runCatching {
            RandomAccessFile("/proc/stat", "r").use { raf ->
                val line = raf.readLine()?.takeIf { it.startsWith("cpu ") } ?: return null
                val p = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
                if (p.size < 4) return null
                val idle = p[3] + (p.getOrNull(4) ?: 0L)
                val total = p.sum()
                val previous = previousCpu
                previousCpu = CpuSample(total, idle)
                if (previous == null) return null
                val totalDelta = total - previous.total
                val idleDelta = idle - previous.idle
                if (totalDelta <= 0L) return null
                ((totalDelta - idleDelta).toDouble() * 100.0 / totalDelta.toDouble()).toFloat().coerceIn(0f, 100f)
            }
        }.getOrNull()
    }

    private data class CpuSample(val total: Long, val idle: Long)
}

internal fun formatAuraBytes(bytes: Long?): String {
    if (bytes == null || bytes < 0L) return "Unavailable"
    val mb = bytes / (1024L * 1024L)
    return if (mb >= 1024) "%.1f GB".format(mb / 1024f) else "$mb MB"
}
