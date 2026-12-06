package com.nexos.app

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private val Navy = Color(0xFF070D1B)
private val Panel = Color(0xFF101B31)
private val Panel2 = Color(0xFF142440)
private val Blue = Color(0xFF368BFF)
private val Cyan = Color(0xFF55D9F2)
private val Muted = Color(0xFF91A4C1)
private val White = Color(0xFFF3F7FF)
private val Amber = Color(0xFFFFC66D)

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
    Settings("Settings", Icons.Default.Settings)
}

private data class GameItem(
    val name: String,
    val packageName: String,
    val icon: android.graphics.drawable.Drawable
)

@Composable
private fun NexosApp() {
    var page by remember { mutableStateOf(Page.Home) }
    var mode by remember { mutableStateOf("Balanced") }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nexos_prefs", Context.MODE_PRIVATE) }

    LaunchedEffect(Unit) { mode = prefs.getString("mode", "Balanced") ?: "Balanced" }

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
                    Page.Home -> HomeScreen(mode)
                    Page.Library -> LibraryScreen()
                    Page.Performance -> MonitorScreen()
                    Page.Optimizer -> OptimizerScreen(mode) { next ->
                        mode = next
                        prefs.edit().putString("mode", next).apply()
                    }
                    Page.Settings -> SettingsScreen(mode) { next ->
                        mode = next
                        prefs.edit().putString("mode", next).apply()
                    }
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
            .imePadding(),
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
private fun HomeScreen(mode: String) {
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
            StatusLine("Shizuku privileged controls", "Not yet integrated")
        }
        Spacer(Modifier.height(12.dp))
        Text("Nexos is running in Standard mode. Privileged changes are not applied in this build.", color = Muted, fontSize = 11.sp)
    }
}

private data class DeviceStats(val ram: String, val battery: String, val temperature: String, val refresh: String)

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
private fun LibraryScreen() {
    val context = LocalContext.current
    var games by remember { mutableStateOf<List<GameItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
        loading = true
        try {
            games = withContext(Dispatchers.IO) { findLaunchableApps(context) }
        } catch (e: Exception) {
            error = e.localizedMessage ?: "Unable to scan applications"
        }
        loading = false
    }

    val filtered = games.filter { it.name.contains(query, ignoreCase = true) }
    ScreenColumn {
        Header("Your collection", "Game Library") {
            Text("${games.size} APPS", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
        Text("LAUNCHABLE APPS • GAME CLASSIFICATION IS USER-VERIFIED", color = Muted, fontSize = 9.sp, letterSpacing = .7.sp)
        Spacer(Modifier.height(8.dp))
        when {
            loading -> Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) { CircularProgressIndicator(color = Cyan) }
            error != null -> Text(error ?: "", color = Amber)
            filtered.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.SportsEsports, null, tint = Muted, modifier = Modifier.size(42.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(if (query.isBlank()) "No launchable apps found" else "No matches", color = White)
                    Text("Try refreshing or changing your search.", color = Muted, fontSize = 12.sp)
                    TextButton(onClick = { refreshKey++ }) { Text("Refresh library", color = Cyan) }
                }
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 14.dp)
            ) {
                items(filtered, key = { it.packageName }) { game ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
                            .background(Panel).clickable { launchApp(context, game.packageName) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Panel2), Alignment.Center) {
                            Text(game.name.take(1).uppercase(), color = Cyan, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(game.name, color = White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(game.packageName, color = Muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { launchApp(context, game.packageName) }) {
                            Icon(Icons.Default.PlayArrow, "Launch ${game.name}", tint = Cyan)
                        }
                    }
                }
            }
        }
    }
}

private fun findLaunchableApps(context: Context): List<GameItem> {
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
        context.startActivity(intent)
    }
}

@Composable
private fun MonitorScreen() {
    val stats = rememberDeviceStats()
    ScreenColumn {
        Header("System telemetry", "Performance")
        Spacer(Modifier.height(14.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("AVAILABLE DEVICE METRICS", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(12.dp))
            StatusLine("Memory used / total", stats.ram)
            StatusLine("Battery level", stats.battery)
            StatusLine("Battery temperature", stats.temperature)
            StatusLine("Display refresh rate", stats.refresh)
        }
        Spacer(Modifier.height(12.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("METRIC AVAILABILITY", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            StatusLine("CPU utilization", "Not sampled in this build")
            StatusLine("GPU utilization / frequency", "Unavailable")
            StatusLine("Game FPS", "Unavailable")
            StatusLine("Frame pacing / jank", "Not integrated")
            StatusLine("Thermal status", "Android thermal API planned")
        }
        Spacer(Modifier.height(12.dp))
        Text("Nexos deliberately does not draw synthetic performance graphs. Metrics will appear only after a supported sampler is implemented.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun OptimizerScreen(mode: String, onMode: (String) -> Unit) {
    val modes = listOf(
        "Standard" to "Normal Android behavior. No privileged changes.",
        "Balanced" to "Recommended everyday gaming profile. Monitoring only in this build.",
        "Performance" to "Prioritizes visibility of device telemetry. No clock or thermal changes.",
        "Extreme" to "Reserved for verified device-specific operations; currently unavailable."
    )
    ScreenColumn {
        Header("Device-aware control", "Optimizer")
        Spacer(Modifier.height(8.dp))
        Text("Select a profile. This foundation stores your choice but does not apply hidden system tweaks.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        modes.forEach { (name, description) ->
            val selected = mode == name
            SurfaceCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(description, color = Muted, fontSize = 11.sp)
                    }
                    RadioButton(selected = selected, onClick = { onMode(name) }, colors = RadioButtonDefaults.colors(selectedColor = Cyan, unselectedColor = Muted))
                }
                if (name == "Extreme") {
                    Text("UNAVAILABLE • SAFETY-GATED", color = Amber, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        SurfaceCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Shield, null, tint = Cyan)
                Spacer(Modifier.width(8.dp))
                Text("Thermal protections are never disabled.", color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SettingsScreen(mode: String, onMode: (String) -> Unit) {
    ScreenColumn {
        Header("Personalize Nexos", "Settings")
        Spacer(Modifier.height(14.dp))
        SurfaceCard(Modifier.fillMaxWidth()) {
            Text("APP EXPERIENCE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            var haptics by remember { mutableStateOf(true) }
            var reducedMotion by remember { mutableStateOf(false) }
            SettingSwitch("Haptic feedback", "Button interaction feedback", haptics) { haptics = it }
            Divider(color = Muted.copy(.18f))
            SettingSwitch("Reduced motion", "Limit decorative transitions", reducedMotion) { reducedMotion = it }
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
            StatusLine("Shizuku", "Not integrated yet")
            StatusLine("Floating overlay", "Not integrated yet")
            StatusLine("Signed update manager", "Not integrated yet")
            StatusLine("Session history", "Not integrated yet")
        }
        Spacer(Modifier.height(12.dp))
        Text("Nexos 0.1.0 • Standard foundation build", color = Muted, fontSize = 11.sp)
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
