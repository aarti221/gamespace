package com.nexos.app

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.view.WindowManager

/** One-shot, read-only snapshot built only from Android APIs. Null means unavailable. */
internal data class DeviceIntelligenceSnapshot(
    val availableRamBytes: Long?,
    val totalRamBytes: Long?,
    val lowMemory: Boolean?,
    val memoryThresholdBytes: Long?,
    val batteryPercent: Int?,
    val charging: Boolean?,
    val batteryTemperatureC: Float?,
    val thermalStatus: Int?,
    val storageAvailableBytes: Long?,
    val storageTotalBytes: Long?,
    val screenWidthPx: Int?,
    val screenHeightPx: Int?,
    val refreshRateHz: Float?,
    val androidRelease: String,
    val apiLevel: Int,
    val manufacturer: String,
    val model: String
)

internal object DeviceIntelligence {
    fun collect(context: Context): DeviceIntelligenceSnapshot {
        val app = context.applicationContext
        val memory = runCatching {
            val manager = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
        }.getOrNull()

        val batteryIntent = runCatching {
            app.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1

        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) runCatching {
            (app.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus
        }.getOrNull() else null

        val storage = runCatching {
            val dir = app.getExternalFilesDir(null) ?: app.filesDir
            val stat = StatFs(dir.absolutePath)
            (stat.availableBlocksLong * stat.blockSizeLong) to (stat.blockCountLong * stat.blockSizeLong)
        }.getOrNull()

        val display = runCatching {
            @Suppress("DEPRECATION")
            val d = (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            d.getRealMetrics(metrics)
            Triple(metrics.widthPixels, metrics.heightPixels, d.refreshRate.takeIf { it.isFinite() && it > 0f })
        }.getOrNull()

        return DeviceIntelligenceSnapshot(
            availableRamBytes = memory?.availMem,
            totalRamBytes = memory?.totalMem,
            lowMemory = memory?.lowMemory,
            memoryThresholdBytes = memory?.threshold,
            batteryPercent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null,
            charging = when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL -> true
                BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> false
                else -> null
            },
            batteryTemperatureC = tempTenths.takeIf { it >= 0 }?.div(10f),
            thermalStatus = thermal,
            storageAvailableBytes = storage?.first,
            storageTotalBytes = storage?.second,
            screenWidthPx = display?.first,
            screenHeightPx = display?.second,
            refreshRateHz = display?.third,
            androidRelease = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { "Unknown" },
            model = Build.MODEL.orEmpty().ifBlank { "Unknown" }
        )
    }
}

internal object NexosProfileRules {
    val selectableProfiles = setOf("Standard", "Balanced", "Performance")
    fun validate(name: String?, fallback: String = "Balanced"): String =
        name?.takeIf { it in selectableProfiles } ?: fallback.takeIf { it in selectableProfiles } ?: "Balanced"
}

/** Repairs interrupted legacy records without changing completed history. */
internal object SessionRecovery {
    fun normalize(input: List<GameSession>): List<GameSession> {
        val valid = input.filter { it.packageName.isNotBlank() && it.gameName.isNotBlank() && it.startedAt > 0L }
            .map { if (it.endedAt != null && it.endedAt < it.startedAt) it.copy(endedAt = it.startedAt) else it }
        val active = valid.filter { it.endedAt == null }.sortedByDescending { it.startedAt }
        if (active.size <= 1) return valid
        val keep = active.first()
        val keepIndex = valid.indexOfFirst { it === keep }
        return valid.mapIndexed { index, session ->
            if (session.endedAt == null && index != keepIndex) session.copy(endedAt = maxOf(keep.startedAt, session.startedAt))
            else session
        }
    }
}

/** In-process truth for the optional overlay; resets safely when the app process dies. */
internal object OverlayRuntimeState {
    @Volatile var running: Boolean = false
}
