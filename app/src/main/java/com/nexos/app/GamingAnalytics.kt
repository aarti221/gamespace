package com.nexos.app

/** Pure calculations over locally tracked sessions. All durations are elapsed wall-clock milliseconds. */
internal data class GameAnalytics(
    val packageName: String,
    val gameName: String,
    val totalDurationMs: Long,
    val sessionCount: Int,
    val averageDurationMs: Long,
    val lastPlayedAt: Long,
    val profileCounts: Map<String, Int>
)

internal object GamingAnalytics {
    fun durationWithin(session: GameSession, rangeStart: Long, rangeEnd: Long): Long {
        if (rangeEnd <= rangeStart || session.startedAt <= 0L) return 0L
        val end = (session.endedAt ?: rangeEnd).coerceAtMost(rangeEnd)
        val start = session.startedAt.coerceAtLeast(rangeStart)
        return (end - start).coerceAtLeast(0L)
    }

    fun totalDuration(sessions: List<GameSession>, now: Long): Long =
        sessions.sumOf { durationWithin(it, it.startedAt, it.endedAt ?: now) }

    fun averageDuration(sessions: List<GameSession>, now: Long): Long {
        if (sessions.isEmpty()) return 0L
        return totalDuration(sessions, now) / sessions.size
    }

    fun byGame(sessions: List<GameSession>, now: Long): List<GameAnalytics> = sessions
        .filter { it.packageName.isNotBlank() && it.gameName.isNotBlank() && it.startedAt > 0L }
        .groupBy { it.packageName }
        .map { (packageName, rows) ->
            val total = rows.sumOf { durationWithin(it, it.startedAt, it.endedAt ?: now) }
            val profiles = rows.mapNotNull { it.profileName?.takeIf(String::isNotBlank) }.groupingBy { it }.eachCount()
            GameAnalytics(
                packageName = packageName,
                gameName = rows.maxByOrNull { it.startedAt }?.gameName.orEmpty(),
                totalDurationMs = total,
                sessionCount = rows.size,
                averageDurationMs = if (rows.isEmpty()) 0L else total / rows.size,
                lastPlayedAt = rows.maxOfOrNull { it.startedAt } ?: 0L,
                profileCounts = profiles
            )
        }
        .sortedByDescending { it.totalDurationMs }

    fun profileUsage(sessions: List<GameSession>): Map<String, Int> = sessions
        .mapNotNull { it.profileName?.takeIf(String::isNotBlank) }
        .groupingBy { it }.eachCount()

    fun batteryDelta(session: GameSession): Int? {
        val start = session.startBatteryPercent ?: return null
        val end = session.endBatteryPercent ?: return null
        return end - start
    }
}

/** Stable identifier allows a dismissed recommendation to stay hidden until its evidence changes. */
internal fun OptimizationRecommendation.dismissalKey(): String =
    listOf(profile, title, severity, evidenceKey).joinToString("|")
