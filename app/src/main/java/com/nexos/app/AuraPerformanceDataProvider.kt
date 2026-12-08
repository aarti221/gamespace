package com.nexos.app

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import java.util.concurrent.CopyOnWriteArrayList

internal class AuraPerformanceDataProvider(private val context: Context) {
    private val history = CopyOnWriteArrayList<Pair<Long, Int>>()
    @Volatile private var latest: List<PerformanceMetric> = emptyList()

    fun sample(): List<PerformanceMetric> {
        val now = System.currentTimeMillis()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mem = ActivityManager.MemoryInfo()
        val metrics = mutableListOf<PerformanceMetric>()
        if (am != null) {
            am.getMemoryInfo(mem)
            val total = mem.totalMem
            val available = mem.availMem
            val usedPct = if (total > 0) (((total - available) * 100) / total).toInt() else -1
            metrics += if (usedPct >= 0) PerformanceMetric("ram", "RAM", usedPct.toString(), "%", true, "ActivityManager", now)
            else unavailable("ram", "RAM", "ActivityManager could not provide memory values", now)
        } else unavailable("ram", "RAM", "ActivityManager unavailable", now)

        val batteryIntent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        metrics += if (level >= 0 && scale > 0) PerformanceMetric("battery", "Battery", ((level * 100f) / scale).toInt().toString(), "%", true, "BatteryManager", now)
        else unavailable("battery", "Battery", "BatteryManager unavailable", now)

        if (Build.VERSION.SDK_INT >= 30) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val status = runCatching { pm?.currentThermalStatus }.getOrNull()
            val text = when (status) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
                else -> null
            }
            metrics += if (text != null) PerformanceMetric("thermal", "Thermal", text, "", true, "PowerManager thermal status", now)
            else unavailable("thermal", "Thermal", "Thermal status unavailable", now)
        } else unavailable("thermal", "Thermal", "Requires Android 11+", now)

        metrics += unavailable("fps", "FPS", "Unavailable on this device", now)
        metrics += unavailable("cpu", "CPU", "No reliable universal public utilization source", now)
        metrics += unavailable("gpu", "GPU", "No reliable universal public utilization source", now)

        val ram = metrics.firstOrNull { it.key == "ram" }?.value?.toIntOrNull()
        if (ram != null) {
            history.add(now to ram)
            while (history.size > 60) history.removeAt(0)
        }
        latest = metrics
        return metrics
    }

    fun latest(): List<PerformanceMetric> = latest.ifEmpty { sample() }
    fun history(): List<Pair<Long, Int>> = history.toList()

    private fun unavailable(key: String, label: String, reason: String, now: Long) =
        PerformanceMetric(key, label, "Unavailable", "", false, "Android public API", now, reason)
}
