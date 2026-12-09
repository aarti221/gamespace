package com.nexos.app

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import kotlin.math.max

internal data class SessionSnapshot(
    val timestamp: Long,
    val batteryPercent: Int?,
    val batteryTemperatureC: Float?,
    val thermalStatus: Int?,
    val thermalHeadroom: Float?
)

internal data class SessionSummary(
    val durationMs: Long,
    val batteryDeltaPercent: Int?,
    val peakBatteryTemperatureC: Float?,
    val worstThermalStatus: Int?,
    val averageSamplingIntervalMs: Long
)

internal object SessionIntelligence {
    fun readSnapshot(context: Context, now: Long = System.currentTimeMillis()): SessionSnapshot {
        val battery = runCatching {
            context.registerReceiver(null, Intent.ACTION_BATTERY_CHANGED.let { IntentFilterCompat(it) })
        }.getOrNull()
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100f / scale).toInt().coerceIn(0, 100) else null
        val tenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val temp = tenths.takeIf { it >= 0 }?.div(10f)
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermal = if (Build.VERSION.SDK_INT >= 29) runCatching { pm.currentThermalStatus }.getOrNull() else null
        val headroom = if (Build.VERSION.SDK_INT >= 30) runCatching { pm.getThermalHeadroom(0) }.getOrNull()?.takeIf { it.isFinite() } else null
        return SessionSnapshot(now, percent, temp, thermal, headroom)
    }

    fun summarize(startedAt: Long, snapshots: List<SessionSnapshot>, endedAt: Long): SessionSummary {
        val ordered = snapshots.sortedBy { it.timestamp }
        val batteryStart = ordered.firstOrNull()?.batteryPercent
        val batteryEnd = ordered.lastOrNull()?.batteryPercent
        val delta = if (batteryStart != null && batteryEnd != null) batteryEnd - batteryStart else null
        val peakTemp = ordered.mapNotNull { it.batteryTemperatureC }.maxOrNull()
        val worstThermal = ordered.mapNotNull { it.thermalStatus }.maxOrNull()
        val intervals = ordered.zipWithNext().map { (a, b) -> max(0L, b.timestamp - a.timestamp) }
        val averageInterval = if (intervals.isEmpty()) 0L else intervals.average().toLong()
        return SessionSummary(
            durationMs = max(0L, endedAt - startedAt),
            batteryDeltaPercent = delta,
            peakBatteryTemperatureC = peakTemp,
            worstThermalStatus = worstThermal,
            averageSamplingIntervalMs = averageInterval
        )
    }
}

private class IntentFilterCompat(action: String) : android.content.IntentFilter(action)
