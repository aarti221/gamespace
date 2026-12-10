package com.nexos.app

import android.content.Context
import java.util.Locale
import java.util.regex.Pattern

/**
 * Reads a real SurfaceFlinger present-to-present FPS value when the device exposes
 * SurfaceFlinger timestats through an authorized Shizuku shell. It never invents an
 * FPS value. Devices without this capability report unavailable.
 */
internal object RealtimeFpsProvider {
    data class Result(
        val fps: Float?,
        val available: Boolean,
        val detail: String
    )

    private var enabledForSession = false
    private var lastPackage: String? = null

    fun start(context: Context, gamePackage: String?): Result {
        if (gamePackage.isNullOrBlank()) return Result(null, false, "No active game package")
        if (!ShizukuController.canUse(context)) {
            return Result(null, false, "Real FPS requires verified Shizuku access to SurfaceFlinger")
        }
        if (!enabledForSession || lastPackage != gamePackage) {
            val command = ShizukuController.runShellCommand(
                context,
                "dumpsys SurfaceFlinger --timestats -clear -enable"
            )
            if (!command.success) {
                enabledForSession = false
                return Result(null, false, command.detail)
            }
            enabledForSession = true
            lastPackage = gamePackage
        }
        return read(context, gamePackage)
    }

    fun read(context: Context, gamePackage: String?): Result {
        if (gamePackage.isNullOrBlank()) return Result(null, false, "No active game package")
        if (!enabledForSession || lastPackage != gamePackage) return start(context, gamePackage)

        val dump = ShizukuController.runShellCommand(
            context,
            "dumpsys SurfaceFlinger --timestats -dump"
        )
        if (!dump.success) return Result(null, false, dump.detail)

        val fps = parseAverageFps(dump.output, gamePackage)
        return if (fps != null && fps.isFinite() && fps > 0f) {
            Result(fps, true, "SurfaceFlinger")
        } else {
            Result(null, false, "No SurfaceFlinger FPS layer found for $gamePackage")
        }
    }

    fun stop(context: Context) {
        if (enabledForSession && ShizukuController.canUse(context)) {
            ShizukuController.runShellCommand(
                context,
                "dumpsys SurfaceFlinger --timestats -disable"
            )
        }
        enabledForSession = false
        lastPackage = null
    }

    private fun parseAverageFps(output: String, packageName: String): Float? {
        val normalizedPackage = packageName.lowercase(Locale.US)
        val blocks = output.split(Regex("(?=layerName\\s*=)"))
        val candidates = mutableListOf<Float>()
        for (block in blocks) {
            val layer = Regex("layerName\\s*=\\s*(.+)").find(block)?.groupValues?.getOrNull(1) ?: continue
            if (!layer.lowercase(Locale.US).contains(normalizedPackage)) continue
            val match = Regex("averageFPS\\s*=\\s*([0-9]+(?:\\.[0-9]+)?)").find(block) ?: continue
            match.groupValues.getOrNull(1)?.toFloatOrNull()?.let { if (it > 0f) candidates += it }
        }
        return candidates.maxOrNull()
    }
}
