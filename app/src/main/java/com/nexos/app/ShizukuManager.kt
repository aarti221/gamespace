package com.nexos.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import rikka.shizuku.Shizuku

enum class ShizukuStatus(val label: String) {
    NOT_INSTALLED("Shizuku not installed"),
    SERVICE_NOT_RUNNING("Shizuku service not running"),
    UNSUPPORTED_VERSION("Shizuku version unsupported"),
    PERMISSION_REQUIRED("Permission required"),
    PERMISSION_DENIED("Permission denied"),
    CONSENT_REQUIRED("Waiting for your consent"),
    CONNECTED("Connected"),
    ERROR("Error")
}

enum class OperationStatus { AVAILABLE, UNSUPPORTED }

data class ShizukuCapability(val name: String, val status: OperationStatus, val note: String)

data class ShizukuState(
    val installed: Boolean,
    val serviceRunning: Boolean,
    val permissionGranted: Boolean,
    val consentGranted: Boolean,
    val connected: Boolean,
    val status: ShizukuStatus,
    val guidance: String,
    val errorMessage: String?,
    val serverVersion: Int?,
    val capabilities: List<ShizukuCapability>,
    val diagnostics: List<String>
) {
    val available: Boolean get() = installed && serviceRunning && permissionGranted && consentGranted && connected
    val canRequestPermission: Boolean
        get() = installed && serviceRunning && !permissionGranted && status != ShizukuStatus.UNSUPPORTED_VERSION
}

/**
 * Detects Shizuku through its official client API. NEXOS only READS connection state here.
 * No privileged operation is executed by this build: every such capability is reported as UNSUPPORTED.
 */
class ShizukuManager(private val context: Context) {

