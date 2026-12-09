package com.nexos.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.abs

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var manager: AuraFloatManager
    private val handler = Handler(Looper.getMainLooper())
    private var startedForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        if (!startForegroundCompat()) { stopSelf(); return }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        manager = AuraFloatManager(this, wm)
        manager.start()
        OverlayRuntimeState.running = true
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, true).apply()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::manager.isInitialized) manager.stop()
        OverlayRuntimeState.running = false
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, false).apply()
        if (startedForeground) runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun startForegroundCompat(): Boolean {
        val channelId = "nexos_aura_float"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "NEXOS AURA FLOAT", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("NEXOS AURA FLOAT")
            .setContentText("Gaming overlay is active")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        return runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(47080, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else startForeground(47080, notification)
            startedForeground = true
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val PREFS = "nexos_prefs"
        private const val KEY_ENABLED = "nexos_overlay_enabled"
        private const val KEY_FPS_ENABLED = "nexos_realtime_fps_enabled"
    }
}

private class AuraFloatManager(
    private val context: Context,
    private val wm: WindowManager
) {
    companion object {
        private const val PREFS = "nexos_prefs"
        private const val KEY_FPS_ENABLED = "nexos_realtime_fps_enabled"
    }
    private val prefs = context.getSharedPreferences("nexos_aura_float", Context.MODE_PRIVATE)
    private val windows = LinkedHashMap<String, FrameLayout>()
    private val states = LinkedHashMap<String, AuraWindowState>()
    private var launcher: View? = null
    private var hud: View? = null
    private var fpsCounter: View? = null
    private var zCounter = 10
    private val bg = Color(0xF20A1428)
    private val panel = Color(0xF2142340)
    private val blue = Color(0xFF087CFF)
    private val cyan = Color(0xFF00D8FF)
    private val text = Color(0xFFF3F7FF)
    private val muted = Color(0xFFA9BEDB)

    fun start() {
        addLauncher()
        addHud()
        if (prefs().getBoolean(KEY_FPS_ENABLED, false)) addFpsCounter()
    }

    fun stop() {
        windows.values.toList().forEach { removeWindowView(it) }
        windows.clear()
        launcher?.let { runCatching { wm.removeView(it) } }
        hud?.let { runCatching { wm.removeView(it) } }
        fpsCounter?.let { runCatching { wm.removeView(it) } }
        RealtimeFpsProvider.stop(context)
        launcher = null
        hud = null
        fpsCounter = null
    }

    private fun addLauncher() {
        val root = ComposeView(context).apply { setContent { Launcher() } }
        launcher = root
        val p = overlayParams(dp(104), dp(470)).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 8
            y = dp(110)
        }
        runCatching { wm.addView(root, p) }
    }

    @Composable
    private fun Launcher() {
        var launcherExpanded by remember { mutableStateOf(true) }
        Surface(shape = RoundedCornerShape(20.dp), color = bg) {
            Column(
                modifier = Modifier.padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val items = listOf(
                    "PERF" to Icons.Default.ShowChart,
                    "CALC" to Icons.Default.Calculate,
                    "NOTE" to Icons.Default.Note,
                    "TIME" to Icons.Default.Timer,
                    "INFO" to Icons.Default.Memory,
                    "TOOLS" to Icons.Default.Tune
                )
                if (launcherExpanded) {
                    items.forEach { (label, icon) ->
                        IconButton(onClick = { openForLabel(label) }, modifier = Modifier.size(48.dp)) {
                            Icon(icon, label, tint = cyan)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("FPS", color = if (fpsEnabled()) cyan else muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Switch(
                            checked = fpsEnabled(),
                            onCheckedChange = { setFpsEnabled(it) },
                            modifier = Modifier.size(width = 44.dp, height = 28.dp)
                        )
                    }
                    IconButton(onClick = { hideAll() }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, "Hide all", tint = muted)
                    }
                } else {
                    IconButton(onClick = { launcherExpanded = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Gamepad, "Expand", tint = cyan)
                    }
                }
            }
        }
    }

    private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun fpsEnabled(): Boolean = prefs().getBoolean(KEY_FPS_ENABLED, false)

    private fun setFpsEnabled(enabled: Boolean) {
        prefs().edit().putBoolean(KEY_FPS_ENABLED, enabled).apply()
        if (enabled) addFpsCounter() else removeFpsCounter()
    }

    private fun addFpsCounter() {
        if (fpsCounter != null) return
        val root = ComposeView(context).apply { setContent { FpsCounter() } }
        fpsCounter = root
        val p = overlayParams(dp(96), dp(42)).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(116)
            y = dp(118)
        }
        addDraggable(root, p, root)
    }

    private fun removeFpsCounter() {
        fpsCounter?.let { runCatching { wm.removeView(it) } }
        fpsCounter = null
        RealtimeFpsProvider.stop(context)
    }

    @Composable
    private fun FpsCounter() {
        var fps by remember { mutableStateOf<Float?>(null) }
        var available by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            while (fpsEnabled()) {
                val gamePackage = readActiveGamePackage(context)
                val result = withContext(Dispatchers.IO) { RealtimeFpsProvider.start(context, gamePackage) }
                fps = result.fps
                available = result.available
                kotlinx.coroutines.delay(1000)
            }
        }
        Surface(shape = RoundedCornerShape(14.dp), color = bg) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    fps?.let { "%.0f FPS".format(Locale.US, it) } ?: "FPS —",
                    color = if (available) cyan else muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    private fun addHud() {
        val root = ComposeView(context).apply { setContent { PerformanceHud() } }
        hud = root
        val p = overlayParams(dp(300), dp(64)).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(8)
        }
        addDraggable(root, p, root)
    }

    @Composable
    private fun PerformanceHud() {
        var snapshot by remember { mutableStateOf(AuraPerformanceProvider.collect(context)) }
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(1500)
                val base = withContext(Dispatchers.IO) { AuraPerformanceProvider.collect(context) }
                val fpsResult = if (fpsEnabled()) withContext(Dispatchers.IO) {
                    RealtimeFpsProvider.start(context, readActiveGamePackage(context))
                } else null
                snapshot = base.copy(fps = fpsResult?.fps)
            }
        }
        val game = readActiveGame(context)
        Surface(shape = RoundedCornerShape(18.dp), color = bg) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(game ?: "NEXOS AURA", color = cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("${cpu(snapshot)} CPU  •  ${formatAuraBytes(snapshot.ramUsedBytes)} RAM", color = text, fontSize = 10.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(snapshot.fps?.let { "${it.toInt()} FPS" } ?: "FPS —", color = if (snapshot.fps == null) muted else cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(snapshot.refreshRateHz?.let { "${it.toInt()} Hz" } ?: "Hz —", color = muted, fontSize = 9.sp)
                }
            }
        }
    }

    private fun openForLabel(label: String) {
        when (label) {
            "PERF" -> open(AuraWindowType.PERFORMANCE)
            "CALC" -> open(AuraWindowType.CALCULATOR)
            "NOTE" -> open(AuraWindowType.NOTES)
            "TIME" -> open(AuraWindowType.TIMER)
            "INFO" -> open(AuraWindowType.DEVICE)
            "TOOLS" -> open(AuraWindowType.TOOLS)
        }
    }

    private fun open(type: AuraWindowType) {
        val id = type.name
        if (windows[id] != null) {
            states[id]?.minimized = false
            focus(id)
            return
        }
        val saved = loadState(type)
        val state = saved ?: defaultState(type)
        states[id] = state
        val frame = FrameLayout(context)
        frame.setBackgroundColor(0x00000000)
        val compose = ComposeView(context).apply { setContent { WindowContent(type, state) } }
        val bar = WindowBar(type, state, frame)
        frame.addView(compose, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(38) })
        frame.addView(bar, FrameLayout.LayoutParams(-1, dp(38)))
        windows[id] = frame
        val p = overlayParams(state.width, state.height).apply {
            gravity = Gravity.TOP or Gravity.START
            x = state.x
            y = state.y
        }
        addDraggable(frame, p, bar)
        focus(id)
    }

    private fun remove(id: String) {
        val view = windows.remove(id) ?: return
        saveState(states[id])
        states.remove(id)
        removeWindowView(view)
    }

    private fun minimize(id: String) {
        states[id]?.minimized = true
        windows[id]?.let { it.visibility = View.GONE }
        saveState(states[id])
    }

    private fun restore(id: String) {
        states[id]?.minimized = false
        windows[id]?.let { it.visibility = View.VISIBLE }
        focus(id)
    }

    private fun focus(id: String) {
        val target = windows[id] ?: return
        target.bringToFront()
        zCounter++
        states.values.forEach { it.focused = it.id == id }
        runCatching { wm.updateViewLayout(target, (target.layoutParams as WindowManager.LayoutParams).apply { } ) }
    }

    private fun hideAll() {
        windows.values.toList().forEach { removeWindowView(it) }
        windows.clear()
        states.clear()
    }

    private fun addDraggable(view: View, params: WindowManager.LayoutParams, dragHandle: View) {
        val listener = DragListener(view, params)
        dragHandle.setOnTouchListener(listener)
        view.setOnClickListener { focusForView(view) }
        try { wm.addView(view, params) } catch (_: Exception) { }
    }

    private fun focusForView(view: View) {
        val id = windows.entries.firstOrNull { it.value === view }?.key ?: return
        focus(id)
    }

    private inner class DragListener(
        private val view: View,
        private val params: WindowManager.LayoutParams
    ) : View.OnTouchListener {
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; moved = false; return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt(); val dy = (e.rawY - downY).toInt()
                    if (abs(dx) + abs(dy) > dp(5)) moved = true
                    if (moved) {
                        params.x = (startX + dx).coerceIn(0, maxX(params.width))
                        params.y = (startY + dy).coerceIn(0, maxY(params.height))
                        runCatching { wm.updateViewLayout(view, params) }
                        syncState(view, params)
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> { if (!moved) focusForView(view); return true }
            }
            return false
        }
    }

    private fun syncState(view: View, p: WindowManager.LayoutParams) {
        val id = windows.entries.firstOrNull { it.value === view }?.key ?: return
        states[id]?.x = p.x; states[id]?.y = p.y
        saveState(states[id])
    }

    private fun screenWidth(): Int = if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds.width() else {
        @Suppress("DEPRECATION") val d = wm.defaultDisplay
        d.width
    }

    private fun screenHeight(): Int = if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds.height() else {
        @Suppress("DEPRECATION") val d = wm.defaultDisplay
        d.height
    }

    private fun maxX(width: Int): Int = (screenWidth() - width).coerceAtLeast(0)
    private fun maxY(height: Int): Int = (screenHeight() - height).coerceAtLeast(0)

    private fun removeWindowView(view: View) { runCatching { wm.removeView(view) } }

    private fun overlayParams(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    )

    private fun defaultState(type: AuraWindowType): AuraWindowState {
        val screenW = screenWidth()
        val screenH = screenHeight()
        val w = dp(if (type == AuraWindowType.DEVICE) 270 else 300)
        val h = dp(if (type == AuraWindowType.NOTES) 250 else 230)
        val x = when (type) {
            AuraWindowType.PERFORMANCE -> dp(82)
            AuraWindowType.CALCULATOR -> screenW - w - dp(12)
            AuraWindowType.NOTES -> dp(82)
            AuraWindowType.TIMER -> screenW - w - dp(12)
            AuraWindowType.DEVICE -> dp(82)
            AuraWindowType.TOOLS -> screenW - w - dp(12)
        }
        val y = when (type) {
            AuraWindowType.PERFORMANCE -> dp(92)
            AuraWindowType.CALCULATOR -> dp(92)
            AuraWindowType.NOTES -> dp(360)
            AuraWindowType.TIMER -> dp(360)
            AuraWindowType.DEVICE -> screenH - h - dp(40)
            AuraWindowType.TOOLS -> screenH - h - dp(40)
        }.coerceIn(dp(10), maxY(h))
        return AuraWindowState(type.name, type, x.coerceIn(0, maxX(w)), y, w, h)
    }

    private fun loadState(type: AuraWindowType): AuraWindowState? {
        val p = prefs
        val prefix = type.name.lowercase(Locale.US)
        if (!p.contains("${prefix}_x")) return null
        val s = defaultState(type)
        return s.copy(
            x = p.getInt("${prefix}_x", s.x).coerceIn(0, maxX(s.width)),
            y = p.getInt("${prefix}_y", s.y).coerceIn(0, maxY(s.height)),
            width = p.getInt("${prefix}_w", s.width).coerceIn(dp(220), dp(520)),
            height = p.getInt("${prefix}_h", s.height).coerceIn(dp(160), dp(520))
        )
    }

    private fun saveState(state: AuraWindowState?) {
        if (state == null) return
        val prefix = state.type.name.lowercase(Locale.US)
        prefs.edit().putInt("${prefix}_x", state.x).putInt("${prefix}_y", state.y)
            .putInt("${prefix}_w", state.width).putInt("${prefix}_h", state.height).apply()
    }

    @Composable
    private fun WindowContent(type: AuraWindowType, state: AuraWindowState) {
        MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme(primary = blue, secondary = cyan)) {
            Surface(color = panel, shape = RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)) {
                when (type) {
                    AuraWindowType.PERFORMANCE -> PerformanceContent()
                    AuraWindowType.CALCULATOR -> CalculatorContent()
                    AuraWindowType.NOTES -> NotesContent()
                    AuraWindowType.TIMER -> TimerContent()
                    AuraWindowType.DEVICE -> DeviceContent()
                    AuraWindowType.TOOLS -> ToolsContent()
                }
            }
        }
    }

    @Composable
    private fun PerformanceContent() {
        var s by remember { mutableStateOf(AuraPerformanceProvider.collect(context)) }
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(1000)
                val base = withContext(Dispatchers.IO) { AuraPerformanceProvider.collect(context) }
                val fpsResult = if (fpsEnabled()) withContext(Dispatchers.IO) {
                    RealtimeFpsProvider.start(context, readActiveGamePackage(context))
                } else null
                s = base.copy(fps = fpsResult?.fps)
            }
        }
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            MetricLine("CPU", s.systemCpuPercent?.let { "%.1f%%".format(Locale.US, it) } ?: "Unavailable", s.cpuAvailable)
            MetricLine("RAM", "${formatAuraBytes(s.ramUsedBytes)} / ${formatAuraBytes(s.ramTotalBytes)}", true)
            MetricLine("Battery", s.batteryPercent?.let { "$it%" } ?: "Unavailable", s.batteryPercent != null)
            MetricLine("Battery temp", s.batteryTemperatureC?.let { "%.1f°C".format(Locale.US, it) } ?: "Unavailable", s.batteryTemperatureC != null)
            MetricLine("Refresh", s.refreshRateHz?.let { "%.0f Hz".format(Locale.US, it) } ?: "Unavailable", s.refreshRateHz != null)
            MetricLine("Game FPS", s.fps?.let { "%.0f FPS".format(Locale.US, it) } ?: "Unavailable", s.fps != null)
            Spacer(Modifier.height(8.dp))
            Text("FPS uses a real SurfaceFlinger measurement when verified Shizuku access is available. No estimated value is shown.", color = muted, fontSize = 9.sp)
        }
    }

    @Composable
    private fun MetricLine(label: String, value: String, available: Boolean) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
            Text(value, color = if (available) cyan else muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }

    @Composable
    private fun CalculatorContent() {
        var expression by remember { mutableStateOf("") }
        val keys = listOf("7","8","9","÷","4","5","6","×","1","2","3","-","0",".","+","=")
        Column(Modifier.fillMaxSize().padding(10.dp)) {
            Text(if (expression.isBlank()) "0" else expression, color = text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(8.dp))
            LazyVerticalGrid(columns = GridCells.Fixed(4), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                item { Key("C") { expression = "" } }
                item { Key("⌫") { expression = expression.dropLast(1) } }
                item { Key("(") { expression += "(" } }
                item { Key(")") { expression += ")" } }
                items(keys) { key ->
                    Key(key) {
                        if (key == "=") expression = AuraCalculator.evaluate(expression) else expression += key
                    }
                }
            }
        }
    }

    @Composable
    private fun Key(label: String, onClick: () -> Unit) {
        Box(Modifier.height(42.dp).background(if (label == "=") blue else Color(0xFF1B2B49), RoundedCornerShape(10.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Text(label, color = text, fontWeight = FontWeight.Bold)
        }
    }

    @Composable
    private fun NotesContent() {
        var note by remember { mutableStateOf(prefs.getString("quick_note", "") ?: "") }
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            BasicTextField(value = note, onValueChange = { if (it.length <= 2000) { note = it; prefs.edit().putString("quick_note", it).apply() } }, textStyle = androidx.compose.ui.text.TextStyle(color = text, fontSize = 13.sp), modifier = Modifier.fillMaxSize().background(Color(0xFF0D1A31), RoundedCornerShape(12.dp)).padding(10.dp))
        }
    }

    @Composable
    private fun TimerContent() {
        var running by remember { mutableStateOf(false) }
        var base by remember { mutableLongStateOf(prefs.getLong("timer_elapsed", 0L)) }
        var started by remember { mutableLongStateOf(0L) }
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(running) { while (running) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(250) } }
        val elapsed = base + if (running) (now - started).coerceAtLeast(0L) else 0L
        Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(formatElapsed(elapsed), color = cyan, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (!running) { started = System.currentTimeMillis(); running = true } else { base = elapsed; running = false; prefs.edit().putLong("timer_elapsed", base).apply() } }) { Text(if (running) "Pause" else "Start") }
                Button(onClick = { running = false; base = 0; started = 0; prefs.edit().putLong("timer_elapsed", 0).apply() }) { Text("Reset") }
            }
        }
    }

    @Composable
    private fun DeviceContent() {
        var s by remember { mutableStateOf(AuraPerformanceProvider.collect(context)) }
        LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); s = AuraPerformanceProvider.collect(context) } }
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Text("${Build.MANUFACTURER} ${Build.MODEL}", color = text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Android ${Build.VERSION.RELEASE} • API ${Build.VERSION.SDK_INT}", color = muted, fontSize = 10.sp)
            Spacer(Modifier.height(10.dp))
            MetricLine("RAM total", formatAuraBytes(s.ramTotalBytes), true)
            MetricLine("RAM used", formatAuraBytes(s.ramUsedBytes), true)
            MetricLine("Battery", s.batteryPercent?.let { "$it%" } ?: "Unavailable", s.batteryPercent != null)
            MetricLine("Battery temp", s.batteryTemperatureC?.let { "%.1f°C".format(Locale.US, it) } ?: "Unavailable", s.batteryTemperatureC != null)
            MetricLine("Display", s.refreshRateHz?.let { "%.0f Hz".format(Locale.US, it) } ?: "Unavailable", s.refreshRateHz != null)
        }
    }

    @Composable
    private fun ToolsContent() {
        var flashlight by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton("Flashlight", Icons.Default.FlashOn) { flashlight = toggleFlashlight(flashlight) }
            ToolButton("Display settings", Icons.Default.DisplaySettings) { openSettings(Settings.ACTION_DISPLAY_SETTINGS) }
            ToolButton("Hide all windows", Icons.Default.Close) { hideAll() }
            Text("Only tools with a real Android implementation are shown here.", color = muted, fontSize = 9.sp)
        }
    }

    @Composable
    private fun ToolButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF1B2B49), RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = cyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(10.dp))
            Text(label, color = text, fontSize = 11.sp)
        }
    }

    private fun toggleFlashlight(current: Boolean): Boolean {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
        val id = runCatching { cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull() ?: return false
        return runCatching { cm.setTorchMode(id, !current); !current }.getOrDefault(current)
    }

    private fun openSettings(action: String) { runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

    private fun readActiveGame(context: Context): String? {
        val prefs = context.getSharedPreferences("nexos_prefs", Context.MODE_PRIVATE)
        val json = prefs.getString("nexos_sessions", null) ?: return null
        return runCatching {
            val a = org.json.JSONArray(json)
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                if (o.optLong("e", 0L) <= 0L) return o.optString("n").takeIf { it.isNotBlank() }
            }
            null
        }.getOrNull()
    }

    private fun readActiveGamePackage(context: Context): String? {
        val prefs = context.getSharedPreferences("nexos_prefs", Context.MODE_PRIVATE)
        val json = prefs.getString("nexos_sessions", null) ?: return null
        return runCatching {
            val a = org.json.JSONArray(json)
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                if (o.optLong("e", 0L) <= 0L) return o.optString("p").takeIf { it.isNotBlank() }
            }
            null
        }.getOrNull()
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
    private fun formatElapsed(ms: Long): String { val s = ms / 1000; return "%02d:%02d".format(Locale.US, s / 60, s % 60) }
    private fun cpu(s: AuraPerformanceSnapshot): String = s.systemCpuPercent?.let { "%.0f%%".format(Locale.US, it) } ?: "—"

    private inner class WindowBar(type: AuraWindowType, state: AuraWindowState, frame: FrameLayout) : FrameLayout(context) {
        init {
            setBackgroundColor(0xFF0A1830.toInt())
            val titleColor = text
            val title = android.widget.TextView(context).apply { text = type.title; setTextColor(titleColor.toArgbInt()); textSize = 12f; setPadding(dp(12), 0, 0, 0); gravity = Gravity.CENTER_VERTICAL }
            addView(title, LayoutParams(dp(190), -1))
            val min = android.widget.TextView(context).apply { text = "–"; setTextColor(cyan.toArgbInt()); textSize = 18f; gravity = Gravity.CENTER; setOnClickListener { minimize(type.name) } }
            val close = android.widget.TextView(context).apply { text = "×"; setTextColor(cyan.toArgbInt()); textSize = 18f; gravity = Gravity.CENTER; setOnClickListener { remove(type.name) } }
            addView(min, LayoutParams(dp(42), -1)); addView(close, LayoutParams(dp(42), -1))
        }
        private fun Color.toArgbInt() = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())
    }
}

private fun Color.toArgbInt(): Int = android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())
