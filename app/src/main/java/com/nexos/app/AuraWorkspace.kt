package com.nexos.app

internal enum class AuraWorkspaceId { MINIMAL, MONITOR, UTILITY, FULL }

internal data class AuraWorkspace(
    val id: AuraWorkspaceId,
    val title: String,
    val windows: List<AuraWindowType>
)

internal object AuraWorkspaces {
    val defaults = listOf(
        AuraWorkspace(AuraWorkspaceId.MINIMAL, "Minimal", listOf(AuraWindowType.PERFORMANCE)),
        AuraWorkspace(AuraWorkspaceId.MONITOR, "Monitor", listOf(AuraWindowType.PERFORMANCE, AuraWindowType.DEVICE)),
        AuraWorkspace(AuraWorkspaceId.UTILITY, "Utility", listOf(AuraWindowType.CALCULATOR, AuraWindowType.NOTES, AuraWindowType.TIMER)),
        AuraWorkspace(AuraWorkspaceId.FULL, "Full", AuraWindowType.values().toList())
    )

    fun byId(id: AuraWorkspaceId): AuraWorkspace = defaults.first { it.id == id }
}