    fun refresh(consentGranted: Boolean): ShizukuState {
        val installed = isInstalled()
        var error: String? = null

        var binderAlive = false
        if (installed) {
            val ping = safe("binder check") { Shizuku.pingBinder() }
            if (ping.error != null) error = ping.error
            binderAlive = ping.value == true
        }

        var preV11 = false
        var serverVersion: Int? = null
        if (binderAlive) {
            val pre = safe("version check") { Shizuku.isPreV11() }
            if (pre.error != null) error = pre.error
            preV11 = pre.value == true
            if (!preV11) {
                val version = safe("server version") { Shizuku.getVersion() }
                if (version.error != null) error = version.error
                serverVersion = version.value
            }
        }

        var permissionGranted = false
        var rationale = false
        if (binderAlive && !preV11) {
            val perm = safe("permission check") { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
            if (perm.error != null) error = perm.error
            permissionGranted = perm.value == true
            if (!permissionGranted) {
                rationale = safe("rationale check") { Shizuku.shouldShowRequestPermissionRationale() }.value == true
            }
        }

        val connected = binderAlive && !preV11 && permissionGranted && consentGranted
        val status = when {
            !installed -> ShizukuStatus.NOT_INSTALLED
            !binderAlive -> if (error != null) ShizukuStatus.ERROR else ShizukuStatus.SERVICE_NOT_RUNNING
            preV11 -> ShizukuStatus.UNSUPPORTED_VERSION
            error != null && !permissionGranted -> ShizukuStatus.ERROR
            !permissionGranted -> if (rationale) ShizukuStatus.PERMISSION_DENIED else ShizukuStatus.PERMISSION_REQUIRED
            !consentGranted -> ShizukuStatus.CONSENT_REQUIRED
            else -> ShizukuStatus.CONNECTED
        }

        val guidance = when (status) {
            ShizukuStatus.NOT_INSTALLED ->
                "Shizuku is optional. Install the Shizuku app from its official project page if you want to use it. NEXOS works fully without it."
            ShizukuStatus.SERVICE_NOT_RUNNING ->
                "Open the Shizuku app and start its service (wireless debugging or root, as Shizuku explains). Then tap Check status."
            ShizukuStatus.UNSUPPORTED_VERSION ->
                "This Shizuku server is too old (pre-v11). Update the Shizuku app."
            ShizukuStatus.PERMISSION_REQUIRED ->
                "Tap Request Shizuku permission. Shizuku will show a confirmation dialog."
            ShizukuStatus.PERMISSION_DENIED ->
                "Permission was denied. Open the Shizuku app, find NEXOS in its authorized apps list and allow it, then tap Check status."
            ShizukuStatus.CONSENT_REQUIRED ->
                "Shizuku permission is granted. Enable NEXOS advanced controls to confirm you want NEXOS to use it."
            ShizukuStatus.CONNECTED ->
                "Connected. This build uses the connection for read-only status only; no privileged operations are executed."
            ShizukuStatus.ERROR ->
                "Shizuku reported an error. Make sure the Shizuku service is running, then tap Check status."
        }

        val capabilities = listOf(
            ShizukuCapability(
                "Read connection status",
                if (connected) OperationStatus.AVAILABLE else OperationStatus.UNSUPPORTED,
                if (connected) "Binder, server version and permission are readable." else "Needs a running service, permission and your consent."
            ),
            ShizukuCapability("Per-game performance tuning", OperationStatus.UNSUPPORTED, "No documented, reversible, safe operation is implemented."),
            ShizukuCapability("CPU/GPU clock changes", OperationStatus.UNSUPPORTED, "Not implemented and not claimed."),
            ShizukuCapability("Thermal protection changes", OperationStatus.UNSUPPORTED, "NEXOS never disables thermal protection."),
            ShizukuCapability("Arbitrary shell commands", OperationStatus.UNSUPPORTED, "NEXOS never executes arbitrary commands.")
        )

        val diagnostics = listOf(
            "Shizuku package: $SHIZUKU_PACKAGE",
            "Installed: $installed",
            "Service running: $binderAlive",
            "Server version: ${serverVersion ?: "unknown"}",
            "Shizuku permission: $permissionGranted",
            "User consent: $consentGranted",
            "Connection verified: $connected",
            "Last error: ${error ?: "none"}"
        )

        return ShizukuState(
            installed = installed,
            serviceRunning = binderAlive,
            permissionGranted = permissionGranted,
            consentGranted = consentGranted,
            connected = connected,
            status = status,
            guidance = guidance,
            errorMessage = error,
            serverVersion = serverVersion,
            capabilities = capabilities,
            diagnostics = diagnostics
        )
    }

    /** Asks Shizuku for permission. Returns false (never throws) if the request could not be started. */
    fun requestPermission(): Boolean {
        return try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) {
                false
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                true
            } else {
                Shizuku.requestPermission(REQUEST_CODE)
                true
            }
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Calls [onChange] on the main thread when Shizuku's binder arrives/dies or a permission result comes back.
     * Returns a function that removes the listeners again.
     */
    fun registerListeners(onChange: () -> Unit): () -> Unit {
        val main = Handler(Looper.getMainLooper())
        val received = Shizuku.OnBinderReceivedListener { main.post { onChange() } }
        val dead = Shizuku.OnBinderDeadListener { main.post { onChange() } }
        val result = Shizuku.OnRequestPermissionResultListener { _, _ -> main.post { onChange() } }
        try {
            Shizuku.addBinderReceivedListenerSticky(received)
            Shizuku.addBinderDeadListener(dead)
            Shizuku.addRequestPermissionResultListener(result)
        } catch (t: Throwable) {
            // Listener registration is best effort; manual "Check status" still works.
        }
        return {
            try {
                Shizuku.removeBinderReceivedListener(received)
                Shizuku.removeBinderDeadListener(dead)
                Shizuku.removeRequestPermissionResultListener(result)
            } catch (t: Throwable) {
                // ignore
            }
        }
    }

    private fun isInstalled(): Boolean {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(SHIZUKU_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private class SafeResult<T>(val value: T?, val error: String?)

    private fun <T> safe(what: String, block: () -> T): SafeResult<T> {
        return try {
            SafeResult(block(), null)
        } catch (t: Throwable) {
            SafeResult<T>(null, "$what failed: ${t.javaClass.simpleName}")
        }
    }

    companion object {
        /** Official Shizuku application id. (1.0.0 used a wrong id, so installation detection never matched.) */
        const val SHIZUKU_PACKAGE: String = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE = 4107
    }
}
