package com.nexos.app

import android.content.Context
import android.content.pm.PackageManager

/**
 * Read-only Shizuku capability disclosure.
 *
 * This project does not currently include Shizuku's public API dependency or binder
 * connection implementation. Package presence alone is not proof that the service is
 * running or that NEXOS has been granted permission, so the manager deliberately
 * never reports a connected state based on a locally stored consent flag.
 */
class ShizukuManager(private val context: Context) {

    fun refresh(@Suppress("UNUSED_PARAMETER") legacyConsentGranted: Boolean = false): ShizukuState {
        val installed = isInstalled()
        return ShizukuState(
            installed = installed,
            serviceRunning = false,
            consentGranted = false,
            connected = false,
            capabilities = emptyList(),
            diagnostics = listOf(
                "Shizuku package: $SHIZUKU_PACKAGE",
                "Installed: $installed",
                "Service status: Not verifiable without Shizuku API integration",
                "NEXOS API integration: Not implemented in this build",
                "Connection verified: No",
                "Privileged operations: Disabled"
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
    /** Always false until a real binder connection and permission check are implemented. */
    val available: Boolean get() = installed && serviceRunning && consentGranted && connected
}
