package com.nexos.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Beta11AnalyticsTest {
    @Test fun durationIsClippedToRequestedRange() {
        val session = GameSession("game.a", "Game A", 100L, 500L)
        assertEquals(200L, GamingAnalytics.durationWithin(session, 200L, 400L))
    }

    @Test fun activeSessionUsesSuppliedNowAsEnd() {
        val active = GameSession("game.a", "Game A", 100L, null)
        assertEquals(250L, GamingAnalytics.durationWithin(active, 100L, 350L))
    }

    @Test fun byGameCalculatesTotalsAndAverage() {
        val rows = listOf(
            GameSession("game.a", "Game A", 100L, 300L, profileName = "Balanced"),
            GameSession("game.a", "Game A", 400L, 800L, profileName = "Standard"),
            GameSession("game.b", "Game B", 100L, 200L, profileName = "Balanced")
        )
        val result = GamingAnalytics.byGame(rows, 900L).first()
        assertEquals("game.a", result.packageName)
        assertEquals(600L, result.totalDurationMs)
        assertEquals(2, result.sessionCount)
        assertEquals(300L, result.averageDurationMs)
    }

    @Test fun profileUsageCountsRecordedProfilesOnly() {
        val rows = listOf(
            GameSession("a", "A", 1L, 2L, profileName = "Balanced"),
            GameSession("b", "B", 3L, 4L, profileName = "Balanced"),
            GameSession("c", "C", 5L, 6L)
        )
        assertEquals(mapOf("Balanced" to 2), GamingAnalytics.profileUsage(rows))
    }

    @Test fun batteryDeltaRequiresBothBoundarySamples() {
        assertNull(GamingAnalytics.batteryDelta(GameSession("a", "A", 1L, 2L, startBatteryPercent = 80)))
        assertEquals(-7, GamingAnalytics.batteryDelta(GameSession("a", "A", 1L, 2L, startBatteryPercent = 80, endBatteryPercent = 73)))
    }

    @Test fun recommendationDismissalIdentityTracksEvidence() {
        val first = OptimizationAdvisor.recommend(OptimizationSignals(15, false, 1_000_000L, false, 0, true))
        val sameCategory = OptimizationAdvisor.recommend(OptimizationSignals(19, false, 1_000_000L, false, 0, true))
        val changed = OptimizationAdvisor.recommend(OptimizationSignals(25, false, 1_000_000L, false, 0, true))
        assertEquals(first.dismissalKey(), sameCategory.dismissalKey())
        assertTrue(first.dismissalKey() != changed.dismissalKey())
    }
}
