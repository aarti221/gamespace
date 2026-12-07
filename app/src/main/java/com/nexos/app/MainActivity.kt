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
import android.os.PowerManager
import android.widget.Toast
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
import kotlinx.coroutines.withContext
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val Navy = Color(0xFF070D1B)
internal val Panel = Color(0xFF101B31)
internal val Panel2 = Color(0xFF142440)
internal val Blue = Color(0xFF368BFF)
internal val Cyan = Color(0xFF55D9F2)
internal val Muted = Color(0xFF91A4C1)
internal val White = Color(0xFFF3F7FF)
internal val Amber = Color(0xFFFFC66D)

internal const val PREFS_NAME = "nexos_prefs"
internal const val KEY_MODE = "mode"
private const val KEY_LIBRARY = "library"
private const val KEY_HAPTICS = "haptics"
internal const val KEY_REDUCED_MOTION = "reduced_motion"
private const val KEY_SESSIONS = "nexos_sessions"
private const val KEY_SHIZUKU_CONSENT = "shizuku_consent"
private const val KEY_GAME_PROFILES = "nexos_game_profiles"
private const val KEY_ACTION_HISTORY = "nexos_action_history"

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
    Dashboard("Dashboard", Icons.Default.Bolt)
}

internal data class GameItem(
    val name: String,
    val packageName: String,
    val icon: android.graphics.drawable.Drawable? = null
)

internal data class GameEntry(
    val packageName: String,
    val name: String,
    val addedAt: Long,
    val favorite: Boolean,
    val isGame: Boolean,
    val removed: Boolean
)

