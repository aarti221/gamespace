package com.nexos.app

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.content.ComponentName
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.util.Locale
import kotlin.math.abs

internal class FloatingWindowManager(
    private val service: OverlayService
) {
    private val context: Context = service
    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val windows = LinkedHashMap<String, ManagedWindow>()
    private var zCounter = 0
    private var launcher: ManagedWindow? = null
    private var hud: ManagedWindow? = null
    private val performance = AuraPerformanceDataProvider(context)

    fun start() {
        if (prefs.getBoolean("aura_reset_layout", false)) {
            val editor = prefs.edit()
            AuraMiniAppType.values().forEach { type ->
                editor.remove("${type.id}_x").remove("${type.id}_y").remove("${type.id}_w").remove("${type.id}_h")
            }
            editor.putBoolean("aura_reset_layout", false).apply()
        }
        createLauncher()
        createHud()
        clampAll()
    }

    fun stop() {
        windows.values.toList().forEach { remove(it.id, persist = false) }
        launcher = null
        hud = null
    }

    fun tick() {
        performance.sample()
        updateHud()
        windows.values.filter { it.state.appType == AuraMiniAppType.PERFORMANCE && !it.state.minimized }
            .forEach { refreshPerformance(it.content) }
        clampAll()
    }

    fun hideAll() {
        windows.values.toList().forEach { it.state.visible = false; it.view.visibility = View.GONE }
        launcher?.view?.visibility = View.VISIBLE
        hud?.view?.visibility = View.VISIBLE
        saveVisibility()
    }

    fun restoreAll() {
        windows.values.toList().forEach { it.state.visible = true; it.view.visibility = View.VISIBLE }
        saveVisibility()
    }

    private fun createLauncher() {
        if (launcher != null) return
        val rail = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(7), dp(5), dp(7))
            background = panelBackground(0xEE061329.toInt(), 0xFF087CFF.toInt(), 16)
        }
        val title = TextView(context).apply {
            text = "AURA"
            setTextColor(Color.rgb(0,216,255))
            textSize = 8f
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(6))
        }
        rail.addView(title, lp(-1, dp(24)))
        val entries = listOf(
            "G" to "Game controls",
            "P" to "Performance",
            "W" to "Floating windows",
            "C" to "Calculator",
            "N" to "Quick Notes",
            "M" to "Music",
            "T" to "Timer",
            "S" to "Settings"
        )
        entries.forEach { (glyph, description) ->
            val b = railButton(glyph, description) {
                when (description) {
                    "Game controls" -> open(AuraMiniAppType.TOOLS)
                    "Performance" -> open(AuraMiniAppType.PERFORMANCE)
                    "Floating windows" -> restoreAll()
                    "Calculator" -> open(AuraMiniAppType.CALCULATOR)
                    "Quick Notes" -> open(AuraMiniAppType.NOTES)
                    "Music" -> open(AuraMiniAppType.MUSIC)
                    "Timer" -> open(AuraMiniAppType.TIMER)
                    "Settings" -> context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            rail.addView(b, lp(dp(38), dp(38)))
        }
        val hide = railButton("×", "Hide all") { hideAll() }
        rail.addView(hide, lp(dp(38), dp(38)))
        val collapse = railButton("‹", "Collapse") {
            val collapsed = rail.tag as? Boolean ?: false
            if (!collapsed) {
                for (i in 0 until rail.childCount - 1) rail.getChildAt(i).visibility = View.GONE
                (it as TextView).text = "›"
                it.contentDescription = "Expand launcher"
                rail.setTag(R.id.nexos_aura_tag, true)
            } else {
                for (i in 0 until rail.childCount - 1) rail.getChildAt(i).visibility = View.VISIBLE
                (it as TextView).text = "‹"
                it.contentDescription = "Collapse launcher"
                rail.setTag(R.id.nexos_aura_tag, false)
            }
        }
        rail.addView(collapse, lp(dp(38), dp(38)))
        val params = baseParams(dp(52), dp(410)).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            x = 8
            y = 0
        }
        launcher = ManagedWindow("launcher", FloatingWindowState("launcher", AuraMiniAppType.TOOLS, 8, 0, params.width, params.height), rail, params)
        add(launcher!!)
        title.setOnTouchListener(DragListener(launcher!!))
    }

    private fun createHud() {
        if (hud != null) return
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = panelBackground(0xE807182F.toInt(), 0xFF087CFF.toInt(), 14)
        }
        val values = listOf("FPS" to "Unavailable", "CPU" to "Unavailable", "GPU" to "Unavailable", "TEMP" to "Unavailable")
        values.forEach { (label, initial) ->
            val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
            val l = TextView(context).apply { text = label; textSize = 8f; setTextColor(0xFFA9BEDB.toInt()) }
            val v = TextView(context).apply { text = initial; textSize = 10f; setTextColor(0xFFF3F7FF.toInt()); tag = "hud_$label" }
            box.addView(l); box.addView(v)
            row.addView(box, lp(dp(76), dp(34)))
        }
        val graph = TextView(context).apply {
            text = "────────"
            textSize = 9f
            setTextColor(0xFF00D8FF.toInt())
            tag = "hud_graph"
        }
        row.addView(graph, lp(dp(90), dp(34)))
        val params = baseParams(dp(390), dp(48)).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; x = 0; y = dp(12) }
        hud = ManagedWindow("hud", FloatingWindowState("hud", AuraMiniAppType.PERFORMANCE, 0, dp(12), params.width, params.height), row, params)
        add(hud!!)
        row.setOnClickListener { open(AuraMiniAppType.PERFORMANCE) }
        row.setOnTouchListener(DragListener(hud!!, clickOnUp = true))
    }

    private fun updateHud() {
        val h = hud?.view as? LinearLayout ?: return
        performance.latest().forEach { metric ->
            val id = "hud_${metric.label.uppercase(Locale.US)}"
            h.findViewWithTag<TextView>(id)?.text = if (metric.available) metric.value + metric.unit else "Unavailable"
        }
        val hist = performance.history()
        val graph = h.findViewWithTag<TextView>("hud_graph")
        if (hist.isNotEmpty()) {
            val points = hist.takeLast(8).map { it.second }
            val min = points.minOrNull() ?: 0
            val max = points.maxOrNull() ?: 1
            graph?.text = points.joinToString("") { p ->
                when {
                    max == min -> "─"
                    p < min + (max - min) / 3 -> "▁"
                    p < min + 2 * (max - min) / 3 -> "▅"
                    else -> "█"
                }
            }
        } else graph?.text = "────────"
    }

    fun open(type: AuraMiniAppType, instanceId: String = type.id) {
        val id = instanceId
        val existing = windows[id]
        if (existing != null) {
            existing.state.visible = true
            existing.state.minimized = false
            existing.content.visibility = View.VISIBLE
            existing.view.visibility = View.VISIBLE
            focus(existing)
            return
        }
        val pos = defaultPosition(type)
        val state = FloatingWindowState(
            id, type,
            prefs.getInt("${id}_x", pos.first),
            prefs.getInt("${id}_y", pos.second),
            prefs.getInt("${id}_w", dp(type.defaultWidthDp)).coerceIn(dp(type.minWidthDp), dp(type.maxWidthDp)),
            prefs.getInt("${id}_h", dp(type.defaultHeightDp)).coerceIn(dp(type.minHeightDp), dp(type.maxHeightDp))
        )
        val content = buildContent(type, state)
        val root = buildWindow(state, content)
        val params = baseParams(state.width, state.height).apply { gravity = Gravity.TOP or Gravity.START; x = state.x; y = state.y }
        val managed = ManagedWindow(id, state, root, params, content)
        windows[id] = managed
        add(managed)
        focus(managed)
    }

    private fun buildWindow(state: FloatingWindowState, content: View): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBackground(0xF20B1F3D.toInt(), 0xFF087CFF.toInt(), 16)
            elevation = dp(10).toFloat()
        }
        val title = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(4), 0)
            background = panelBackground(0xEE07182F.toInt(), 0x3300D8FF, 14)
        }
        val icon = TextView(context).apply {
            text = state.appType.title.take(1)
            textSize = 10f
            setTextColor(0xFF00D8FF.toInt())
            gravity = Gravity.CENTER
        }
        val titleText = TextView(context).apply {
            text = state.appType.title
            textSize = 11f
            setTextColor(0xFFF3F7FF.toInt())
            setPadding(dp(7), 0, 0, 0)
        }
        title.addView(icon, lp(dp(24), dp(34)))
        title.addView(titleText, LinearLayout.LayoutParams(0, dp(34), 1f))
        val min = smallButton("−") {
            val managed = managedById(state.windowId) ?: return@smallButton
            if (state.minimized) {
                state.minimized = false
                managed.params.height = state.height.coerceAtLeast(dp(state.appType.minHeightDp))
                content.visibility = View.VISIBLE
                (it as TextView).text = "−"
            } else {
                state.height = managed.params.height
                state.minimized = true
                managed.params.height = dp(40)
                content.visibility = View.GONE
                (it as TextView).text = "＋"
            }
            runCatching { wm.updateViewLayout(managed.view, managed.params) }
        }
        val max = smallButton("□") { toggleMaximize(state.windowId) }
        val close = smallButton("×") { remove(state.windowId) }
        title.addView(min, lp(dp(32), dp(34)))
        title.addView(max, lp(dp(32), dp(34)))
        title.addView(close, lp(dp(32), dp(34)))
        title.setOnTouchListener(DragListenerById(state.windowId))
        root.addView(title, lp(-1, dp(36)))
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        val resize = TextView(context).apply {
            text = "↘"
            textSize = 12f
            setTextColor(0xFF00D8FF.toInt())
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(5), 0)
            setOnTouchListener(ResizeListener(state.windowId))
        }
        root.addView(resize, lp(-1, dp(18)))
        return root
    }

    private fun buildContent(type: AuraMiniAppType, state: FloatingWindowState): View = when (type) {
        AuraMiniAppType.PERFORMANCE -> performanceContent()
        AuraMiniAppType.CALCULATOR -> calculatorContent()
        AuraMiniAppType.NOTES -> notesContent(state)
        AuraMiniAppType.MUSIC -> musicContent()
        AuraMiniAppType.TIMER -> timerContent(state)
        AuraMiniAppType.DEVICE -> deviceContent()
        AuraMiniAppType.TOOLS -> toolsContent()
    }

    private fun performanceContent(): View {
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf("FPS", "CPU", "GPU").forEach { key ->
            val gauge = AuraGaugeView(context).apply { tag = "perf_$key"; label = key }
            row.addView(gauge, lp(0, dp(92), 1f))
        }
        box.addView(row)
        val temp = TextView(context).apply { tag = "perf_thermal"; setTextColor(0xFFF3F7FF.toInt()); textSize = 11f }
        val battery = TextView(context).apply { tag = "perf_battery"; setTextColor(0xFFA9BEDB.toInt()); textSize = 11f }
        val history = TextView(context).apply { tag = "perf_history"; setTextColor(0xFF00D8FF.toInt()); textSize = 11f; setPadding(0, dp(10), 0, 0) }
        box.addView(temp); box.addView(battery); box.addView(history)
        scroll.addView(box)
        refreshPerformance(box)
        return scroll
    }

    private fun refreshPerformance(root: View) {
        val metrics = performance.latest()
        metrics.forEach { m ->
            val gauge = root.findViewWithTag<AuraGaugeView>("perf_${m.key.uppercase(Locale.US)}")
            gauge?.valueText = if (m.available) m.value + m.unit else "Unavailable"
            gauge?.invalidate()
        }
        root.findViewWithTag<TextView>("perf_thermal")?.text = metrics.firstOrNull { it.key == "thermal" }?.let { "THERMAL  •  ${it.value}  •  ${it.source}" } ?: "THERMAL  •  Unavailable"
        root.findViewWithTag<TextView>("perf_battery")?.text = metrics.firstOrNull { it.key == "battery" }?.let { "BATTERY  •  ${it.value}${it.unit}" } ?: "BATTERY  •  Unavailable"
        val hist = performance.history()
        root.findViewWithTag<TextView>("perf_history")?.text = "HISTORY  •  " + if (hist.isEmpty()) "Unavailable" else hist.takeLast(24).joinToString(" ") { it.second.toString() + "%" }
    }

    private fun calculatorContent(): View {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(7), dp(10), dp(7)) }
        val display = TextView(context).apply { text = "0"; gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL; textSize = 24f; setTextColor(0xFFF3F7FF.toInt()); setPadding(dp(8), dp(5), dp(8), dp(9)); tag = "calc_display" }
        box.addView(display, lp(-1, dp(52)))
        val keys = arrayOf(arrayOf("C","⌫","(",")"), arrayOf("7","8","9","÷"), arrayOf("4","5","6","×"), arrayOf("1","2","3","−"), arrayOf("0",".","+","="))
        keys.forEach { rowData ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            rowData.forEach { key ->
                val b = TextView(context).apply {
                    text = key; gravity = Gravity.CENTER; textSize = 16f
                    setTextColor(if (key == "=") 0xFF001321 else 0xFFF3F7FF)
                    background = panelBackground(if (key == "=") 0xFF00D8FF.toInt() else 0xCC0B1F3D.toInt(), 0x4400D8FF, 10)
                    setOnClickListener {
                        val d = display
                        when (key) {
                            "C" -> d.text = "0"
                            "⌫" -> d.text = d.text.toString().dropLast(1).ifBlank { "0" }
                            "=" -> d.text = AuraCalculatorEngine.evaluate(d.text.toString())
                            else -> d.text = if (d.text == "0" && key !in listOf(".","+","−","×","÷","(",")")) key else d.text.toString() + key
                        }
                    }
                }
                row.addView(b, lp(0, dp(48), 1f))
            }
            box.addView(row, lp(-1, dp(48)))
        }
        return box
    }

    private fun notesContent(state: FloatingWindowState): View {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(6), dp(10), dp(6)) }
        val edit = EditText(context).apply {
            tag = "notes_edit"
            setText(prefs.getString("aura_note_${state.windowId}", ""))
            setTextColor(0xFFF3F7FF.toInt())
            setHintTextColor(0xFF7089AA.toInt())
            hint = "Quick note..."
            setBackgroundColor(0x22000000)
            setSingleLine(false)
            setGravity(Gravity.TOP)
            maxLines = 12
        }
        edit.addTextChangedListener(SimpleTextWatcher { prefs.edit().putString("aura_note_${state.windowId}", it.take(4000)).apply() })
        box.addView(edit, LinearLayout.LayoutParams(-1, 0, 1f))
        val row = LinearLayout(context)
        val clear = smallButton("Clear") { edit.setText("") }
        val pin = smallButton(if (prefs.getBoolean("aura_note_pin_${state.windowId}", false)) "Pinned" else "Pin") {
            val next = !prefs.getBoolean("aura_note_pin_${state.windowId}", false)
            prefs.edit().putBoolean("aura_note_pin_${state.windowId}", next).apply()
            (it as TextView).text = if (next) "Pinned" else "Pin"
        }
        row.addView(pin, lp(0, dp(34), 1f)); row.addView(clear, lp(0, dp(34), 1f)); box.addView(row)
        return box
    }

    private fun musicContent(): View {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val title = TextView(context).apply { text = "ACTIVE MEDIA SESSION"; textSize = 10f; setTextColor(0xFF00D8FF.toInt()); gravity = Gravity.CENTER }
        val info = TextView(context).apply { textSize = 12f; setTextColor(0xFFA9BEDB.toInt()); gravity = Gravity.CENTER; setPadding(dp(5), dp(10), dp(5), dp(8)) }
        val controls = LinearLayout(context).apply { gravity = Gravity.CENTER }
        fun button(label: String, action: (MediaController) -> Unit) = smallButton(label) {
            val controller = currentMediaController() ?: return@smallButton
            action(controller)
            refreshMusic(info)
        }
        controls.addView(button("Previous") { it.transportControls.skipToPrevious() }, lp(0, dp(38), 1f))
        controls.addView(button("Play/Pause") {
            if (it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING) it.transportControls.pause()
            else it.transportControls.play()
        }, lp(0, dp(38), 1f))
        controls.addView(button("Next") { it.transportControls.skipToNext() }, lp(0, dp(38), 1f))
        box.addView(title); box.addView(info, lp(-1, dp(72))); box.addView(controls, lp(-1, dp(40)))
        val settings = smallButton("Media access settings") {
            runCatching { context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        box.addView(settings, lp(-1, dp(38)))
        refreshMusic(info)
        return box
    }

    private fun currentMediaController(): MediaController? = runCatching {
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val component = ComponentName(context, NexosMediaNotificationListener::class.java)
        manager.getActiveSessions(component).firstOrNull()
    }.getOrNull()

    private fun refreshMusic(info: TextView) {
        val controller = currentMediaController()
        val metadata = controller?.metadata
        val title = metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
        val artist = metadata?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST)
        info.text = if (controller == null) "No compatible active media session available." else
            listOfNotNull(title?.takeIf { it.isNotBlank() }, artist?.takeIf { it.isNotBlank() }).joinToString(" • ").ifBlank { "Active media session" }
    }

    private fun timerContent(state: FloatingWindowState): View {
        val id = state.windowId
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val modeCountdown = prefs.getBoolean("aura_timer_countdown_$id", false)
        val display = TextView(context).apply {
            tag = "timer_display_$id"; textSize = 28f; setTextColor(0xFF00D8FF.toInt())
            gravity = Gravity.CENTER; text = formatTimerState(id)
        }
        val modeButton = smallButton(if (modeCountdown) "Countdown" else "Stopwatch") {
            if (prefs.getBoolean("aura_timer_running_$id", false)) return@smallButton
            val next = !prefs.getBoolean("aura_timer_countdown_$id", false)
            prefs.edit().putBoolean("aura_timer_countdown_$id", next).apply()
            (it as TextView).text = if (next) "Countdown" else "Stopwatch"
            display.text = formatTimerState(id)
        }
        val presetRow = LinearLayout(context).apply { gravity = Gravity.CENTER }
        listOf(1L, 5L, 10L).forEach { minutes ->
            val b = smallButton("${minutes}m") {
                if (!prefs.getBoolean("aura_timer_running_$id", false)) {
                    prefs.edit().putLong("aura_timer_remaining_$id", minutes * 60_000L)
                        .putBoolean("aura_timer_countdown_$id", true).apply()
                    modeButton.text = "Countdown"
                    display.text = formatTimerState(id)
                }
            }
            presetRow.addView(b, lp(0, dp(32), 1f))
        }
        val controls = LinearLayout(context).apply { gravity = Gravity.CENTER }
        val start = smallButton(if (prefs.getBoolean("aura_timer_running_$id", false)) "Pause" else "Start") {
            val running = prefs.getBoolean("aura_timer_running_$id", false)
            if (running) {
                val now = System.currentTimeMillis()
                if (prefs.getBoolean("aura_timer_countdown_$id", false)) {
                    val remaining = (prefs.getLong("aura_timer_end_$id", now) - now).coerceAtLeast(0L)
                    prefs.edit().putLong("aura_timer_remaining_$id", remaining).putBoolean("aura_timer_running_$id", false).apply()
                } else {
                    val elapsed = prefs.getLong("aura_timer_elapsed_$id", 0L) + (now - prefs.getLong("aura_timer_started_$id", now)).coerceAtLeast(0L)
                    prefs.edit().putLong("aura_timer_elapsed_$id", elapsed).putBoolean("aura_timer_running_$id", false).apply()
                }
                (it as TextView).text = "Start"
            } else {
                val now = System.currentTimeMillis()
                if (prefs.getBoolean("aura_timer_countdown_$id", false)) {
                    val remaining = prefs.getLong("aura_timer_remaining_$id", 0L)
                    if (remaining > 0L) prefs.edit().putLong("aura_timer_end_$id", now + remaining).putBoolean("aura_timer_running_$id", true).apply()
                } else {
                    prefs.edit().putLong("aura_timer_started_$id", now).putBoolean("aura_timer_running_$id", true).apply()
                }
                (it as TextView).text = "Pause"
            }
        }
        val reset = smallButton("Reset") {
            prefs.edit().putBoolean("aura_timer_running_$id", false)
                .putLong("aura_timer_elapsed_$id", 0L)
                .putLong("aura_timer_remaining_$id", 0L)
                .putLong("aura_timer_end_$id", 0L).apply()
            display.text = formatTimerState(id)
            start.text = "Start"
        }
        controls.addView(start, lp(0, dp(40), 1f))
        controls.addView(reset, lp(0, dp(40), 1f))
        box.addView(modeButton, lp(-1, dp(34)))
        box.addView(display, lp(-1, dp(60)))
        box.addView(presetRow, lp(-1, dp(34)))
        box.addView(controls, lp(-1, dp(40)))
        return box
    }

    fun updateTimers() {
        windows.values.filter { it.state.appType == AuraMiniAppType.TIMER && !it.state.minimized }.forEach { w ->
            val id = w.id
            val running = prefs.getBoolean("aura_timer_running_$id", false)
            val countdown = prefs.getBoolean("aura_timer_countdown_$id", false)
            val now = System.currentTimeMillis()
            if (running && countdown) {
                val remaining = (prefs.getLong("aura_timer_end_$id", now) - now).coerceAtLeast(0L)
                prefs.edit().putLong("aura_timer_remaining_$id", remaining).apply()
                if (remaining == 0L) prefs.edit().putBoolean("aura_timer_running_$id", false).apply()
            }
            w.view.findViewWithTag<TextView>("timer_display_$id")?.text = formatTimerState(id)
        }
    }

    private fun formatTimerState(id: String): String {
        val countdown = prefs.getBoolean("aura_timer_countdown_$id", false)
        val running = prefs.getBoolean("aura_timer_running_$id", false)
        val now = System.currentTimeMillis()
        val ms = if (countdown) {
            if (running) (prefs.getLong("aura_timer_end_$id", now) - now).coerceAtLeast(0L)
            else prefs.getLong("aura_timer_remaining_$id", 0L)
        } else {
            val stored = prefs.getLong("aura_timer_elapsed_$id", 0L)
            if (running) stored + (now - prefs.getLong("aura_timer_started_$id", now)).coerceAtLeast(0L) else stored
        }
        val total = (ms / 1000L).coerceAtLeast(0L)
        return String.format(Locale.US, "%02d:%02d", total / 60L, total % 60L)
    }

    private fun deviceContent(): View {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val storage = android.os.StatFs(android.os.Environment.getDataDirectory().path)
        val battery = performance.latest().firstOrNull { it.key == "battery" }?.value ?: "Unavailable"
        val batteryIntent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val charging = when (batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)) {
            android.os.BatteryManager.BATTERY_STATUS_CHARGING, android.os.BatteryManager.BATTERY_STATUS_FULL -> "Charging"
            else -> "Not charging"
        }
        val usedRam = (mi.totalMem - mi.availMem).coerceAtLeast(0L)
        listOf(
            "MODEL" to "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
            "ANDROID" to android.os.Build.VERSION.RELEASE,
            "RAM TOTAL" to formatBytes(mi.totalMem),
            "RAM AVAILABLE" to formatBytes(mi.availMem),
            "RAM USED" to formatBytes(usedRam),
            "STORAGE TOTAL" to formatBytes(storage.totalBytes),
            "STORAGE AVAILABLE" to formatBytes(storage.availableBytes),
            "BATTERY" to "$battery% • $charging"
        ).forEach { (a,b) ->
            val t = TextView(context).apply { text = "$a  •  $b"; textSize = 10f; setTextColor(0xFFF3F7FF.toInt()); setPadding(0, dp(4), 0, dp(4)) }
            box.addView(t)
        }
        return ScrollView(context).apply { addView(box) }
    }

    private fun toolsContent(): View {
        val box = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(8)) }
        val row1 = LinearLayout(context)
        row1.addView(toolButton("Screenshot") { requestProjection("nexos.REQUEST_SCREENSHOT") }, lp(0, dp(48), 1f))
        row1.addView(toolButton("Record") { requestProjection("nexos.REQUEST_RECORD") }, lp(0, dp(48), 1f))
        box.addView(row1)
        box.addView(toolButton("Stop recording") {
            val i = Intent(context, OverlayService::class.java).apply { action = OverlayService.ACTION_STOP_RECORD }
            context.startService(i)
        }, lp(-1, dp(40)))
        val row2 = LinearLayout(context)
        row2.addView(toolButton("Brightness settings") { openBrightness() }, lp(0, dp(48), 1f))
        row2.addView(toolButton("Flashlight") { toggleFlashlight() }, lp(0, dp(48), 1f))
        box.addView(row2)
        val brightness = SeekBar(context).apply {
            max = 255
            progress = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser && Settings.System.canWrite(context)) {
                        runCatching { Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(1, 255)) }
                    }
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
        }
        box.addView(brightness, lp(-1, dp(36)))
        val status = TextView(context).apply { text = "Screenshot/recording require MediaProjection consent. Brightness slider requires Android WRITE_SETTINGS access."; textSize = 9f; setTextColor(0xFF7089AA.toInt()); setPadding(dp(4), dp(7), dp(4), 0) }
        box.addView(status)
        return box
    }

    private fun requestProjection(action: String) {
        val i = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("nexos_projection_action", action)
        }
        context.startActivity(i)
    }

    private fun openBrightness() {
        runCatching {
            if (Settings.System.canWrite(context)) {
                context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    private var flashlight = false
    private fun toggleFlashlight() {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager ?: return
        val id = runCatching { cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull() ?: return
        flashlight = !flashlight
        runCatching { cm.setTorchMode(id, flashlight) }.onFailure { flashlight = false }
    }

    private fun add(w: ManagedWindow) {
        windows[w.id] = w
        runCatching { wm.addView(w.view, w.params) }.onFailure { windows.remove(w.id) }
        w.state.visible = true
    }

    private fun remove(id: String, persist: Boolean = true) {
        val w = windows.remove(id) ?: return
        runCatching { wm.removeView(w.view) }
        if (persist && id != "launcher" && id != "hud") saveState(w.state)
    }

    private fun focus(w: ManagedWindow) {
        zCounter++
        w.state.zIndex = zCounter
        w.state.focused = true
        windows.values.filter { it !== w }.forEach { it.state.focused = false }
        // Re-adding is the most portable way to bring an application-overlay window to front.
        runCatching {
            wm.removeView(w.view)
            wm.addView(w.view, w.params)
        }
    }

    private fun toggleMaximize(id: String) {
        val w = managedById(id) ?: return
        val metrics = context.resources.displayMetrics
        if (!w.state.maximized) {
            w.state.maximized = true
            w.params.width = (metrics.widthPixels * 0.82f).toInt()
            w.params.height = (metrics.heightPixels * 0.78f).toInt()
            w.params.x = ((metrics.widthPixels - w.params.width) / 2).coerceAtLeast(0)
            w.params.y = ((metrics.heightPixels - w.params.height) / 2).coerceAtLeast(0)
        } else {
            w.state.maximized = false
            w.params.width = dp(w.state.appType.defaultWidthDp)
            w.params.height = dp(w.state.appType.defaultHeightDp)
            w.params.x = w.state.x
            w.params.y = w.state.y
        }
        w.state.width = w.params.width
        w.state.height = w.params.height
        runCatching { wm.updateViewLayout(w.view, w.params) }
    }

    private fun clampAll() {
        val metrics = context.resources.displayMetrics
        windows.values.forEach { w ->
            if (w.id == "launcher" || w.id == "hud") return@forEach
            val maxX = (metrics.widthPixels - w.params.width).coerceAtLeast(0)
            val maxY = (metrics.heightPixels - w.params.height).coerceAtLeast(0)
            w.params.x = w.params.x.coerceIn(0, maxX)
            w.params.y = w.params.y.coerceIn(0, maxY)
            w.state.x = w.params.x; w.state.y = w.params.y
            runCatching { wm.updateViewLayout(w.view, w.params) }
        }
    }

    private fun saveState(s: FloatingWindowState) {
        prefs.edit().putInt("${s.windowId}_x", s.x).putInt("${s.windowId}_y", s.y)
            .putInt("${s.windowId}_w", s.width).putInt("${s.windowId}_h", s.height).apply()
    }

    private fun saveVisibility() { prefs.edit().putBoolean("aura_hidden_all", windows.values.any { !it.state.visible }).apply() }

    private fun managedById(id: String) = windows[id]

    private fun defaultPosition(type: AuraMiniAppType): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        val w = dp(type.defaultWidthDp); val h = dp(type.defaultHeightDp)
        val x = when (type) {
            AuraMiniAppType.PERFORMANCE -> dp(64)
            AuraMiniAppType.MUSIC -> (dm.widthPixels - w) / 2
            AuraMiniAppType.CALCULATOR -> dm.widthPixels - w - dp(16)
            AuraMiniAppType.NOTES -> dp(70)
            AuraMiniAppType.TIMER -> dm.widthPixels - w - dp(30)
            AuraMiniAppType.DEVICE -> dp(70)
            AuraMiniAppType.TOOLS -> dm.widthPixels - w - dp(24)
        }
        val y = when (type) {
            AuraMiniAppType.PERFORMANCE -> dp(80)
            AuraMiniAppType.MUSIC -> dp(80)
            AuraMiniAppType.CALCULATOR -> dp(85)
            AuraMiniAppType.NOTES -> dm.heightPixels / 3
            AuraMiniAppType.TIMER -> dm.heightPixels / 3
            AuraMiniAppType.DEVICE -> dm.heightPixels - h - dp(32)
            AuraMiniAppType.TOOLS -> dm.heightPixels - h - dp(32)
        }
        return x.coerceAtLeast(0) to y.coerceAtLeast(dp(55))
    }

    private fun baseParams(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        android.graphics.PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START; softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE }

    private fun railButton(text: String, description: String, action: (View) -> Unit) =
        TextView(context).apply {
            this.text = text
            contentDescription = description
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(0xFFF3F7FF.toInt())
            background = panelBackground(0xCC0B1F3D.toInt(), 0x4400D8FF, 10)
            setOnClickListener(action)
        }

    private fun toolButton(text: String, action: () -> Unit) =
        TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 10f
            setTextColor(0xFFF3F7FF.toInt())
            background = panelBackground(0xCC0B1F3D.toInt(), 0x4400D8FF, 10)
            setOnClickListener { action() }
        }

    private fun smallButton(text: String, action: (View) -> Unit) =
        TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 10f
            setTextColor(0xFF00D8FF.toInt())
            setOnClickListener { action(this) }
        }

    private fun panelBackground(fill: Int, stroke: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            val opacity = prefs.getFloat("aura_opacity", 0.92f).coerceIn(0.35f, 1f)
            val baseAlpha = (Color.alpha(fill) * opacity).toInt().coerceIn(0, 255)
            val effectiveFill = (fill and 0x00FFFFFF) or (baseAlpha shl 24)
            val effectiveStroke = if (prefs.getBoolean("aura_reduce_glow", false)) (stroke and 0x00FFFFFF) or (0x99 shl 24) else stroke
            setColor(effectiveFill)
            setStroke(dp(1), effectiveStroke)
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun lp(w: Int, h: Int, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight)

    private fun dp(v: Int) = (v * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    private fun formatBytes(bytes: Long) = when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f GB", bytes / 1073741824.0)
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.0f MB", bytes / 1048576.0)
        else -> "${bytes / 1024L} KB"
    }
    private fun formatTime(ms: Long): String {
        val total = (ms / 1000L).toInt().coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
    }

    private inner class DragListener(private val w: ManagedWindow, private val clickOnUp: Boolean = false) : View.OnTouchListener {
        private var downX = 0f; private var downY = 0f; private var sx = 0; private var sy = 0; private var moved = false
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; sx = w.params.x; sy = w.params.y; moved = false; return true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt(); val dy = (e.rawY - downY).toInt()
                    if (abs(dx)+abs(dy) > dp(5)) moved = true
                    if (moved) move(w, sx + dx, sy + dy)
                    return true
                }
                MotionEvent.ACTION_UP -> { if (!moved && clickOnUp) open(AuraMiniAppType.PERFORMANCE); return true }
            }
            return false
        }
    }

    private inner class DragListenerById(private val id: String) : View.OnTouchListener {
        private var downX = 0f; private var downY = 0f; private var sx = 0; private var sy = 0; private var moved = false
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val w = managedById(id) ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX=e.rawX; downY=e.rawY; sx=w.params.x; sy=w.params.y; moved=false; focus(w); return true }
                MotionEvent.ACTION_MOVE -> { val dx=(e.rawX-downX).toInt(); val dy=(e.rawY-downY).toInt(); if(abs(dx)+abs(dy)>dp(5)) moved=true; if(moved) move(w,sx+dx,sy+dy); return true }
                MotionEvent.ACTION_UP -> return true
            }
            return false
        }
    }

    private inner class ResizeListener(private val id: String) : View.OnTouchListener {
        private var downX=0f; private var downY=0f; private var sw=0; private var sh=0
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val w=managedById(id) ?: return false
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{downX=e.rawX;downY=e.rawY;sw=w.params.width;sh=w.params.height;focus(w);return true}
                MotionEvent.ACTION_MOVE->{val nw=(sw+(e.rawX-downX)).toInt().coerceIn(dp(w.state.appType.minWidthDp),dp(w.state.appType.maxWidthDp));val nh=(sh+(e.rawY-downY)).toInt().coerceIn(dp(w.state.appType.minHeightDp),dp(w.state.appType.maxHeightDp));w.params.width=nw;w.params.height=nh;w.state.width=nw;w.state.height=nh;runCatching{wm.updateViewLayout(w.view,w.params)};return true}
            }
            return true
        }
    }

    private fun move(w: ManagedWindow, x: Int, y: Int) {
        val dm=context.resources.displayMetrics
        w.params.x=x.coerceIn(0,(dm.widthPixels-w.params.width).coerceAtLeast(0))
        w.params.y=y.coerceIn(0,(dm.heightPixels-w.params.height).coerceAtLeast(0))
        w.state.x=w.params.x; w.state.y=w.params.y; w.state.lastUpdated=System.currentTimeMillis()
        runCatching { wm.updateViewLayout(w.view,w.params) }
        saveState(w.state)
    }

    private data class ManagedWindow(
        val id: String,
        val state: FloatingWindowState,
        val view: LinearLayout,
        val params: WindowManager.LayoutParams,
        val content: View = view
    )
}

