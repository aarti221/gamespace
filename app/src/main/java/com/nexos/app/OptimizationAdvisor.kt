package com.nexos.app

/** Explainable, local-only recommendations. This class never changes device settings. */
internal data class OptimizationSignals(
    val batteryPercent: Int?,
    val isCharging: Boolean?,
    val availableMemoryBytes: Long?,
    val lowMemory: Boolean?,
    val thermalStatus: Int?,
    val thermalStatusSupported: Boolean
)

internal data class OptimizationRecommendation(
    val profile: String,
    val title: String,
    val reason: String,
    val actions: List<String>,
    val severity: String
)

internal object OptimizationAdvisor {
    fun recommend(signals: OptimizationSignals): OptimizationRecommendation {
        val thermal = signals.thermalStatus
        if (signals.thermalStatusSupported && thermal != null && thermal >= 3) {
            return OptimizationRecommendation(
                profile = "Standard",
                title = "Reduce device load",
                reason = "Android reports elevated thermal status. Nexos recommends pausing or shortening demanding play and letting the device cool naturally. This is guidance only; thermal protections remain controlled by Android.",
                actions = listOf("Choose Standard as your saved Nexos profile", "Allow the device to cool naturally", "Avoid charging during demanding play if the device is unusually warm"),
                severity = "HIGH"
            )
        }
        if (signals.lowMemory == true) {
            return OptimizationRecommendation(
                profile = "Balanced",
                title = "Memory pressure detected",
                reason = "Android reports low available memory. Nexos recommends the Balanced profile and using Android's normal app controls for apps you no longer need.",
                actions = listOf("Choose Balanced as your saved Nexos profile", "Close unneeded apps using Android controls", "Recheck memory after returning to the game"),
                severity = "MEDIUM"
            )
        }
        val battery = signals.batteryPercent
        if (battery != null && battery <= 20 && signals.isCharging == false) {
            return OptimizationRecommendation(
                profile = "Balanced",
                title = "Battery is running low",
                reason = "Battery is at $battery% and the device is not charging. Balanced avoids choosing a more demanding saved profile; Nexos does not alter Android power settings.",
                actions = listOf("Choose Balanced as your saved Nexos profile", "Consider ending the session or charging safely", "Review battery usage in Android Settings"),
                severity = "MEDIUM"
            )
        }
        if (battery != null && battery <= 35 && signals.isCharging == false) {
            return OptimizationRecommendation(
                profile = "Balanced",
                title = "Conserve remaining battery",
                reason = "Battery is at $battery%. Balanced is a sensible saved preference for a longer session, but Nexos does not change refresh rate, brightness, or system power mode.",
                actions = listOf("Keep Balanced selected", "Use Android's brightness and battery controls if needed"),
                severity = "LOW"
            )
        }
        return OptimizationRecommendation(
            profile = "Balanced",
            title = "Balanced is a good starting point",
            reason = "No high-priority thermal, memory, or battery warning was reported by Android. Keep Balanced unless you have a specific reason to choose another preference.",
            actions = listOf("Keep Balanced selected", "Review device conditions during longer sessions"),
            severity = "INFO"
        )
    }
}
