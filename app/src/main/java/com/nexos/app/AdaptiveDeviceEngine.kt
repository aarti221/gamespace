package com.nexos.app

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics

internal enum class DeviceLayoutClass { COMPACT, STANDARD, EXPANDED }

internal data class DeviceCapabilities(
    val widthDp: Int,
    val heightDp: Int,
    val density: Float,
    val refreshRateHz: Float,
    val layoutClass: DeviceLayoutClass,
    val reducedMotionRecommended: Boolean
)

internal object AdaptiveDeviceEngine {
    fun read(context: Context): DeviceCapabilities {
        val metrics = context.resources.displayMetrics
        val configuration = context.resources.configuration
        val widthDp = configuration.screenWidthDp.takeIf { it > 0 } ?: (metrics.widthPixels / metrics.density).toInt()
        val heightDp = configuration.screenHeightDp.takeIf { it > 0 } ?: (metrics.heightPixels / metrics.density).toInt()
        val display = if (Build.VERSION.SDK_INT >= 30) context.display else null
        val hz = display?.refreshRate ?: 60f
        val cls = when {
            widthDp < 360 -> DeviceLayoutClass.COMPACT
            widthDp >= 600 -> DeviceLayoutClass.EXPANDED
            else -> DeviceLayoutClass.STANDARD
        }
        return DeviceCapabilities(widthDp, heightDp, metrics.density, hz, cls, hz <= 60f || metrics.density >= 3.5f)
    }

    fun scale(baseDp: Float, capabilities: DeviceCapabilities): Float = when (capabilities.layoutClass) {
        DeviceLayoutClass.COMPACT -> baseDp * 0.88f
        DeviceLayoutClass.STANDARD -> baseDp
        DeviceLayoutClass.EXPANDED -> baseDp * 1.08f
    }
}
