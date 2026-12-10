package com.nexos.app

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI
import java.util.concurrent.TimeUnit
import java.security.MessageDigest

enum class UpdateState { NO_SERVER_CONFIGURED, UP_TO_DATE, UPDATE_AVAILABLE, ERROR }

enum class UpdateChannel { STABLE, BETA }

data class UpdateRelease(
    val versionName: String,
    val versionCode: Long,
    val channel: UpdateChannel,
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

    /**
     * Update manifest endpoint. Keep this configurable so the same APK can be used
     * with a real HTTPS release channel without hard-coding a dead endpoint.
     * The build may provide UPDATE_MANIFEST_URL through BuildConfig.
     */
    val updateServerUrl: String? = try {
        BuildConfig.UPDATE_MANIFEST_URL.trim().ifEmpty { null }
    } catch (_: Throwable) {
        null
    }

    fun defaultChannel(): UpdateChannel =
        if (currentVersionName().contains("-beta", ignoreCase = true)) UpdateChannel.BETA else UpdateChannel.STABLE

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

    fun checkForUpdate(
        serverUrl: String? = updateServerUrl,
        channel: UpdateChannel = defaultChannel()
    ): UpdateCheckResult {
        val server = serverUrl?.trim()
        if (server.isNullOrEmpty()) {
            return UpdateCheckResult(UpdateState.NO_SERVER_CONFIGURED, null, "No HTTPS update manifest is configured for the ${channel.name.lowercase()} channel.")
        }
        if (!isHttps(server)) {
            return UpdateCheckResult(UpdateState.ERROR, null, "Update manifest must use HTTPS.")
        }
        return try {
            val release = fetchReleaseManifest(server)
                ?: return UpdateCheckResult(UpdateState.ERROR, null, "The update manifest is missing or invalid.")
            if (release.channel != channel) {
                return UpdateCheckResult(UpdateState.ERROR, release, "Manifest channel ${release.channel.name.lowercase()} does not match selected ${channel.name.lowercase()} channel.")
            }
            if (!isHttps(release.downloadUrl)) {
                return UpdateCheckResult(UpdateState.ERROR, release, "Release download URL must use HTTPS.")
            }
            if (release.sha256.length != 64 || !release.sha256.matches(Regex("[0-9a-fA-F]{64}"))) {
                return UpdateCheckResult(UpdateState.ERROR, release, "Release manifest contains an invalid SHA-256 checksum.")
            }
            if (release.versionCode <= 0L || release.versionName.isBlank()) {
                return UpdateCheckResult(UpdateState.ERROR, release, "Release manifest contains an invalid version.")
            }
            val versionCompare = compareVersions(currentVersionName(), release.versionName)
            val codeCompare = release.versionCode.compareTo(currentVersionCode())
            when {
                versionCompare < 0 && codeCompare > 0 ->
                    UpdateCheckResult(UpdateState.UPDATE_AVAILABLE, release, "Update available: ${release.versionName}")
                versionCompare == 0 && codeCompare == 0 ->
                    UpdateCheckResult(UpdateState.UP_TO_DATE, release, "Nexos is up to date.")
                versionCompare > 0 || codeCompare > 0 ->
                    UpdateCheckResult(UpdateState.ERROR, release, "Manifest version and versionCode are inconsistent with the installed app. Refusing update.")
                else ->
                    UpdateCheckResult(UpdateState.UP_TO_DATE, release, "Nexos is up to date.")
            }
        } catch (e: Exception) {
            UpdateCheckResult(UpdateState.ERROR, null, "Update check failed: ${e.localizedMessage ?: "network error"}")
        }
    }

    /** SemVer-aware comparison used for beta and stable update channels. */
    fun compareVersions(current: String, latest: String): Int =
        ReleaseVersionComparator.compare(current, latest)

    private fun isHttps(url: String): Boolean = try {
        val uri = URI(url)
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    } catch (_: Exception) {
        false
    }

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
                channel = when (obj.optString("channel", "stable").lowercase()) {
                    "beta" -> UpdateChannel.BETA
                    "stable" -> UpdateChannel.STABLE
                    else -> throw IllegalArgumentException("Unknown update channel")
                },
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

    /** Download an HTTPS update package to [destination], reporting progress 0..100. */
    fun downloadUpdate(downloadUrl: String, destination: File, onProgress: (Int) -> Unit): Boolean {
        if (!isHttps(downloadUrl)) return false
        val connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 30000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.android.package-archive,application/octet-stream")
            setRequestProperty("Cache-Control", "no-cache")
        }
        val temp = File(destination.parentFile ?: context.cacheDir, destination.name + ".part")
        return try {
            if (connection.responseCode !in 200..299) return false
            destination.parentFile?.mkdirs()
            temp.delete()
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastProgress = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            if (percent != lastProgress) { lastProgress = percent; onProgress(percent) }
                        }
                    }
                    output.flush()
                }
            }
            if (!temp.exists() || temp.length() <= 0L) return false
            if (destination.exists()) destination.delete()
            if (!temp.renameTo(destination)) {
                temp.copyTo(destination, overwrite = true)
                temp.delete()
            }
            onProgress(100)
            true
        } catch (_: Exception) {
            false
        } finally {
            if (temp.exists()) temp.delete()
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

    /** Verify that [apkPath] is signed by the same certificate as the installed app. */
    fun verifyApkSignature(apkPath: String): Boolean {
        val pm = context.packageManager
        return try {
            if (Build.VERSION.SDK_INT >= 28) {
                val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val update = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
                val installedCerts = installed.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentToString() }?.toSet().orEmpty()
                val updateCerts = update.signingInfo?.apkContentsSigners?.map { it.toByteArray().contentToString() }?.toSet().orEmpty()
                installedCerts.isNotEmpty() && installedCerts == updateCerts
            } else {
                @Suppress("DEPRECATION")
                val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                val update = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES) ?: return false
                val installedCerts = installed.signatures?.map { it.toByteArray().contentToString() }?.toSet().orEmpty()
                val updateCerts = update.signatures?.map { it.toByteArray().contentToString() }?.toSet().orEmpty()
                installedCerts.isNotEmpty() && installedCerts == updateCerts
            }
        } catch (_: Exception) {
            false
        }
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
