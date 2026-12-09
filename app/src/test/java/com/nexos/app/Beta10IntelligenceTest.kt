package com.nexos.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Beta10IntelligenceTest {
    @Test fun severeThermalRecommendsStandard() {
        val result = OptimizationAdvisor.recommend(
            OptimizationSignals(80, true, 2_000_000_000L, false, 4, true)
        )
        assertEquals("Standard", result.profile)
        assertEquals("HIGH", result.severity)
    }

    @Test fun lowMemoryRecommendsBalanced() {
        val result = OptimizationAdvisor.recommend(
            OptimizationSignals(80, true, 1_000_000L, true, 0, true)
        )
        assertEquals("Balanced", result.profile)
    }

    @Test fun lowBatteryWhileDischargingRecommendsBalanced() {
        val result = OptimizationAdvisor.recommend(
            OptimizationSignals(15, false, 2_000_000_000L, false, 0, true)
        )
        assertEquals("Balanced", result.profile)
    }

    @Test fun normalSignalsDoNotInventDeviceChange() {
        val result = OptimizationAdvisor.recommend(
            OptimizationSignals(75, true, 2_000_000_000L, false, 0, true)
        )
        assertEquals("Balanced", result.profile)
        assertTrue(result.reason.contains("No high-priority"))
    }

    @Test fun unavailableChargingStateDoesNotTriggerLowBatteryRule() {
        val result = OptimizationAdvisor.recommend(
            OptimizationSignals(15, null, 2_000_000_000L, false, null, false)
        )
        assertEquals("Balanced", result.profile)
        assertEquals("INFO", result.severity)
    }

    @Test fun invalidSavedProfileFallsBackSafely() {
        assertEquals("Balanced", NexosProfileRules.validate("corrupted-value"))
        assertEquals("Standard", NexosProfileRules.validate("Extreme", "Standard"))
        assertEquals("Performance", NexosProfileRules.validate("Performance"))
    }

    @Test fun sessionRecoveryKeepsOnlyNewestActiveSession() {
        val old = GameSession("game.old", "Old", 100L, null)
        val newest = GameSession("game.new", "New", 200L, null)
        val normalized = SessionRecovery.normalize(listOf(old, newest))
        assertEquals(1, normalized.count { it.endedAt == null })
        assertEquals(200L, normalized.first { it.endedAt == null }.startedAt)
        assertEquals(200L, normalized.first { it.startedAt == 100L }.endedAt)
    }

    @Test fun invalidSessionRowsAreDroppedAndNegativeDurationIsClamped() {
        val invalid = GameSession("", "Broken", 100L, null)
        val reversed = GameSession("game.ok", "Okay", 300L, 200L)
        val normalized = SessionRecovery.normalize(listOf(invalid, reversed))
        assertEquals(1, normalized.size)
        assertEquals(300L, normalized.single().endedAt)
    }
}
