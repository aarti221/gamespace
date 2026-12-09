package com.nexos.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class UpdateState { NO_SERVER_CONFIGURED, UP_TO_DATE, UPDATE_AVAILABLE, ERROR }

data class UpdateRelease(
    val versionName: String,
    val versionCode: Long,
    val changelog: String,
    val downloadUrl: String,
    val sha256: String,
    val releaseNotesUrl: String? = null,
    val publishedAt: String? = null
)

data class UpdateCheckResult(
    val state: UpdateState,
    val release: UpdateRelease? = null,
    val message: String = ""
)

data class UpdateHistoryEntry(val timestamp: Long, val type: String, val description: String)

class UpdateManager(private val context: Context) {

    /** No update server is configured in this build. */
    val updateServerUrl: String? = null

    private val prefs get() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun currentVersionName(): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
        } catch (e: Exception) {
            "unknown"
        }
    }

    fun currentVersionCode(): Long {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        } catch (e: Exception) {
            0L
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= 26) context.packageManager.canRequestPackageInstalls() else true
    }

    fun checkForUpdate(serverUrl: String? = updateServerUrl): UpdateCheckResult {
        val server = serverUrl?.trim()
        if (server.isNullOrEmpty()) {
            return UpdateCheckResult(UpdateState.NO_SERVER_CONFIGURED, null, "No update server is configured in this build. Nexos cannot check for updates.")
        }
        if (!isHttps(server)) {
            return UpdateCheckResult(UpdateState.ERROR, null, "Update server must use secure HTTPS.")
        }
        return try {
            val release = fetchReleaseManifest(server)
                ?: return UpdateCheckResult(UpdateState.ERROR, null, "Could not retrieve a valid release manifest.")
            if (!isHttps(release.downloadUrl)) {
                return UpdateCheckResult(UpdateState.ERROR, release, "Release download URL must use secure HTTPS.")
            }
            val versionCompare = compareVersions(currentVersionName(), release.versionName)
            if (versionCompare < 0 && release.versionCode > currentVersionCode()) {
                UpdateCheckResult(UpdateState.UPDATE_AVAILABLE, release, "Update available: ${release.versionName}")
            } else {
                UpdateCheckResult(UpdateState.UP_TO_DATE, release, "Nexos is up to date.")
            }
        } catch (e: Exception) {
            UpdateCheckResult(UpdateState.ERROR, null, "Update check failed: ${e.localizedMessage ?: "unknown error"}")
        }
    }

    /** SemVer-aware comparison used for beta and stable update channels. */
    fun compareVersions(current: String, latest: String): Int =
        ReleaseVersionComparator.compare(current, latest)

    private fun isHttps(url: String): Boolean = url.startsWith("https://")

    private fun fetchReleaseManifest(serverUrl: String): UpdateRelease? {
        val connection = (URL(serverUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (connection.responseCode != 200) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val obj = JSONObject(body)
            UpdateRelease(
                versionName = obj.optString("versionName", ""),
                versionCode = obj.optLong("versionCode", 0L),
                changelog = obj.optString("changelog", ""),
                downloadUrl = obj.optString("downloadUrl", ""),
                sha256 = obj.optString("sha256", ""),
                releaseNotesUrl = obj.optString("releaseNotesUrl", "").ifEmpty { null },
                publishedAt = obj.optString("publishedAt", "").ifEmpty { null }
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Download an HTTPS update package to [destination], reporting progress 0..100. Returns true on success. */
    fun downloadUpdate(downloadUrl: String, destination: File, onProgress: (Int) -> Unit): Boolean {
        if (!isHttps(downloadUrl)) return false
        val connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 30000
        }
        return try {
            if (connection.responseCode != 200) return false
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val percent = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                        onProgress(percent)
                    }
                    output.flush()
                }
            }
            onProgress(100)
            true
        } catch (e: Exception) {
            try { if (destination.exists()) destination.delete() } catch (ignore: Exception) { }
            false
        } finally {
            connection.disconnect()
        }
    }

    /** Verify SHA-256 checksum of [file] against [expectedHex]. */
    fun verifyChecksum(file: File, expectedHex: String): Boolean {
        if (expectedHex.isBlank()) return false
        return sha256(file).equals(expectedHex.trim(), ignoreCase = true)
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Verify that [apkPath] is signed by the same certificate as the installed app. Never install unverified. */
    fun verifyApkSignature(apkPath: String): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        val pm = context.packageManager
        val installed = try {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (e: Exception) { return false }
        val update = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
        val installedCerts = installed.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentToString() }?.toSet() ?: emptySet()
        val updateCerts = update.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentToString() }?.toSet() ?: emptySet()
        return installedCerts.isNotEmpty() && installedCerts == updateCerts
    }

    /** Build an Android-supported install intent (system installer confirms; never silent; never bypass protections). */
    fun createInstallIntent(apkFile: File): android.content.Intent {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", apkFile)
        return android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** Only hand off to Android installation after verification. Returns null if not permitted. */
    fun installUpdate(apkFile: File): android.content.Intent? {
        if (!canRequestPackageInstalls()) return null
        if (!verifyApkSignature(apkFile.absolutePath)) return null
        recordUpdateHistory("INSTALL_HANDOFF", "Handed off verified update ${apkFile.name} to Android installer")
        return createInstallIntent(apkFile)
    }

    fun loadUpdateHistory(): List<UpdateHistoryEntry> {
        val json = prefs.getString(KEY_UPDATE_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(json)
            val result = mutableListOf<UpdateHistoryEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                result.add(UpdateHistoryEntry(obj.optLong("t", 0L), obj.optString("type"), obj.optString("d")))
            }
            result
        } catch (e: Exception) { emptyList() }
    }

    fun recordUpdateHistory(type: String, description: String) {
        val history = listOf(UpdateHistoryEntry(System.currentTimeMillis(), type, description)) + loadUpdateHistory()
        val array = JSONArray()
        for (entry in history.take(50)) {
            val obj = JSONObject()
            obj.put("t", entry.timestamp)
            obj.put("type", entry.type)
            obj.put("d", entry.description)
            array.put(obj)
        }
        prefs.edit().putString(KEY_UPDATE_HISTORY, array.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "nexos_prefs"
        private const val KEY_UPDATE_HISTORY = "nexos_update_history"
    }
}


