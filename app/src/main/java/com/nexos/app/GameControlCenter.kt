package com.nexos.app

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val Violet = Color(0xFF8B5CF6)
private val Graphite = Color(0xFF1A2236)
private val GraphiteTop = Color(0xFF1F2B47)

/** SharedPreferences-backed implementation of the storage abstraction used by [GameSettingsStore]. */
internal class PrefsKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
}

private enum class GccDialog { TEMPERATURE, MEMORY, ANDROID_SETTINGS }

private data class DisplaySnapshot(val caps: DisplayCaps, val brightnessPercent: Int?, val timeoutMs: Long?)

private data class CapabilityItem(
    val label: String,
    val status: MetricState,
    val note: String,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null
)

private fun formatDateTime(timestamp: Long): String =
    if (timestamp <= 0L) "Unknown" else SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestamp))

private fun Context.findComponentActivity(): ComponentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is ComponentActivity) return c
        c = c.baseContext
    }
    return null
}

@Composable
private fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        val pref = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_REDUCED_MOTION, false)
        val scale = try {
            android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } catch (e: Exception) {
            1f
        }
        pref || scale == 0f
    }
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

// ---------------------------------------------------------------------------------------------
// Entry point
// ---------------------------------------------------------------------------------------------

@Composable
internal fun GameControlCenterScreen(
    packageName: String,
    gameName: String,
    entry: GameEntry?,
    sessions: List<GameSession>,
    shizuku: ShizukuState,
    onBack: () -> Unit,
    onLaunch: (String) -> Unit,
    onStartSession: (String, String) -> Unit,
    onEndSession: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onRemove: (String) -> Unit,
    onOpenMonitor: () -> Unit,
    onOpenShizuku: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()
    val scroll = rememberScrollState()
    val configuration = LocalConfiguration.current
    val wide = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || configuration.screenWidthDp >= 720

    var viewportCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var profileCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dialog by remember { mutableStateOf<GccDialog?>(null) }

    // Re-read permissions and package state whenever the user comes back (e.g. from Android settings).
    var resumeTick by remember { mutableStateOf(0) }
    DisposableEffect(context) {
        val owner = context.findComponentActivity()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick += 1
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    if (!PackageNames.isValid(packageName)) {
        Column(
            Modifier.fillMaxSize().background(Navy).statusBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GccHeader(onBack)
            GlassCard(Modifier.fillMaxWidth(), accent = Amber) {
                SectionTitle("INVALID PACKAGE", Amber)
                Spacer(Modifier.height(8.dp))
                Text("This library entry has an invalid package name, so NEXOS cannot open, launch or store settings for it.", color = White, fontSize = 13.sp)
            }
        }
        return
    }

    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val store = remember {
        GameSettingsStore(PrefsKeyValueStore(prefs)) { GameProfile.fromLegacy(prefs.getString(KEY_MODE, null)) }
    }
    var settings by remember(packageName) { mutableStateOf(store.get(packageName)) }
    val updateSettings: (GameSettings) -> Unit = { next ->
        if (store.save(packageName, next)) {
            settings = store.get(packageName)
        } else {
            toast(context, "Could not save settings for this game")
        }
    }

    val displayName = gameName.ifBlank { packageName }
    val installedInfo by produceState<InstalledGameInfo?>(initialValue = null, packageName, resumeTick) {
        value = withContext(Dispatchers.IO) { GameDeviceInfo.loadInstalledInfo(context, packageName) }
    }
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, packageName, resumeTick) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(144, 144).asImageBitmap() }.getOrNull()
        }
    }
    val displaySnapshot by produceState<DisplaySnapshot?>(initialValue = null, resumeTick) {
        value = withContext(Dispatchers.IO) {
            DisplaySnapshot(
                GameDeviceInfo.displayCaps(context),
                GameDeviceInfo.systemBrightnessPercent(context),
                GameDeviceInfo.screenTimeoutMs(context)
            )
        }
    }

    val stats = rememberDeviceStats()
    val thermalCode = remember(resumeTick, stats) { GameDeviceInfo.thermalStatusCode(context) }
    val overlayGranted = remember(resumeTick) { android.provider.Settings.canDrawOverlays(context) }
    val notificationsEnabled = remember(resumeTick) {
        try { NotificationManagerCompat.from(context).areNotificationsEnabled() } catch (e: Exception) { false }
    }

    val activeSession = SessionTracker.active(sessions)
    val activeHere = activeSession != null && activeSession.packageName == packageName
    val activeElsewhere = activeSession != null && !activeHere
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(activeSession?.startedAt, activeSession?.packageName) {
        now = System.currentTimeMillis()
        while (activeSession != null) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }

    val info = installedInfo
    val canLaunch = info != null && info.installed && info.launchable

    val openAndroidSettings: (AndroidSettingsTarget) -> Unit = { target ->
        if (!GameDeviceInfo.openSettings(context, target, packageName)) {
            toast(context, "This device has no ${target.label.lowercase(Locale.getDefault())} screen")
        }
    }
    val scrollToProfile: () -> Unit = {
        val c = profileCoords
        val v = viewportCoords
        if (c != null && v != null && c.isAttached && v.isAttached) {
            val delta = c.positionInRoot().y - v.positionInRoot().y
            scope.launch { scroll.animateScrollTo((scroll.value + delta).toInt().coerceAtLeast(0)) }
        }
    }

    val capabilityItems = buildCapabilityItems(
        info = info,
        displayCaps = displaySnapshot?.caps,
        thermalAvailable = thermalCode != null,
        overlayGranted = overlayGranted,
        notificationsEnabled = notificationsEnabled,
        shizuku = shizuku,
        onOverlay = { openAndroidSettings(AndroidSettingsTarget.OVERLAY) },
        onNotifications = { openAndroidSettings(AndroidSettingsTarget.NOTIFICATIONS) },
        onShizuku = onOpenShizuku
    )

    val leftSections: @Composable ColumnScope.() -> Unit = {
        GccHero(
            name = displayName, packageName = packageName, icon = iconBitmap, info = info,
            settings = settings, activeHere = activeHere, favorite = entry?.favorite == true,
            canLaunch = canLaunch, onLaunch = { onLaunch(packageName) },
            onFavorite = { onToggleFavorite(packageName) }
        )
        Spacer(Modifier.height(12.dp))
        GccProfileCard(
            settings = settings,
            onChange = updateSettings,
            onOpenSettings = openAndroidSettings,
            modifier = Modifier.onGloballyPositioned { profileCoords = it }
        )
        Spacer(Modifier.height(12.dp))
        GccSessionCard(
            gameName = displayName, packageName = packageName, sessions = sessions, active = activeSession,
            activeHere = activeHere, activeElsewhere = activeElsewhere, now = now,
            installed = info?.installed == true, autoTrack = settings.autoTrackSessions,
            onAutoTrack = { updateSettings(settings.copy(autoTrackSessions = it)) },
            onStart = { onStartSession(packageName, displayName) }, onEnd = onEndSession,
            reducedMotion = reducedMotion
        )
        Spacer(Modifier.height(12.dp))
        GccInstalledCard(info, entry)
    }

    val rightSections: @Composable ColumnScope.() -> Unit = {
        GccTelemetryCard(stats, thermalCode, settings, reducedMotion)
        Spacer(Modifier.height(12.dp))
        GccToolsCard(
            canLaunch = canLaunch, activeHere = activeHere, canStart = info?.installed == true && !activeElsewhere,
            onLaunch = { onLaunch(packageName) },
            onToggleSession = { if (activeHere) onEndSession() else onStartSession(packageName, displayName) },
            onMonitor = onOpenMonitor,
            onTemperature = { dialog = GccDialog.TEMPERATURE },
            onRam = { dialog = GccDialog.MEMORY },
            onProfile = scrollToProfile,
            onAndroidSettings = { dialog = GccDialog.ANDROID_SETTINGS },
            onShizuku = onOpenShizuku
        )
        Spacer(Modifier.height(12.dp))
        GccDisplayCard(displaySnapshot, settings, onOpenDisplay = { openAndroidSettings(AndroidSettingsTarget.DISPLAY) })
        Spacer(Modifier.height(12.dp))
        GccCapabilityCard(capabilityItems)
        Spacer(Modifier.height(12.dp))
        GccShizukuCard(shizuku, onOpenShizuku)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1730), Navy, Color(0xFF0A0F22))))
            .statusBarsPadding()
            .onGloballyPositioned { viewportCoords = it }
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        GccHeader(onBack)
        Spacer(Modifier.height(8.dp))
        if (wide) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), content = leftSections)
                Column(Modifier.weight(1f), content = rightSections)
            }
        } else {
            Column(Modifier.fillMaxWidth()) {
                leftSections()
                Spacer(Modifier.height(12.dp))
                rightSections()
            }
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = {
            onRemove(packageName)
            onBack()
        }) {
            Icon(Icons.Default.Delete, null, tint = Amber, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Remove from library", color = Amber)
        }
        Spacer(Modifier.height(28.dp))
    }

    when (dialog) {
        GccDialog.TEMPERATURE -> {
            val detail = remember(dialog) { GameDeviceInfo.temperatureDetail(context) }
            GccInfoDialog("Device temperature", onDismiss = { dialog = null }) {
                StatusLine("Battery temperature", detail.batteryTempC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "Unavailable")
                StatusLine("Thermal status", detail.thermalStatusLabel ?: "Unavailable (needs Android 10+)")
                StatusLine("Thermal headroom", detail.thermalHeadroom?.let { String.format(Locale.US, "%.2f", it) } ?: "Unavailable")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Battery temperature is the only temperature Android exposes to ordinary apps. Thermal headroom (Android 11+, when the device reports it) is a forecast where 1.0 means severe throttling. CPU/GPU temperatures are not available.",
                    color = Muted, fontSize = 11.sp
                )
            }
        }
        GccDialog.MEMORY -> {
            val detail = remember(dialog) { GameDeviceInfo.memoryDetail(context) }
            GccInfoDialog("Memory (RAM)", onDismiss = { dialog = null }) {
                if (detail == null) {
                    Text("Memory information is unavailable.", color = Muted, fontSize = 12.sp)
                } else {
                    StatusLine("Total", "${detail.totalMb} MB")
                    StatusLine("Used", "${detail.usedMb} MB")
                    StatusLine("Available", "${detail.availableMb} MB")
                    StatusLine("Low-memory threshold", "${detail.lowMemoryThresholdMb} MB")
                    StatusLine("Low memory now", if (detail.lowMemory) "Yes" else "No")
                }
            }
        }
        GccDialog.ANDROID_SETTINGS -> {
            GccInfoDialog("Android settings", onDismiss = { dialog = null }) {
                AndroidSettingsTarget.values().forEach { target ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                            dialog = null
                            openAndroidSettings(target)
                        }.padding(vertical = 10.dp, horizontal = 4.dp)
                    ) {
                        Text(target.label, color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(target.detail, color = Muted, fontSize = 11.sp)
                    }
                }
            }
        }
        null -> Unit
    }
}

