package com.nexos.app

import org.json.JSONObject

/**
 * Per-game performance profiles.
 *
 * IMPORTANT: a profile is a SAVED PREFERENCE plus on-screen guidance. NEXOS does not change CPU/GPU
 * clocks, thermal behaviour or any other system setting when a profile is selected.
 */
enum class GameProfile(
    val label: String,
    val tagline: String,
    val description: String,
    val guidance: List<String>,
    /** Preset applied to the saved display preference when this profile is chosen (null = user editable). */
    val presetRefresh: RefreshPreference?,
    /** Preset for the in-app thermal alert (null = user editable). */
    val presetThermalAlert: Boolean?
) {
    BALANCED(
        label = "Balanced",
        tagline = "Everyday default",
        description = "Standard Android behaviour. NEXOS saves this choice and keeps its own telemetry visible; no system changes are made.",
        guidance = listOf("Leave Android display and battery settings as you normally use them."),
        presetRefresh = RefreshPreference.AUTO,
        presetThermalAlert = true
    ),
    PERFORMANCE(
        label = "Performance",
        tagline = "Smoothness first",
        description = "Saves a preference for smoother play. NEXOS does not overclock the GPU/CPU or guarantee higher FPS; it shows guidance you can act on yourself.",
        guidance = listOf(
            "Set the highest refresh rate in Android Display settings if your device offers one.",
            "Keep the device cool and ideally plugged in for long sessions.",
            "Close heavy background apps yourself if the game stutters."
        ),
        presetRefresh = RefreshPreference.HIGHEST,
        presetThermalAlert = true
    ),
    BATTERY_SAVER(
        label = "Battery Saver",
        tagline = "Longer play time",
        description = "Saves a preference for longer sessions. NEXOS does not switch on Android Battery Saver for you; it shows guidance and opens the right Android screen on request.",
        guidance = listOf(
            "Lower screen brightness in Android settings.",
            "Use the standard (60 Hz) refresh rate if your device offers a choice.",
            "Consider enabling Android Battery Saver from its settings screen."
        ),
        presetRefresh = RefreshPreference.STANDARD,
        presetThermalAlert = true
    ),
    CUSTOM(
        label = "Custom",
        tagline = "Your own preferences",
        description = "Lets you edit the saved preferences below. These are stored per game; only the thermal alert is acted on by NEXOS itself.",
        guidance = listOf("Choose a refresh-rate preference and whether NEXOS shows a thermal warning."),
        presetRefresh = null,
        presetThermalAlert = null
    );

    companion object {
        /** Parses a value written by this version (enum name or label). Returns null when unknown. */
        fun fromStored(value: String?): GameProfile? {
            if (value.isNullOrBlank()) return null
            return values().firstOrNull { it.name.equals(value, ignoreCase = true) || it.label.equals(value, ignoreCase = true) }
        }

        /**
         * Maps values written by 1.0.0 ("Standard", "Balanced", "Performance", "Extreme") onto the new set.
         * Anything unknown or unsupported maps to BALANCED so no stored data can crash the UI.
         */
        fun fromLegacy(value: String?): GameProfile = when (value?.trim()?.lowercase()) {
            "performance" -> PERFORMANCE
            "battery saver", "battery_saver", "batterysaver" -> BATTERY_SAVER
            "custom" -> CUSTOM
            else -> BALANCED
        }
    }
}

enum class RefreshPreference(val label: String) {
    AUTO("Auto"),
    HIGHEST("Highest available"),
    STANDARD("Standard (60 Hz)");

    companion object {
        fun fromStored(value: String?): RefreshPreference =
            values().firstOrNull { it.name.equals(value, ignoreCase = true) } ?: AUTO
    }
}

data class GameSettings(
    val profile: GameProfile = GameProfile.BALANCED,
    val autoTrackSessions: Boolean = true,
    val refreshPreference: RefreshPreference = RefreshPreference.AUTO,
    val thermalAlert: Boolean = true,
    /** 0 means "never explicitly saved" (defaults or migrated legacy value). */
    val updatedAt: Long = 0L
) {
    /** Selects a profile and applies its preset preferences. CUSTOM keeps the current values. */
    fun withProfile(next: GameProfile): GameSettings = copy(
        profile = next,
        refreshPreference = next.presetRefresh ?: refreshPreference,
        thermalAlert = next.presetThermalAlert ?: thermalAlert
    )
}

