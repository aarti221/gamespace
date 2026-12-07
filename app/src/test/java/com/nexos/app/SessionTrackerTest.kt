package com.nexos.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTrackerTest {

    private val gameA = "com.example.gamea"
    private val gameB = "com.example.gameb"

    private fun started(sessions: List<GameSession>, pkg: String, name: String, now: Long): List<GameSession> {
        val result = SessionTracker.start(sessions, pkg, name, now)
        assertTrue("expected Started but was $result", result is StartResult.Started)
        return (result as StartResult.Started).sessions
    }

    @Test
    fun startRecordsGameNamePackageAndStartTime() {
        val sessions = started(emptyList(), gameA, "Game A", 1_000L)
        assertEquals(1, sessions.size)
        val s = sessions[0]
        assertEquals(gameA, s.packageName)
        assertEquals("Game A", s.gameName)
        assertEquals(1_000L, s.startedAt)
        assertNull(s.endedAt)
        assertEquals(s, SessionTracker.active(sessions))
    }

    @Test
    fun duplicateActiveSessionIsPreventedForSameAndOtherGame() {
        val sessions = started(emptyList(), gameA, "Game A", 1_000L)

        val sameGame = SessionTracker.start(sessions, gameA, "Game A", 2_000L)
        assertTrue(sameGame is StartResult.AlreadyActive)

        val otherGame = SessionTracker.start(sessions, gameB, "Game B", 2_000L)
        assertTrue(otherGame is StartResult.AlreadyActive)
        assertEquals(gameA, (otherGame as StartResult.AlreadyActive).active.packageName)
        assertEquals(1, sessions.size)
    }

    @Test
    fun endClosesTheActiveSessionAndAllowsANewOne() {
        var sessions = started(emptyList(), gameA, "Game A", 1_000L)
        sessions = SessionTracker.end(sessions, 61_000L)
        assertNull(SessionTracker.active(sessions))
        assertEquals(61_000L, sessions[0].endedAt)
        assertEquals(60_000L, sessions[0].durationMs(99_999L))

        sessions = started(sessions, gameB, "Game B", 70_000L)
        assertEquals(2, sessions.size)
        assertEquals(gameB, SessionTracker.active(sessions)?.packageName)
    }

    @Test
    fun endWithNoActiveSessionChangesNothing() {
        val sessions = started(emptyList(), gameA, "Game A", 1_000L)
        val ended = SessionTracker.end(sessions, 2_000L)
        assertEquals(ended, SessionTracker.end(ended, 9_000L))
    }

    @Test
    fun totalTimeCountsEndedAndActiveSessions() {
        var sessions = started(emptyList(), gameA, "Game A", 0L)
        sessions = SessionTracker.end(sessions, 60_000L)
        sessions = started(sessions, gameB, "Game B", 100_000L)

        // Regression: version 1.0.0 dropped ended time while a session was active.
        assertEquals(60_000L + 30_000L, SessionTracker.totalMs(sessions, 130_000L))
        assertEquals(60_000L, SessionTracker.totalMsFor(sessions, gameA, 130_000L))
        assertEquals(30_000L, SessionTracker.totalMsFor(sessions, gameB, 130_000L))
    }

    @Test
    fun clockGoingBackwardsNeverProducesNegativeDurations() {
        val s = GameSession(gameA, "Game A", 10_000L, null)
        assertEquals(0L, s.durationMs(5_000L))
    }

    @Test
    fun invalidPackageIsRejected() {
        assertTrue(SessionTracker.start(emptyList(), "bad package", "X", 1L) is StartResult.InvalidPackage)
        assertTrue(SessionTracker.start(emptyList(), "", "X", 1L) is StartResult.InvalidPackage)
    }

    @Test
    fun blankGameNameFallsBackToPackage() {
        val sessions = started(emptyList(), gameA, "   ", 1_000L)
        assertEquals(gameA, sessions[0].gameName)
    }

    @Test
    fun sessionsSurviveSerializationRoundTripIncludingActiveOne() {
        var sessions = started(emptyList(), gameA, "Game A", 1_000L)
        sessions = SessionTracker.end(sessions, 5_000L)
        sessions = started(sessions, gameB, "Game B", 9_000L)

        val restored = SessionTracker.parse(SessionTracker.serialize(sessions))
        assertEquals(sessions, restored)
        assertNotNull(SessionTracker.active(restored))
        assertEquals(gameB, SessionTracker.active(restored)?.packageName)
    }

    @Test
    fun parseNeverThrowsOnMalformedData() {
        assertTrue(SessionTracker.parse(null).isEmpty())
        assertTrue(SessionTracker.parse("").isEmpty())
        assertTrue(SessionTracker.parse("not json").isEmpty())
        assertTrue(SessionTracker.parse("""[1,2,{"p":"","a":5}]""").isEmpty())
    }

    @Test
    fun parseUnderstandsTheVersion1Format() {
        val json = """[{"p":"com.example.gamea","n":"Game A","a":1000,"e":0},{"p":"com.example.gameb","n":"Game B","a":500,"e":900}]"""
        val sessions = SessionTracker.parse(json)
        assertEquals(2, sessions.size)
        assertEquals(gameA, SessionTracker.active(sessions)?.packageName)
        assertEquals(900L, sessions[1].endedAt)
    }

    @Test
    fun duplicateOpenSessionsFromOlderVersionsAreRepaired() {
        val json = """[{"p":"com.example.gameb","n":"Game B","a":2000,"e":0},{"p":"com.example.gamea","n":"Game A","a":1000,"e":0}]"""
        val sessions = SessionTracker.parse(json)
        assertEquals(1, sessions.count { it.isActive })
        assertEquals(gameB, SessionTracker.active(sessions)?.packageName)
        assertEquals(2000L, sessions.first { it.packageName == gameA }.endedAt)
    }

    @Test
    fun recentIsNewestFirstAndFilterableByGame() {
        var sessions = started(emptyList(), gameA, "A", 1_000L)
        sessions = SessionTracker.end(sessions, 2_000L)
        sessions = started(sessions, gameB, "B", 3_000L)
        sessions = SessionTracker.end(sessions, 4_000L)
        sessions = started(sessions, gameA, "A", 5_000L)

        assertEquals(listOf(5_000L, 3_000L, 1_000L), SessionTracker.recent(sessions, 10).map { it.startedAt })
        assertEquals(listOf(5_000L, 1_000L), SessionTracker.recent(sessions, 10, gameA).map { it.startedAt })
        assertEquals(1, SessionTracker.recent(sessions, 1).size)
    }

    @Test
    fun historyIsCappedButActiveSessionIsKept() {
        var sessions = emptyList<GameSession>()
        for (i in 1..(SessionTracker.MAX_SESSIONS + 20)) {
            sessions = started(sessions, gameA, "A", i * 1_000L)
            sessions = SessionTracker.end(sessions, i * 1_000L + 500L)
        }
        sessions = started(sessions, gameB, "B", 99_999_999L)
        assertEquals(SessionTracker.MAX_SESSIONS, sessions.size)
        assertEquals(gameB, SessionTracker.active(sessions)?.packageName)
    }
}
