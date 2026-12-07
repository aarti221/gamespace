package com.nexos.app

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import android.view.WindowManager
import java.util.Locale

data class InstalledGameInfo(
    val installed: Boolean,
    val launchable: Boolean,
    val versionName: String?,
    val versionCode: Long?,
    val firstInstallTime: Long?,
    val lastUpdateTime: Long?,
    val targetSdk: Int?,
    val error: String?
)

data class DisplayCaps(
    val currentHz: Float?,
    val supportedHz: List<Float>,
    val resolution: String?,
    val error: String?
) {
    val maxHz: Float? get() = supportedHz.maxOrNull() ?: currentHz
}

data class MemoryDetail(val totalMb: Long, val availableMb: Long, val usedMb: Long, val lowMemoryThresholdMb: Long, val lowMemory: Boolean)

data class TemperatureDetail(
    val batteryTempC: Float?,
    val thermalStatusLabel: String?,
    val thermalHeadroom: Float?
)

enum class AndroidSettingsTarget(val label: String, val detail: String) {
    DISPLAY("Display settings", "Brightness, screen timeout, refresh rate (where the device offers it)"),
    BATTERY_SAVER("Battery Saver settings", "Android's own battery saver"),
    APP_INFO("This game's app info", "Permissions, notifications, storage and battery for the game"),
    NOTIFICATIONS("NEXOS notification settings", "Needed for the floating overlay's foreground notification"),
    OVERLAY("NEXOS overlay permission", "Allow NEXOS to draw the floating overlay")
}

object GameDeviceInfo {

    /** Never throws. An uninstalled or invalid package yields installed = false. */
    fun loadInstalledInfo(context: Context, packageName: String): InstalledGameInfo {
        if (!PackageNames.isValid(packageName)) {
            return InstalledGameInfo(false, false, null, null, null, null, null, "Invalid package name")
        }
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
            val launchable = try {
                pm.getLaunchIntentForPackage(packageName) != null
            } catch (e: Exception) {
                false
            }
            InstalledGameInfo(
                installed = true,
                launchable = launchable,
                versionName = info.versionName,
                versionCode = code,
                firstInstallTime = info.firstInstallTime,
                lastUpdateTime = info.lastUpdateTime,
                targetSdk = info.applicationInfo?.targetSdkVersion,
                error = null
            )
        } catch (e: PackageManager.NameNotFoundException) {
            InstalledGameInfo(false, false, null, null, null, null, null, null)
        } catch (e: Exception) {
            InstalledGameInfo(false, false, null, null, null, null, null, e.javaClass.simpleName)
        }
    }

    @Suppress("DEPRECATION")
    fun defaultDisplay(context: Context): Display? {
        return try {
            if (Build.VERSION.SDK_INT >= 30) {
                context.display
            } else {
                (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
            }
        } catch (e: Exception) {
            null
        }
    }

    fun displayCaps(context: Context): DisplayCaps {
        val display = defaultDisplay(context) ?: return DisplayCaps(null, emptyList(), null, "Display not available from this context")
        return try {
            val current = display.refreshRate.takeIf { it > 0f }
            val mode = display.mode
            val sameSize = display.supportedModes.filter {
                it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight
            }
            val rates = sameSize.map { Math.round(it.refreshRate * 10f) / 10f }.distinct().sorted()
            DisplayCaps(current, rates, "${mode.physicalWidth} x ${mode.physicalHeight}", null)
        } catch (e: Exception) {
            DisplayCaps(display.refreshRate.takeIf { it > 0f }, emptyList(), null, e.javaClass.simpleName)
        }
    }

    /** Reading the system brightness needs no permission. Returns null if unreadable. */
    fun systemBrightnessPercent(context: Context): Int? {
        return try {
            val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            (raw * 100 / 255).coerceIn(0, 100)
        } catch (e: Exception) {
            null
        }
    }

    fun screenTimeoutMs(context: Context): Long? {
        return try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT).toLong().takeIf { it > 0 }
        } catch (e: Exception) {
            null
        }
    }

    fun memoryDetail(context: Context): MemoryDetail? {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val mb = 1024L * 1024L
            MemoryDetail(
                totalMb = mi.totalMem / mb,
                availableMb = mi.availMem / mb,
                usedMb = ((mi.totalMem - mi.availMem).coerceAtLeast(0L)) / mb,
                lowMemoryThresholdMb = mi.threshold / mb,
                lowMemory = mi.lowMemory
            )
        } catch (e: Exception) {
            null
        }
    }

    fun temperatureDetail(context: Context): TemperatureDetail {
        val batteryTemp = try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val tenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
            if (tenths == Int.MIN_VALUE || tenths <= 0) null else tenths / 10f
        } catch (e: Exception) {
            null
        }
        var statusLabel: String? = null
        var headroom: Float? = null
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val pm = context.getSystemService(PowerManager::class.java)
                if (pm != null) {
                    statusLabel = thermalLabel(pm.currentThermalStatus)
                    if (Build.VERSION.SDK_INT >= 30) {
                        val h = pm.getThermalHeadroom(0)
                        headroom = if (h.isNaN()) null else h
                    }
                }
            } catch (e: Exception) {
                // thermal API unavailable on this device
            }
        }
        return TemperatureDetail(batteryTemp, statusLabel, headroom)
    }

    fun thermalLabel(code: Int): String = when (code) {
        PowerManager.THERMAL_STATUS_NONE -> "Not throttled"
        PowerManager.THERMAL_STATUS_LIGHT -> "Light throttling"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate throttling"
        PowerManager.THERMAL_STATUS_SEVERE -> "Severe throttling"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical throttling"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown required"
        else -> "Unknown"
    }

    /** Thermal status code (API 29+) or null when the API is unavailable. */
    fun thermalStatusCode(context: Context): Int? {
        if (Build.VERSION.SDK_INT < 29) return null
        return try {
            context.getSystemService(PowerManager::class.java)?.currentThermalStatus
        } catch (e: Exception) {
            null
        }
    }

    /** Opens an Android settings screen. Returns false (never throws) when the device has no such screen. */
    fun openSettings(context: Context, target: AndroidSettingsTarget, gamePackage: String?): Boolean {
        val intent = when (target) {
            AndroidSettingsTarget.DISPLAY -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            AndroidSettingsTarget.BATTERY_SAVER -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            AndroidSettingsTarget.APP_INFO -> {
                if (!PackageNames.isValid(gamePackage)) return false
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$gamePackage"))
            }
            AndroidSettingsTarget.NOTIFICATIONS ->
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            AndroidSettingsTarget.OVERLAY ->
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
        }
        return startSafely(context, intent)
    }

    fun startSafely(context: Context, intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    fun formatHz(hz: Float): String =
        if (hz % 1f == 0f) "${hz.toInt()} Hz" else String.format(Locale.US, "%.1f Hz", hz)

    fun formatTimeout(ms: Long): String {
        val sec = ms / 1000L
        return if (sec < 60) "$sec s" else if (sec % 60L == 0L) "${sec / 60} min" else "${sec / 60} min ${sec % 60} s"
    }
}