private fun buildCapabilityItems(
    info: InstalledGameInfo?,
    displayCaps: DisplayCaps?,
    thermalAvailable: Boolean,
    overlayGranted: Boolean,
    notificationsEnabled: Boolean,
    shizuku: ShizukuState,
    onOverlay: () -> Unit,
    onNotifications: () -> Unit,
    onShizuku: () -> Unit
): List<CapabilityItem> {
    val items = mutableListOf<CapabilityItem>()
    items += when {
        info == null -> CapabilityItem("Launch via NEXOS", MetricState.LIMITED, "Checking package…")
        info.installed && info.launchable -> CapabilityItem("Launch via NEXOS", MetricState.AVAILABLE, "Game has a launcher activity.")
        info.installed -> CapabilityItem("Launch via NEXOS", MetricState.UNSUPPORTED, "Installed but exposes no launcher activity.")
        else -> CapabilityItem("Launch via NEXOS", MetricState.UNSUPPORTED, "App is not installed.")
    }
    items += CapabilityItem("Session tracking (launched via NEXOS)", MetricState.AVAILABLE, "Start, end and history are stored on this device.")
    items += CapabilityItem("Detect games launched outside NEXOS", MetricState.UNSUPPORTED, "Would need Usage Access; not implemented in this build.")
    items += if (thermalAvailable) CapabilityItem("Thermal status", MetricState.AVAILABLE, "Reported by Android.")
    else CapabilityItem("Thermal status", MetricState.UNSUPPORTED, "Needs Android 10+ and device support.")
    items += when {
        displayCaps == null -> CapabilityItem("Refresh-rate information", MetricState.LIMITED, "Checking display…")
        displayCaps.currentHz == null -> CapabilityItem("Refresh-rate information", MetricState.UNSUPPORTED, displayCaps.error ?: "Not reported.")
        displayCaps.supportedHz.isEmpty() -> CapabilityItem("Refresh-rate information", MetricState.LIMITED, "Current rate only; supported modes not reported.")
        else -> CapabilityItem("Refresh-rate information", MetricState.AVAILABLE, "Current and supported rates reported by Android.")
    }
    items += if (overlayGranted) CapabilityItem("Floating overlay permission", MetricState.AVAILABLE, "Granted.")
    else CapabilityItem("Floating overlay permission", MetricState.PERMISSION_REQUIRED, "Optional. Needed only for the overlay.", "Open", onOverlay)
    items += if (notificationsEnabled) CapabilityItem("Notifications (overlay service)", MetricState.AVAILABLE, "Enabled.")
    else CapabilityItem("Notifications (overlay service)", MetricState.PERMISSION_REQUIRED, "Optional. The overlay's foreground notification may be hidden.", "Open", onNotifications)
    items += when (shizuku.status) {
        ShizukuStatus.CONNECTED -> CapabilityItem("Shizuku connection", MetricState.LIMITED, "Connected; status-only in this build.", "Open", onShizuku)
        else -> CapabilityItem("Shizuku connection", MetricState.UNSUPPORTED, shizuku.status.label + ". Optional.", "Open", onShizuku)
    }
    items += CapabilityItem("Per-game system tuning", MetricState.UNSUPPORTED, "No safe, reversible operation is implemented. Profiles are saved preferences.")
    items += CapabilityItem("GPU utilization / FPS", MetricState.UNSUPPORTED, "No public API. NEXOS never fakes these values.")
    return items
}

