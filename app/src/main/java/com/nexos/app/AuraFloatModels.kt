package com.nexos.app

internal enum class AuraWindowType(val title: String) {
    PERFORMANCE("Performance"),
    CALCULATOR("Calculator"),
    NOTES("Quick Notes"),
    TIMER("Timer"),
    DEVICE("Device Info"),
    TOOLS("Quick Tools")
}

internal data class AuraWindowState(
    val id: String,
    val type: AuraWindowType,
    var x: Int,
    var y: Int,
    var width: Int,
    var height: Int,
    var minimized: Boolean = false,
    var focused: Boolean = false
)
