package com.nexos.app

import android.content.Context
import android.content.pm.PackageManager

/**
 * Read-only Shizuku capability disclosure backed by the same verified capability
 * check used by NEXOS privileged operations.
 */
class ShizukuManager(private val context: Context) {

    fun refresh(@Suppress("UNUSED_PARAMETER") legacyConsentGranted: Boolean = false): ShizukuState {
        val installed = isInstalled()
        val connected = installed && ShizukuController.canUse(context)
        return ShizukuState(
            installed = installed,
            serviceRunning = connected,
            consentGranted = connected,
            connected = connected,
            capabilities = if (connected) listOf(
                "SurfaceFlinger real-time FPS measurement",
                "Emergency game force-stop"
            ) else emptyList(),
            diagnostics = listOf(
                "Shizuku package: $SHIZUKU_PACKAGE",
                "Installed: $installed",
                "Connection verified: $connected",
                if (connected) "Privileged NEXOS operations: enabled for verified capabilities" else "Privileged NEXOS operations: disabled"
            )
        )
    }

    private fun isInstalled(): Boolean = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: Exception) {
        false
    }

    companion object {
        const val SHIZUKU_PACKAGE: String = "moe.shizuku.privileged.api"
    }
}

data class ShizukuState(
    val installed: Boolean,
    val serviceRunning: Boolean,
    val consentGranted: Boolean,
    val connected: Boolean,
    val capabilities: List<String>,
    val diagnostics: List<String>
) {
    val available: Boolean get() = installed && serviceRunning && consentGranted && connected
}
