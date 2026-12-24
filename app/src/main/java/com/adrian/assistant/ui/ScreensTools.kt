package com.adrian.assistant.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.KeyguardManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings as SettingsIcon
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.adrian.assistant.core.AdrianBrain
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianReminderStore
import com.adrian.assistant.core.QuickControls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Increments every time the app comes back to the foreground, so status rows refresh after Settings visits. */
@Composable
fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

fun permissionGranted(ctx: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED

@Composable
fun SearchBox(value: String, hint: String, onChange: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .obsidianSurface(16.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, null, tint = AdColors.Subtle, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(fontFamily = BodyFont, color = AdColors.TextPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(AdColors.Teal),
                decorationBox = { inner ->
                    if (value.isEmpty()) Text(hint, color = AdColors.Subtle, fontSize = 14.sp, fontFamily = BodyFont)
                    inner()
                }
            )
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(if (selected) AdColors.Teal.copy(alpha = 0.18f) else AdColors.PanelElevated)
            .border(1.dp, if (selected) AdColors.Teal.copy(alpha = 0.6f) else AdColors.Hairline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontFamily = BodyFont,
            color = if (selected) AdColors.TextPrimary else AdColors.Muted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

// ───────────────────────── PHONE GUARDIAN ─────────────────────────

private data class Check(val label: String, val ok: Boolean, val good: String, val bad: String)

@Composable
fun GuardScreen() {
    val ctx = LocalContext.current
    var scans by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    var scanMessage by remember { mutableStateOf("Tap scan to inspect installed app permissions.") }
    var findings by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val resume = rememberResumeTick()
    val checks = remember(scans, resume) {
        val perms = listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CAMERA)
            .count { permissionGranted(ctx, it) }
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        listOf(
            Check("Core Permissions", perms == 3, "OK", "$perms of 3"),
            Check("Screen Lock", km.isDeviceSecure, "Secured", "No lock"),
            Check("Notification Shield", NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName), "Active", "Off"),
            Check("Floating Bubble", Settings.canDrawOverlays(ctx), "Active", "Off")
        )
    }
    val safe = checks.all { it.ok }
    val tint = if (safe) AdColors.Mint else AdColors.Amber

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Phone Guardian", onBack = { AdrianHub.screen = "home" })
        Column(
            Modifier.fillMaxWidth().obsidianSurface(24.dp, highlighted = safe).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ShieldIcon(safe, Modifier.size(94.dp))
            Spacer(Modifier.height(6.dp))
            Text(if (safe) "Device checks passed" else "Needs attention", style = MaterialTheme.typography.headlineMedium, color = tint)
            Text("Permission & lock review · Not a malware engine", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
            Spacer(Modifier.height(14.dp))
            checks.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = if (c.ok) AdColors.Mint else AdColors.Amber, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(c.label, style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary, modifier = Modifier.weight(1f))
                    Text(if (c.ok) c.good else c.bad, style = MaterialTheme.typography.labelMedium, color = if (c.ok) AdColors.Mint else AdColors.Amber)
                }
            }
            Spacer(Modifier.height(12.dp))
            GradientButton(if (scanning) "Scanning…" else "Scan app permissions", {
                if (!scanning) {
                    scanning = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            val sensitive = setOf(
                                Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS,
                                Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS,
                                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.CAMERA,
                                Manifest.permission.READ_CALL_LOG, Manifest.permission.SYSTEM_ALERT_WINDOW
                            )
                            runCatching {
                                ctx.packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                                    .filter { it.packageName != ctx.packageName }
                                    .mapNotNull { app ->
                                        val requested = runCatching {
                                            @Suppress("DEPRECATION")
                                            ctx.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet().orEmpty()
                                        }.getOrDefault(emptySet())
                                        val matches = requested.intersect(sensitive)
                                        if (matches.size >= 3) {
                                            val label = runCatching { ctx.packageManager.getApplicationLabel(app).toString() }.getOrDefault(app.packageName)
                                            label to "${matches.size} sensitive permission groups requested."
                                        } else null
                                    }.sortedBy { it.first.lowercase() }
                            }.getOrDefault(emptyList())
                        }
                        findings = result
                        scans++
                        scanMessage = "Scanned visible apps: ${result.size} flagged for review."
                        scanning = false
                    }
                }
            }, Modifier.fillMaxWidth(), Icons.Rounded.Search)
            Spacer(Modifier.height(8.dp))
            Text(scanMessage, style = MaterialTheme.typography.bodySmall, color = AdColors.Teal)
        }
        if (scans > 0) {
            SectionLabel("Permission Review")
            if (findings.isEmpty()) {
                Text("No visible app crossed the review threshold.", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
            } else findings.forEach { (name, detail) ->
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).obsidianSurface(16.dp).padding(13.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = AdColors.Amber)
                }
            }
        }
        SectionLabel("Quick Tools")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GuardTile(Icons.Rounded.SettingsIcon, "System\nSettings", Modifier.weight(1f)) {
                ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            GuardTile(Icons.Rounded.FolderOpen, "Find\nFiles", Modifier.weight(1f)) { AdrianHub.screen = "files" }
            GuardTile(Icons.Rounded.Apps, "Manage\nApps", Modifier.weight(1f)) { AdrianHub.screen = "apps" }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun GuardTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.obsidianSurface(18.dp).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = AdColors.Teal, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = AdColors.TextPrimary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ShieldIcon(ok: Boolean, modifier: Modifier) {
    val tint = if (ok) AdColors.Mint else AdColors.Amber
    Canvas(modifier) {
        val w = this.size.width
        val h = this.size.height
        val shield = Path().apply {
            moveTo(w * 0.5f, h * 0.04f)
            cubicTo(w * 0.65f, h * 0.14f, w * 0.82f, h * 0.16f, w * 0.92f, h * 0.16f)
            lineTo(w * 0.92f, h * 0.5f)
            cubicTo(w * 0.92f, h * 0.76f, w * 0.7f, h * 0.92f, w * 0.5f, h * 0.98f)
            cubicTo(w * 0.3f, h * 0.92f, w * 0.08f, h * 0.76f, w * 0.08f, h * 0.5f)
            lineTo(w * 0.08f, h * 0.16f)
            cubicTo(w * 0.18f, h * 0.16f, w * 0.35f, h * 0.14f, w * 0.5f, h * 0.04f)
            close()
        }
        drawPath(shield, Brush.verticalGradient(listOf(tint.copy(alpha = 0.28f), tint.copy(alpha = 0.04f))))
        drawPath(shield, tint, style = Stroke(width = w * 0.055f, join = StrokeJoin.Round))
        val mark = Path().apply {
            moveTo(w * 0.3f, h * 0.52f); lineTo(w * 0.45f, h * 0.66f); lineTo(w * 0.72f, h * 0.36f)
        }
        drawPath(mark, tint, style = Stroke(width = w * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// ───────────────────────── APPS ─────────────────────────

@Composable
fun AppsScreen() {
    val ctx = LocalContext.current
    val brain = remember { AdrianBrain.get(ctx) }
    val apps = remember { brain.loadApps() }
    var query by remember { mutableStateOf("") }
    val shown = apps.filter { query.isBlank() || it.second.contains(query, ignoreCase = true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Apps (${shown.size})", onBack = { AdrianHub.screen = "guard" })
        SearchBox(query, "Search installed apps…") { query = it }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(shown, key = { it.first }) { (pkg, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .obsidianSurface(16.dp)
                        .clickable { brain.launchPackage(pkg, label) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(pkg, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(label, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
                }
            }
        }
    }
}

// ───────────────────────── FILES ─────────────────────────

@Composable
fun FilesScreen(actions: RootActions) {
    val ctx = LocalContext.current
    val brain = remember { AdrianBrain.get(ctx) }
    var query by remember { mutableStateOf("") }
    val docs = AdrianHub.documents
    val results = if (query.isBlank()) docs.take(30) else com.adrian.assistant.FileSearch.search(docs, query).take(50)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Find Files", onBack = { AdrianHub.screen = "guard" })
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(14.dp)) {
            Text("${brain.roots().size} folder(s) · ${docs.size} files indexed", style = MaterialTheme.typography.labelMedium, color = AdColors.Teal)
            Spacer(Modifier.height(10.dp))
            OutlineButton("Add folder to search", actions.chooseFolder, Modifier.fillMaxWidth(), Icons.Rounded.FolderOpen)
            Text("Or say “Find budget” and pick an app to open it.", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(10.dp))
        SearchBox(query, "Filter by file name…") { query = it }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(results, key = { it.uri.toString() }) { doc ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .obsidianSurface(16.dp)
                        .clickable { brain.openDocument(doc) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Description, null, tint = AdColors.VioletLight, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(doc.name, style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary)
                }
            }
        }
    }
}

// ───────────────────────── REMINDERS (WITH PERSISTENT LIST & CANCEL) ─────────────────────────

@Composable
fun RemindersScreen() {
    val ctx = LocalContext.current
    val store = remember { AdrianReminderStore.get(ctx) }
    val calendar = remember { Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) } }
    var selectedDate by remember { mutableStateOf(SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(calendar.time)) }
    var selectedTime by remember { mutableStateOf(SimpleDateFormat("h:mm a", Locale.getDefault()).format(calendar.time)) }
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    val reminders = remember(refresh) { store.all() }
    val now = System.currentTimeMillis()
    val dateFmt = remember { SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()) }

    fun syncLabels() {
        selectedDate = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(calendar.time)
        selectedTime = SimpleDateFormat("h:mm a", Locale.getDefault()).format(calendar.time)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Reminders", onBack = { AdrianHub.screen = "home" })
        Column(Modifier.fillMaxWidth().obsidianSurface(22.dp, highlighted = true).padding(16.dp)) {
            Text("SCHEDULE NEW", style = MaterialTheme.typography.labelSmall, color = AdColors.Teal)
            Spacer(Modifier.height(8.dp))
            SearchBox(title, "What should I remind you about?") { title = it }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("+15 min", false) {
                    calendar.timeInMillis = System.currentTimeMillis() + 15 * 60_000L; syncLabels()
                }
                Chip("+1 hour", false) {
                    calendar.timeInMillis = System.currentTimeMillis() + 60 * 60_000L; syncLabels()
                }
                Chip("Tonight 8 PM", false) {
                    calendar.timeInMillis = System.currentTimeMillis()
                    calendar.set(Calendar.HOUR_OF_DAY, 20); calendar.set(Calendar.MINUTE, 0); calendar.set(Calendar.SECOND, 0)
                    if (calendar.timeInMillis <= System.currentTimeMillis()) calendar.add(Calendar.DAY_OF_YEAR, 1)
                    syncLabels()
                }
                Chip("Tomorrow 9 AM", false) {
                    calendar.timeInMillis = System.currentTimeMillis()
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                    calendar.set(Calendar.HOUR_OF_DAY, 9); calendar.set(Calendar.MINUTE, 0); calendar.set(Calendar.SECOND, 0)
                    syncLabels()
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton("Date: $selectedDate", {
                    DatePickerDialog(ctx, { _, year, month, day ->
                        calendar.set(Calendar.YEAR, year); calendar.set(Calendar.MONTH, month); calendar.set(Calendar.DAY_OF_MONTH, day)
                        syncLabels()
                    }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
                }, Modifier.weight(1f))
                OutlineButton(selectedTime, {
                    TimePickerDialog(ctx, { _, hour, minute ->
                        calendar.set(Calendar.HOUR_OF_DAY, hour); calendar.set(Calendar.MINUTE, minute)
                        syncLabels()
                    }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), false).show()
                }, Modifier.weight(0.85f))
            }
            Spacer(Modifier.height(12.dp))
            GradientButton("Set reminder", {
                val triggerAt = calendar.timeInMillis
                if (triggerAt <= System.currentTimeMillis()) {
                    note = "Choose a future date and time."
                } else {
                    store.schedule(title, triggerAt)
                    note = "Scheduled for $selectedDate at $selectedTime."
                    title = ""
                    refresh++
                }
            }, Modifier.fillMaxWidth(), Icons.Rounded.Alarm)
            if (note.isNotEmpty()) {
                Text(note, color = if (note.startsWith("Choose")) AdColors.Amber else AdColors.Mint, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Scheduled (${reminders.size})")
            if (reminders.any { it.triggerAt <= now }) {
                TextButton(onClick = { store.clearPast(); refresh++ }) { Text("Clear past", color = AdColors.Amber, fontSize = 12.sp) }
            }
        }
        if (reminders.isEmpty()) {
            Text("No saved reminders yet.", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted, modifier = Modifier.padding(8.dp))
        } else {
            reminders.forEach { r ->
                val past = r.triggerAt <= now
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .obsidianSurface(18.dp, highlighted = !past)
                        .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusDot(if (past) AdColors.Subtle else AdColors.Amber, 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.titleMedium, color = if (past) AdColors.Muted else AdColors.TextPrimary)
                        Text(
                            dateFmt.format(Date(r.triggerAt)) + if (past) " · Passed" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (past) AdColors.Subtle else AdColors.Teal
                        )
                    }
                    IconButton(onClick = { store.cancel(r.id); refresh++ }) {
                        Icon(Icons.Rounded.DeleteOutline, "Cancel reminder", tint = AdColors.Danger, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ───────────────────────── AI INTELLIGENCE: MODES & QUICK TOGGLES ─────────────────────────

@Composable
fun ModesScreen() {
    val ctx = LocalContext.current
    val brain = remember { AdrianBrain.get(ctx) }
    var refresh by remember { mutableIntStateOf(0) }
    val resume = rememberResumeTick()
    val mode = AdrianHub.mode
    val dndAccess = remember(resume, refresh) { QuickControls.hasDndAccess(ctx) }
    val torch = remember(refresh) { QuickControls.isTorchOn(ctx) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("AI & Modes", onBack = { AdrianHub.screen = "home" })
        SectionLabel("Quick Shortcuts")
        Phase7NavRow("Identity & AI", "Rename your AI, built-in Gemini & tone") { AdrianHub.screen = "ai_setup" }
        Phase7NavRow("Theme & Outlook", "${AdrianAppearance.palette.name} · Light/Dark & colors") { AdrianHub.screen = "theme" }
        Phase7NavRow("Phone Insights & Steps", "Steps, distance, battery, storage & RAM") { AdrianHub.screen = "insights" }
        Phase7NavRow("Memory", "Opt-in saved preferences and facts") { AdrianHub.screen = "memory" }
        Phase7NavRow("Smart Routines", "Confirmed & scheduled command sequences") { AdrianHub.screen = "routines" }

        if (!dndAccess) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().obsidianSurface(16.dp, highlighted = true).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Grant Do Not Disturb access for full mode switching.", color = AdColors.Amber, fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { ctx.startActivity(QuickControls.dndAccessIntent()) }) { Text("Grant", color = AdColors.Teal) }
            }
        }

        SectionLabel("Quick Toggles")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToggleTile(Icons.Rounded.FlashlightOn, if (torch) "Torch On" else "Torch", torch, Modifier.weight(1f)) {
                QuickControls.setTorch(ctx, null); refresh++
            }
            ToggleTile(Icons.Rounded.Wifi, "Wi-Fi", false, Modifier.weight(1f)) { ctx.startActivity(QuickControls.wifiIntent()) }
            ToggleTile(Icons.Rounded.DoNotDisturbOn, "DND", dndAccess && QuickControls.isDndOn(ctx), Modifier.weight(1f)) {
                brain.handle("do not disturb"); refresh++
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToggleTile(Icons.Rounded.VolumeDown, "Vol Down", false, Modifier.weight(1f)) { QuickControls.volume(ctx, "down", null); refresh++ }
            ToggleTile(Icons.Rounded.VolumeUp, "Vol Up", false, Modifier.weight(1f)) { QuickControls.volume(ctx, "up", null); refresh++ }
        }

        SectionLabel("Assistant Modes")
        QuickControls.modes.forEach { m ->
            val p = remember(refresh, m) { QuickControls.profile(ctx, m) }
            val selected = m == mode
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .obsidianSurface(20.dp, highlighted = selected)
                    .clickable { brain.setMode(m); refresh++ }
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(if (selected) AdColors.Teal else AdColors.Subtle, 10.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("$m Mode", style = MaterialTheme.typography.titleLarge, color = AdColors.TextPrimary, modifier = Modifier.weight(1f))
                    if (selected) Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = AdColors.Teal)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuickControls.dndLevels.forEach { level ->
                        Chip(level.replaceFirstChar { it.uppercase() }, p.dnd == level) {
                            QuickControls.saveProfile(ctx, m, p.copy(dnd = level)); refresh++
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (p.volume < 0) "Volume: unchanged" else "Volume: ${p.volume}%", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted, modifier = Modifier.weight(1f))
                    TextButton(onClick = { QuickControls.saveProfile(ctx, m, p.copy(volume = -1)); refresh++ }) { Text("Keep", color = AdColors.Teal, fontSize = 12.sp) }
                }
                Slider(
                    value = if (p.volume < 0) 0f else p.volume.toFloat(),
                    onValueChange = { QuickControls.saveProfile(ctx, m, p.copy(volume = it.toInt())); refresh++ },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = AdColors.Teal, activeTrackColor = AdColors.Teal, inactiveTrackColor = AdColors.PanelHigh)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ToggleTile(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 76.dp)
            .obsidianSurface(18.dp, highlighted = on)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, null, tint = if (on) AdColors.Teal else AdColors.Muted, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = if (on) AdColors.TextPrimary else AdColors.Muted, textAlign = TextAlign.Center)
    }
}
