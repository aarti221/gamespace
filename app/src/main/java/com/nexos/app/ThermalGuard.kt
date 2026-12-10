package com.nexos.app

import android.content.Context
import android.os.Build
import android.os.PowerManager
import java.util.concurrent.atomic.AtomicBoolean

internal enum class ThermalProtectionLevel { NORMAL, WARNING, SEVERE, CRITICAL }

internal data class ThermalSample(
    val status: Int?,
    val headroom: Float?,
    val forecastHeadroom: Float?,
    val batteryTemperatureC: Float?
)

internal object ThermalGuardPolicy {
    fun classify(sample: ThermalSample): ThermalProtectionLevel {
        val status = sample.status ?: return ThermalProtectionLevel.NORMAL
        return when {
            status >= PowerManager.THERMAL_STATUS_CRITICAL -> ThermalProtectionLevel.CRITICAL
            status == PowerManager.THERMAL_STATUS_SEVERE -> ThermalProtectionLevel.SEVERE
            status == PowerManager.THERMAL_STATUS_MODERATE ||
                (sample.forecastHeadroom != null && sample.forecastHeadroom >= 1f) -> ThermalProtectionLevel.WARNING
            else -> ThermalProtectionLevel.NORMAL
        }
    }
}

internal object ThermalGuardRuntime {
    private val active = AtomicBoolean(false)
    @Volatile var lastAction: String = "Idle"
        private set
    @Volatile var lastSample: ThermalSample? = null
        private set

    fun publish(sample: ThermalSample, action: String) {
        lastSample = sample
        lastAction = action
    }

    fun setActive(value: Boolean) { active.set(value) }
    fun isActive(): Boolean = active.get()

    fun readSample(context: Context): ThermalSample {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val status = if (Build.VERSION.SDK_INT >= 29) runCatching { pm.currentThermalStatus }.getOrNull() else null
        val headroom = if (Build.VERSION.SDK_INT >= 30) runCatching { pm.getThermalHeadroom(0) }.getOrNull()?.takeIf { it.isFinite() } else null
        val forecast = if (Build.VERSION.SDK_INT >= 30) runCatching { pm.getThermalHeadroom(10) }.getOrNull()?.takeIf { it.isFinite() } else null
        val battery = runCatching {
            val i = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val t = i?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
            t.takeIf { it >= 0 }?.div(10f)
        }.getOrNull()
        return ThermalSample(status, headroom, forecast, battery)
    }
}
