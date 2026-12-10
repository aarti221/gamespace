package com.nexos.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionIntelligenceTest {
    @Test fun summaryUsesRealSnapshotValues() {
        val snapshots = listOf(
            SessionSnapshot(0L, 90, 30f, 0, 0.2f),
            SessionSnapshot(5_000L, 88, 34f, 2, 0.6f),
            SessionSnapshot(10_000L, 84, 36f, 3, 1.1f)
        )
        val summary = SessionIntelligence.summarize(0L, snapshots, 10_000L)
        assertEquals(10_000L, summary.durationMs)
        assertEquals(-6, summary.batteryDeltaPercent)
        assertEquals(36f, summary.peakBatteryTemperatureC)
        assertEquals(3, summary.worstThermalStatus)
        assertEquals(5_000L, summary.averageSamplingIntervalMs)
    }
}
