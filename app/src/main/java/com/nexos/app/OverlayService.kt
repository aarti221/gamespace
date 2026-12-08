package com.nexos.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var panel: LinearLayout? = null
    private var timerView: TextView? = null
    private var batteryView: TextView? = null
    private var thermalView: TextView? = null
    private var profileView: TextView? = null
    private var gameView: TextView? = null
    private var monitoringView: TextView? = null
    private var monitoringButton: TextView? = null
    private var sessionView: TextView? = null
    private var expanded = false
    private var monitoring = true
    private var startedForeground = false

    private val handler = Handler(Looper.getMainLooper())
    private val updateRunnable = object : Runnable {
        override fun run() {
            if (!monitoring) return
            // Permission revocation handling
            if (!Settings.canDrawOverlays(this@OverlayService)) {
                stopSelf()
                return
            }
            refresh()
            handler.postDelayed(this, UPDATE_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startOverlay()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateRunnable)
        removeOverlay()
        OverlayRuntimeState.running = false
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_OVERLAY_ENABLED, false).apply()
        stopForegroundService()
        super.onDestroy()
    }

    private fun startOverlay() {
        // Verify permission; gracefully disable if not granted
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        if (!startForegroundService()) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createOverlayView()

        val layoutType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 16
            y = 72
        }

        try {
            rootView?.setOnTouchListener(DragTouchListener(layoutParams))
            windowManager?.addView(rootView, layoutParams)
        } catch (e: Exception) {
            stopSelf()
            return
        }

        OverlayRuntimeState.running = true
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_OVERLAY_ENABLED, true).apply()
        refresh()
        handler.postDelayed(updateRunnable, UPDATE_INTERVAL_MS)
    }

    private fun createOverlayView() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B1426.toInt())
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }

        val toggle = TextView(this).apply {
            text = "N"
            setTextColor(0xFF070D1B.toInt())
            setBackgroundColor(0xFF55D9F2.toInt())
            textSize = 16f
            setPadding(dp(12), dp(8), dp(12), dp(8))
            isClickable = true
            setOnClickListener {
                expanded = !expanded
                panel?.visibility = if (expanded) View.VISIBLE else View.GONE
            }
        }
        root.addView(toggle)

        val panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(0), dp(8), dp(0), dp(0))
        }
        panel = panelView

        gameView = makeLine("GAME", "No tracked session")
        timerView = makeLine("SESSION", "0:00")
        sessionView = timerView
        batteryView = makeLine("BATTERY", "--")
        thermalView = makeLine("THERMAL", "--")
        profileView = makeLine("PROFILE", "Balanced")
        monitoringView = makeLine("TELEMETRY", "ON")

        panelView.addView(gameView)
        panelView.addView(timerView)
        panelView.addView(batteryView)
        panelView.addView(thermalView)
        panelView.addView(profileView)
        panelView.addView(monitoringView)

        monitoringButton = TextView(this).apply {
            text = "Stop monitoring"
            setTextColor(0xFFFFC66D.toInt())
            textSize = 11f
            setPadding(dp(4), dp(8), dp(4), dp(8))
            isClickable = true
            setOnClickListener {
                monitoring = !monitoring
                monitoringView?.text = if (monitoring) "Monitoring  •  on" else "Monitoring  •  off"
                monitoringButton?.text = if (monitoring) "Stop monitoring" else "Start monitoring"
                if (monitoring) {
                    handler.removeCallbacks(updateRunnable)
                    handler.postDelayed(updateRunnable, UPDATE_INTERVAL_MS)
                } else {
                    handler.removeCallbacks(updateRunnable)
                }
            }
        }
        panelView.addView(monitoringButton)

        val displayButton = TextView(this).apply {
            text = "Open display settings"
            setTextColor(0xFFB7A5FF.toInt())
            textSize = 11f
            setPadding(dp(4), dp(8), dp(4), dp(8))
            isClickable = true
            setOnClickListener {
                try {
                    val settingsIntent = Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(settingsIntent)
                } catch (_: Exception) { }
            }
        }
        panelView.addView(displayButton)

        val returnButton = TextView(this).apply {
            text = "Open Nexos"
            setTextColor(0xFF55D9F2.toInt())
            textSize = 11f
            setPadding(dp(4), dp(8), dp(4), dp(8))
            isClickable = true
            setOnClickListener {
                val intent = Intent(this@OverlayService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
        }
        panelView.addView(returnButton)

        val closeButton = TextView(this).apply {
            text = "Close overlay"
            setTextColor(0xFF91A4C1.toInt())
            textSize = 11f
            setPadding(dp(4), dp(8), dp(4), dp(8))
            isClickable = true
            setOnClickListener { stopSelf() }
        }
        panelView.addView(closeButton)

        root.addView(panelView)
        rootView = root
    }

    private fun makeLine(label: String, value: String): TextView {
        return TextView(this).apply {
            text = "$label  •  $value"
            setTextColor(0xFFF3F7FF.toInt())
            textSize = 11f
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
    }

    private fun refresh() {
        val active = readActiveSession(this)
        gameView?.text = "GAME  •  ${active?.first ?: "No tracked session"}"
        timerView?.text = "SESSION  •  ${active?.second?.let(::formatDuration) ?: "Not running"}"
        batteryView?.text = "BATTERY  •  ${readBattery(this)}"
        thermalView?.text = "THERMAL  •  ${readThermal(this)}"
        profileView?.text = "PROFILE  •  ${readActiveGameProfile(this) ?: readProfile(this)}"
    }

    private fun removeOverlay() {
        val view = rootView ?: return
        try {
            windowManager?.removeView(view)
        } catch (e: Exception) {
            // ignore
        }
        rootView = null
        panel = null
    }

    private fun startForegroundService(): Boolean {
        if (startedForeground) return true
        val channelId = "nexos_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Nexos overlay", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Nexos overlay")
            .setContentText("Floating controls active")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            startedForeground = true
            return true
        } catch (e: Exception) {
            return false
        }
    }

    private fun stopForegroundService() {
        if (startedForeground) {
            try { stopForeground(true) } catch (e: Exception) { }
            startedForeground = false
        }
    }

    private inner class DragTouchListener(
        private val params: WindowManager.LayoutParams
    ) : View.OnTouchListener {
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        override fun onTouch(view: View, event: android.view.MotionEvent): Boolean {
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    return true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(6)) dragging = true
                    if (dragging) {
                        params.x = (startX - dx).coerceAtLeast(0)
                        params.y = (startY + dy).coerceAtLeast(0)
                        try { windowManager?.updateViewLayout(rootView, params) } catch (_: Exception) { }
                    }
                    return true
                }
                android.view.MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        expanded = !expanded
                        panel?.visibility = if (expanded) View.VISIBLE else View.GONE
                    }
                    return true
                }
            }
            return false
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun readBattery(context: Context): String {
        val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING
        return if (percent >= 0) "$percent%${if (charging) " • charging" else ""}" else "Unavailable"
    }

    private fun readThermal(context: Context): String {
        if (Build.VERSION.SDK_INT < 30) return "Unavailable"
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val statusCode = powerManager.getCurrentThermalStatus()
        return when (statusCode) {
            android.os.PowerManager.THERMAL_STATUS_NONE -> "Not throttled"
            android.os.PowerManager.THERMAL_STATUS_LIGHT -> "Light throttling"
            android.os.PowerManager.THERMAL_STATUS_MODERATE -> "Moderate throttling"
            android.os.PowerManager.THERMAL_STATUS_SEVERE -> "Severe throttling"
            android.os.PowerManager.THERMAL_STATUS_CRITICAL -> "Critical throttling"
            android.os.PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency shutdown"
            android.os.PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown required"
            else -> "Unavailable"
        }
    }

    private fun readProfile(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_MODE, "Balanced") ?: "Balanced"
    }

    private fun readActiveSession(context: Context): Pair<String, Long>? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_SESSIONS, null) ?: return null
        return try {
            val array = org.json.JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                if (obj.optLong("e", 0L) <= 0L) {
                    val startedAt = obj.optLong("a", 0L)
                    if (startedAt <= 0L) return null
                    val gameName = obj.optString("n", "Tracked game").ifBlank { "Tracked game" }
                    return gameName to (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun readActiveGameProfile(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sessions = prefs.getString(KEY_SESSIONS, null) ?: return null
        val profiles = prefs.getString(KEY_GAME_PROFILES, null) ?: return null
        return runCatching {
            val array = org.json.JSONArray(sessions)
            var packageName: String? = null
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                if (item.optLong("e", 0L) <= 0L) {
                    packageName = item.optString("p").takeIf { it.isNotBlank() }
                    break
                }
            }
            val pkg = packageName ?: return null
            org.json.JSONObject(profiles).optString(pkg).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).toInt()
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        val mm = String.format(java.util.Locale.US, "%02d", minutes)
        val ss = String.format(java.util.Locale.US, "%02d", seconds)
        return if (hours > 0) "${hours}:${mm}:${ss}" else "${minutes}:${ss}"
    }

    companion object {
        private const val NOTIFICATION_ID = 47080
        private const val UPDATE_INTERVAL_MS = 1000L
        private const val PREFS_NAME = "nexos_prefs"
        private const val KEY_MODE = "mode"
        private const val KEY_SESSIONS = "nexos_sessions"
        private const val KEY_GAME_PROFILES = "nexos_game_profiles"
        private const val KEY_OVERLAY_ENABLED = "nexos_overlay_enabled"
    }
}
