package com.nexos.app

import android.os.PowerManager
import org.junit.Assert.assertEquals
import org.junit.Test

class ThermalGuardTest {
    @Test fun criticalStatus_isCritical() {
        val sample = ThermalSample(PowerManager.THERMAL_STATUS_CRITICAL, 1.1f, 1.2f, 40f)
        assertEquals(ThermalProtectionLevel.CRITICAL, ThermalGuardPolicy.classify(sample))
    }

    @Test fun severeStatus_isSevere() {
        val sample = ThermalSample(PowerManager.THERMAL_STATUS_SEVERE, 0.95f, 0.98f, 39f)
        assertEquals(ThermalProtectionLevel.SEVERE, ThermalGuardPolicy.classify(sample))
    }

    @Test fun moderateStatus_isWarning() {
        val sample = ThermalSample(PowerManager.THERMAL_STATUS_MODERATE, 0.7f, 0.8f, 37f)
        assertEquals(ThermalProtectionLevel.WARNING, ThermalGuardPolicy.classify(sample))
    }
}
