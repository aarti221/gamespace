package com.nexos.app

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
import android.os.PowerManager
import android.provider.Settings
import android.content.pm.ServiceInfo

class NexosThermalGuardService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var severeSince = 0L
    private var protectionTriggered = false
    private val monitor = object : Runnable {
        override fun run() {
            evaluate()
            if (!protectionTriggered || ThermalGuardRuntime.isActive()) handler.postDelayed(this, INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!startForegroundCompat()) { stopSelf(); return }
        ThermalGuardRuntime.setActive(true)
        handler.post(monitor)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        ThermalGuardRuntime.setActive(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun evaluate() {
        val sample = ThermalGuardRuntime.readSample(this)
        val level = ThermalGuardPolicy.classify(sample)
        val now = System.currentTimeMillis()
        when (level) {
            ThermalProtectionLevel.NORMAL -> {
                severeSince = 0L
                protectionTriggered = false
                ThermalGuardRuntime.publish(sample, "Monitoring")
            }
            ThermalProtectionLevel.WARNING -> {
                severeSince = 0L
                ThermalGuardRuntime.publish(sample, "Warning: thermal load rising")
            }
            ThermalProtectionLevel.SEVERE -> {
                if (severeSince == 0L) severeSince = now
                val sustained = now - severeSince >= SEVERE_SUSTAIN_MS
                ThermalGuardRuntime.publish(sample, if (sustained) "Severe thermal protection armed" else "Severe thermal load detected")
                if (sustained && !protectionTriggered) triggerProtection("Android reports sustained severe thermal pressure")
            }
            ThermalProtectionLevel.CRITICAL -> {
                if (!protectionTriggered) triggerProtection("Android reports critical or emergency thermal status")
            }
        }
        updateNotification(sample, level)
    }

    private fun triggerProtection(reason: String) {
        protectionTriggered = true
        // Stop NEXOS work first: this is always safe and does not claim hardware control.
        runCatching { stopService(Intent(this, OverlayService::class.java)) }
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val autoExit = prefs.getBoolean(KEY_AUTO_EXIT, true)
        val gamePackage = readActiveGamePackage(this)
        var action = "NEXOS overlay/background work stopped"

        if (!autoExit) {
            ThermalGuardRuntime.publish(ThermalGuardRuntime.lastSample ?: ThermalGuardRuntime.readSample(this), "NEXOS workload stopped; automatic game exit is disabled")
            sendEmergencyNotification(reason, "Automatic game exit is disabled in settings")
            return
        }

        // Preferred route: leave the foreground game using the user's explicitly enabled accessibility service.
        if (NexosAccessibilityService.requestEmergencyExit()) {
            action += "; active app exited"
        } else if (gamePackage != null) {
            val shizuku = ShizukuController.forceStop(this, gamePackage)
            if (shizuku.success) {
                action += "; game force-stopped through Shizuku"
            } else {
                // Last safe fallback: ask Android to show the Home activity. This does not pretend to force-stop the game.
                runCatching {
                    startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                action += "; Home requested; game force-stop unavailable"
            }
        } else {
            runCatching {
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            action += "; Home requested"
        }
        ThermalGuardRuntime.publish(ThermalGuardRuntime.lastSample ?: ThermalGuardRuntime.readSample(this), action)
        sendEmergencyNotification(reason, action)
    }

    private fun startForegroundCompat(): Boolean {
        val channelId = "nexos_thermal_guard"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "NEXOS Thermal Guard", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("NEXOS Thermal Guard")
            .setContentText("Thermal protection is monitoring the device")
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setOngoing(true)
            .build()
        return runCatching {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    private fun updateNotification(sample: ThermalSample, level: ThermalProtectionLevel) {
        val manager = getSystemService(NotificationManager::class.java)
        val status = sample.status?.let { thermalLabel(it) } ?: "Unavailable"
        val text = when (level) {
            ThermalProtectionLevel.NORMAL -> "Thermal status: $status"
            ThermalProtectionLevel.WARNING -> "Thermal warning: $status"
            ThermalProtectionLevel.SEVERE -> "Thermal pressure: $status"
            ThermalProtectionLevel.CRITICAL -> "THERMAL EMERGENCY: protection active"
        }
        manager.notify(NOTIFICATION_ID, Notification.Builder(this, "nexos_thermal_guard")
            .setContentTitle("NEXOS Thermal Guard")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setOngoing(true).build())
    }

    private fun sendEmergencyNotification(reason: String, action: String) {
        getSystemService(NotificationManager::class.java).notify(EMERGENCY_ID, Notification.Builder(this, "nexos_thermal_guard")
            .setContentTitle("NEXOS Thermal Emergency")
            .setContentText("$reason. $action")
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setAutoCancel(true).build())
    }

    private fun thermalLabel(status: Int): String = when (status) {
        PowerManager.THERMAL_STATUS_NONE -> "Normal"
        PowerManager.THERMAL_STATUS_LIGHT -> "Light"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
        else -> "Unknown"
    }

    companion object {
        private const val PREFS = "nexos_prefs"
        private const val KEY_AUTO_EXIT = "nexos_thermal_auto_exit"
        private const val NOTIFICATION_ID = 47081
        private const val EMERGENCY_ID = 47082
        private const val INTERVAL_MS = 2000L
        private const val SEVERE_SUSTAIN_MS = 10_000L

        fun start(context: Context) {
            val intent = Intent(context, NexosThermalGuardService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
            }
        }
        fun stop(context: Context) { context.stopService(Intent(context, NexosThermalGuardService::class.java)) }
    }
}

private fun readActiveGamePackage(context: Context): String? {
    val prefs = context.getSharedPreferences("nexos_prefs", Context.MODE_PRIVATE)
    val json = prefs.getString("nexos_sessions", null) ?: return null
    return runCatching {
        val array = org.json.JSONArray(json)
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optLong("e", 0L) <= 0L) return item.optString("p").takeIf { it.isNotBlank() }
        }
        null
    }.getOrNull()
}
