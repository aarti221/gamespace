package com.nexos.app

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.content.pm.ServiceInfo
import android.app.usage.UsageStatsManager

/** Keeps NEXOS alive while conservatively responding to severe RAM pressure. */
class UniversalGamingGuardService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastCleanup = 0L
    private val monitor = object : Runnable {
        override fun run() {
            evaluateMemory()
            handler.postDelayed(this, INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!startForegroundCompat()) { stopSelf(); return }
        handler.post(monitor)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        UniversalGamingProfile.setActiveGame(this, null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun evaluateMemory() {
        val game = UniversalGamingProfile.activeGame(this) ?: return
        if (!UniversalGamingProfile.ramGuardEnabled(this) || !ShizukuController.canUse(this)) return
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        if (info.totalMem <= 0L) return
        val used = ((info.totalMem - info.availMem) * 100L) / info.totalMem
        if (used < RAM_PRESSURE_PERCENT || System.currentTimeMillis() - lastCleanup < CLEANUP_COOLDOWN_MS) return

        // Conservative cleanup: only third-party packages that have not been used recently.
        val usageManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val usage = runCatching { usageManager.queryAndAggregateUsageStats(end - 6 * 60 * 60 * 1000L, end) }.getOrDefault(emptyMap())
        if (usage.isEmpty()) return // Do not guess when Usage Access is unavailable.
        val packages = runCatching { packageManager.getInstalledPackages(0) }.getOrDefault(emptyList())
        val protected = setOf(packageName, game, UniversalGamingProfile.activeGame(this), defaultHomePackage())
        val candidates = packages.asSequence()
            .filter { ((it.applicationInfo?.flags ?: 0) and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0 }
            .map { it.packageName }
            .filter { it !in protected }
            .sortedBy { usage[it]?.lastTimeUsed ?: 0L }
            .filter { (usage[it]?.lastTimeUsed ?: 0L) < end - 10 * 60 * 1000L }
            .take(MAX_CLEANUP_PACKAGES)
            .toList()

        // We do not blindly kill system packages. Force-stop is used only for stale, third-party
        // packages after Android reports near-exhausted memory and Usage Access is available.
        var cleaned = 0
        candidates.forEach { pkg ->
            val result = ShizukuController.runShellCommand(this, "am force-stop ${UniversalGamingProfile.shellQuote(pkg)}")
            if (result.success) cleaned++
        }
        lastCleanup = System.currentTimeMillis()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID,
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("NEXOS Smart RAM Guard")
                .setContentText("High memory pressure: closed $cleaned eligible background apps")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .setAutoCancel(true)
                .build())
    }

    private fun defaultHomePackage(): String? = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
    }.getOrNull()

    private fun packageNameOfNexos(): String = packageName

    private fun startForegroundCompat(): Boolean {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "NEXOS Gaming Guard", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("NEXOS Universal Gaming Profile")
            .setContentText("Gaming profile and smart RAM guard are active")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .build()
        return runCatching {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val CHANNEL_ID = "nexos_gaming_guard"
        private const val NOTIFICATION_ID = 47084
        private const val INTERVAL_MS = 5000L
        private const val CLEANUP_COOLDOWN_MS = 60_000L
        private const val RAM_PRESSURE_PERCENT = 90L
        private const val MAX_CLEANUP_PACKAGES = 8

        fun start(context: Context, gamePackage: String) {
            UniversalGamingProfile.setActiveGame(context, gamePackage)
            if (!UniversalGamingProfile.isEnabled(context) || !ShizukuController.canUse(context)) return
            val intent = Intent(context, UniversalGamingGuardService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
            }
        }

        fun stop(context: Context, restore: Boolean = true) {
            val game = UniversalGamingProfile.activeGame(context)
            if (restore) UniversalGamingProfile.restore(context, game)
            context.stopService(Intent(context, UniversalGamingGuardService::class.java))
        }
    }
}
