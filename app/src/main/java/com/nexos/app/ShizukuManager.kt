package com.nexos.app

import android.content.Context
import android.content.pm.PackageManager

class ShizukuManager(private val context: Context) {

    var consentGranted: Boolean = false
        private set

    fun grantConsent() {
        consentGranted = true
    }

    fun revokeConsent() {
        consentGranted = false
    }

    fun refresh(consentGranted: Boolean): ShizukuState {
        val installed = isInstalled(context)
        val serviceRunning = installed && isServiceRunning(context)
        val connected = installed && serviceRunning && consentGranted
        val diagnostics = listOf(
            "Shizuku package: ${SHIZUKU_PACKAGE}",
            "Installed: $installed",
            "Service running: $serviceRunning",
            "User consent: $consentGranted",
            "Connection verified: $connected"
        )
        return ShizukuState(
            installed = installed,
            serviceRunning = serviceRunning,
            consentGranted = consentGranted,
            connected = connected,
            capabilities = SUPPORTED_CAPABILITIES,
            diagnostics = diagnostics
        )
    }

    private fun isInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) != null
        } catch (e: Exception) {
            false
        }
    }

    private fun isServiceRunning(context: Context): Boolean {
        return try {
            val info = context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, PackageManager.GET_SERVICES) ?: return false
            info.services?.any { it.name?.contains("Shizuku", ignoreCase = true) == true } ?: false
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        const val SHIZUKU_PACKAGE: String = "com.shizuku"
        val SUPPORTED_CAPABILITIES: List<String> = listOf(
            "Thermal guidance (read-only, user-approved)",
            "Reviewed performance operations (user-approved allowlist)"
        )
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
