package com.nexos.app

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Universal gaming profile. Without verified Shizuku it remains a normal Android profile.
 * With Shizuku, only reversible, device-supported shell operations are attempted.
 */
internal data class GamingDiagnosis(
    val shizukuAvailable: Boolean,
    val ramUsedPercent: Int,
    val availableRamBytes: Long,
    val thermalStatus: Int?,
    val batteryTemperatureC: Float?,
    val refreshRateHz: Float?,
    val overlayReady: Boolean,
    val gameModeResult: String
)

internal data class OptimizationResult(
    val success: Boolean,
    val applied: List<String>,
    val skipped: List<String>,
    val details: String
)

internal object UniversalGamingProfile {
    const val PREFS = "nexos_prefs"
    const val KEY_ENABLED = "universal_gaming_profile"
    const val KEY_RAM_GUARD = "universal_ram_guard"
    const val KEY_ACTIVE_GAME = "universal_active_game"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun ramGuardEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_RAM_GUARD, true)

    fun setRamGuardEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_RAM_GUARD, enabled).apply()
    }

    fun setActiveGame(context: Context, packageName: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ACTIVE_GAME, packageName).apply()
    }

    fun activeGame(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACTIVE_GAME, null)

    fun diagnose(context: Context, gamePackage: String): GamingDiagnosis {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val used = if (memory.totalMem > 0L) (((memory.totalMem - memory.availMem) * 100L) / memory.totalMem).toInt().coerceIn(0, 100) else 0
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermal = if (Build.VERSION.SDK_INT >= 29) runCatching { power.currentThermalStatus }.getOrNull() else null
        val battery = readBatteryTemperature(context)
        val refresh = runCatching {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager)?.defaultDisplay?.refreshRate
        }.getOrNull()?.takeIf { it > 0f }
        val gameMode = if (ShizukuController.canUse(context)) {
            val probe = ShizukuController.runShellCommand(context, "cmd game mode list ${shellQuote(gamePackage)}")
            if (probe.success) "Game-mode service reachable" else "Game-mode command unavailable"
        } else "Shizuku not authorized"
        return GamingDiagnosis(
            shizukuAvailable = ShizukuController.canUse(context),
            ramUsedPercent = used,
            availableRamBytes = memory.availMem,
            thermalStatus = thermal,
            batteryTemperatureC = battery,
            refreshRateHz = refresh,
            overlayReady = Settings.canDrawOverlays(context),
            gameModeResult = gameMode
        )
    }

    fun optimize(context: Context, gamePackage: String): OptimizationResult {
        val applied = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        if (!ShizukuController.canUse(context)) {
            return OptimizationResult(false, emptyList(), listOf("Shizuku authorization"), "Universal privileged optimization is unavailable. NEXOS remains in normal Android mode.")
        }

        val setPerformance = ShizukuController.runShellCommand(
            context,
            "cmd game mode set ${shellQuote(gamePackage)} performance"
        )
        if (setPerformance.success) {
            applied += "Android Game Mode: performance (device-supported)"
        } else {
            val fallback = ShizukuController.runShellCommand(context, "cmd game mode performance ${shellQuote(gamePackage)}")
            if (fallback.success) applied += "Android Game Mode: performance (device-supported)"
            else skipped += "Android Game Mode: performance (${fallback.detail})"
        }

        val active = ShizukuController.runShellCommand(context, "am set-inactive ${shellQuote(gamePackage)} false")
        if (active.success) applied += "Game marked active for the session" else skipped += "Game standby override (${active.detail})"

        setActiveGame(context, gamePackage)
        return OptimizationResult(
            success = applied.isNotEmpty(),
            applied = applied,
            skipped = skipped,
            details = if (applied.isNotEmpty()) "Supported optimizations were applied through verified Shizuku access." else "No supported privileged optimization was accepted by this device."
        )
    }

    fun restore(context: Context, gamePackage: String?) {
        if (gamePackage.isNullOrBlank() || !ShizukuController.canUse(context)) return
        runCatching { ShizukuController.runShellCommand(context, "cmd game mode set ${shellQuote(gamePackage)} standard") }
        runCatching { ShizukuController.runShellCommand(context, "am set-inactive ${shellQuote(gamePackage)} true") }
        setActiveGame(context, null)
    }

    private fun readBatteryTemperature(context: Context): Float? {
        val intent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val tenths = intent.getIntExtra("temperature", Int.MIN_VALUE)
        return if (tenths != Int.MIN_VALUE) tenths / 10f else null
    }

    internal fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