private class AuraGaugeView(context: Context) : View(context) {
    var label: String = ""
    var valueText: String = "Unavailable"
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = (minOf(width, height) / 2f - 12f).coerceAtLeast(10f)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 6f
        paint.color = android.graphics.Color.argb(70, 0, 165, 255)
        canvas.drawCircle(cx, cy, radius, paint)
        paint.color = android.graphics.Color.rgb(0, 216, 255)
        val sweep = if (valueText == "Unavailable") 35f else 220f
        canvas.drawArc(cx - radius, cy - radius, cx + radius, cy + radius, -90f, sweep, false, paint)
        paint.style = android.graphics.Paint.Style.FILL
        paint.textAlign = android.graphics.Paint.Align.CENTER
        paint.color = android.graphics.Color.rgb(169, 190, 219)
        paint.textSize = 10f
        canvas.drawText(label, cx, cy + radius + 2f, paint)
        paint.color = android.graphics.Color.rgb(243, 247, 255)
        paint.textSize = if (valueText.length > 10) 8f else 11f
        canvas.drawText(valueText, cx, cy + 4f, paint)
    }
}

private class SimpleTextWatcher(private val onChange: (String) -> Unit) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { onChange(s?.toString() ?: "") }
    override fun afterTextChanged(s: android.text.Editable?) = Unit
}

private const val PREFS = "nexos_prefs"