object PackageNames {
    private val PATTERN = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    fun isValid(packageName: String?): Boolean =
        packageName != null && packageName.length <= 255 && PATTERN.matches(packageName)
}

/** Minimal string key/value abstraction so storage logic can be unit-tested without Android. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

class GameSettingsStore(
    private val store: KeyValueStore,
    private val defaultProfile: () -> GameProfile = { GameProfile.BALANCED }
) {
    companion object {
        const val KEY_GAME_SETTINGS = "nexos_game_settings_v1"
        /** Written by 1.0.0: package -> profile name. Read only, for migration. */
        const val KEY_LEGACY_PROFILES = "nexos_game_profiles"
    }

    @Synchronized
    fun hasSaved(packageName: String): Boolean = readAll().has(packageName)

    /** Never throws: invalid package names and corrupted data fall back to defaults. */
    @Synchronized
    fun get(packageName: String): GameSettings {
        if (!PackageNames.isValid(packageName)) return GameSettings(profile = defaultProfile())
        val saved = readAll().optJSONObject(packageName)
        if (saved != null) {
            val profile = GameProfile.fromStored(saved.optString("pr")) ?: GameProfile.BALANCED
            return GameSettings(
                profile = profile,
                autoTrackSessions = saved.optBoolean("at", true),
                refreshPreference = RefreshPreference.fromStored(saved.optString("rf")),
                thermalAlert = saved.optBoolean("ta", true),
                updatedAt = saved.optLong("u", 0L)
            )
        }
        val legacy = readLegacy().optString(packageName, "")
        val profile = if (legacy.isNotBlank()) GameProfile.fromLegacy(legacy) else defaultProfile()
        return GameSettings().withProfile(profile)
    }

    /** Returns false (and stores nothing) for an invalid package name. */
    @Synchronized
    fun save(packageName: String, settings: GameSettings, now: Long = System.currentTimeMillis()): Boolean {
        if (!PackageNames.isValid(packageName)) return false
        val all = readAll()
        val obj = JSONObject()
        obj.put("pr", settings.profile.name)
        obj.put("at", settings.autoTrackSessions)
        obj.put("rf", settings.refreshPreference.name)
        obj.put("ta", settings.thermalAlert)
        obj.put("u", now)
        all.put(packageName, obj)
        store.putString(KEY_GAME_SETTINGS, all.toString())
        return true
    }

    private fun readAll(): JSONObject = parseObject(store.getString(KEY_GAME_SETTINGS))
    private fun readLegacy(): JSONObject = parseObject(store.getString(KEY_LEGACY_PROFILES))

    private fun parseObject(json: String?): JSONObject {
        if (json.isNullOrBlank()) return JSONObject()
        return try {
            JSONObject(json)
        } catch (e: Exception) {
            JSONObject()
        }
    }
}

/** Pure helper: compares the saved refresh preference with what the display reports. */
object DisplayHints {
    fun refreshHint(preference: RefreshPreference, currentHz: Float?, maxHz: Float?): String {
        if (currentHz == null) return "Refresh rate could not be read on this device."
        return when (preference) {
            RefreshPreference.AUTO -> "No action needed. Android manages the refresh rate."
            RefreshPreference.HIGHEST ->
                if (maxHz != null && maxHz - currentHz >= 5f)
                    "Display is at ${currentHz.toInt()} Hz but supports up to ${maxHz.toInt()} Hz. Choose the high/smooth refresh rate in Android Display settings; NEXOS cannot change it."
                else "Display is already at its highest reported rate."
            RefreshPreference.STANDARD ->
                if (currentHz > 61f)
                    "Display is at ${currentHz.toInt()} Hz. For longer play time choose the standard refresh rate in Android Display settings; NEXOS cannot change it."
                else "Display is already at a standard rate."
        }
    }
}
