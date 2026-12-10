package com.nexos.app

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.DisplayMetrics
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Navy = Color(0xFF070914)
private val Panel = Color(0xFF111629)
private val Panel2 = Color(0xFF1A2038)
private val Blue = Color(0xFF5577FF)
private val Cyan = Color(0xFF54E5E8)
private val Muted = Color(0xFF9AA8C4)
private val White = Color(0xFFF4F6FF)
private val Amber = Color(0xFFFFC66D)
private val Violet = Color(0xFF9B7BFF)

private const val PREFS_NAME = "nexos_prefs"
private const val KEY_MODE = "mode"
private const val KEY_LIBRARY = "library"
private const val KEY_HAPTICS = "haptics"
private const val KEY_REDUCED_MOTION = "reduced_motion"
private const val KEY_SESSIONS = "nexos_sessions"
private const val KEY_SHIZUKU_CONSENT = "shizuku_consent"
private const val KEY_GAME_PROFILES = "nexos_game_profiles"
private const val KEY_ACTION_HISTORY = "nexos_action_history"
private const val KEY_AUTO_PROFILE_PACKAGES = "nexos_auto_profile_packages"
private const val KEY_DISMISSED_RECOMMENDATIONS = "nexos_dismissed_recommendations"
private const val KEY_THERMAL_GUARD = "nexos_thermal_guard"
private const val KEY_THERMAL_AUTO_EXIT = "nexos_thermal_auto_exit"
private const val KEY_UNIVERSAL_OPTIMIZATION_RESULT = "universal_optimization_result"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexosApp() }
    }
}

private enum class Page(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Default.Dashboard),
    Library("Library", Icons.Default.SportsEsports),
    Performance("Monitor", Icons.Default.ShowChart),
    Optimizer("Optimizer", Icons.Default.Tune),
    Settings("Settings", Icons.Default.Settings),
    Shizuku("Shizuku", Icons.Default.Shield),
    Dashboard("Dashboard", Icons.Default.Bolt),
    Analytics("Sessions", Icons.Default.Insights),
    Aura("AURA", Icons.Default.Tune)
}

private data class GameItem(
    val name: String,
    val packageName: String,
    val icon: android.graphics.drawable.Drawable? = null
)

private data class GameEntry(
    val packageName: String,
    val name: String,
    val addedAt: Long,
    val favorite: Boolean,
    val isGame: Boolean,
    val removed: Boolean
)

internal data class GameSession(
    val packageName: String,
    val gameName: String,
    val startedAt: Long,
    val endedAt: Long?,
    val profileName: String? = null,
    val startBatteryPercent: Int? = null,
    val endBatteryPercent: Int? = null,
    val startThermalStatus: Int? = null,
    val endThermalStatus: Int? = null
)

@Composable
private fun NexosApp() {
    var page by remember { mutableStateOf(Page.Home) }
    var mode by remember { mutableStateOf("Balanced") }
    var selectedGame by remember { mutableStateOf<GameItem?>(null) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var library by remember { mutableStateOf<List<GameEntry>>(loadEntries(context)) }
    var scanning by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableStateOf(0) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var sessions by remember { mutableStateOf<List<GameSession>>(loadSessions(context)) }
    var activeSession by remember { mutableStateOf<GameSession?>(sessions.firstOrNull { it.endedAt == null }) }
    var shizukuState by remember { mutableStateOf(ShizukuManager(context).refresh()) }
    var shizukuRefreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) { mode = modeDefault(context) }
    LaunchedEffect(library) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_LIBRARY, serializeLibrary(library)).apply()
    }
    LaunchedEffect(sessions) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_SESSIONS, serializeSessions(sessions)).apply()
    }
    LaunchedEffect(shizukuRefreshKey) {
        shizukuState = ShizukuManager(context).refresh()
    }
    LaunchedEffect(refreshKey) {
        scanning = true
        scanError = null
        try {
            val discovered = withContext(Dispatchers.IO) { scanLaunchableApps(context) }
            library = reconcileLibrary(discovered, library)
        } catch (e: Exception) {
            scanError = e.localizedMessage ?: "Unable to scan applications"
        }
        scanning = false
    }

    BackHandler(enabled = selectedGame != null) { selectedGame = null }

    val startSession: (String, String) -> Unit = { packageName, gameName ->
        val current = activeSession
        if (current?.packageName != packageName) {
            val now = System.currentTimeMillis()
            if (current != null) UniversalGamingGuardService.stop(context, restore = true)
            val closeMarkers = if (current != null) readSessionMarkers(context) else null
            val closed = if (current != null) sessions.map {
                if (it.startedAt == current.startedAt && it.packageName == current.packageName && it.endedAt == null) {
                    it.copy(
                        endedAt = maxOf(now, current.startedAt),
                        endBatteryPercent = closeMarkers?.first,
                        endThermalStatus = closeMarkers?.second
                    )
                } else it
            } else sessions
            val markers = readSessionMarkers(context)
            val session = GameSession(
                packageName, gameName, now, null,
                profileName = loadGameProfile(context, packageName),
                startBatteryPercent = markers.first,
                startThermalStatus = markers.second
            )
            sessions = listOf(session) + closed
            activeSession = session
        }
    }
    val endSession: () -> Unit = {
        val current = activeSession
        if (current != null) {
            activeSession = null
            UniversalGamingGuardService.stop(context, restore = true)
            val endedAt = maxOf(System.currentTimeMillis(), current.startedAt)
            val markers = readSessionMarkers(context)
            sessions = sessions.map {
                if (it.startedAt == current.startedAt && it.packageName == current.packageName && it.endedAt == null)
                    it.copy(endedAt = endedAt, endBatteryPercent = markers.first, endThermalStatus = markers.second)
                else it
            }
        }
    }

    val refreshShizuku: () -> Unit = { shizukuRefreshKey += 1 }

    var showLaunch by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(if (prefs.getBoolean(KEY_REDUCED_MOTION, false)) 650L else 1900L)
        showLaunch = false
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue, secondary = Cyan, background = Navy,
            surface = Panel, onPrimary = White, onBackground = White,
            onSurface = White
        )
    ) {
        Box(Modifier.fillMaxSize().background(Navy)) {
        Scaffold(
            containerColor = Navy,
            bottomBar = {
                NavigationBar(
                    containerColor = Color(0xFF0B1426),
                    contentColor = White
                ) {
                    listOf(Page.Home, Page.Library, Page.Analytics, Page.Aura, Page.Settings).forEach { item ->
                        NavigationBarItem(
                            selected = page == item,
                            onClick = { page = item },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Cyan,
                                selectedTextColor = Cyan,
                                indicatorColor = Blue.copy(alpha = .18f),
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        ) { padding ->
            AnimatedContent(
                targetState = page,
                label = "page",
                modifier = Modifier.padding(padding)
            ) { target ->
                when (target) {
                    Page.Home -> HomeScreen(mode, sessions, activeSession, startSession, endSession, shizukuState) { page = it }
                    Page.Library -> LibraryScreen(
                        library = library,
                        scanning = scanning,
                        error = scanError,
                        selectedGame = selectedGame,
                        onRefresh = { refreshKey += 1 },
                        onGameClick = { game -> selectedGame = game },
                        onBackFromDetails = { selectedGame = null },
                        onLaunch = { packageName -> launchApp(context, packageName) },
                        onToggleFavorite = { packageName ->
                            library = library.map { if (it.packageName == packageName) it.copy(favorite = !it.favorite) else it }
                        },
                        onToggleGame = { packageName ->
                            library = library.map { if (it.packageName == packageName) it.copy(isGame = !it.isGame) else it }
                        },
                        onRemove = { packageName ->
                            library = library.filter { it.packageName != packageName }
                        },
                        onStartSession = startSession,
                        onEndSession = endSession
                    )
                    Page.Performance -> MonitorScreen()
                    Page.Optimizer -> OptimizerScreen(mode) { next ->
                        mode = NexosProfileRules.validate(next)
                        prefs.edit().putString(KEY_MODE, mode).apply()
                    }
                    Page.Settings -> SettingsScreen(mode, prefs, shizukuState) { next ->
                        mode = NexosProfileRules.validate(next)
                        prefs.edit().putString(KEY_MODE, mode).apply()
                    }
                    Page.Shizuku -> ShizukuScreen(shizukuState, refreshShizuku)
                    Page.Analytics -> AnalyticsScreen(sessions = sessions, activeSession = activeSession)
                    Page.Aura -> AuraFloatScreen()
                    Page.Dashboard -> DashboardScreen(
                        library = library,
                        selectedGame = selectedGame,
                        mode = mode,
                        shizuku = shizukuState,
                        activeSession = activeSession,
                        onSelectGame = { game -> selectedGame = game },
                        onLaunch = { packageName -> launchApp(context, packageName) },
                        onMode = { next ->
                            mode = NexosProfileRules.validate(next)
                            prefs.edit().putString(KEY_MODE, mode).apply()
                            val changedAt = System.currentTimeMillis()
                            recordAction(context, OptimizationAction(
                                id = changedAt, timestamp = changedAt, gamePackage = "", gameName = "Device",
                                profile = mode, description = "User selected the default Nexos profile '$mode' from Gaming Control Center. Preference only; no Android system settings changed.",
                                applied = false
                            ))
                        },
                        onStartSession = startSession,
                        onEndSession = endSession,
                        onToggleFavorite = { packageName ->
                            library = library.map { if (it.packageName == packageName) it.copy(favorite = !it.favorite) else it }
                        },
                        onNavigate = { target -> page = target }
                    )
                }
            }
        }
        if (showLaunch) NexosLaunchScreen()
        }
    }
}

@Composable
private fun NexosLaunchScreen() {
    var reveal by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { reveal = true }
    val scale by animateFloatAsState(if (reveal) 1f else .72f, label = "nexos-logo-scale")
    val alpha by animateFloatAsState(if (reveal) 1f else 0f, label = "nexos-logo-alpha")
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF20234B), Navy))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(112.dp).clip(RoundedCornerShape(34.dp)).background(Brush.linearGradient(listOf(Cyan, Blue, Violet))).padding(3.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(31.dp)).background(Navy), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = Cyan, modifier = Modifier.size((58 * scale).dp))
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("N E X O S", color = White.copy(alpha = alpha), fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
            Spacer(Modifier.height(8.dp))
            Text("CONTROL THE GAME. COMMAND THE DEVICE.", color = Cyan.copy(alpha = alpha), fontSize = 9.sp, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(28.dp))
            Text("2.0.0  •  BETA PREVIEW", color = Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
        }
    }
}

@Composable
private fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1730), Navy, Navy)))
            .systemBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        content = content
    )
}

@Composable
private fun Header(kicker: String, title: String, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(kicker.uppercase(Locale.getDefault()), color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text(title, color = White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        }
        trailing?.invoke()
    }
}

