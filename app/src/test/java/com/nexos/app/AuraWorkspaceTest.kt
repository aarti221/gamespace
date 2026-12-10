package com.nexos.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AuraWorkspaceTest {
    @Test fun defaultsAreStableAndDistinct() {
        assertEquals(4, AuraWorkspaces.defaults.size)
        assertEquals(listOf(AuraWindowType.PERFORMANCE), AuraWorkspaces.byId(AuraWorkspaceId.MINIMAL).windows)
        assertEquals(3, AuraWorkspaces.byId(AuraWorkspaceId.UTILITY).windows.size)
    }
}
