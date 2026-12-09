package com.nexos.app

import android.content.Context
import android.content.pm.PackageManager
import java.lang.reflect.Method

/** Optional Shizuku bridge. It never assumes Shizuku is present or authorized. */
internal object ShizukuController {
    data class Result(val attempted: Boolean, val success: Boolean, val detail: String)

    fun canUse(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            val clazz = Class.forName("rikka.shizuku.Shizuku")
            val ping = clazz.getMethod("pingBinder")
            val permission = clazz.getMethod("checkSelfPermission")
            (ping.invoke(null) as? Boolean == true) &&
                (permission.invoke(null) as? Int == PackageManager.PERMISSION_GRANTED)
        } catch (_: Throwable) { false }
    }

    /** Best-effort force-stop through Shizuku when its API is actually available and granted. */
    fun forceStop(context: Context, packageName: String): Result {
        if (packageName.isBlank()) return Result(false, false, "No game package is known")
        if (!canUse(context)) return Result(false, false, "Shizuku is not connected or NEXOS permission is not granted")
        return try {
            val clazz = Class.forName("rikka.shizuku.Shizuku")
            val method = clazz.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
            method.isAccessible = true
            val remote = method.invoke(null, arrayOf("am", "force-stop", packageName), null, null)
            val waitFor = remote.javaClass.getMethod("waitFor")
            val code = (waitFor.invoke(remote) as Number).toInt()
            runCatching { remote.javaClass.getMethod("destroy").invoke(remote) }
            Result(true, code == 0, if (code == 0) "Game force-stop requested through Shizuku" else "Shizuku force-stop exited with code $code")
        } catch (t: Throwable) {
            Result(true, false, "Shizuku force-stop unavailable: ${t.javaClass.simpleName}")
        }
    }
}
