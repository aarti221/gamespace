package com.nexos.app

import android.graphics.drawable.Drawable

internal enum class AuraMiniAppType(
    val id: String,
    val title: String,
    val defaultWidthDp: Int,
    val defaultHeightDp: Int,
    val minWidthDp: Int = 190,
    val minHeightDp: Int = 120,
    val maxWidthDp: Int = 620,
    val maxHeightDp: Int = 520
) {
    PERFORMANCE("performance", "Performance", 340, 300, 280, 220),
    CALCULATOR("calculator", "Calculator", 300, 400, 250, 340),
    NOTES("notes", "Quick Notes", 330, 270, 240, 180),
    MUSIC("music", "Music Player", 330, 235, 260, 190),
    TIMER("timer", "Timer", 280, 250, 230, 210),
    DEVICE("device", "Device Info", 320, 280, 260, 210),
    TOOLS("tools", "Quick Tools", 300, 260, 250, 210)
}

internal data class FloatingWindowState(
    val windowId: String,
    val appType: AuraMiniAppType,
    var x: Int,
    var y: Int,
    var width: Int,
    var height: Int,
    var visible: Boolean = true,
    var minimized: Boolean = false,
    var maximized: Boolean = false,
    var focused: Boolean = false,
    var zIndex: Int = 0,
    var lastUpdated: Long = System.currentTimeMillis()
)

internal data class PerformanceMetric(
    val key: String,
    val label: String,
    val value: String,
    val unit: String = "",
    val available: Boolean,
    val source: String,
    val timestamp: Long = System.currentTimeMillis(),
    val reason: String? = null
)

internal interface FloatingMiniApp {
    val type: AuraMiniAppType
    fun onOpen() {}
    fun onClose() {}
    fun onMinimize() {}
    fun onRestore() {}
}
