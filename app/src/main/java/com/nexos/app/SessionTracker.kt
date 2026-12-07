package com.nexos.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * One gaming session. [endedAt] == null means the session is still active.
 * Elapsed time is wall-clock time since [startedAt], so an active session keeps counting across app restarts.
 */
data class GameSession(
    val packageName: String,
    val gameName: String,
    val startedAt: Long,
    val endedAt: Long?
) {
    val isActive: Boolean get() = endedAt == null

    fun durationMs(now: Long): Long = ((endedAt ?: now) - startedAt).coerceAtLeast(0L)
}

sealed class StartResult {
    data class Started(val sessions: List<GameSession>, val session: GameSession) : StartResult()
    data class AlreadyActive(val active: GameSession) : StartResult()
    object InvalidPackage : StartResult()
}

/**
 * Pure session logic (no Android dependencies except org.json) so it can be unit-tested.
 * The JSON layout (keys p, n, a, e) is shared with OverlayService and must not change.
 */
object SessionTracker {
    const val MAX_SESSIONS = 200

    fun active(sessions: List<GameSession>): GameSession? =
        sessions.filter { it.isActive }.maxByOrNull { it.startedAt }

    /** Starts a session unless one is already active (for any game). */
    fun start(sessions: List<GameSession>, packageName: String, gameName: String, now: Long): StartResult {
        if (!PackageNames.isValid(packageName)) return StartResult.InvalidPackage
        val existing = active(sessions)
        if (existing != null) return StartResult.AlreadyActive(existing)
        val name = gameName.trim().ifEmpty { packageName }
        val session = GameSession(packageName, name, now, null)
        return StartResult.Started((listOf(session) + sessions).take(MAX_SESSIONS), session)
    }

    /** Ends the active session, if any. Returns the list unchanged when nothing is active. */
    fun end(sessions: List<GameSession>, now: Long): List<GameSession> {
        val current = active(sessions) ?: return sessions
        return sessions.map {
            if (it.isActive && it.packageName == current.packageName && it.startedAt == current.startedAt) {
                it.copy(endedAt = maxOf(now, it.startedAt))
            } else it
        }
    }

    /** Total tracked time (ended sessions + the elapsed time of an active one). */
    fun totalMs(sessions: List<GameSession>, now: Long): Long =
        sessions.sumOf { it.durationMs(now) }

    fun totalMsFor(sessions: List<GameSession>, packageName: String, now: Long): Long =
        sessions.filter { it.packageName == packageName }.sumOf { it.durationMs(now) }

    fun recent(sessions: List<GameSession>, limit: Int, packageName: String? = null): List<GameSession> =
        sessions
            .filter { packageName == null || it.packageName == packageName }
            .sortedByDescending { it.startedAt }
            .take(limit)

    /**
     * Repairs data that may contain more than one open session (older versions allowed duplicates).
     * The newest open session stays active; older open ones are closed at the moment the newest started.
     */
    fun normalize(sessions: List<GameSession>): List<GameSession> {
        val open = sessions.filter { it.isActive }
        if (open.size <= 1) return sessions
        val newest = open.maxByOrNull { it.startedAt } ?: return sessions
        return sessions.map {
            if (it.isActive && !(it.packageName == newest.packageName && it.startedAt == newest.startedAt)) {
                it.copy(endedAt = maxOf(newest.startedAt, it.startedAt))
            } else it
        }
    }

    fun serialize(sessions: List<GameSession>): String {
        val array = JSONArray()
        for (s in sessions) {
            val obj = JSONObject()
            obj.put("p", s.packageName)
            obj.put("n", s.gameName)
            obj.put("a", s.startedAt)
            obj.put("e", s.endedAt ?: 0L)
            array.put(obj)
        }
        return array.toString()
    }

    /** Never throws; malformed entries are skipped. */
    fun parse(json: String?): List<GameSession> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(json)
            val result = mutableListOf<GameSession>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val pkg = obj.optString("p")
                val startedAt = obj.optLong("a", 0L)
                if (pkg.isBlank() || startedAt <= 0L) continue
                result.add(
                    GameSession(
                        packageName = pkg,
                        gameName = obj.optString("n").ifBlank { pkg },
                        startedAt = startedAt,
                        endedAt = obj.optLong("e", 0L).takeIf { it > 0L }
                    )
                )
            }
            normalize(result)
        } catch (e: Exception) {
            emptyList()
        }
    }
}