// ---------------------------------------------------------------------------------------------
// Shared building blocks
// ---------------------------------------------------------------------------------------------

@Composable
private fun GlassCard(modifier: Modifier = Modifier, accent: Color = Cyan, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(GraphiteTop, Graphite)))
            .border(1.dp, Brush.linearGradient(listOf(accent.copy(alpha = .55f), Violet.copy(alpha = .22f))), shape)
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun SectionTitle(text: String, accent: Color = Cyan) {
    Text(text, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
}

@Composable
private fun StatusChip(text: String, color: Color) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        Modifier.clip(shape).background(color.copy(alpha = .15f)).border(1.dp, color.copy(alpha = .5f), shape)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(text, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PulseDot(color: Color, reducedMotion: Boolean) {
    val a = if (reducedMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "pulse")
        transition.animateFloat(
            initialValue = .35f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
            label = "pulseAlpha"
        ).value
    }
    Box(Modifier.size(8.dp).alpha(a).clip(CircleShape).background(color))
}

@Composable
private fun GccHeader(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back to library", tint = White) }
        Column(Modifier.weight(1f)) {
            Text("GAME CONTROL CENTER", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text("Command console", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun GccInfoDialog(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = Cyan) } },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), content = content) },
        containerColor = Graphite,
        titleContentColor = White,
        textContentColor = Muted
    )
}

