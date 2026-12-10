package com.nexos.app

/** Android-reported signals used only to choose a saved Nexos preference at game launch. */
internal data class GameAutomationSignals(
    val batteryPercent: Int?,
    val charging: Boolean?,
    val lowMemory: Boolean?,
    val thermalStatus: Int?
)

internal data class GameAutomationDecision(
    val profile: String,
    val reason: String
)

/** Deterministic, local-only rules. This engine never changes Android system settings. */
internal object GameAutomationEngine {
    fun recommend(signals: GameAutomationSignals, currentProfile: String): GameAutomationDecision {
        val thermal = signals.thermalStatus
        if (thermal != null && thermal >= 3) {
            return GameAutomationDecision(
                profile = "Standard",
                reason = "Android reports severe thermal pressure; Standard was saved as this game's conservative Nexos preference. Allow the device to cool naturally."
            )
        }
        if (signals.lowMemory == true) {
            return GameAutomationDecision(
                profile = "Balanced",
                reason = "Android reports low-memory pressure; Balanced was saved as this game's preference."
            )
        }
        val battery = signals.batteryPercent
        if (battery != null && battery <= 20 && signals.charging == false) {
            return GameAutomationDecision(
                profile = "Balanced",
                reason = "Battery is at $battery% and the device is not charging; Balanced was saved as this game's preference."
            )
        }
        if (signals.lowMemory == null && battery == null && thermal == null) {
            return GameAutomationDecision(
                profile = currentProfile,
                reason = "Device signals are unavailable; the existing game profile was kept unchanged."
            )
        }
        return GameAutomationDecision(
            profile = currentProfile,
            reason = "No launch rule requires a profile change; the existing game profile was kept."
        )
    }
}