@Composable
private fun SurfaceCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Panel2, Panel)))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun SessionsSection(
    sessions: List<GameSession>,
    activeSession: GameSession?,
    endSession: () -> Unit
) {
    val now = System.currentTimeMillis()
    val activeElapsedMs = activeSession?.let { (now - it.startedAt).coerceAtLeast(0L) } ?: 0L
    val endedMs = sessions.sumOf { s -> (s.endedAt ?: 0L) - s.startedAt }.let { if (it > 0) it else 0L }
    val totalMs = endedMs + activeElapsedMs
    val recentSessions = sessions.sortedByDescending { it.startedAt }.take(5)

    Spacer(Modifier.height(14.dp))
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("GAMING SESSIONS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        if (activeSession != null) {
            Text("ACTIVE • ${activeSession.gameName}", color = White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Elapsed ${formatDuration(activeElapsedMs)}", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = endSession) { Text("End session", color = Amber) }
        } else {
            Text("No active gaming session.", color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text("RECENT SESSIONS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        if (recentSessions.isEmpty()) {
            Text("No sessions recorded yet.", color = Muted, fontSize = 12.sp)
        } else {
            recentSessions.forEach { s ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.gameName, color = White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.packageName, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(formatDuration((s.endedAt ?: s.startedAt) - s.startedAt), color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("TOTAL RECORDED GAMING TIME ${formatDuration(totalMs)}", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
    }
}

@Composable
private fun HomeScreen(
    mode: String,
    sessions: List<GameSession>,
    activeSession: GameSession?,
    startSession: (String, String) -> Unit,
    endSession: () -> Unit,
    shizuku: ShizukuState,
    onNavigate: (Page) -> Unit
) {
    val stats = rememberDeviceStats()
    val context = LocalContext.current
    val overlayGranted = android.provider.Settings.canDrawOverlays(context)
    ScreenColumn {
        Header("NEXOS // AURA FLOAT", "Game center") {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(Blue.copy(.4f), Cyan.copy(.14f)))), Alignment.Center) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = Cyan, modifier = Modifier.size(27.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("REAL FEATURES ONLY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(6.dp))
            Text("NEXOS focuses on controls Android can actually deliver.", color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("No fake FPS, no placebo boost buttons and no UI for unsupported system tweaks.", color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                HomeAction("Games", Icons.Default.SportsEsports, Modifier.weight(1f)) { onNavigate(Page.Library) }
                HomeAction("AURA FLOAT", Icons.Default.Tune, Modifier.weight(1f)) { onNavigate(Page.Aura) }
            }
        }
        Spacer(Modifier.height(15.dp))
        activeSession?.let { active ->
            SurfaceCard(Modifier.fillMaxWidth()) {
                Text("ACTIVE GAME", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(5.dp))
                Text(active.gameName, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(formatDuration((System.currentTimeMillis() - active.startedAt).coerceAtLeast(0L)), color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = endSession) { Text("End session", color = Amber) }
            }
            Spacer(Modifier.height(15.dp))
        }
        Text("LIVE DEVICE", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MetricTile("RAM USED", stats.ram, Icons.Default.Memory, Modifier.weight(1f))
            MetricTile("BATTERY", stats.battery, Icons.Default.BatteryStd, Modifier.weight(1f))
        }
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MetricTile("BATTERY TEMP", stats.temperature, Icons.Default.DeviceThermostat, Modifier.weight(1f))
            MetricTile("DISPLAY", stats.refresh, Icons.Default.DisplaySettings, Modifier.weight(1f))
        }
        Spacer(Modifier.height(15.dp))
        LiveMonitoringCard(activeSession, shizuku) { onNavigate(Page.Performance) }
        Spacer(Modifier.height(15.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("WHAT NEXOS CAN VERIFY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Overlay", if (overlayGranted) "Permission ready" else "Permission required")
            StatusLine("Game FPS", "Unavailable without a supported game/OEM source")
            StatusLine("GPU utilization", "Unavailable through universal public APIs")
            StatusLine("Optimization", "Guided controls only; no hidden system tweaks")
            Spacer(Modifier.height(7.dp))
            Text("The difference is intentional: unsupported features are not presented as working.", color = Muted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(15.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("SESSION HISTORY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(6.dp))
            Text("${sessions.size} recorded sessions", color = White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Open Sessions for detailed play history and durations.", color = Muted, fontSize = 10.sp)
            TextButton(onClick = { onNavigate(Page.Analytics) }) { Text("Open sessions", color = Cyan) }
        }
    }
}

@Composable
private fun LiveMonitoringCard(activeSession: GameSession?, shizuku: ShizukuState, onOpenMonitor: () -> Unit) {
    val context = LocalContext.current
    val monitor = remember { RealtimeMonitor.shared(context) }
    var snapshot by remember { mutableStateOf(RealtimeMonitor.unavailable()) }
    LaunchedEffect(activeSession?.packageName, shizuku.available) {
        while (true) {
            snapshot = withContext(Dispatchers.IO) { monitor.sample(activeSession?.packageName, shizuku.available) }
            delay(1000)
        }
    }
    SurfaceCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("REAL-TIME MONITORING", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Text(if (activeSession != null) "Live device + game telemetry" else "Live device telemetry", color = Muted, fontSize = 10.sp)
            }
            TextButton(onClick = onOpenMonitor) { Text("Details", color = Cyan) }
        }
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiveMetric("CPU", RealtimeMonitor.formatPercent(snapshot.cpuUtilizationPercent), Icons.Default.Memory, Modifier.weight(1f))
            LiveMetric("RAM", snapshot.ramUsedBytes?.let { used -> snapshot.ramTotalBytes?.let { total -> "${formatBytes(used)} / ${formatBytes(total)}" } } ?: "Unavailable", Icons.Default.Memory, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiveMetric("FPS", snapshot.fps?.let { "%.0f".format(Locale.US, it) } ?: "Unavailable", Icons.Default.ShowChart, Modifier.weight(1f))
            LiveMetric("TEMP", snapshot.batteryTemperatureC?.let { "%.1f°C".format(Locale.US, it) } ?: "Unavailable", Icons.Default.DeviceThermostat, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiveMetric("THERMAL", snapshot.thermalLabel, Icons.Default.Thermostat, Modifier.weight(1f))
            LiveMetric("REFRESH", snapshot.refreshRateHz?.let { "%.1f Hz".format(Locale.US, it) } ?: "Unavailable", Icons.Default.DisplaySettings, Modifier.weight(1f))
        }
        if (snapshot.fps != null) {
            Spacer(Modifier.height(6.dp))
            Text("Frame time ${"%.1f ms".format(Locale.US, snapshot.frameTimeMs ?: 0f)} • ${snapshot.fpsSource ?: "verified source"}", color = Muted, fontSize = 9.sp)
        } else {
            Spacer(Modifier.height(6.dp))
            Text("FPS appears only when NEXOS has a verified real FPS source. No estimate is shown.", color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun LiveMetric(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(13.dp)).background(Color.White.copy(alpha = 0.035f)).padding(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(value, color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HomeAction(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(15.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF26365C), Color(0xFF17233D))))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = Cyan, modifier = Modifier.size(23.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private data class DeviceStats(val ram: String, val battery: String, val temperature: String, val refresh: String)

private enum class MetricState { AVAILABLE, LIMITED, UNSUPPORTED, PERMISSION_REQUIRED }

private data class MetricInfo(
    val key: String,
    val label: String,
    val state: MetricState,
    val value: String,
    val reason: String? = null
)

private data class MetricSample(val metric: String, val value: String, val timestamp: Long)

private fun collectMetrics(context: Context): List<MetricInfo> {
    val stats = readStats(context)
    val thermal = readThermalState(context)
    val storage = readStorageBytes(context)
    val displayInfo = readDisplayInfo(context)
    val processMemory = readProcessMemory(context)
    val cpuUtilization = runCatching { RealtimeMonitor.shared(context).sample().cpuUtilizationPercent }.getOrNull()
    return listOf(
        MetricInfo("memory", "Memory usage", MetricState.AVAILABLE, stats.ram, null),
        MetricInfo("process_memory", "App process memory", if (processMemory != null) MetricState.AVAILABLE else MetricState.UNSUPPORTED, processMemory ?: "Unavailable", if (processMemory != null) null else "Per-process memory is not available from the framework in this build."),
        MetricInfo("cpu_info", "CPU information", MetricState.LIMITED, "Not sampled", "Public Android APIs expose limited CPU detail in this build."),
        MetricInfo(
            "cpu_utilization",
            "CPU utilization",
            if (cpuUtilization != null) MetricState.AVAILABLE else MetricState.LIMITED,
            RealtimeMonitor.formatPercent(cpuUtilization),
            if (cpuUtilization != null) null else "CPU utilization needs two consecutive samples and readable /proc/stat on this device; no estimate is substituted."
        ),
        MetricInfo("refresh_rate", "Display refresh rate", MetricState.AVAILABLE, stats.refresh, null),
        MetricInfo("thermal", "Thermal status", MetricState.AVAILABLE, thermal.third, null),
        MetricInfo("battery", "Battery status", MetricState.AVAILABLE, stats.battery, null),
        MetricInfo("storage", "Storage information", MetricState.AVAILABLE, if (storage == null) "Unavailable" else formatBytes(storage.first), if (storage == null) "Unavailable storage source" else null),
        MetricInfo("gpu", "GPU information", MetricState.UNSUPPORTED, "Unavailable", "No universal public GPU API is available to ordinary applications."),
        MetricInfo("fps", "Game FPS", MetricState.PERMISSION_REQUIRED, "Unavailable", "No reliable FPS source is permitted without game-mode or performance access.")
    )
}

private fun readProcessMemory(context: Context): String? {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val info = am.getProcessMemoryInfo(intArrayOf(android.os.Process.myPid()))?.firstOrNull()
    val pss = info?.totalPss
    return if (pss != null && pss > 0) "${pss / 1024} MB" else null
}

@Composable
private fun ShizukuScreen(
    shizuku: ShizukuState,
    onRefresh: () -> Unit
) {
    ScreenColumn {
        Header("Optional capability", "Shizuku")
        Spacer(Modifier.height(14.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("SHIZUKU STATUS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Shizuku app installed", if (shizuku.installed) "Yes" else "No")
            StatusLine("NEXOS connection", if (shizuku.connected) "Verified" else "Unavailable")
            StatusLine("Connection verified", if (shizuku.connected) "Yes" else "No")
            StatusLine("Privileged operations", if (shizuku.available) "Enabled" else "Disabled")
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("CAPABILITY STATUS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "NEXOS uses a permission-verified Shizuku bridge. Only explicitly supported, reversible operations are executed; unsupported device commands are reported instead of being faked.",
                color = Muted,
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("CONNECTION DIAGNOSTICS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            shizuku.diagnostics.forEach { diagnostic ->
                val separator = diagnostic.indexOf(":")
                if (separator >= 0) StatusLine(diagnostic.substring(0, separator), diagnostic.substring(separator + 1).trim())
                else Text(diagnostic, color = Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Check status")
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "NEXOS continues to work normally without Shizuku. Universal Gaming Profile activates its privileged optimization layer only after Shizuku is actually connected and authorized.",
            color = Muted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun rememberDeviceStats(): DeviceStats {
    val context = LocalContext.current
    var stats by remember { mutableStateOf(readStats(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(5000)
            stats = withContext(Dispatchers.IO) { readStats(context) }
        }
    }
    return stats
}

private fun readStats(context: Context): DeviceStats {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    val used = (mi.totalMem - mi.availMem).coerceAtLeast(0)
    val ram = "${used / 1024 / 1024} / ${mi.totalMem / 1024 / 1024} MB"
    val batteryIntent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val battery = if (level >= 0 && scale > 0) "${level * 100 / scale}%" else "Unavailable"
    val tenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
    val temp = if (tenths >= 0) String.format(Locale.US, "%.1f°C", tenths / 10f) else "Unavailable"
    val display = if (Build.VERSION.SDK_INT >= 30) context.display else (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
    val hz = display?.refreshRate ?: 0f
    return DeviceStats(ram, battery, temp, if (hz > 0) "${hz.toInt()} Hz" else "Unavailable")
}


@Composable
private fun MetricTile(title: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    SurfaceCard(modifier) {
        Icon(icon, null, tint = Cyan, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(12.dp))
        Text(value, color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(title, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(value, color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun FilterPill(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) Blue.copy(alpha = 0.25f) else Panel2)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Cyan else Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun LibraryScreen(
    library: List<GameEntry>,
    scanning: Boolean,
    error: String?,
    selectedGame: GameItem?,
    onRefresh: () -> Unit,
    onGameClick: (GameItem) -> Unit,
    onBackFromDetails: () -> Unit,
    onLaunch: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleGame: (String) -> Unit,
    onRemove: (String) -> Unit,
    onStartSession: (String, String) -> Unit,
    onEndSession: () -> Unit
) {
    var filter by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }
    var sortBy by remember { mutableStateOf("name") }

    val visible: List<GameEntry> = library
        .filter { !it.removed }
        .filter { entry ->
            when (filter) {
                "games" -> entry.isGame
                "favorites" -> entry.favorite
                else -> true
            }
        }
        .filter { entry -> entry.name.contains(query.trim(), ignoreCase = true) }
        .let { list ->
            if (sortBy == "recent") list.sortedByDescending { it.addedAt } else list.sortedBy { it.name.lowercase(Locale.getDefault()) }
        }

    val currentGame = selectedGame
    if (currentGame != null) {
        GameDetailsScreen(
            game = currentGame,
            entry = library.firstOrNull { it.packageName == currentGame.packageName },
            onBack = onBackFromDetails,
            onLaunch = onLaunch,
            onToggleFavorite = onToggleFavorite,
            onToggleGame = onToggleGame,
            onRemove = onRemove,
            onStartSession = onStartSession,
            onEndSession = onEndSession
        )
    } else {
        val trackedCount = library.count { entry -> !entry.removed }
        ScreenColumn {
            Header("Your collection", "Game Library") {
                Text("${trackedCount} APPS", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search installed apps…", color = Muted) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Blue, unfocusedBorderColor = Panel2,
                    focusedTextColor = White, unfocusedTextColor = White,
                    cursorColor = Cyan
                )
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill(selected = filter == "all", label = "All apps", onClick = { filter = "all" })
                FilterPill(selected = filter == "games", label = "My games", onClick = { filter = "games" })
                FilterPill(selected = filter == "favorites", label = "Favorites", onClick = { filter = "favorites" })
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill(selected = sortBy == "name", label = "Name", onClick = { sortBy = "name" })
                FilterPill(selected = sortBy == "recent", label = "Recently added", onClick = { sortBy = "recent" })
            }
            Spacer(Modifier.height(8.dp))
            Text("LAUNCHABLE APPS • GAME CLASSIFICATION IS USER-VERIFIED", color = Muted, fontSize = 9.sp, letterSpacing = .7.sp)
            Spacer(Modifier.height(8.dp))
            when {
                scanning -> Box(Modifier.fillMaxWidth().height(220.dp), Alignment.Center) { CircularProgressIndicator(color = Cyan) }
                error != null -> Box(Modifier.fillMaxWidth().height(220.dp), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.SportsEsports, null, tint = Muted, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(error ?: "", color = Amber, fontSize = 12.sp)
                        TextButton(onClick = onRefresh) { Text("Refresh library", color = Cyan) }
                    }
                }
                visible.isEmpty() -> Box(Modifier.fillMaxWidth().height(220.dp), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.SportsEsports, null, tint = Muted, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(if (query.isBlank()) "No launchable apps found" else "No matches", color = White, fontSize = 15.sp)
                        Text("Try refreshing or changing your search.", color = Muted, fontSize = 12.sp)
                        TextButton(onClick = onRefresh) { Text("Refresh library", color = Cyan) }
                    }
                }
                else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    for (entry in visible) {
                        LibraryRow(
                            entry = entry,
                            onClick = { onGameClick(GameItem(entry.name, entry.packageName)) },
                            onLaunch = { onLaunch(entry.packageName) },
                            onToggleFavorite = onToggleFavorite,
                            onToggleGame = onToggleGame
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(
    entry: GameEntry,
    onClick: () -> Unit,
    onLaunch: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleGame: (String) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
            .background(Panel).clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Panel2), Alignment.Center) {
            Text(entry.name.take(1).uppercase(), color = Cyan, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.name, color = White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.packageName, color = Muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { onToggleFavorite(entry.packageName) }) {
            Icon(
                imageVector = if (entry.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (entry.favorite) "Remove from favorites" else "Add to favorites",
                tint = if (entry.favorite) Amber else Muted
            )
        }
        IconButton(onClick = onLaunch) {
            Icon(Icons.Default.PlayArrow, "Launch ${entry.name}", tint = Cyan)
        }
    }
}

private fun isGameAutoProfileEnabled(context: Context, packageName: String): Boolean =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getStringSet(KEY_AUTO_PROFILE_PACKAGES, emptySet())
        ?.contains(packageName) == true

private fun setGameAutoProfileEnabled(context: Context, packageName: String, enabled: Boolean) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val packages = prefs.getStringSet(KEY_AUTO_PROFILE_PACKAGES, emptySet())?.toMutableSet() ?: mutableSetOf()
    if (enabled) packages.add(packageName) else packages.remove(packageName)
    prefs.edit().putStringSet(KEY_AUTO_PROFILE_PACKAGES, packages).apply()
}

private fun readGameAutomationSignals(context: Context): GameAutomationSignals {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memory = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
    val battery = readBatteryStatus(context)
    val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching { (context.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus }.getOrNull()
    } else null
    return GameAutomationSignals(
        batteryPercent = battery.first.takeIf { it in 0..100 },
        charging = battery.second,
        lowMemory = memory.lowMemory,
        thermalStatus = thermal
    )
}

@Composable
private fun GameDetailsScreen(
    game: GameItem,
    entry: GameEntry?,
    onBack: () -> Unit,
    onLaunch: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleGame: (String) -> Unit,
    onRemove: (String) -> Unit,
    onStartSession: (String, String) -> Unit,
    onEndSession: () -> Unit
) {
    val context = LocalContext.current
    var gameProfile by remember { mutableStateOf(loadGameProfile(context, game.packageName)) }
    var autoProfileEnabled by remember { mutableStateOf(isGameAutoProfileEnabled(context, game.packageName)) }
    var automationNote by remember { mutableStateOf<String?>(null) }
    ScreenColumn {
        Header("Game details", game.name) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = White) }
        }
        Spacer(Modifier.height(20.dp))
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(26.dp)).background(Panel2), Alignment.Center) {
            Text(game.name.take(1).uppercase(), color = Cyan, fontWeight = FontWeight.Bold, fontSize = 36.sp)
        }
        Spacer(Modifier.height(16.dp))
        Text(game.name, color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        Text(game.packageName, color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(18.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("LIBRARY ENTRY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Status", "Installed and launchable")
            StatusLine("Added", formatDate(entry?.addedAt ?: 0L))
            StatusLine("Classification", if (entry?.isGame == true) "User classified as game" else "Not classified")
            StatusLine("Favorite", if (entry?.favorite == true) "Yes" else "No")
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("PER-GAME PROFILE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Assigned profile", gameProfile)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OPTIMIZATION_PROFILES.forEach { profile ->
                    val selectable = profile.status == MetricState.AVAILABLE
                    FilterPill(
                        selected = gameProfile == profile.name,
                        label = profile.name,
                        onClick = {
                            if (selectable) {
                                setGameProfile(context, game.packageName, profile.name)
                                gameProfile = profile.name
                                val changedAt = System.currentTimeMillis()
                                recordAction(context, OptimizationAction(
                                    id = changedAt, timestamp = changedAt, gamePackage = game.packageName,
                                    gameName = game.name, profile = profile.name,
                                    description = "User selected the per-game Nexos profile '${profile.name}'. Preference only; no Android system settings changed.",
                                    applied = false
                                ))
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            val profileInfo = OPTIMIZATION_PROFILES.firstOrNull { it.name == gameProfile } ?: OPTIMIZATION_PROFILES.first()
            Text(profileInfo.description, color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("LAUNCH-TIME PROFILE AUTOMATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Spacer(Modifier.height(6.dp))
            Text("When enabled, Nexos checks Android-reported battery, memory and thermal signals when you launch this game, then updates this game's saved Nexos profile. It does not change Android system settings.", color = Muted, fontSize = 11.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (autoProfileEnabled) "Automation enabled" else "Automation disabled", color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("Per-game opt-in · reversible", color = Muted, fontSize = 10.sp)
                }
                Switch(checked = autoProfileEnabled, onCheckedChange = { enabled ->
                    setGameAutoProfileEnabled(context, game.packageName, enabled)
                    autoProfileEnabled = enabled
                    automationNote = if (enabled) "Profile will be reviewed automatically at the next launch." else "Automatic profile selection is off for this game."
                }, colors = SwitchDefaults.colors(checkedThumbColor = Cyan, checkedTrackColor = Blue))
            }
            automationNote?.let { Text(it, color = Cyan, fontSize = 10.sp) }
            Text("Rules: severe thermal pressure → Standard; low memory or low battery → Balanced; otherwise keep the current game profile. Missing signals never trigger a guessed change.", color = Muted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = {
            if (isGameAutoProfileEnabled(context, game.packageName)) {
                val current = loadGameProfile(context, game.packageName)
                val decision = GameAutomationEngine.recommend(readGameAutomationSignals(context), current)
                if (decision.profile != current) {
                    setGameProfile(context, game.packageName, decision.profile)
                    gameProfile = decision.profile
                }
                automationNote = "Launch check: ${decision.profile}. ${decision.reason}"
                recordAction(context, OptimizationAction(
                    id = System.currentTimeMillis(), timestamp = System.currentTimeMillis(),
                    gamePackage = game.packageName, gameName = game.name, profile = decision.profile,
                    description = "Launch-time profile rule: ${decision.reason} Saved Nexos preference only; no Android system settings changed.",
                    applied = false
                ))
            }
            val profile = loadGameProfile(context, game.packageName)
            recordAction(
                context,
                OptimizationAction(
                    id = System.currentTimeMillis(),
                    timestamp = System.currentTimeMillis(),
                    gamePackage = game.packageName,
                    gameName = game.name,
                    profile = profile,
                    description = "Launched ${game.name}; read saved profile '$profile'. Preference only; no system settings changed.",
                    applied = false
                )
            )
            val launchIntent = context.packageManager.getLaunchIntentForPackage(game.packageName)
            if (launchIntent != null) {
                onStartSession(game.packageName, game.name)
                onLaunch(game.packageName)
                automationNote = "${game.name} launched. Nexos is tracking this session; end it from Home, Dashboard or Insights when you finish."
            } else {
                automationNote = "Android could not find a launch activity for this app. No session was started."
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Launch & track session")
        }
        Spacer(Modifier.height(10.dp))
        Button(onClick = { onStartSession(game.packageName, game.name) }, modifier = Modifier.fillMaxWidth()) {
            Text("Start session")
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = { onEndSession() }) {
            Text("End session", color = Amber)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = { onRemove(game.packageName) }) {
            Text("Remove from library", color = Amber)
        }
    }
}

private fun formatDate(timestamp: Long): String {
    if (timestamp <= 0L) return "Unknown"
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestamp))
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).toInt()
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    val mm = String.format(Locale.US, "%02d", minutes)
    val ss = String.format(Locale.US, "%02d", seconds)
    return if (hours > 0) "${hours}:${mm}:${ss}" else "${minutes}:${ss}"
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "Unavailable"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.size - 1) {
        value /= 1024.0
        unit += 1
    }
    return String.format(Locale.US, "%.1f %s", value, units[unit])
}

private fun readBatteryStatus(context: Context): Pair<Int, Boolean?> {
    val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = when (status) {
        BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL -> true
        BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> false
        else -> null
    }
    val levelPercent = if (level >= 0 && scale > 0) (level * 100 / scale).toInt() else -1
    return Pair(levelPercent, charging)
}

private fun readThermalState(context: Context): Triple<Boolean, Int, String> {
    if (Build.VERSION.SDK_INT < 30) return Triple(false, -1, "Unavailable")
    val statusCode = runCatching {
        context.getSystemService(PowerManager::class.java)?.currentThermalStatus
    }.getOrNull() ?: return Triple(false, -1, "Unavailable")
    val statusLabel = when (statusCode) {
        PowerManager.THERMAL_STATUS_NONE -> "Not throttled"
        PowerManager.THERMAL_STATUS_LIGHT -> "Light throttling"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate throttling"
        PowerManager.THERMAL_STATUS_SEVERE -> "Severe throttling"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical throttling"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency shutdown"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown required"
        else -> "Unavailable"
    }
    return Triple(statusCode in PowerManager.THERMAL_STATUS_NONE..PowerManager.THERMAL_STATUS_SHUTDOWN, statusCode, statusLabel)
}

private fun readStorageBytes(context: Context): Pair<Long, Long>? {
    return runCatching {
        val storageDir = context.getExternalFilesDir(null) ?: context.cacheDir
        val statFs = android.os.StatFs(storageDir.path)
        val blockSize = statFs.blockSizeLong
        val totalBytes = blockSize * statFs.blockCountLong
        val availableBytes = blockSize * statFs.availableBlocksLong
        availableBytes to totalBytes
    }.getOrNull()
}

private fun readDisplayInfo(context: Context): Triple<Int, Int, Float>? {
    return runCatching {
        val display = if (Build.VERSION.SDK_INT >= 30) {
            context.display
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
        }
        if (display == null) return@runCatching null
        val displayMetrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(displayMetrics)
        val refreshRate = display.refreshRate.takeIf { it.isFinite() && it > 0f } ?: return@runCatching null
        Triple(displayMetrics.widthPixels, displayMetrics.heightPixels, refreshRate)
    }.getOrNull()
}

private fun loadEntries(context: Context): List<GameEntry> {
    val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_LIBRARY, null) ?: return emptyList()
    return try {
        val array = JSONArray(json)
        val result = mutableListOf<GameEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result.add(
                GameEntry(
                    packageName = obj.optString("p"),
                    name = obj.optString("n"),
                    addedAt = obj.optLong("a", 0L),
                    favorite = obj.optBoolean("f", false),
                    isGame = obj.optBoolean("g", false),
                    removed = obj.optBoolean("r", false)
                )
            )
        }
        result
    } catch (e: Exception) {
        emptyList()
    }
}

private fun serializeLibrary(entries: List<GameEntry>): String {
    val array = JSONArray()
    for (e in entries) {
        val obj = JSONObject()
        obj.put("p", e.packageName)
        obj.put("n", e.name)
        obj.put("a", e.addedAt)
        obj.put("f", e.favorite)
        obj.put("g", e.isGame)
        obj.put("r", e.removed)
        array.put(obj)
    }
    return array.toString()
}

private fun reconcileLibrary(discovered: List<GameItem>, entries: List<GameEntry>): List<GameEntry> {
    val result = mutableListOf<GameEntry>()
    for (item in discovered) {
        val existing = entries.firstOrNull { it.packageName == item.packageName }
        result.add(
            GameEntry(
                packageName = item.packageName,
                name = item.name,
                addedAt = existing?.addedAt ?: System.currentTimeMillis(),
                favorite = existing?.favorite ?: false,
                isGame = existing?.isGame ?: false,
                removed = existing?.removed ?: false
            )
        )
    }
    // Entries whose app is no longer installed are dropped (stale handling).
    return result
}

private fun loadSessions(context: Context): List<GameSession> {
    val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SESSIONS, null) ?: return emptyList()
    return try {
        val array = JSONArray(json)
        val result = mutableListOf<GameSession>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result.add(
                GameSession(
                    packageName = obj.optString("p"),
                    gameName = obj.optString("n"),
                    startedAt = obj.optLong("a", 0L),
                    endedAt = obj.optLong("e", 0L).takeIf { it > 0L },
                    profileName = obj.optString("profile").takeIf { it.isNotBlank() && it != "null" },
                    startBatteryPercent = obj.optInt("sb", -1).takeIf { it in 0..100 },
                    endBatteryPercent = obj.optInt("eb", -1).takeIf { it in 0..100 },
                    startThermalStatus = obj.optInt("st", -1).takeIf { it >= 0 },
                    endThermalStatus = obj.optInt("et", -1).takeIf { it >= 0 }
                )
            )
        }
        SessionRecovery.normalize(result)
    } catch (e: Exception) {
        emptyList()
    }
}

private fun serializeSessions(sessions: List<GameSession>): String {
    val array = JSONArray()
    for (s in sessions) {
        val obj = JSONObject()
        obj.put("p", s.packageName)
        obj.put("n", s.gameName)
        obj.put("a", s.startedAt)
        obj.put("e", s.endedAt ?: 0L)
        s.profileName?.let { obj.put("profile", it) }
        s.startBatteryPercent?.let { obj.put("sb", it) }
        s.endBatteryPercent?.let { obj.put("eb", it) }
        s.startThermalStatus?.let { obj.put("st", it) }
        s.endThermalStatus?.let { obj.put("et", it) }
        array.put(obj)
    }
    return array.toString()
}

private fun readSessionMarkers(context: Context): Pair<Int?, Int?> {
    val app = context.applicationContext
    val battery = runCatching {
        app.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val batteryPercent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null
    val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) runCatching {
        (app.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus
    }.getOrNull() else null
    return batteryPercent to thermal
}

private fun scanLaunchableApps(context: Context): List<GameItem> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = if (Build.VERSION.SDK_INT >= 33) {
        pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, 0)
    }
    return resolved.mapNotNull { info ->
        val ai = info.activityInfo?.applicationInfo ?: return@mapNotNull null
        if (ai.packageName == context.packageName) return@mapNotNull null
        GameItem(info.loadLabel(pm).toString(), ai.packageName, info.loadIcon(pm))
    }.distinctBy { it.packageName }.sortedBy { it.name.lowercase(Locale.getDefault()) }
}

private fun launchApp(context: Context, packageName: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Beta 18: bring AURA FLOAT online before the game so the turbo intro and
        // collapsed NEXOS Game Manager handle are ready as the game appears.
        if (android.provider.Settings.canDrawOverlays(context)) {
            runCatching {
                val serviceIntent = Intent(context, OverlayService::class.java)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(serviceIntent)
                else context.startService(serviceIntent)
            }
            Handler(Looper.getMainLooper()).postDelayed({
                runCatching { context.startActivity(intent) }
            }, 180L)
        } else {
            context.startActivity(intent)
        }
    }
}

private fun openAndroidSettings(context: Context, action: String) {
    val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching {
        if (intent.resolveActivity(context.packageManager) != null) context.startActivity(intent)
    }
}

@Composable
private fun MonitorScreen() {
    val context = LocalContext.current
    val stats = rememberDeviceStats()
    val thermal = readThermalState(context)
    val storage = readStorageBytes(context)
    val displayInfo = readDisplayInfo(context)
    var monitoring by remember { mutableStateOf(false) }
    var metrics by remember { mutableStateOf<List<MetricInfo>>(emptyList()) }
    var sampleHistory by remember { mutableStateOf<List<MetricSample>>(emptyList()) }
    var diagnosticsRefresh by remember { mutableIntStateOf(0) }
    val intelligence = remember(diagnosticsRefresh) { DeviceIntelligence.collect(context) }
    val diagnostics = remember(diagnosticsRefresh) {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        val batteryInfo = readBatteryStatus(context)
        val thermalInfo = readThermalState(context)
        val storageInfo = readStorageBytes(context)
        val displaySnapshot = readDisplayInfo(context)
        DeviceDiagnostics.evaluate(
            DiagnosticInput(
                batteryPercent = batteryInfo.first.takeIf { it in 0..100 },
                charging = batteryInfo.second,
                availableMemoryBytes = memoryInfo.availMem,
                lowMemory = memoryInfo.lowMemory,
                thermalStatus = thermalInfo.second.takeIf { thermalInfo.first },
                thermalSupported = thermalInfo.first,
                availableStorageBytes = storageInfo?.first,
                totalStorageBytes = storageInfo?.second,
                refreshRateHz = displaySnapshot?.third
            )
        )
    }

    LaunchedEffect(monitoring) {
        if (!monitoring) return@LaunchedEffect
        while (true) {
            val snapshot = withContext(Dispatchers.IO) { collectMetrics(context) }
            metrics = snapshot
            sampleHistory = sampleHistory + snapshot.filter { it.state == MetricState.AVAILABLE }.map { MetricSample(it.label, it.value, System.currentTimeMillis()) }
            kotlinx.coroutines.delay(2000)
        }
    }

    ScreenColumn {
        Header("System telemetry", "Performance")
        Spacer(Modifier.height(14.dp))
        LiveMonitoringCard(null, ShizukuManager(context).refresh()) { }
        Spacer(Modifier.height(14.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("DEVICE OVERVIEW", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Android version", "Android ${Build.VERSION.RELEASE}  •  API ${Build.VERSION.SDK_INT}")
            StatusLine("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
            StatusLine("Manufacturer", Build.MANUFACTURER ?: "Unavailable")
            StatusLine("Model", Build.MODEL ?: "Unavailable")
            StatusLine("Memory used / total", stats.ram)
            StatusLine("Battery level", stats.battery)
            StatusLine("Battery temperature", stats.temperature)
            StatusLine("Total physical RAM", intelligence.totalRamBytes?.let(::formatBytes) ?: "Unavailable")
            StatusLine("Memory pressure threshold", intelligence.memoryThresholdBytes?.let(::formatBytes) ?: "Unavailable")
            StatusLine("Battery charging", when (intelligence.charging) { true -> "Charging / full"; false -> "Not charging"; null -> "Unavailable" })
            StatusLine("Battery temperature", intelligence.batteryTemperatureC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Unavailable")
            StatusLine("Available RAM", intelligence.availableRamBytes?.let(::formatBytes) ?: "Unavailable")
            StatusLine("App-accessible storage free / total", if (intelligence.storageAvailableBytes != null && intelligence.storageTotalBytes != null) "${formatBytes(intelligence.storageAvailableBytes)} / ${formatBytes(intelligence.storageTotalBytes)}" else "Unavailable")
            StatusLine("Screen resolution", if (intelligence.screenWidthPx != null && intelligence.screenHeightPx != null) "${intelligence.screenWidthPx} × ${intelligence.screenHeightPx}" else "Unavailable")
            StatusLine("Current refresh rate", intelligence.refreshRateHz?.let { String.format(Locale.US, "%.1f Hz", it) } ?: "Unavailable")
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("MEMORY INFORMATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Memory used / total", stats.ram)
            StatusLine("Available memory", intelligence.availableRamBytes?.let(::formatBytes) ?: "Unavailable")
            StatusLine("Total physical RAM", intelligence.totalRamBytes?.let(::formatBytes) ?: "Unavailable")
            StatusLine("Low-memory pressure", when (intelligence.lowMemory) { true -> "Reported by Android"; false -> "Not reported"; null -> "Unavailable" })
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("BATTERY STATUS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Battery level", stats.battery)
            StatusLine("Charging", when (readBatteryStatus(context).second) { true -> "Charging"; false -> "Not charging"; null -> "Unavailable" })
            StatusLine("Battery temperature", stats.temperature)
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("THERMAL INTELLIGENCE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Thermal status", if (thermal.first) thermal.third else "Unavailable")
            StatusLine("Thermal capability", if (thermal.first) "Available" else "Unavailable")
            if (thermal.first) {
                when (thermal.second) {
                    PowerManager.THERMAL_STATUS_SEVERE -> StatusLine("Guidance", "Severe thermal throttling: reduce CPU/GPU load and stop sustained benchmarking.")
                    PowerManager.THERMAL_STATUS_CRITICAL -> StatusLine("Guidance", "Critical thermal state: stop sustained gaming workloads immediately.")
                    PowerManager.THERMAL_STATUS_EMERGENCY -> StatusLine("Guidance", "Emergency thermal shutdown imminent: stop gaming sessions immediately.")
                    PowerManager.THERMAL_STATUS_MODERATE -> StatusLine("Guidance", "Moderate thermal throttling: avoid further sustained load.")
                    PowerManager.THERMAL_STATUS_LIGHT -> StatusLine("Guidance", "Light thermal throttling: keep sustained load low.")
                    PowerManager.THERMAL_STATUS_NONE -> StatusLine("Guidance", "No thermal throttling detected by Android.")
                    else -> StatusLine("Guidance", "No thermal action required by Android.")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("DISPLAY INFORMATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            val displayInfo = readDisplayInfo(context)
            StatusLine("Resolution", if (displayInfo == null) "Unavailable" else "${displayInfo.first} x ${displayInfo.second}")
            StatusLine("Refresh rate", if (displayInfo == null) "Unavailable" else "${displayInfo.third} Hz")
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("STORAGE INFORMATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            val storage = readStorageBytes(context)
            StatusLine("Available storage", if (storage == null) "Unavailable" else formatBytes(storage.first))
            StatusLine("Total storage", if (storage == null) "Unavailable" else formatBytes(storage.second))
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("DEVICE DIAGNOSTICS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text("Read-only checks from Android-reported signals", color = Muted, fontSize = 10.sp)
                }
                TextButton(onClick = { diagnosticsRefresh++ }) { Text("Recheck", color = Cyan) }
            }
            Spacer(Modifier.height(8.dp))
            diagnostics.forEach { finding ->
                val tint = when (finding.severity) {
                    DiagnosticSeverity.GOOD -> Cyan
                    DiagnosticSeverity.INFO -> Blue
                    DiagnosticSeverity.WARNING -> Amber
                    DiagnosticSeverity.CRITICAL -> Color(0xFFFF7777)
                    DiagnosticSeverity.UNKNOWN -> Muted
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(finding.title, color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(finding.detail, color = Muted, fontSize = 10.sp)
                    }
                    Text(finding.status, color = tint, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("GUIDED ANDROID CONTROLS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text("These shortcuts open Android settings. Nexos does not silently change system settings.", color = Muted, fontSize = 10.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { openAndroidSettings(context, android.provider.Settings.ACTION_DISPLAY_SETTINGS) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open display settings")
            }
            OutlinedButton(onClick = { openAndroidSettings(context, android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open battery saver settings")
            }
            OutlinedButton(onClick = { openAndroidSettings(context, android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open storage settings")
            }
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("METRIC AVAILABILITY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("CPU utilization", "Not sampled in this build")
            StatusLine("GPU utilization / frequency", "Unavailable")
            StatusLine("Game FPS", "Unavailable")
            StatusLine("Frame pacing / jank", "Not integrated")
        }
        Spacer(Modifier.height(16.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ShowChart, null, tint = Cyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (monitoring) "MONITORING ACTIVE" else "MONITORING STOPPED", color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { monitoring = !monitoring }, modifier = Modifier.fillMaxWidth()) {
                Text(if (monitoring) "Stop monitoring" else "Start monitoring")
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { metrics = collectMetrics(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("Refresh metrics")
            }
        }
        Spacer(Modifier.height(12.dp))
        metrics.forEach { metric ->
            MetricCard(metric)
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("RECENT SAMPLES", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            sampleHistory.take(10).forEach { sample ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(sample.metric, color = White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Text(sample.value, color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("NEXOS draws telemetry only from real Android/device sources. Unsupported metrics remain unavailable rather than being simulated.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun MetricCard(metric: MetricInfo) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(metric.label, color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(metric.value, color = Cyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Text(metric.state.name, color = when (metric.state) {
                MetricState.AVAILABLE -> Cyan
                MetricState.LIMITED -> Amber
                MetricState.UNSUPPORTED -> Muted
                MetricState.PERMISSION_REQUIRED -> Amber
            }, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        if (metric.reason != null) {
            Text("Reason: ${metric.reason}", color = Muted, fontSize = 10.sp)
        }
    }
}

private data class OptimizationProfile(
    val name: String,
    val description: String,
    val intendedUse: String,
    val supportedActions: List<String>,
    val compatibilityRequirements: List<String>,
    val expectedTradeoffs: List<String>,
    val status: MetricState
)

private data class OptimizationAction(
    val id: Long,
    val timestamp: Long,
    val gamePackage: String,
    val gameName: String,
    val profile: String,
    val description: String,
    val applied: Boolean
)

private val OPTIMIZATION_PROFILES: List<OptimizationProfile> = listOf(
    OptimizationProfile(
        name = "Standard",
        description = "Normal Android behavior. No privileged changes.",
        intendedUse = "Everyday use, baseline and troubleshooting.",
        supportedActions = listOf("Select profile preference (reversible)", "No system changes"),
        compatibilityRequirements = listOf("Any Android 8.0+ device"),
        expectedTradeoffs = listOf("No performance change"),
        status = MetricState.AVAILABLE
    ),
    OptimizationProfile(
        name = "Balanced",
        description = "Recommended everyday gaming profile. Monitoring only in this build.",
        intendedUse = "Everyday gaming with no sustained power trade-offs.",
        supportedActions = listOf("Select profile preference (reversible)", "No system changes"),
        compatibilityRequirements = listOf("Any Android 8.0+ device"),
        expectedTradeoffs = listOf("No performance change"),
        status = MetricState.AVAILABLE
    ),
    OptimizationProfile(
        name = "Performance",
        description = "Prioritizes visibility of device telemetry. No clock or thermal changes.",
        intendedUse = "Sustained gaming when you want richer monitoring.",
        supportedActions = listOf("Select profile preference (reversible)", "No system changes"),
        compatibilityRequirements = listOf("Any Android 8.0+ device"),
        expectedTradeoffs = listOf("No system-level performance change in this build"),
        status = MetricState.LIMITED
    ),
    OptimizationProfile(
        name = "Extreme",
        description = "Reserved for verified device-specific operations; currently unavailable.",
        intendedUse = "Not for use in this build.",
        supportedActions = listOf("None in this build"),
        compatibilityRequirements = listOf("Safety-gated; requires reviewed, reversible, permission-approved operations"),
        expectedTradeoffs = listOf("Not applicable"),
        status = MetricState.UNSUPPORTED
    )
)

private fun loadGameProfiles(context: Context): Map<String, String> {
    val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_GAME_PROFILES, null) ?: return emptyMap()
    return try {
        val obj = JSONObject(json)
        val result = mutableMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            result[key] = NexosProfileRules.validate(obj.optString(key, "Balanced"))
        }
        result
    } catch (e: Exception) {
        emptyMap()
    }
}

private fun serializeGameProfiles(map: Map<String, String>): String {
    val obj = JSONObject()
    for ((key, value) in map) obj.put(key, value)
    return obj.toString()
}

private fun loadGameProfile(context: Context, packageName: String): String {
    val profiles = loadGameProfiles(context)
    return NexosProfileRules.validate(profiles[packageName], modeDefault(context))
}

private fun modeDefault(context: Context): String {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val stored = prefs.getString(KEY_MODE, "Balanced")
    return NexosProfileRules.validate(stored).also { if (it != stored) prefs.edit().putString(KEY_MODE, it).apply() }
}

private fun setGameProfile(context: Context, packageName: String, profile: String) {
    val profiles = loadGameProfiles(context).toMutableMap()
    profiles[packageName] = NexosProfileRules.validate(profile)
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_GAME_PROFILES, serializeGameProfiles(profiles)).apply()
}

private fun loadActionHistory(context: Context): List<OptimizationAction> {
    val json = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_ACTION_HISTORY, null) ?: return emptyList()
    return try {
        val array = JSONArray(json)
        val result = mutableListOf<OptimizationAction>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result.add(
                OptimizationAction(
                    id = obj.optLong("id", 0L),
                    timestamp = obj.optLong("t", 0L),
                    gamePackage = obj.optString("p"),
                    gameName = obj.optString("n"),
                    profile = obj.optString("profile"),
                    description = obj.optString("d"),
                    applied = obj.optBoolean("applied", false)
                )
            )
        }
        result
    } catch (e: Exception) {
        emptyList()
    }
}

private fun serializeActionHistory(history: List<OptimizationAction>): String {
    val array = JSONArray()
    for (a in history) {
        val obj = JSONObject()
        obj.put("id", a.id)
        obj.put("t", a.timestamp)
        obj.put("p", a.gamePackage)
        obj.put("n", a.gameName)
        obj.put("profile", a.profile)
        obj.put("d", a.description)
        obj.put("applied", a.applied)
        array.put(obj)
    }
    return array.toString()
}

private fun recordAction(context: Context, action: OptimizationAction) {
    val history = loadActionHistory(context)
    val updated = listOf(action) + history
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_ACTION_HISTORY, serializeActionHistory(updated.take(50))).apply()
}

private fun clearActionHistory(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_ACTION_HISTORY, serializeActionHistory(emptyList())).apply()
}

@Composable
private fun OptimizerScreen(mode: String, onMode: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var actionHistory by remember { mutableStateOf(loadActionHistory(context)) }
    var dismissedRecommendationKeys by remember {
        mutableStateOf(prefs.getStringSet(KEY_DISMISSED_RECOMMENDATIONS, emptySet()).orEmpty().toSet())
    }
    var refreshSignals by remember { mutableIntStateOf(0) }
    val signals = remember(refreshSignals) {
        val snapshot = DeviceIntelligence.collect(context)
        OptimizationSignals(
            batteryPercent = snapshot.batteryPercent,
            isCharging = snapshot.charging,
            availableMemoryBytes = snapshot.availableRamBytes,
            lowMemory = snapshot.lowMemory,
            thermalStatus = snapshot.thermalStatus,
            thermalStatusSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        )
    }
    val recommendation = remember(signals) { OptimizationAdvisor.recommend(signals) }

    ScreenColumn {
        Header("Device-aware control", "Smart Optimizer")
        Text("Nexos evaluates Android-reported device conditions and explains a suggested profile. Nothing is applied automatically.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))

        if (recommendation.dismissalKey() !in dismissedRecommendationKeys) SurfaceCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("INTELLIGENCE RECOMMENDATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(recommendation.title, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Text(recommendation.severity, color = if (recommendation.severity == "HIGH") Amber else Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text(recommendation.reason, color = Muted, fontSize = 12.sp)
            Text("CONFIDENCE · ${recommendation.confidence}", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Text("EXPECTED BENEFIT · ${recommendation.expectedBenefit}", color = Muted, fontSize = 10.sp)
            Spacer(Modifier.height(10.dp))
            recommendation.actions.forEach { Text("• $it", color = White, fontSize = 11.sp) }
            Spacer(Modifier.height(12.dp))
            Text("Suggested saved profile: ${recommendation.profile}", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Button(
                onClick = {
                    onMode(recommendation.profile)
                    val stamp = System.currentTimeMillis()
                    recordAction(context, OptimizationAction(
                        id = stamp, timestamp = stamp, gamePackage = "", gameName = "Device",
                        profile = recommendation.profile,
                        description = "User accepted recommendation: ${recommendation.title}. Saved profile preference only; no Android system setting was changed.",
                        applied = false
                    ))
                    actionHistory = loadActionHistory(context)
                    val acceptedKeys = (dismissedRecommendationKeys + recommendation.dismissalKey()).take(50).toSet()
                    dismissedRecommendationKeys = acceptedKeys
                    prefs.edit().putStringSet(KEY_DISMISSED_RECOMMENDATIONS, acceptedKeys).apply()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Use recommendation") }
            Text("This saves a Nexos preference only. It does not change CPU/GPU clocks, thermal limits, refresh rate, background processes, or Android power mode.", color = Muted, fontSize = 10.sp)
            TextButton(onClick = {
                val updated = (dismissedRecommendationKeys + recommendation.dismissalKey()).take(50).toSet()
                dismissedRecommendationKeys = updated
                prefs.edit().putStringSet(KEY_DISMISSED_RECOMMENDATIONS, updated).apply()
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Dismiss until device conditions change", color = Muted)
            }
        }

        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DEVICE SIGNALS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { refreshSignals++ }) { Text("Refresh") }
            }
            StatusLine("Battery", signals.batteryPercent?.let { "$it%" } ?: "Unavailable")
            StatusLine("Charging", when (signals.isCharging) { true -> "Yes"; false -> "No"; null -> "Unavailable" })
            StatusLine("Available memory", signals.availableMemoryBytes?.let { formatInsightBytes(it) } ?: "Unavailable")
            StatusLine("Low-memory signal", when (signals.lowMemory) { true -> "Reported by Android"; false -> "Not reported"; null -> "Unavailable" })
            val thermalText = when (signals.thermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Normal"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
                else -> if (signals.thermalStatusSupported) "Unavailable" else "Unsupported on this Android version"
            }
            StatusLine("Thermal status", thermalText)
        }

        Spacer(Modifier.height(12.dp))
        Text("PROFILE PREFERENCES", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        OPTIMIZATION_PROFILES.forEach { profile ->
            val selected = mode == profile.name
            val selectable = profile.status == MetricState.AVAILABLE || profile.status == MetricState.LIMITED
            SurfaceCard(Modifier.fillMaxWidth().padding(bottom = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(profile.name, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(profile.description, color = Muted, fontSize = 11.sp)
                        Text("${profile.status.name} · preference only", color = if (selectable) Cyan else Amber, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    RadioButton(selected = selected, onClick = {
                        if (selectable) {
                            onMode(profile.name)
                            val changedAt = System.currentTimeMillis()
                            recordAction(context, OptimizationAction(
                                id = changedAt, timestamp = changedAt, gamePackage = "", gameName = "Device",
                                profile = profile.name, description = "User selected the default Nexos profile '${profile.name}'. Preference only; no Android system settings changed.",
                                applied = false
                            ))
                            actionHistory = loadActionHistory(context)
                        }
                    }, enabled = selectable,
                        colors = RadioButtonDefaults.colors(selectedColor = Cyan, unselectedColor = Muted))
                }
            }
        }
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("SAFETY GUARANTEES", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            Text("""• Thermal protections are never disabled.
• No hidden system modifications or silent app killing.
• No arbitrary Shizuku commands are executed.
• No FPS gain is claimed without reliable measurement.
• Recommendations are local and informational.""", color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            Button(onClick = { onMode("Standard") }, modifier = Modifier.fillMaxWidth()) { Text("Reset saved profile to Standard") }
        }
        SurfaceCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DECISION HISTORY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { clearActionHistory(context); actionHistory = emptyList() }) { Text("Clear") }
            }
            if (actionHistory.isEmpty()) Text("No decisions recorded yet.", color = Muted, fontSize = 12.sp)
            else actionHistory.take(12).forEach { action ->
                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(action.gameName.ifEmpty { "Device" }, color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(action.profile, color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(action.description, color = Muted, fontSize = 10.sp)
                    Text("Saved preference · no system action", color = Amber, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DashboardScreen(
    library: List<GameEntry>,
    selectedGame: GameItem?,
    mode: String,
    shizuku: ShizukuState,
    activeSession: GameSession?,
    onSelectGame: (GameItem) -> Unit,
    onLaunch: (String) -> Unit,
    onMode: (String) -> Unit,
    onStartSession: (String, String) -> Unit,
    onEndSession: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onNavigate: (Page) -> Unit
) {
    val context = LocalContext.current
    val stats = rememberDeviceStats()
    val thermal = readThermalState(context)
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(activeSession) {
        if (activeSession == null) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000)
        }
    }

    ScreenColumn {
        Header("Gaming command center", "DASHBOARD")
        Spacer(Modifier.height(12.dp))

        if (landscape) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) {
                    DashboardLeftPanel(library, selectedGame, onSelectGame, onToggleFavorite, onNavigate)
                }
                Box(Modifier.weight(1.4f)) {
                    DashboardCenterPanel(context, selectedGame, mode, shizuku, activeSession, onLaunch, onMode, onStartSession, onEndSession)
                }
                Box(Modifier.weight(1f)) {
                    DashboardRightPanel(context, stats, thermal, shizuku)
                }
            }
            Spacer(Modifier.height(12.dp))
            DashboardBottomArea(activeSession, now, selectedGame, stats, thermal, onStartSession, onEndSession, onNavigate, onLaunch)
        } else {
            DashboardLeftPanel(library, selectedGame, onSelectGame, onToggleFavorite, onNavigate)
            Spacer(Modifier.height(12.dp))
            DashboardCenterPanel(context, selectedGame, mode, shizuku, activeSession, onLaunch, onMode, onStartSession, onEndSession)
            Spacer(Modifier.height(12.dp))
            DashboardRightPanel(context, stats, thermal, shizuku)
            Spacer(Modifier.height(12.dp))
            DashboardBottomArea(activeSession, now, selectedGame, stats, thermal, onStartSession, onEndSession, onNavigate, onLaunch)
        }
    }
}

@Composable
private fun DashboardLeftPanel(
    library: List<GameEntry>,
    selectedGame: GameItem?,
    onSelectGame: (GameItem) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onNavigate: (Page) -> Unit
) {
    val visible = library.filter { !it.removed }
    val favorites = visible.filter { it.favorite }
    SurfaceCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Bolt, null, tint = Cyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("NEXOS", color = Cyan, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Text("Gaming command center", color = Muted, fontSize = 10.sp)
        Spacer(Modifier.height(12.dp))

        Text("NAVIGATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        FilterPill(selected = false, label = "Home", onClick = { onNavigate(Page.Home) }, modifier = Modifier.fillMaxWidth())
        FilterPill(selected = false, label = "Library", onClick = { onNavigate(Page.Library) }, modifier = Modifier.fillMaxWidth())
        FilterPill(selected = false, label = "Monitor", onClick = { onNavigate(Page.Performance) }, modifier = Modifier.fillMaxWidth())
        FilterPill(selected = false, label = "Optimizer", onClick = { onNavigate(Page.Optimizer) }, modifier = Modifier.fillMaxWidth())
        FilterPill(selected = false, label = "Shizuku", onClick = { onNavigate(Page.Shizuku) }, modifier = Modifier.fillMaxWidth())
        FilterPill(selected = false, label = "Settings", onClick = { onNavigate(Page.Settings) }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))

        Text("GAME LIBRARY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        if (visible.isEmpty()) {
            Text("No games in your library.", color = Muted, fontSize = 11.sp)
        } else {
            visible.take(8).forEach { entry ->
                DashboardLibraryRow(entry, selectedGame?.packageName == entry.packageName, { onSelectGame(GameItem(entry.name, entry.packageName, null)) }, onToggleFavorite)
            }
        }
        Spacer(Modifier.height(12.dp))

        Text("FAVORITES", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        if (favorites.isEmpty()) {
            Text("No favorites yet.", color = Muted, fontSize = 11.sp)
        } else {
            favorites.take(8).forEach { entry ->
                DashboardLibraryRow(entry, selectedGame?.packageName == entry.packageName, { onSelectGame(GameItem(entry.name, entry.packageName, null)) }, onToggleFavorite)
            }
        }
    }
}

@Composable
private fun DashboardLibraryRow(
    entry: GameEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (selected) Blue.copy(alpha = 0.22f) else Panel2)
            .clickable { onClick() }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Panel), Alignment.Center) {
            Text(entry.name.take(1).uppercase(), color = Cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.name, color = White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.packageName, color = Muted, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { onToggleFavorite(entry.packageName) }) {
            Icon(
                imageVector = if (entry.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (entry.favorite) "Remove from favorites" else "Add to favorites",
                tint = if (entry.favorite) Amber else Muted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun UniversalGamingProfileCard(
    context: Context,
    selectedGame: GameItem,
    shizuku: ShizukuState
) {
    var optimizing by remember(selectedGame.packageName) { mutableStateOf(false) }
    var status by remember(selectedGame.packageName) { mutableStateOf<String?>(null) }
    var applied by remember(selectedGame.packageName) { mutableStateOf<List<String>>(emptyList()) }
    var skipped by remember(selectedGame.packageName) { mutableStateOf<List<String>>(emptyList()) }
    var ramGuard by remember { mutableStateOf(UniversalGamingProfile.ramGuardEnabled(context)) }

    SurfaceCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("UNIVERSAL GAMING PROFILE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Text(
                    if (shizuku.available) "Shizuku verified · privileged profile ready" else "Normal Android mode · Shizuku optional",
                    color = if (shizuku.available) Cyan else Muted, fontSize = 11.sp
                )
            }
            Text(if (shizuku.available) "READY" else "NORMAL", color = if (shizuku.available) Cyan else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text("Optimize runs a real device/game diagnosis and applies only reversible operations accepted by this device. Unsupported tweaks are skipped.", color = Muted, fontSize = 10.sp)
        Spacer(Modifier.height(8.dp))
        SettingSwitch(
            title = "Smart RAM Guard",
            subtitle = "When RAM pressure reaches 90%, manage eligible third-party background apps; NEXOS and the active game are protected.",
            checked = ramGuard,
            onChecked = {
                ramGuard = it
                UniversalGamingProfile.setRamGuardEnabled(context, it)
            }
        )
        Spacer(Modifier.height(6.dp))
        Button(
            onClick = {
                optimizing = true
                status = "Running full diagnosis…"
                applied = emptyList()
                skipped = emptyList()
            },
            enabled = shizuku.available && !optimizing,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (optimizing) "Optimizing…" else "OPTIMIZE")
        }

        LaunchedEffect(optimizing, selectedGame.packageName) {
            if (!optimizing) return@LaunchedEffect
            withContext(Dispatchers.IO) {
                val diagnosis = UniversalGamingProfile.diagnose(context, selectedGame.packageName)
                withContext(Dispatchers.Main) {
                    status = "Diagnosis complete · RAM ${diagnosis.ramUsedPercent}% · ${diagnosis.gameModeResult}"
                }
                val result = UniversalGamingProfile.optimize(context, selectedGame.packageName)
                withContext(Dispatchers.Main) {
                    applied = result.applied
                    skipped = result.skipped
                    status = result.details
                    optimizing = false
                }
                recordAction(context, OptimizationAction(
                    id = System.currentTimeMillis(), timestamp = System.currentTimeMillis(),
                    gamePackage = selectedGame.packageName, gameName = selectedGame.name,
                    profile = "Universal Gaming Profile",
                    description = (result.applied + result.skipped).joinToString("; ").ifBlank { result.details },
                    applied = result.success
                ))
            }
        }

        status?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = if (applied.isNotEmpty()) Cyan else Amber, fontSize = 10.sp)
        }
        if (applied.isNotEmpty()) {
            Spacer(Modifier.height(5.dp))
            applied.forEach { Text("✓ $it", color = Cyan, fontSize = 10.sp) }
        }
        if (skipped.isNotEmpty()) {
            Spacer(Modifier.height(5.dp))
            skipped.take(4).forEach { Text("• Skipped: $it", color = Muted, fontSize = 9.sp) }
        }
    }
}

@Composable
private fun DashboardCenterPanel(
    context: Context,
    selectedGame: GameItem?,
    mode: String,
    shizuku: ShizukuState,
    activeSession: GameSession?,
    onLaunch: (String) -> Unit,
    onMode: (String) -> Unit,
    onStartSession: (String, String) -> Unit,
    onEndSession: () -> Unit
) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("SELECTED GAME", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        if (selectedGame == null) {
            Text("No game selected.", color = White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("Choose a game from the library to launch it and assign a profile.", color = Muted, fontSize = 11.sp)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameArtwork(context, selectedGame.packageName, selectedGame.name)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(selectedGame.name, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(selectedGame.packageName, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                onStartSession(selectedGame.packageName, selectedGame.name)
                if (shizuku.available) UniversalGamingGuardService.start(context, selectedGame.packageName)
                onLaunch(selectedGame.packageName)
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Launch ${selectedGame.name}")
            }
            Spacer(Modifier.height(10.dp))

            UniversalGamingProfileCard(context, selectedGame, shizuku)
            Spacer(Modifier.height(10.dp))

            Text("OPTIMIZATION PROFILE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OPTIMIZATION_PROFILES.forEach { profile ->
                    val selectable = profile.status == MetricState.AVAILABLE
                    FilterPill(
                        selected = mode == profile.name,
                        label = profile.name,
                        onClick = { if (selectable) onMode(profile.name) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            val profileInfo = OPTIMIZATION_PROFILES.firstOrNull { it.name == mode } ?: OPTIMIZATION_PROFILES.first()
            Text(profileInfo.description, color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))

            Text("SESSION CONTROLS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            if (activeSession == null) {
                Button(onClick = { onStartSession(selectedGame.packageName, selectedGame.name) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Start session")
                }
            } else {
                Button(onClick = onEndSession, modifier = Modifier.fillMaxWidth()) {
                    Text("End session")
                }
            }
        }
    }
}

@Composable
private fun GameArtwork(context: Context, packageName: String, name: String) {
    val appIcon = remember(packageName) { loadAppIcon(context, packageName) }
    val bitmap = remember(appIcon) { appIcon?.let { runCatching { it.toBitmap() }.getOrNull() } }
    Box(Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)).background(Panel2), Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap = bitmap.asImageBitmap(), contentDescription = name, modifier = Modifier.size(72.dp))
        } else {
            Text(name.take(1).uppercase(), color = Cyan, fontWeight = FontWeight.Bold, fontSize = 30.sp)
        }
    }
}

private fun loadAppIcon(context: Context, packageName: String): android.graphics.drawable.Drawable? {
    return try {
        context.packageManager.getApplicationIcon(packageName)
    } catch (e: Exception) {
        null
    }
}

@Composable
private fun DashboardRightPanel(
    context: Context,
    stats: DeviceStats,
    thermal: Triple<Boolean, Int, String>,
    shizuku: ShizukuState
) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("DEVICE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        StatusLine("Android version", "Android ${Build.VERSION.RELEASE}  •  API ${Build.VERSION.SDK_INT}")
        StatusLine("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
        Spacer(Modifier.height(10.dp))

        Text("THERMAL", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        StatusLine("Thermal status", if (thermal.first) thermal.third else "Unavailable")
        StatusLine("Thermal capability", if (thermal.first) "Available" else "Unavailable")
        Spacer(Modifier.height(10.dp))

        Text("MEMORY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        StatusLine("Memory used / total", stats.ram)
        Spacer(Modifier.height(10.dp))

        Text("BATTERY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        StatusLine("Battery level", stats.battery)
        StatusLine("Charging", when (readBatteryStatus(context).second) { true -> "Charging"; false -> "Not charging"; null -> "Unavailable" })
        StatusLine("Battery temperature", stats.temperature)
        Spacer(Modifier.height(10.dp))

        Text("MONITORING AVAILABILITY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        StatusLine("Memory", "Available")
        StatusLine("Battery", "Available")
        StatusLine("Thermal", if (thermal.first) "Available" else "Unavailable")
        StatusLine("GPU / FPS", "Unavailable")
        StatusLine("Shizuku", if (shizuku.installed) "Installed" else "Not installed")
    }
}

@Composable
private fun DashboardBottomArea(
    activeSession: GameSession?,
    now: Long,
    selectedGame: GameItem?,
    stats: DeviceStats,
    thermal: Triple<Boolean, Int, String>,
    onStartSession: (String, String) -> Unit,
    onEndSession: () -> Unit,
    onNavigate: (Page) -> Unit,
    onLaunch: (String) -> Unit
) {
    val sessionMs = if (activeSession != null) (now - activeSession.startedAt).coerceAtLeast(0L) else 0L
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("SESSION DURATION", color = Muted, fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
        Text(formatDuration(sessionMs), color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (activeSession != null) {
            Text(activeSession.gameName, color = Cyan, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Text("No active session", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))

        Text("QUICK TOOLS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (activeSession == null) {
                Button(onClick = { if (selectedGame != null) onStartSession(selectedGame.packageName, selectedGame.name) }, enabled = selectedGame != null, modifier = Modifier.weight(1f)) {
                    Text("Start session")
                }
            } else {
                Button(onClick = onEndSession, modifier = Modifier.weight(1f)) {
                    Text("End session")
                }
            }
            Button(onClick = { onNavigate(Page.Performance) }, modifier = Modifier.weight(1f)) {
                Text("Open monitor")
            }
            Button(onClick = { onNavigate(Page.Optimizer) }, modifier = Modifier.weight(1f)) {
                Text("Open optimizer")
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { if (selectedGame != null) onLaunch(selectedGame.packageName) }, enabled = selectedGame != null, modifier = Modifier.weight(1f)) {
                Text("Launch")
            }
            Button(onClick = { onNavigate(Page.Library) }, modifier = Modifier.weight(1f)) {
                Text("Open library")
            }
        }
        Spacer(Modifier.height(10.dp))

        Text("PERFORMANCE STATUS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        Text("Thermal: ${if (thermal.first) thermal.third else "Unavailable"}  ·  Memory: ${stats.ram}  ·  Battery: ${stats.battery}", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun SettingsScreen(mode: String, prefs: SharedPreferences, shizuku: ShizukuState, onModeChange: (String) -> Unit) {
    var haptics by remember { mutableStateOf(prefs.getBoolean(KEY_HAPTICS, true)) }
    var reducedMotion by remember { mutableStateOf(prefs.getBoolean(KEY_REDUCED_MOTION, false)) }
    ScreenColumn {
        Header("Personalize Nexos", "Settings")
        Spacer(Modifier.height(14.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("APP EXPERIENCE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            SettingSwitch("Haptic feedback", "Button interaction feedback", haptics) { enabled ->
                haptics = enabled
                prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
            }
            Divider(color = Muted.copy(.18f))
            SettingSwitch("Reduced motion", "Limit decorative transitions", reducedMotion) { enabled ->
                reducedMotion = enabled
                prefs.edit().putBoolean(KEY_REDUCED_MOTION, enabled).apply()
            }
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("DEFAULT PERFORMANCE PROFILE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            Text(mode, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Change this from the Optimizer tab.", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("INTEGRATIONS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            StatusLine("Shizuku", if (shizuku.installed) "Installed · NEXOS integration unavailable" else "Not installed")
            StatusLine("Floating overlay", "Optional · see below")
            StatusLine("Signed update manager", "Implemented · no server configured")
            StatusLine("Session history", "Integrated · local persistence")
        }
        Spacer(Modifier.height(12.dp))
        OverlayControls()
        Spacer(Modifier.height(12.dp))
        ThermalSafetyControls(prefs)
        Spacer(Modifier.height(12.dp))
        UpdateCenter()
        Spacer(Modifier.height(12.dp))
        Text("NEXOS 2.0.0-beta.14 • BUILD 24", color = Muted, fontSize = 11.sp)
        SurfaceCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("BETA CHANNEL", color = Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Spacer(Modifier.weight(1f))
                Text("PREVIEW", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(7.dp))
            Text("You are using the Nexos 2.0 beta preview.", color = White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("In-app beta delivery is being prepared. Updates are not available until a verified release feed is configured. Stable 1.0.0 remains a separate release line.", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ThermalSafetyControls(prefs: SharedPreferences) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(prefs.getBoolean(KEY_THERMAL_GUARD, false)) }
    var autoExit by remember { mutableStateOf(prefs.getBoolean(KEY_THERMAL_AUTO_EXIT, true)) }
    val sample = remember { ThermalGuardRuntime.lastSample }
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("THERMAL SAFETY GUARD", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(6.dp))
        Text("Protect the device when thermal pressure becomes dangerous. NEXOS stops its own non-essential work first and only attempts to leave the game at severe/critical conditions.", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        SettingSwitch("Thermal Guard", "Monitor thermal status and thermal headroom", enabled) { value ->
            enabled = value
            prefs.edit().putBoolean(KEY_THERMAL_GUARD, value).apply()
            if (value) NexosThermalGuardService.start(context) else NexosThermalGuardService.stop(context)
        }
        Divider(color = Muted.copy(.18f))
        SettingSwitch("Emergency game exit", "At severe sustained or critical thermal status, leave the active game when a supported control path exists", autoExit) { value ->
            autoExit = value
            prefs.edit().putBoolean(KEY_THERMAL_AUTO_EXIT, value).apply()
        }
        Spacer(Modifier.height(7.dp))
        StatusLine("Current thermal status", sample?.status?.let(::formatThermalStatus) ?: "Monitoring when guard runs")
        StatusLine("Thermal headroom", sample?.headroom?.let { String.format(Locale.US, "%.2f", it) } ?: "Unavailable")
        StatusLine("Protection action", ThermalGuardRuntime.lastAction)
        Spacer(Modifier.height(7.dp))
        Text("CPU/GPU clocks are not forced by NEXOS. Android remains the final hardware thermal controller. Shizuku and Accessibility are optional control paths, never assumed.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun UpdateCenter() {
    val context = LocalContext.current
    val updateManager = remember { UpdateManager(context) }
    val scope = rememberCoroutineScope()
    var checkResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf(updateManager.loadUpdateHistory()) }
    var selectedChannel by remember { mutableStateOf(updateManager.defaultChannel()) }

    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("UPDATE CENTER", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(8.dp))
        StatusLine("Current version", updateManager.currentVersionName() + " (code " + updateManager.currentVersionCode() + ")")
        StatusLine("Update server", updateManager.updateServerUrl ?: "Not configured in this build")
        StatusLine("Install permission", if (updateManager.canRequestPackageInstalls()) "Granted" else "Required")

        Text("UPDATE CHANNEL", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedChannel == UpdateChannel.BETA,
                onClick = { selectedChannel = UpdateChannel.BETA; checkResult = null; errorMessage = null },
                label = { Text("Beta") },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = selectedChannel == UpdateChannel.STABLE,
                onClick = { selectedChannel = UpdateChannel.STABLE; checkResult = null; errorMessage = null },
                label = { Text("Stable") },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text("The selected channel uses the same signed HTTPS manifest and refuses malformed or unsigned updates.", color = Muted, fontSize = 10.sp)

        if (updateManager.updateServerUrl.isNullOrBlank()) {
            Text("This APK has no release manifest endpoint configured yet, so an online update check cannot run. Set UPDATE_MANIFEST_URL in the release build before publishing.", color = Amber, fontSize = 11.sp)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                checking = true
                errorMessage = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        updateManager.checkForUpdate(channel = selectedChannel)
                    }
                    checkResult = result
                    checking = false
                    if (result.state == UpdateState.ERROR) errorMessage = result.message
                    updateManager.recordUpdateHistory("CHECK_${selectedChannel.name}", result.message)
                    history = updateManager.loadUpdateHistory()
                }
            },
            enabled = !checking && !downloading,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (checking) "Checking…" else "Check for updates") }

        checkResult?.let { result ->
            Spacer(Modifier.height(8.dp))
            StatusLine("Update status", result.state.name)
            Text(result.message, color = Muted, fontSize = 11.sp)
            result.release?.let { release ->
                Spacer(Modifier.height(8.dp))
                Text("RELEASE INFORMATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                StatusLine("Latest version", release.versionName + " (code " + release.versionCode + ")")
                StatusLine("Channel", release.channel.name)
                if (release.changelog.isNotEmpty()) Text(release.changelog, color = Muted, fontSize = 11.sp)
                StatusLine("Verification", "HTTPS + SHA-256 + matching app signature")
                if (result.state == UpdateState.UPDATE_AVAILABLE) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            progress = 0
                            errorMessage = null
                            downloading = true
                            scope.launch {
                                val outcome = withContext(Dispatchers.IO) {
                                    val dest = java.io.File(context.cacheDir, "updates/update-${release.versionName}.apk")
                                    dest.parentFile?.mkdirs()
                                    if (!updateManager.downloadUpdate(release.downloadUrl, dest) { p ->
                                            scope.launch { progress = p }
                                        }) return@withContext "Download failed"
                                    if (!updateManager.verifyChecksum(dest, release.sha256)) {
                                        dest.delete(); return@withContext "Checksum verification failed"
                                    }
                                    if (!updateManager.verifyApkSignature(dest.absolutePath)) {
                                        dest.delete(); return@withContext "Signature verification failed"
                                    }
                                    val intent = updateManager.installUpdate(dest)
                                    if (intent == null) {
                                        dest.delete(); return@withContext "Install permission required or verification failed"
                                    }
                                    context.startActivity(intent)
                                    null
                                }
                                downloading = false
                                if (outcome != null) {
                                    errorMessage = outcome
                                    progress = 0
                                } else {
                                    progress = 100
                                    updateManager.recordUpdateHistory("INSTALL_HANDOFF", "Verified ${release.versionName} and opened Android installer")
                                    history = updateManager.loadUpdateHistory()
                                }
                            }
                        },
                        enabled = !downloading && !checking,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (downloading) "Downloading… $progress%" else "Download & verify update") }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Download progress: $progress%", color = Muted, fontSize = 11.sp)
        errorMessage?.let { Text(it, color = Amber, fontSize = 11.sp) }
        Spacer(Modifier.height(8.dp))
        Text("INSTALLATION PERMISSIONS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Text("Android's installer remains in control. NEXOS only hands off an HTTPS, checksum-verified APK whose signing certificate matches the installed app.", color = Muted, fontSize = 11.sp)
        if (!updateManager.canRequestPackageInstalls()) {
            Button(onClick = {
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + context.packageName))
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }, modifier = Modifier.fillMaxWidth()) { Text("Manage install permission") }
        }
        Spacer(Modifier.height(8.dp))
        Text("UPDATE HISTORY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        if (history.isEmpty()) Text("No update history.", color = Muted, fontSize = 12.sp)
        else history.take(10).forEach { entry ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(entry.type, color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(entry.description, color = Muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun OverlayControls() {
    val context = LocalContext.current
    var permissionGranted by remember { mutableStateOf(android.provider.Settings.canDrawOverlays(context)) }
    var overlayEnabled by remember { mutableStateOf(OverlayRuntimeState.running) }
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("AURA FLOAT", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(6.dp))
        Text("Real floating windows over games: performance telemetry, calculator, notes, timer, device information and supported quick tools.", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(9.dp))
        StatusLine("Overlay permission", if (permissionGranted) "Granted" else "Required")
        StatusLine("Overlay service", if (overlayEnabled) "Running" else "Stopped")
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}")))
        }, modifier = Modifier.fillMaxWidth()) { Text(if (permissionGranted) "Open overlay settings" else "Grant overlay permission") }
        Spacer(Modifier.height(6.dp))
        Button(onClick = {
            permissionGranted = android.provider.Settings.canDrawOverlays(context)
            if (permissionGranted) {
                runCatching {
                    val i = Intent(context, OverlayService::class.java)
                    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
                }
            }
            overlayEnabled = OverlayRuntimeState.running
        }, enabled = permissionGranted, modifier = Modifier.fillMaxWidth()) { Text("Start AURA FLOAT") }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = {
            context.stopService(Intent(context, OverlayService::class.java))
            overlayEnabled = false
        }, modifier = Modifier.fillMaxWidth()) { Text("Stop AURA FLOAT") }
    }
}

@Composable
private fun AuraFloatScreen() {
    val context = LocalContext.current
    var permission by remember { mutableStateOf(android.provider.Settings.canDrawOverlays(context)) }
    var running by remember { mutableStateOf(OverlayRuntimeState.running) }
    ScreenColumn {
        Header("NEXOS // OVERLAY", "AURA FLOAT")
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("IN-GAME MULTITASKING", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(6.dp))
            Text("Compact windows designed to stay out of the game controls.", color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("The game remains the primary surface; AURA FLOAT only occupies its own touch regions.", color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            StatusLine("Permission", if (permission) "Ready" else "Required")
            StatusLine("Service", if (running) "Running" else "Stopped")
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                permission = android.provider.Settings.canDrawOverlays(context)
                if (permission) runCatching {
                    val i = Intent(context, OverlayService::class.java)
                    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
                }
                running = OverlayRuntimeState.running
            }, enabled = permission, modifier = Modifier.fillMaxWidth()) { Text("Launch AURA FLOAT") }
            OutlinedButton(onClick = { context.stopService(Intent(context, OverlayService::class.java)); running = false }, modifier = Modifier.fillMaxWidth()) { Text("Stop overlay") }
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("AVAILABLE WINDOWS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            listOf("Performance", "Calculator", "Quick Notes", "Timer", "Device Info", "Quick Tools").forEach { name ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("READY", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Exact game FPS, GPU utilization and system-wide performance modes are intentionally not shown because Android does not expose them universally to third-party apps.", color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(subtitle, color = Muted, fontSize = 10.sp)
        }
        Switch(checked = checked, onCheckedChange = onChecked, colors = SwitchDefaults.colors(checkedThumbColor = White, checkedTrackColor = Blue))
    }
}


@Composable
private fun AnalyticsScreen(sessions: List<GameSession>, activeSession: GameSession?) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000L)
        }
    }
    val allSessions = remember(sessions, activeSession) {
        if (activeSession != null && sessions.none { it.startedAt == activeSession.startedAt && it.packageName == activeSession.packageName })
            listOf(activeSession) + sessions else sessions
    }
    val calendar = remember(now) {
        java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
    }
    val todayStart = calendar.timeInMillis
    val weekStart = now - 7L * 24L * 60L * 60L * 1000L
    val completed = allSessions.filter { it.endedAt != null }
    val totalMs = GamingAnalytics.totalDuration(completed, now)
    val todayMs = allSessions.sumOf { GamingAnalytics.durationWithin(it, todayStart, now) }
    val weeklyMs = allSessions.sumOf { GamingAnalytics.durationWithin(it, weekStart, now) }
    val dailyTrend = (6 downTo 0).map { daysAgo ->
        val start = java.util.Calendar.getInstance().apply {
            timeInMillis = todayStart
            add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
        }.timeInMillis
        val end = minOf(start + 24L * 60L * 60L * 1000L, now)
        val label = SimpleDateFormat("EEE", Locale.getDefault()).format(Date(start))
        label to allSessions.sumOf { GamingAnalytics.durationWithin(it, start, end) }
    }
    val averageMs = GamingAnalytics.averageDuration(completed, now)
    val runningMs = activeSession?.let { (now - it.startedAt).coerceAtLeast(0L) } ?: 0L
    val snapshot = remember(now / 30_000L) { runCatching { DeviceIntelligence.collect(context) }.getOrNull() }
    val perGame = remember(allSessions, now) { GamingAnalytics.byGame(allSessions, now).take(5) }
    val profileUsage = remember(allSessions) { GamingAnalytics.profileUsage(allSessions) }
    val recent = remember(allSessions) { allSessions.sortedByDescending { it.startedAt }.take(6) }
    val batteryTracked = completed.mapNotNull { session -> GamingAnalytics.batteryDelta(session)?.let { session to it } }
    val thermalTracked = completed.count { it.startThermalStatus != null && it.endThermalStatus != null && it.startThermalStatus != it.endThermalStatus }
    val thermalHistory = completed.filter { it.startThermalStatus != null && it.endThermalStatus != null && it.startThermalStatus != it.endThermalStatus }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("GAMING INTELLIGENCE", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("Your play, understood.", color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Insights use locally recorded Nexos sessions and Android-reported device data. A session is tracked only when started inside Nexos.", color = Muted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InsightMetric("TODAY", formatInsightDuration(todayMs), Modifier.weight(1f))
            InsightMetric("LAST 7 DAYS", formatInsightDuration(weeklyMs), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InsightMetric("COMPLETED TOTAL", formatInsightDuration(totalMs), Modifier.weight(1f))
            InsightMetric("AVG SESSION", formatInsightDuration(averageMs), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InsightMetric("COMPLETED", completed.size.toString(), Modifier.weight(1f))
            InsightMetric("ACTIVE NOW", if (activeSession != null) formatInsightDuration(runningMs) else "None", Modifier.weight(1f))
        }
        InsightSection("LAST 7 DAYS · DAILY TREND")
        val maxDaily = dailyTrend.maxOfOrNull { it.second }?.coerceAtLeast(1L) ?: 1L
        dailyTrend.forEach { (day, duration) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(day, color = Muted, fontSize = 10.sp, modifier = Modifier.width(34.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(8.dp)).background(Panel2)) {
                    Box(Modifier.fillMaxWidth((duration.toFloat() / maxDaily).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(Brush.horizontalGradient(listOf(Blue, Cyan))))
                }
                Text(formatInsightDuration(duration), color = White, fontSize = 10.sp, modifier = Modifier.width(58.dp), textAlign = TextAlign.End)
            }
        }
        if (activeSession != null) {
            Card(colors = CardDefaults.cardColors(containerColor = Panel2), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("SESSION IN PROGRESS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(activeSession.gameName, color = White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(formatInsightDuration(runningMs), color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    StatusLine("Session profile", activeSession.profileName ?: loadGameProfile(context, activeSession.packageName))
                    Text("Only this Nexos-tracked session is included in the live total.", color = Muted, fontSize = 10.sp)
                }
            }
        }
        InsightSection("DEVICE HEALTH · CURRENT SNAPSHOT")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InsightMetric("BATTERY", snapshot?.batteryPercent?.let { "$it%" } ?: "Unavailable", Modifier.weight(1f))
            InsightMetric("AVAILABLE RAM", snapshot?.availableRamBytes?.let { formatInsightBytes(it) } ?: "Unavailable", Modifier.weight(1f))
        }
        val thermalLabel = formatThermalStatus(snapshot?.thermalStatus)
        InsightMetric("THERMAL STATUS", thermalLabel, Modifier.fillMaxWidth())

        InsightSection("TOP GAMES · SESSION COMPARISON")
        if (perGame.isEmpty()) {
            Text("No tracked gaming sessions yet. Start a game from the NEXOS library to build your history.", color = Muted, fontSize = 12.sp)
        } else {
            perGame.forEachIndexed { index, item ->
                val maxDuration = perGame.maxOf { it.totalDurationMs }.coerceAtLeast(1L)
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}. ${item.gameName}", color = White, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatInsightDuration(item.totalDurationMs), color = Cyan, fontSize = 12.sp)
                        }
                        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp)).background(Panel2)) {
                            Box(Modifier.fillMaxWidth((item.totalDurationMs.toFloat() / maxDuration).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(Brush.horizontalGradient(listOf(Blue, Cyan))))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${item.sessionCount} tracked sessions", color = Muted, fontSize = 10.sp)
                            Text("Avg ${formatInsightDuration(item.averageDurationMs)}", color = Muted, fontSize = 10.sp)
                        }
                        if (item.profileCounts.isNotEmpty()) {
                            Text("Profiles: ${item.profileCounts.entries.sortedByDescending { it.value }.joinToString(" · ") { "${it.key} ${it.value}×" }}", color = Muted, fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        InsightSection("PROFILE USAGE")
        if (profileUsage.isEmpty()) {
            Text("Profile usage will appear after you start a tracked session with a saved profile.", color = Muted, fontSize = 12.sp)
        } else {
            profileUsage.toList().sortedByDescending { it.second }.forEach { (profile, count) ->
                StatusLine(profile, "$count sessions")
            }
        }

        InsightSection("SESSION DEVICE MARKERS")
        if (batteryTracked.isEmpty()) {
            Text("Battery change per session is unavailable until a session has both start and end battery readings.", color = Muted, fontSize = 11.sp)
        } else {
            batteryTracked.take(5).forEach { (session, delta) ->
                StatusLine(session.gameName, if (delta < 0) "Battery ${-delta}% lower at end" else if (delta > 0) "Battery +$delta% at end" else "No percentage change")
            }
        }
        StatusLine("Thermal status changed", "$thermalTracked completed sessions with different start/end Android thermal states")
        if (thermalHistory.isNotEmpty()) {
            thermalHistory.forEach { session ->
                StatusLine(session.gameName, "${formatThermalStatus(session.startThermalStatus)} → ${formatThermalStatus(session.endThermalStatus)}")
            }
        } else {
            Text("Thermal history is unavailable until a tracked session has both boundary readings.", color = Muted, fontSize = 11.sp)
        }
        Text("These are start/end markers, not continuous telemetry. Battery percentage can change between readings for reasons other than gameplay; thermal readings are Android status categories, not measured temperatures.", color = Muted, fontSize = 10.sp)

        InsightSection("RECENT ACTIVITY")
        if (recent.isEmpty()) {
            Text("Your recent activity will appear here after your first tracked session.", color = Muted, fontSize = 12.sp)
        } else {
            recent.forEach { session ->
                val duration = GamingAnalytics.durationWithin(session, session.startedAt, session.endedAt ?: now)
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(session.gameName, color = White, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (session.endedAt == null) "ACTIVE" else formatInsightDuration(duration), color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("${Date(session.startedAt)} · ${session.profileName ?: "Profile not recorded (older session)"}", color = Muted, fontSize = 10.sp)
                    }
                }
            }
        }
        Text("Limitations: exact FPS, GPU utilization and CPU frequency are not measured here. Session totals cover only NEXOS-tracked sessions. Device markers are sampled at session start/end; no continuous background collection or data upload occurs.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun InsightMetric(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text(value, color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InsightSection(title: String) {
    Text(title, color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

private fun formatThermalStatus(status: Int?): String = when (status) {
    PowerManager.THERMAL_STATUS_NONE -> "Normal"
    PowerManager.THERMAL_STATUS_LIGHT -> "Light"
    PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
    PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
    PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
    PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
    PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
    else -> "Unavailable"
}

private fun formatInsightDuration(ms: Long): String {
    val minutes = ms / 60_000L
    val hours = minutes / 60L
    return if (hours > 0) "${hours}h ${minutes % 60}m" else "${minutes}m"
}

private fun formatInsightBytes(bytes: Long): String {
    val gib = bytes / (1024.0 * 1024.0 * 1024.0)
    return String.format(Locale.getDefault(), "%.1f GB", gib)
}
