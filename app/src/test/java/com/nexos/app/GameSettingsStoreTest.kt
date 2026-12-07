package com.nexos.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class MemoryStore(initial: Map<String, String> = emptyMap()) : KeyValueStore {
    val data = initial.toMutableMap()
    override fun getString(key: String): String? = data[key]
    override fun putString(key: String, value: String) {
        data[key] = value
    }
}

class GameSettingsStoreTest {

    private val gameA = "com.example.gamea"
    private val gameB = "com.example.gameb"

    @Test
    fun defaultsToBalancedWhenNothingSaved() {
        val store = GameSettingsStore(MemoryStore())
        val s = store.get(gameA)
        assertEquals(GameProfile.BALANCED, s.profile)
        assertTrue(s.autoTrackSessions)
        assertEquals(0L, s.updatedAt)
        assertFalse(store.hasSaved(gameA))
    }

    @Test
    fun profilesAreSavedIndependentlyPerGame() {
        val backing = MemoryStore()
        val store = GameSettingsStore(backing)
        store.save(gameA, GameSettings().withProfile(GameProfile.PERFORMANCE), now = 1000L)
        store.save(gameB, GameSettings().withProfile(GameProfile.BATTERY_SAVER), now = 2000L)

        assertEquals(GameProfile.PERFORMANCE, store.get(gameA).profile)
        assertEquals(GameProfile.BATTERY_SAVER, store.get(gameB).profile)
        assertEquals(1000L, store.get(gameA).updatedAt)
    }

    @Test
    fun profilePersistsAcrossStoreInstancesSimulatingRestart() {
        val backing = MemoryStore()
        GameSettingsStore(backing).save(gameA, GameSettings().withProfile(GameProfile.CUSTOM).copy(thermalAlert = false), now = 5L)

        val restored = GameSettingsStore(backing).get(gameA)
        assertEquals(GameProfile.CUSTOM, restored.profile)
        assertFalse(restored.thermalAlert)
        assertTrue(GameSettingsStore(backing).hasSaved(gameA))
    }

    @Test
    fun presetsApplyExceptForCustom() {
        val performance = GameSettings().withProfile(GameProfile.PERFORMANCE)
        assertEquals(RefreshPreference.HIGHEST, performance.refreshPreference)

        val battery = performance.withProfile(GameProfile.BATTERY_SAVER)
        assertEquals(RefreshPreference.STANDARD, battery.refreshPreference)

        val custom = battery.withProfile(GameProfile.CUSTOM)
        assertEquals("Custom keeps current values", RefreshPreference.STANDARD, custom.refreshPreference)
    }

    @Test
    fun invalidPackageNamesAreRejectedAndNeverThrow() {
        val backing = MemoryStore()
        val store = GameSettingsStore(backing)
        assertFalse(store.save("", GameSettings()))
        assertFalse(store.save("not a package", GameSettings()))
        assertFalse(store.save("nodots", GameSettings()))
        assertTrue(backing.data.isEmpty())
        assertEquals(GameProfile.BALANCED, store.get("???").profile)
    }

    @Test
    fun corruptedStorageFallsBackToDefaults() {
        val backing = MemoryStore(mapOf(GameSettingsStore.KEY_GAME_SETTINGS to "{not json"))
        val store = GameSettingsStore(backing)
        assertEquals(GameProfile.BALANCED, store.get(gameA).profile)
        // and it can still be written afterwards
        assertTrue(store.save(gameA, GameSettings().withProfile(GameProfile.PERFORMANCE)))
        assertEquals(GameProfile.PERFORMANCE, store.get(gameA).profile)
    }

    @Test
    fun legacyProfilesFromVersion1AreMigratedWithoutCrashing() {
        val legacy = """{"com.example.gamea":"Performance","com.example.gameb":"Extreme"}"""
        val store = GameSettingsStore(MemoryStore(mapOf(GameSettingsStore.KEY_LEGACY_PROFILES to legacy)))
        assertEquals(GameProfile.PERFORMANCE, store.get(gameA).profile)
        assertEquals("Unsupported legacy value maps to Balanced", GameProfile.BALANCED, store.get(gameB).profile)
    }

    @Test
    fun newSettingsWinOverLegacyOnes() {
        val backing = MemoryStore(mapOf(GameSettingsStore.KEY_LEGACY_PROFILES to """{"com.example.gamea":"Performance"}"""))
        val store = GameSettingsStore(backing)
        store.save(gameA, GameSettings().withProfile(GameProfile.BATTERY_SAVER))
        assertEquals(GameProfile.BATTERY_SAVER, store.get(gameA).profile)
    }

    @Test
    fun unknownStoredProfileFallsBackToBalanced() {
        val backing = MemoryStore(mapOf(GameSettingsStore.KEY_GAME_SETTINGS to """{"com.example.gamea":{"pr":"TURBO","at":false}}"""))
        val s = GameSettingsStore(backing).get(gameA)
        assertEquals(GameProfile.BALANCED, s.profile)
        assertFalse(s.autoTrackSessions)
    }

    @Test
    fun globalDefaultProfileIsUsedForGamesWithoutSavedSettings() {
        val store = GameSettingsStore(MemoryStore()) { GameProfile.PERFORMANCE }
        assertEquals(GameProfile.PERFORMANCE, store.get(gameA).profile)
    }

    @Test
    fun packageNameValidation() {
        assertTrue(PackageNames.isValid("com.nexos.app"))
        assertTrue(PackageNames.isValid("com.example.game_3d"))
        assertFalse(PackageNames.isValid(null))
        assertFalse(PackageNames.isValid("com"))
        assertFalse(PackageNames.isValid("1com.example"))
        assertFalse(PackageNames.isValid("com..example"))
        assertFalse(PackageNames.isValid("com.example; rm -rf"))
    }

    @Test
    fun refreshHints() {
        assertTrue(DisplayHints.refreshHint(RefreshPreference.HIGHEST, 60f, 120f).contains("120 Hz"))
        assertTrue(DisplayHints.refreshHint(RefreshPreference.HIGHEST, 120f, 120f).contains("already"))
        assertTrue(DisplayHints.refreshHint(RefreshPreference.STANDARD, 120f, 120f).contains("120 Hz"))
        assertTrue(DisplayHints.refreshHint(RefreshPreference.AUTO, null, null).contains("could not be read"))
    }
}
