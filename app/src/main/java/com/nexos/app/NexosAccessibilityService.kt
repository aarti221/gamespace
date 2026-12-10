package com.nexos.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class NexosAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun leaveCurrentApp(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    companion object {
        @Volatile private var instance: NexosAccessibilityService? = null
        fun isConnected(): Boolean = instance != null
        fun requestEmergencyExit(): Boolean = instance?.leaveCurrentApp() == true
    }
}
