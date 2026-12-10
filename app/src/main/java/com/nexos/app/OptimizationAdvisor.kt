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
    val severity: String,
    val confidence: String = "Limited",
    val expectedBenefit: String = "A clearer saved preference; no measured performance gain is promised.",
    val evidenceKey: String = "general"
)

/** Deterministic rule engine. Signals not present are never inferred. */
internal object OptimizationAdvisor {
    fun recommend(signals: OptimizationSignals): OptimizationRecommendation {
        val thermal = signals.thermalStatus
        if (signals.thermalStatusSupported && thermal != null && thermal >= 3) {
            return OptimizationRecommendation(
                profile = "Standard",
                title = "Reduce device load",
                reason = "Android reports elevated thermal status (level $thermal). Pause or shorten demanding play and let the device cool naturally. Android retains full control of thermal protection.",
                actions = listOf("Choose Standard as your saved Nexos profile", "Allow the device to cool naturally", "Avoid charging during demanding play if the device is unusually warm"),
                severity = if (thermal >= 4) "HIGH" else "MEDIUM",
                confidence = "High — direct Android thermal status",
                expectedBenefit = "A conservative Nexos preference and a reminder to reduce workload; no temperature reduction is guaranteed.",
                evidenceKey = "thermal:$thermal"
            )
        }
        if (signals.lowMemory == true) {
            val memoryDetail = signals.availableMemoryBytes?.let { " with ${it / (1024L * 1024L)} MB available" }.orEmpty()
            return OptimizationRecommendation(
                profile = "Balanced",
                title = "Memory pressure detected",
                reason = "Android reports low-memory pressure$memoryDetail.",
                actions = listOf("Choose Balanced as your saved Nexos profile", "Close unneeded apps using Android's normal app controls", "Recheck memory before a long session"),
                severity = "MEDIUM",
                confidence = "High — Android low-memory flag",
                expectedBenefit = "A conservative saved profile and practical memory-management guidance; no FPS improvement is claimed.",
                evidenceKey = "memory:low"
            )
        }
        val battery = signals.batteryPercent
        if (battery != null && battery <= 20 && signals.isCharging == false) {
            return OptimizationRecommendation(
                profile = "Balanced",
                title = "Battery is running low",
                reason = "Battery is at $battery% and the device is not charging.",
                actions = listOf("Choose Balanced as your saved Nexos profile", "Consider ending the session or charging safely", "Review battery usage in Android Settings"),
                severity = "MEDIUM",
                confidence = "High — battery and charging state reported by Android",
                expectedBenefit = "Makes the saved profile choice more conservative; it does not change Android power settings.",
                evidenceKey = "battery:low"
            )
        }
        if (battery != null && battery <= 35 && signals.isCharging == false) {
            return OptimizationRecommendation(
                profile = "Balanced",
                title = "Conserve remaining battery",
                reason = "Battery is at $battery% and the device is not charging.",
                actions = listOf("Keep Balanced selected", "Use Android's brightness and battery controls if needed"),
                severity = "LOW",
                confidence = "High — battery and charging state reported by Android",
                expectedBenefit = "Keeps a conservative saved preference without silently changing system settings.",
                evidenceKey = "battery:moderate"
            )
        }
        val missing = listOf(
            signals.batteryPercent == null,
            signals.isCharging == null,
            signals.lowMemory == null,
            signals.thermalStatus == null
        ).count { it }
        return OptimizationRecommendation(
            profile = "Balanced",
            title = if (missing >= 3) "Limited device information" else "Balanced is a good starting point",
            reason = if (missing >= 3) "Several Android device signals are unavailable. Nexos keeps the existing preference rather than guessing." else "No high-priority thermal, memory, or battery warning was reported by Android. Keep Balanced unless you have a specific reason to choose another preference.",
            actions = listOf("Keep Balanced selected", "Refresh device signals when conditions change"),
            severity = "INFO",
            confidence = if (missing >= 3) "Low — multiple signals unavailable" else "Moderate — no active warning in the available signals",
            expectedBenefit = "Provides a neutral saved preference; no performance change is promised.",
            evidenceKey = "normal:$missing"
        )
    }
}
