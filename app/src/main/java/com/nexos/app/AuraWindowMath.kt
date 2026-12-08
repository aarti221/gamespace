package com.nexos.app

internal object AuraWindowMath {
    fun clampPosition(x: Int, y: Int, width: Int, height: Int, displayWidth: Int, displayHeight: Int): Pair<Int, Int> =
        x.coerceIn(0, (displayWidth - width).coerceAtLeast(0)) to
            y.coerceIn(0, (displayHeight - height).coerceAtLeast(0))

    fun elapsed(start: Long, now: Long): Long = (now - start).coerceAtLeast(0L)

    fun formatTimer(ms: Long): String {
        val total = (ms / 1000L).coerceAtLeast(0L)
        return "%02d:%02d".format(java.util.Locale.US, total / 60L, total % 60L)
    }
}