// ---------------------------------------------------------------------------------------------
// Sections
// ---------------------------------------------------------------------------------------------

@Composable
private fun GccHero(
    name: String,
    packageName: String,
    icon: ImageBitmap?,
    info: InstalledGameInfo?,
    settings: GameSettings,
    activeHere: Boolean,
    favorite: Boolean,
    canLaunch: Boolean,
    onLaunch: () -> Unit,
    onFavorite: () -> Unit
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)).background(Panel2), Alignment.Center) {
                if (icon != null) {
                    Image(bitmap = icon, contentDescription = name, modifier = Modifier.size(72.dp))
                } else {
                    Text(name.take(1).uppercase(), color = Cyan, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(packageName, color = Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onFavorite) {
                Icon(
                    if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    if (favorite) "Remove from favorites" else "Add to favorites",
                    tint = if (favorite) Amber else Muted
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                info == null -> StatusChip("CHECKING", Muted)
                info.installed -> StatusChip("INSTALLED", Cyan)
                else -> StatusChip("NOT INSTALLED", Amber)
            }
            StatusChip(settings.profile.label.uppercase(Locale.getDefault()), Violet)
            if (activeHere) StatusChip("SESSION ACTIVE", Cyan)
        }
        if (info != null && !info.installed) {
            Spacer(Modifier.height(10.dp))
            Text(
                info.error?.let { "Package information could not be read ($it)." }
                    ?: "This app is no longer installed. Your saved settings and session history are kept; you can remove it from the library.",
                color = Amber, fontSize = 12.sp
            )
        } else if (info != null && info.installed && !info.launchable) {
            Spacer(Modifier.height(10.dp))
            Text("This app has no launcher activity, so NEXOS cannot open it.", color = Amber, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onLaunch,
            enabled = canLaunch,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Cyan, contentColor = Navy,
                disabledContainerColor = Panel2, disabledContentColor = Muted
            )
        ) {
            Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Launch game", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun GccInstalledCard(info: InstalledGameInfo?, entry: GameEntry?) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("INSTALLED GAME INFORMATION")
        Spacer(Modifier.height(8.dp))
        if (info == null) {
            Text("Reading package information…", color = Muted, fontSize = 12.sp)
        } else if (!info.installed) {
            StatusLine("Status", "Not installed")
            StatusLine("In library since", formatDate(entry?.addedAt ?: 0L))
        } else {
            StatusLine("Version", (info.versionName ?: "unknown") + (info.versionCode?.let { " (code $it)" } ?: ""))
            StatusLine("First installed", formatDate(info.firstInstallTime ?: 0L))
            StatusLine("Last updated", formatDate(info.lastUpdateTime ?: 0L))
            StatusLine("Target SDK", info.targetSdk?.toString() ?: "Unknown")
            StatusLine("Launcher activity", if (info.launchable) "Available" else "None")
            StatusLine("In library since", formatDate(entry?.addedAt ?: 0L))
            StatusLine("Classified as game", if (entry?.isGame == true) "Yes (by you)" else "No")
        }
    }
}

@Composable
private fun ProfileOption(profile: GameProfile, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) Violet.copy(alpha = .22f) else Panel2.copy(alpha = .7f))
            .border(1.dp, if (selected) Violet else Muted.copy(alpha = .25f), shape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(profile.label, color = if (selected) White else Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(profile.tagline, color = Muted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun GccProfileCard(
    settings: GameSettings,
    onChange: (GameSettings) -> Unit,
    onOpenSettings: (AndroidSettingsTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier.fillMaxWidth(), accent = Violet) {
        SectionTitle("PERFORMANCE PROFILE", Violet)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusChip(if (settings.updatedAt > 0L) "SAVED · ${formatDateTime(settings.updatedAt)}" else "DEFAULT · NOT SAVED YET", Cyan)
            StatusChip("APPLIED TO ANDROID: NONE · NO SYSTEM CHANGES", Amber)
        }
        Spacer(Modifier.height(10.dp))
        val profiles = GameProfile.values()
        for (rowStart in profiles.indices step 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                for (i in rowStart until minOf(rowStart + 2, profiles.size)) {
                    ProfileOption(profiles[i], settings.profile == profiles[i], Modifier.weight(1f)) {
                        onChange(settings.withProfile(profiles[i]))
                    }
                }
            }
        }
        Text(settings.profile.description, color = White, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        settings.profile.guidance.forEach { line ->
            Text("• $line", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 2.dp))
        }
        Spacer(Modifier.height(10.dp))
        SectionTitle("SAVED PREFERENCES", Violet)
        Spacer(Modifier.height(6.dp))
        if (settings.profile == GameProfile.CUSTOM) {
            Text("Refresh-rate preference", color = White, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RefreshPreference.values().forEach { pref ->
                    FilterPill(
                        selected = settings.refreshPreference == pref,
                        label = pref.label,
                        onClick = { onChange(settings.copy(refreshPreference = pref)) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            GccSwitchRow(
                "Thermal alert in NEXOS",
                "Show a warning on this screen when Android reports Moderate throttling or worse. Applied by NEXOS only.",
                settings.thermalAlert
            ) { onChange(settings.copy(thermalAlert = it)) }
        } else {
            StatusLine("Refresh-rate preference", settings.refreshPreference.label)
            StatusLine("Thermal alert in NEXOS", if (settings.thermalAlert) "On" else "Off")
            Text("Switch to Custom to edit these values.", color = Muted, fontSize = 10.sp)
        }
        if (settings.profile == GameProfile.PERFORMANCE) {
            TextButton(onClick = { onOpenSettings(AndroidSettingsTarget.DISPLAY) }) { Text("Open Display settings", color = Cyan) }
        } else if (settings.profile == GameProfile.BATTERY_SAVER) {
            TextButton(onClick = { onOpenSettings(AndroidSettingsTarget.BATTERY_SAVER) }) { Text("Open Battery Saver settings", color = Cyan) }
        }
    }
}

@Composable
private fun GccSwitchRow(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 10.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked, onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(checkedThumbColor = White, checkedTrackColor = Violet)
        )
    }
}

@Composable
private fun GccSessionCard(
    gameName: String,
    packageName: String,
    sessions: List<GameSession>,
    active: GameSession?,
    activeHere: Boolean,
    activeElsewhere: Boolean,
    now: Long,
    installed: Boolean,
    autoTrack: Boolean,
    onAutoTrack: (Boolean) -> Unit,
    onStart: () -> Unit,
    onEnd: () -> Unit,
    reducedMotion: Boolean
) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("SESSION TRACKING")
        Spacer(Modifier.height(8.dp))
        if (active != null && activeHere) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulseDot(Cyan, reducedMotion)
                Spacer(Modifier.width(8.dp))
                Text("ACTIVE SESSION", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            }
            Text(formatDuration(active.durationMs(now)), color = White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text("Started ${formatDateTime(active.startedAt)} · counts wall-clock time, even if NEXOS is closed", color = Muted, fontSize = 10.sp)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onEnd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Navy)
            ) {
                Icon(Icons.Default.Stop, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("End session", fontWeight = FontWeight.Bold)
            }
        } else if (active != null && activeElsewhere) {
            Text("Another session is active: ${active.gameName} (${formatDuration(active.durationMs(now))}).", color = Amber, fontSize = 12.sp)
            Text("Only one session can run at a time. End it before starting a new one.", color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onEnd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp)) {
                Text("End ${active.gameName} session", color = Amber, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text("No active session.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onStart, enabled = installed, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = White, disabledContainerColor = Panel2, disabledContentColor = Muted)
            ) {
                Icon(Icons.Default.Timer, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Start session", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        GccSwitchRow(
            "Auto-start when launched via NEXOS",
            "Starts a session when you press Launch here, unless one is already running.",
            autoTrack, onAutoTrack
        )
        Divider(color = Muted.copy(alpha = .18f))
        Spacer(Modifier.height(6.dp))
        StatusLine("Tracked time · this game", formatDuration(SessionTracker.totalMsFor(sessions, packageName, now)))
        StatusLine("Tracked time · all games", formatDuration(SessionTracker.totalMs(sessions, now)))
        Spacer(Modifier.height(6.dp))
        SectionTitle("RECENT SESSIONS · $gameName".uppercase(Locale.getDefault()))
        Spacer(Modifier.height(4.dp))
        val recent = SessionTracker.recent(sessions, 5, packageName)
        if (recent.isEmpty()) {
            Text("No sessions recorded for this game yet.", color = Muted, fontSize = 12.sp)
        } else {
            recent.forEach { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDateTime(s.startedAt), color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(
                        if (s.isActive) "active · ${formatDuration(s.durationMs(now))}" else formatDuration(s.durationMs(now)),
                        color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Limitation: only games launched through NEXOS are tracked automatically. Games opened from your home screen are not detected (this would need Usage Access, which is not implemented).",
            color = Muted, fontSize = 10.sp
        )
    }
}

@Composable
private fun GccStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Panel2.copy(alpha = .7f)).padding(12.dp)) {
        Text(value, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = Muted, fontSize = 9.sp, letterSpacing = .8.sp)
    }
}

@Composable
private fun GccTelemetryCard(stats: DeviceStats, thermalCode: Int?, settings: GameSettings, reducedMotion: Boolean) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PulseDot(Cyan, reducedMotion)
            Spacer(Modifier.width(8.dp))
            SectionTitle("LIVE TELEMETRY · SYSTEM REPORTED")
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GccStat("RAM USED", stats.ram, Modifier.weight(1f))
            GccStat("BATTERY TEMP", stats.temperature, Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GccStat("THERMAL", thermalCode?.let { GameDeviceInfo.thermalLabel(it) } ?: "Unavailable", Modifier.weight(1f))
            GccStat("BATTERY", stats.battery, Modifier.weight(1f))
        }
        val throttled = thermalCode != null && thermalCode >= android.os.PowerManager.THERMAL_STATUS_MODERATE
        if (settings.thermalAlert && throttled && thermalCode != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Amber.copy(alpha = .14f)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Warning, null, tint = Amber, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Android reports: ${GameDeviceInfo.thermalLabel(thermalCode)}. Consider pausing heavy gameplay to let the device cool.", color = Amber, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("GPU load and FPS are not shown: Android exposes no reliable public source, and NEXOS never invents values.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, (if (enabled) Cyan else Muted).copy(alpha = .45f)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Cyan, disabledContentColor = Muted.copy(alpha = .6f))
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
private fun GccToolsCard(
    canLaunch: Boolean,
    activeHere: Boolean,
    canStart: Boolean,
    onLaunch: () -> Unit,
    onToggleSession: () -> Unit,
    onMonitor: () -> Unit,
    onTemperature: () -> Unit,
    onRam: () -> Unit,
    onProfile: () -> Unit,
    onAndroidSettings: () -> Unit,
    onShizuku: () -> Unit
) {
    GlassCard(Modifier.fillMaxWidth(), accent = Violet) {
        SectionTitle("GAMING TOOLS", Violet)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton(Icons.Default.PlayArrow, "Open game", Modifier.weight(1f), canLaunch, onLaunch)
            ToolButton(
                if (activeHere) Icons.Default.Stop else Icons.Default.Timer,
                if (activeHere) "Stop session" else "Start session",
                Modifier.weight(1f), activeHere || canStart, onToggleSession
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton(Icons.Default.ShowChart, "Performance monitor", Modifier.weight(1f), true, onMonitor)
            ToolButton(Icons.Default.Tune, "Profile settings", Modifier.weight(1f), true, onProfile)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton(Icons.Default.DeviceThermostat, "Device temperature", Modifier.weight(1f), true, onTemperature)
            ToolButton(Icons.Default.Memory, "RAM information", Modifier.weight(1f), true, onRam)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton(Icons.Default.Settings, "Android settings", Modifier.weight(1f), true, onAndroidSettings)
            ToolButton(Icons.Default.Shield, "Shizuku status", Modifier.weight(1f), true, onShizuku)
        }
    }
}

@Composable
private fun GccDisplayCard(snapshot: DisplaySnapshot?, settings: GameSettings, onOpenDisplay: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("DISPLAY CONTROL CENTER")
        Spacer(Modifier.height(6.dp))
        StatusChip("SAVED PREFERENCE · NOT APPLIED BY NEXOS", Amber)
        Spacer(Modifier.height(8.dp))
        if (snapshot == null) {
            Text("Reading display capabilities…", color = Muted, fontSize = 12.sp)
        } else {
            val caps = snapshot.caps
            StatusLine("Refresh rate now", caps.currentHz?.let { GameDeviceInfo.formatHz(it) } ?: "Unavailable")
            StatusLine(
                "Supported rates",
                if (caps.supportedHz.isEmpty()) "Not reported" else caps.supportedHz.joinToString(" / ") { GameDeviceInfo.formatHz(it) }
            )
            StatusLine("Resolution", caps.resolution ?: "Unavailable")
            StatusLine("System brightness", snapshot.brightnessPercent?.let { "$it%" } ?: "Unavailable")
            StatusLine("Screen timeout", snapshot.timeoutMs?.let { GameDeviceInfo.formatTimeout(it) } ?: "Unavailable")
            Spacer(Modifier.height(6.dp))
            Text("Refresh preference: ${settings.refreshPreference.label}", color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(DisplayHints.refreshHint(settings.refreshPreference, caps.currentHz, caps.maxHz), color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text("• Brightness: adjust it in Android settings; NEXOS never changes it silently.", color = Muted, fontSize = 11.sp)
        Text("• Screen timeout: raise it in Display settings if the screen sleeps during cutscenes.", color = Muted, fontSize = 11.sp)
        Text("• Full screen: each game controls its own immersive mode; NEXOS cannot force it.", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        ToolButton(Icons.Default.DisplaySettings, "Open display settings", Modifier.fillMaxWidth(), true, onOpenDisplay)
    }
}

@Composable
private fun GccCapabilityCard(items: List<CapabilityItem>) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("PERMISSIONS & CAPABILITIES")
        Spacer(Modifier.height(8.dp))
        items.forEach { item ->
            val color = when (item.status) {
                MetricState.AVAILABLE -> Cyan
                MetricState.LIMITED, MetricState.PERMISSION_REQUIRED -> Amber
                MetricState.UNSUPPORTED -> Muted
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.label, color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    StatusChip(item.status.name.replace('_', ' '), color)
                }
                Text(item.note, color = Muted, fontSize = 10.sp)
                if (item.actionLabel != null && item.action != null) {
                    TextButton(onClick = item.action, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)) {
                        Text(item.actionLabel, color = Cyan, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun GccShizukuCard(shizuku: ShizukuState, onOpenShizuku: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), accent = Violet) {
        SectionTitle("SHIZUKU (OPTIONAL)", Violet)
        Spacer(Modifier.height(8.dp))
        StatusLine("Status", shizuku.status.label)
        Text(shizuku.guidance, color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        StatusLine("Per-game system tuning", "UNSUPPORTED")
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onOpenShizuku) { Text("Open Shizuku screen", color = Cyan) }
    }
}