internal object ReleaseVersionComparator {
    /**
     * Compare numeric core versions and SemVer-style prerelease identifiers.
     * Stable releases sort after prereleases (2.0.0 > 2.0.0-beta.12).
     * Returns -1 if current < latest, 0 if equal, 1 if current > latest.
     */
    fun compare(current: String, latest: String): Int {
        fun parse(raw: String): Pair<List<Long>, List<String>?> {
            val normalized = raw.trim().removePrefix("v")
            val parts = normalized.split("+", limit = 2).first()
            val coreAndPre = parts.split("-", limit = 2)
            val core = coreAndPre.first().split(".").map { it.toLongOrNull() ?: 0L }
            val prerelease = coreAndPre.getOrNull(1)?.split(".")
            return core to prerelease
        }

        val (aCore, aPre) = parse(current)
        val (bCore, bPre) = parse(latest)
        for (i in 0 until maxOf(aCore.size, bCore.size)) {
            val a = aCore.getOrElse(i) { 0L }
            val b = bCore.getOrElse(i) { 0L }
            if (a != b) return a.compareTo(b).coerceIn(-1, 1)
        }
        if (aPre == null && bPre == null) return 0
        if (aPre == null) return 1
        if (bPre == null) return -1
        for (i in 0 until maxOf(aPre.size, bPre.size)) {
            val a = aPre.getOrNull(i) ?: return -1
            val b = bPre.getOrNull(i) ?: return 1
            val aNumber = a.toLongOrNull()
            val bNumber = b.toLongOrNull()
            val comparison = when {
                aNumber != null && bNumber != null -> aNumber.compareTo(bNumber)
                aNumber != null -> -1
                bNumber != null -> 1
                else -> a.compareTo(b)
            }
            if (comparison != 0) return comparison.coerceIn(-1, 1)
        }
        return 0
    }
}