@Composable
private fun NexosApp() {
    var page by remember { mutableStateOf(Page.Home) }
    var mode by remember { mutableStateOf("Balanced") }
    var selectedGame by remember { mutableStateOf<GameItem?>(null) }
    var dashboardGame by remember { mutableStateOf<GameItem?>(null) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var library by remember { mutableStateOf<List<GameEntry>>(loadEntries(context)) }
    var scanning by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableStateOf(0) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var sessions by remember { mutableStateOf<List<GameSession>>(loadSessions(context)) }
    val activeSession: GameSession? = SessionTracker.active(sessions)
    var shizukuConsent by remember { mutableStateOf(prefs.getBoolean(KEY_SHIZUKU_CONSENT, false)) }
    var shizukuState by remember { mutableStateOf(ShizukuManager(context).refresh(prefs.getBoolean(KEY_SHIZUKU_CONSENT, false))) }
    var shizukuRefreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) { mode = prefs.getString(KEY_MODE, "Balanced") ?: "Balanced" }
    LaunchedEffect(library) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_LIBRARY, serializeLibrary(library)).apply()
    }
    LaunchedEffect(sessions) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_SESSIONS, SessionTracker.serialize(sessions)).apply()
    }
    LaunchedEffect(shizukuConsent) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHIZUKU_CONSENT, shizukuConsent).apply()
    }
    LaunchedEffect(shizukuConsent, shizukuRefreshKey) {
        shizukuState = ShizukuManager(context).refresh(shizukuConsent)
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

    DisposableEffect(Unit) {
        val unregister = ShizukuManager(context).registerListeners { shizukuRefreshKey += 1 }
        onDispose { unregister() }
    }

    BackHandler(enabled = page == Page.Library && selectedGame != null) { selectedGame = null }

    val startSession: (String, String) -> Unit = { packageName, gameName ->
        when (val result = SessionTracker.start(sessions, packageName, gameName, System.currentTimeMillis())) {
            is StartResult.Started -> {
                sessions = result.sessions
            }
            is StartResult.AlreadyActive ->
                Toast.makeText(context, "A session for ${result.active.gameName} is already active. End it first.", Toast.LENGTH_SHORT).show()
            StartResult.InvalidPackage ->
                Toast.makeText(context, "Cannot start a session: invalid package name.", Toast.LENGTH_SHORT).show()
        }
    }
    val endSession: () -> Unit = {
        sessions = SessionTracker.end(sessions, System.currentTimeMillis())
    }
    val launchGame: (String) -> Unit = { packageName ->
        val name = library.firstOrNull { it.packageName == packageName }?.name ?: packageName
        if (launchApp(context, packageName)) {
            val profile = GameSettingsStore(PrefsKeyValueStore(prefs)) { GameProfile.fromLegacy(prefs.getString(KEY_MODE, null)) }.get(packageName)
            recordAction(
                context,
                OptimizationAction(
                    id = System.currentTimeMillis(),
                    timestamp = System.currentTimeMillis(),
                    gamePackage = packageName,
                    gameName = name,
                    profile = profile.profile.label,
                    description = "Launched $name through NEXOS; saved profile '${profile.profile.label}'; no system changes applied.",
                    applied = false
                )
            )
            if (profile.autoTrackSessions && SessionTracker.active(sessions) == null) {
                startSession(packageName, name)
            }
        } else {
            Toast.makeText(context, "Cannot launch $name: it is not installed or has no launcher activity.", Toast.LENGTH_LONG).show()
        }
    }

    val grantShizukuConsent: () -> Unit = { shizukuConsent = true }
    val revokeShizukuConsent: () -> Unit = { shizukuConsent = false }
    val refreshShizuku: () -> Unit = { shizukuRefreshKey += 1 }
    val requestShizukuPermission: () -> Unit = {
        if (!ShizukuManager(context).requestPermission()) {
            Toast.makeText(context, "Could not request Shizuku permission. Make sure the Shizuku service is running.", Toast.LENGTH_LONG).show()
        }
        shizukuRefreshKey += 1
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue, secondary = Cyan, background = Navy,
            surface = Panel, onPrimary = White, onBackground = White,
            onSurface = White
        )
    ) {
        Scaffold(
            containerColor = Navy,
            bottomBar = {
                NavigationBar(
                    containerColor = Color(0xFF0B1426),
                    contentColor = White
                ) {
                    Page.values().forEach { item ->
                        NavigationBarItem(
                            selected = page == item,
                            onClick = { page = item },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, fontSize = 10.sp, maxLines = 1) },
                            alwaysShowLabel = false,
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
                    Page.Home -> HomeScreen(mode, sessions, activeSession, startSession, endSession, shizukuState)
                    Page.Library -> LibraryScreen(
                        library = library,
                        scanning = scanning,
                        error = scanError,
                        sessions = sessions,
                        shizuku = shizukuState,
                        selectedGame = selectedGame,
                        onOpenMonitor = { page = Page.Performance },
                        onOpenShizuku = { page = Page.Shizuku },
                        onRefresh = { refreshKey += 1 },
                        onGameClick = { game -> selectedGame = game },
                        onBackFromDetails = { selectedGame = null },
                        onLaunch = launchGame,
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
                        mode = next
                        prefs.edit().putString(KEY_MODE, next).apply()
                    }
                    Page.Settings -> SettingsScreen(mode, prefs, shizukuState) { next ->
                        mode = next
                        prefs.edit().putString(KEY_MODE, next).apply()
                    }
                    Page.Shizuku -> ShizukuScreen(shizukuState, grantShizukuConsent, revokeShizukuConsent, refreshShizuku, requestShizukuPermission)
                    Page.Dashboard -> DashboardScreen(
                        library = library,
                        selectedGame = dashboardGame,
                        mode = mode,
                        shizuku = shizukuState,
                        activeSession = activeSession,
                        onSelectGame = { game -> dashboardGame = game },
                        onOpenControlCenter = { game ->
                            selectedGame = game
                            page = Page.Library
                        },
                        onLaunch = launchGame,
                        onMode = { next ->
                            mode = next
                            prefs.edit().putString(KEY_MODE, next).apply()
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
    val activeElapsedMs = activeSession?.durationMs(now) ?: 0L
    val totalMs = SessionTracker.totalMs(sessions, now)
    val recentSessions = SessionTracker.recent(sessions, 5)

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
                    Text(formatDuration(s.durationMs(now)), color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
    shizuku: ShizukuState
) {
    val context = LocalContext.current
    val stats = rememberDeviceStats()
    ScreenColumn {
        Header("Gaming intelligence system", "NEXOS") {
            Box(Modifier.size(42.dp).clip(CircleShape).background(Blue.copy(.18f)), Alignment.Center) {
                Icon(Icons.Default.Bolt, null, tint = Cyan, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("YOUR DEVICE", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    Text("${Build.MANUFACTURER} ${Build.MODEL}", color = White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Android ${Build.VERSION.RELEASE}  •  API ${Build.VERSION.SDK_INT}", color = Muted, fontSize = 12.sp)
                }
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Blue.copy(.16f)).padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Text(mode.uppercase(), color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(15.dp))
            Text("ENTER THE GAME. CONTROL THE EXPERIENCE.", color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = .7.sp)
            Text("Device-aware tools. Honest metrics. No fake boosts.", color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(14.dp))
        Text("LIVE DEVICE SNAPSHOT", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("RAM USED", stats.ram, Icons.Default.Memory, Modifier.weight(1f))
            MetricTile("BATTERY", stats.battery, Icons.Default.BatteryStd, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("BATTERY TEMP", stats.temperature, Icons.Default.DeviceThermostat, Modifier.weight(1f))
            MetricTile("REFRESH RATE", stats.refresh, Icons.Default.DisplaySettings, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VerifiedUser, null, tint = Cyan)
                Spacer(Modifier.width(9.dp))
                Text("CAPABILITY STATUS", color = White, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            StatusLine("System memory", "System reported")
            StatusLine("Battery temperature", stats.temperature)
            StatusLine("GPU utilization / exact FPS", "Unavailable via universal public API")
            StatusLine("Shizuku privileged controls", if (shizuku.available) "Available with user consent" else "Unavailable")
        }
        Spacer(Modifier.height(12.dp))
        SessionsSection(sessions, activeSession, endSession)
        Spacer(Modifier.height(12.dp))
        Text("Nexos is running in Standard mode. Privileged changes are not applied in this build.", color = Muted, fontSize = 11.sp)
    }
}

internal data class DeviceStats(val ram: String, val battery: String, val temperature: String, val refresh: String)

internal enum class MetricState { AVAILABLE, LIMITED, UNSUPPORTED, PERMISSION_REQUIRED }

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
    return listOf(
        MetricInfo("memory", "Memory usage", MetricState.AVAILABLE, stats.ram, null),
        MetricInfo("process_memory", "App process memory", if (processMemory != null) MetricState.AVAILABLE else MetricState.UNSUPPORTED, processMemory ?: "Unavailable", if (processMemory != null) null else "Per-process memory is not available from the framework in this build."),
        MetricInfo("cpu_info", "CPU information", MetricState.LIMITED, "Not sampled", "Public Android APIs expose limited CPU detail in this build."),
        MetricInfo("cpu_utilization", "CPU utilization", MetricState.UNSUPPORTED, "Not sampled", "No reliable public CPU sampling source is available without framework access."),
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
    onGrantConsent: () -> Unit,
    onRevokeConsent: () -> Unit,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit
) {
    val context = LocalContext.current
    ScreenColumn {
        Header("Optional capability", "Shizuku")
        Spacer(Modifier.height(14.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("CONNECTION STATE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                shizuku.status.label,
                color = when (shizuku.status) {
                    ShizukuStatus.CONNECTED -> Cyan
                    ShizukuStatus.ERROR, ShizukuStatus.PERMISSION_DENIED, ShizukuStatus.UNSUPPORTED_VERSION -> Amber
                    else -> White
                },
                fontSize = 18.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(shizuku.guidance, color = Muted, fontSize = 12.sp)
            if (shizuku.errorMessage != null) {
                Spacer(Modifier.height(6.dp))
                Text("Error: ${shizuku.errorMessage}", color = Amber, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("SHIZUKU STATUS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Shizuku installed", if (shizuku.installed) "Yes" else "No")
            StatusLine("Service running", if (shizuku.serviceRunning) "Yes" else "No")
            StatusLine("Shizuku permission", if (shizuku.permissionGranted) "Granted" else "Not granted")
            StatusLine("NEXOS consent", if (shizuku.consentGranted) "Granted" else "Not granted")
            StatusLine("Connection verified", if (shizuku.connected) "Yes" else "No")
            StatusLine("Server version", shizuku.serverVersion?.toString() ?: "Unknown")
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("CAPABILITIES", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            shizuku.capabilities.forEach { capability ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, null, tint = Cyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(capability.name, color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(
                            capability.status.name,
                            color = if (capability.status == OperationStatus.AVAILABLE) Cyan else Muted,
                            fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                        )
                    }
                    Text(capability.note, color = Muted, fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("CONNECTION DIAGNOSTICS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            shizuku.diagnostics.forEach { diagnostic ->
                val separator = diagnostic.indexOf(":")
                if (separator >= 0) {
                    StatusLine(diagnostic.substring(0, separator), diagnostic.substring(separator + 1).trim())
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("HOW SHIZUKU WORKS IN NEXOS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            Text("Shizuku is an optional, user-installed service. NEXOS uses its official client API only to read connection and permission state. No privileged operation is executed in this build; anything that would need one is shown as UNSUPPORTED instead of reporting success. NEXOS never disables thermal protection and never runs arbitrary commands.", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(14.dp))
        if (shizuku.canRequestPermission) {
            Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth()) {
                Text("Request Shizuku permission")
            }
            Spacer(Modifier.height(8.dp))
        }
        if (shizuku.installed && shizuku.serviceRunning && shizuku.permissionGranted && !shizuku.consentGranted) {
            Button(onClick = onGrantConsent, modifier = Modifier.fillMaxWidth()) {
                Text("Enable advanced controls")
            }
            Spacer(Modifier.height(8.dp))
        }
        if (shizuku.consentGranted) {
            Button(onClick = onRevokeConsent, modifier = Modifier.fillMaxWidth()) {
                Text("Revoke consent")
            }
            Spacer(Modifier.height(8.dp))
        }
        if (shizuku.installed) {
            Button(onClick = {
                val launch = context.packageManager.getLaunchIntentForPackage(ShizukuManager.SHIZUKU_PACKAGE)
                if (launch == null || !GameDeviceInfo.startSafely(context, launch)) {
                    Toast.makeText(context, "Could not open the Shizuku app.", Toast.LENGTH_SHORT).show()
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Open Shizuku app")
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Check status")
        }
        Spacer(Modifier.height(12.dp))
        Text("Nexos continues to work normally without Shizuku. No game, performance or system data is collected or transmitted.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
internal fun rememberDeviceStats(): DeviceStats {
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
internal fun StatusLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(value, color = Muted, fontSize = 10.sp)
    }
}

@Composable
internal fun FilterPill(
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
    sessions: List<GameSession>,
    shizuku: ShizukuState,
    selectedGame: GameItem?,
    onOpenMonitor: () -> Unit,
    onOpenShizuku: () -> Unit,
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
        val currentEntry = library.firstOrNull { it.packageName == currentGame.packageName }
        GameControlCenterScreen(
            packageName = currentGame.packageName,
            gameName = currentEntry?.name ?: currentGame.name,
            entry = currentEntry,
            sessions = sessions,
            shizuku = shizuku,
            onBack = onBackFromDetails,
            onLaunch = onLaunch,
            onStartSession = onStartSession,
            onEndSession = onEndSession,
            onToggleFavorite = onToggleFavorite,
            onRemove = onRemove,
            onOpenMonitor = onOpenMonitor,
            onOpenShizuku = onOpenShizuku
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

internal fun formatDate(timestamp: Long): String {
    if (timestamp <= 0L) return "Unknown"
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestamp))
}

internal fun formatDuration(ms: Long): String {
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

private fun readBatteryStatus(context: Context): Pair<Int, Boolean> {
    val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
    val levelPercent = if (level >= 0 && scale > 0) (level * 100 / scale).toInt() else -1
    return Pair(levelPercent, charging)
}

private fun readThermalState(context: Context): Triple<Boolean, Int, String> {
    if (Build.VERSION.SDK_INT < 30) return Triple(false, -1, "Unavailable")
    val statusCode = context.getSystemService(PowerManager::class.java)?.getCurrentThermalStatus() ?: PowerManager.THERMAL_STATUS_NONE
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
    return Triple(true, statusCode, statusLabel)
}

private fun readStorageBytes(context: Context): Pair<Long, Long>? {
    val storageDir = context.getExternalFilesDir(null) ?: context.cacheDir ?: return null
    val statFs = android.os.StatFs(storageDir.path)
    val blockSize = statFs.blockSize.toLong()
    val totalBytes = blockSize * statFs.blockCount.toLong()
    val availableBytes = blockSize * statFs.availableBlocks.toLong()
    return Pair(availableBytes, totalBytes)
}

private fun readDisplayInfo(context: Context): Triple<Int, Int, Float>? {
    val display = if (Build.VERSION.SDK_INT >= 30) context.display else (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
    val displayMetrics = DisplayMetrics()
    display.getRealMetrics(displayMetrics)
    return Triple(displayMetrics.widthPixels, displayMetrics.heightPixels, display.refreshRate)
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

private fun loadSessions(context: Context): List<GameSession> =
    SessionTracker.parse(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_SESSIONS, null))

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

/** Returns true only if the launch intent was found and Android accepted it. Never throws. */
private fun launchApp(context: Context, packageName: String): Boolean {
    if (!PackageNames.isValid(packageName)) return false
    return try {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (e: Exception) {
        false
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
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("DEVICE OVERVIEW", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Android version", "Android ${Build.VERSION.RELEASE}  •  API ${Build.VERSION.SDK_INT}")
            StatusLine("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
            StatusLine("Memory used / total", stats.ram)
            StatusLine("Battery level", stats.battery)
            StatusLine("Battery temperature", stats.temperature)
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("MEMORY INFORMATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Memory used / total", stats.ram)
            StatusLine("Available memory", stats.ram)
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("BATTERY STATUS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Battery level", stats.battery)
            StatusLine("Charging", if (readBatteryStatus(context).second) "Charging" else "Not charging")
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
        Text("Nexos deliberately does not draw synthetic performance graphs. Metrics will appear only after a supported sampler is implemented.", color = Muted, fontSize = 12.sp)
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
            result[key] = obj.optString(key, "Balanced")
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
    return profiles[packageName] ?: modeDefault(context)
}

private fun modeDefault(context: Context): String {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_MODE, "Balanced") ?: "Balanced"
}

private fun setGameProfile(context: Context, packageName: String, profile: String) {
    val profiles = loadGameProfiles(context).toMutableMap()
    profiles[packageName] = profile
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
    var actionHistory by remember { mutableStateOf(loadActionHistory(context)) }

    ScreenColumn {
        Header("Device-aware control", "Optimizer")
        Spacer(Modifier.height(8.dp))
        Text("Select a profile. This foundation stores your choice, checks compatibility, records what was actually applied, and does not apply hidden system tweaks.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))

        Text("PROFILE SELECTION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(8.dp))
        OPTIMIZATION_PROFILES.forEach { profile ->
            val selected = mode == profile.name
            val selectable = profile.status == MetricState.AVAILABLE
            SurfaceCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(profile.name, color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(profile.description, color = Muted, fontSize = 11.sp)
                    }
                    RadioButton(
                        selected = selected && selectable,
                        onClick = { if (selectable) onMode(profile.name) },
                        enabled = selectable,
                        colors = RadioButtonDefaults.colors(selectedColor = Cyan, unselectedColor = Muted)
                    )
                }
                if (!selectable) {
                    Text("UNAVAILABLE • SAFETY-GATED", color = Amber, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        val current = OPTIMIZATION_PROFILES.firstOrNull { it.name == mode } ?: OPTIMIZATION_PROFILES.first()
        SurfaceCard(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text("PROFILE DETAILS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("Description", current.description)
            StatusLine("Intended use", current.intendedUse)
            StatusLine("Current status", current.status.name)
            Spacer(Modifier.height(8.dp))
            Text("Supported actions", color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            current.supportedActions.forEach { action -> Text("• $action", color = Muted, fontSize = 11.sp) }
            Spacer(Modifier.height(6.dp))
            Text("Compatibility requirements", color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            current.compatibilityRequirements.forEach { requirement -> Text("• $requirement", color = Muted, fontSize = 11.sp) }
            Spacer(Modifier.height(6.dp))
            Text("Expected trade-offs", color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            current.expectedTradeoffs.forEach { tradeoff -> Text("• $tradeoff", color = Muted, fontSize = 11.sp) }
        }
        Spacer(Modifier.height(12.dp))

        SurfaceCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Shield, null, tint = Cyan)
                Spacer(Modifier.width(8.dp))
                Text("Thermal protections are never disabled.", color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text("No hidden or irreversible system modifications. No silent app killing. No security protections disabled. No system settings changed without clear user consent.", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))

        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("CAPABILITY STATUS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            OPTIMIZATION_PROFILES.forEach { profile ->
                StatusLine(profile.name, profile.status.name)
            }
            Spacer(Modifier.height(8.dp))
            Text("No FPS improvement is claimed unless reliably measured.", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))

        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("RESET / REVERSAL", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { onMode("Standard") }, modifier = Modifier.fillMaxWidth()) {
                Text("Reset to Standard")
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                clearActionHistory(context)
                actionHistory = emptyList()
            }, modifier = Modifier.fillMaxWidth()) {
                Text("Reset action history")
            }
        }
        Spacer(Modifier.height(12.dp))

        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("ACTION HISTORY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            if (actionHistory.isEmpty()) {
                Text("No actions recorded yet.", color = Muted, fontSize = 12.sp)
            } else {
                actionHistory.take(10).forEach { action ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(action.gameName.ifEmpty { action.gamePackage }, color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(action.profile, color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(action.description, color = Muted, fontSize = 10.sp)
                        Text(if (action.applied) "Applied" else "Not applied", color = if (action.applied) Cyan else Amber, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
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
    onOpenControlCenter: (GameItem) -> Unit,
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
                    DashboardCenterPanel(context, selectedGame, mode, activeSession, onLaunch, onMode, onStartSession, onEndSession, onOpenControlCenter)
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
            DashboardCenterPanel(context, selectedGame, mode, activeSession, onLaunch, onMode, onStartSession, onEndSession, onOpenControlCenter)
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
private fun DashboardCenterPanel(
    context: Context,
    selectedGame: GameItem?,
    mode: String,
    activeSession: GameSession?,
    onLaunch: (String) -> Unit,
    onMode: (String) -> Unit,
    onStartSession: (String, String) -> Unit,
    onEndSession: () -> Unit,
    onOpenControlCenter: (GameItem) -> Unit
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
            Button(onClick = { onLaunch(selectedGame.packageName) }, modifier = Modifier.fillMaxWidth()) {
                Text("Launch ${selectedGame.name}")
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { onOpenControlCenter(selectedGame) }, modifier = Modifier.fillMaxWidth()) {
                Text("Open Game Control Center")
            }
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
        StatusLine("Charging", if (readBatteryStatus(context).second) "Charging" else "Not charging")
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
    val settingsContext = LocalContext.current
    val versionLabel = remember { UpdateManager(settingsContext).let { "NEXOS ${it.currentVersionName()} • build ${it.currentVersionCode()}" } }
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
            StatusLine("Shizuku", shizuku.status.label)
            StatusLine("Floating overlay", "Optional · see below")
            StatusLine("Signed update manager", "Implemented · no server configured")
            StatusLine("Session history", "Integrated · local persistence")
        }
        Spacer(Modifier.height(12.dp))
        OverlayControls()
        Spacer(Modifier.height(12.dp))
        UpdateCenter()
        Spacer(Modifier.height(12.dp))
        Text(versionLabel, color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun UpdateCenter() {
    val context = LocalContext.current
    val updateManager = remember { UpdateManager(context) }
    var checkResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var checking by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf(updateManager.loadUpdateHistory()) }

    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("UPDATE CENTER", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(8.dp))
        StatusLine("Current version", updateManager.currentVersionName() + " (code " + updateManager.currentVersionCode() + ")")
        StatusLine("Update server", updateManager.updateServerUrl ?: "Not configured")
        StatusLine("Install permission", if (updateManager.canRequestPackageInstalls()) "Granted" else "Required")
        if (updateManager.updateServerUrl.isNullOrBlank()) {
            Text("No update server is configured in this build. Nexos cannot check for updates.", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            checking = true
            errorMessage = null
            val result = updateManager.checkForUpdate()
            checking = false
            checkResult = result
            if (result.state == UpdateState.ERROR) errorMessage = result.message
            updateManager.recordUpdateHistory("CHECK", result.message)
            history = updateManager.loadUpdateHistory()
        }, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
            Text(if (checking) "Checking…" else "Check for updates")
        }
        checkResult?.let { result ->
            Spacer(Modifier.height(8.dp))
            StatusLine("Update status", result.state.name)
            Text(result.message, color = Muted, fontSize = 11.sp)
            result.release?.let { release ->
                Spacer(Modifier.height(8.dp))
                Text("RELEASE INFORMATION", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                StatusLine("Latest version", release.versionName + " (code " + release.versionCode + ")")
                if (release.changelog.isNotEmpty()) {
                    Text(release.changelog, color = Muted, fontSize = 11.sp)
                }
                StatusLine("Verification", "HTTPS + SHA-256 + signature match required")
                if (result.state == UpdateState.UPDATE_AVAILABLE) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        progress = 0
                        errorMessage = null
                        val dest = java.io.File(context.cacheDir, "updates/update-" + release.versionName + ".apk")
                        dest.parentFile?.mkdirs()
                        val ok = updateManager.downloadUpdate(release.downloadUrl, dest) { p -> progress = p }
                        if (!ok) {
                            errorMessage = "Download failed"
                            progress = 0
                        } else if (!updateManager.verifyChecksum(dest, release.sha256)) {
                            errorMessage = "Checksum verification failed"
                            dest.delete()
                            progress = 0
                        } else if (!updateManager.verifyApkSignature(dest.absolutePath)) {
                            errorMessage = "Signature verification failed"
                            dest.delete()
                            progress = 0
                        } else {
                            val intent = updateManager.installUpdate(dest)
                            if (intent != null) context.startActivity(intent) else errorMessage = "Install permission required or verification failed"
                        }
                        history = updateManager.loadUpdateHistory()
                    }, modifier = Modifier.fillMaxWidth()) { Text("Download & verify update") }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Download progress: $progress%", color = Muted, fontSize = 11.sp)
        if (errorMessage != null) {
            Text(errorMessage ?: "", color = Amber, fontSize = 11.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text("INSTALLATION PERMISSIONS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Text("Installing updates requires Android's 'Install unknown apps' permission. Nexos hands verified updates to Android's system installer, which asks you to confirm; it never silently installs, never bypasses Android protections, never stores signing secrets, and never embeds private signing keys.", color = Muted, fontSize = 11.sp)
        Button(onClick = {
            val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + context.packageName))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }, modifier = Modifier.fillMaxWidth()) { Text("Manage install permission") }
        Spacer(Modifier.height(8.dp))
        Text("UPDATE HISTORY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        if (history.isEmpty()) {
            Text("No update history.", color = Muted, fontSize = 12.sp)
        } else {
            history.take(10).forEach { entry ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.type, color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(entry.description, color = Muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun OverlayControls() {
    val context = LocalContext.current
    var permissionGranted by remember { mutableStateOf(android.provider.Settings.canDrawOverlays(context)) }
    var overlayEnabled by remember { mutableStateOf(false) }

    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("FLOATING OVERLAY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(8.dp))
        Text("An optional floating Nexos control over games. It shows session timer, battery, thermal status and your selected profile. It never blocks touch input, runs no background processing when disabled, and can be closed or disabled at any time.", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        StatusLine("Overlay permission", if (permissionGranted) "Granted" else "Not granted")
        StatusLine("Overlay enabled", if (overlayEnabled) "Yes" else "No")
        Button(onClick = {
            val intent = Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + context.packageName))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Grant overlay permission")
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { permissionGranted = android.provider.Settings.canDrawOverlays(context) }, modifier = Modifier.fillMaxWidth()) {
            Text("Re-check permission")
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            val granted = android.provider.Settings.canDrawOverlays(context)
            permissionGranted = granted
            if (granted) {
                val serviceIntent = Intent(context, OverlayService::class.java)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(serviceIntent) else context.startService(serviceIntent)
                overlayEnabled = true
            }
        }, enabled = permissionGranted, modifier = Modifier.fillMaxWidth()) {
            Text("Enable floating overlay")
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            context.stopService(Intent(context, OverlayService::class.java))
            overlayEnabled = false
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Disable floating overlay")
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
