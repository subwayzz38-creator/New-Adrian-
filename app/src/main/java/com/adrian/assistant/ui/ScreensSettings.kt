package com.adrian.assistant.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.adrian.assistant.AdrianAccessibilityService
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianProfileStore
import com.adrian.assistant.core.QuickControls
import com.adrian.assistant.data.AdrianDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

private data class SettingsItem(
    val group: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String,
    val tint: Color,
    val route: String
)

@Composable
fun MoreScreen() {
    val ctx = LocalContext.current
    val resume = rememberResumeTick()
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "1.4.1" }
    val displayName = remember(resume) { AdrianProfileStore.get(ctx).displayName.ifBlank { "Set your name" } }
    val botName = AdrianHub.assistantName
    var search by remember { mutableStateOf("") }

    val items = listOf(
        SettingsItem("Personalize", Icons.Rounded.Psychology, "Identity & AI", "Name your AI ($botName), Gemini & tone", AdColors.Violet, "ai_setup"),
        SettingsItem("Personalize", Icons.Rounded.Palette, "Theme & Outlook", "${AdrianAppearance.palette.name} · Colors, shape & density", AdColors.Teal, "theme"),
        SettingsItem("Phone & Activity", Icons.AutoMirrored.Rounded.DirectionsWalk, "Phone Insights & Steps", "Steps, distance, battery, storage & RAM", AdColors.Mint, "insights"),
        SettingsItem("Phone & Activity", Icons.Rounded.AccountBalanceWallet, "VOLT Finance", "M-PESA tracker, chart & CSV export", AdColors.Mint, "volt"),
        SettingsItem("Phone & Activity", Icons.Rounded.Lock, "VAULT Private", "Encrypted password-locked notes", AdColors.Amber, "vault"),
        SettingsItem("Phone & Activity", Icons.Rounded.FolderOpen, "Personal Workspace", "Projects, tasks, notes & backup", AdColors.VioletLight, "workspace"),
        SettingsItem("Phone & Activity", Icons.Rounded.Alarm, "Reminders", "Schedule & cancel alarms", AdColors.Amber, "reminders"),
        SettingsItem("Assistant & Automation", Icons.Rounded.Language, "Voice & Language", "${Locale.getDefault().displayName} · WhatsApp confirm-to-send", AdColors.Teal, "settings:voice"),
        SettingsItem("Assistant & Automation", Icons.Rounded.RecordVoiceOver, "Wake Phrase", "Hey $botName, wake name & stats", AdColors.Violet, "settings:wake"),
        SettingsItem("Assistant & Automation", Icons.Rounded.Notifications, "Notification Preferences", "Spoken alerts & VIP contacts", AdColors.Violet, "settings:notifications"),
        SettingsItem("Assistant & Automation", Icons.Rounded.Bolt, "Smart Routines", "Manual & scheduled automations", AdColors.Teal, "routines"),
        SettingsItem("Assistant & Automation", Icons.Rounded.AutoAwesome, "Assistant Modes", "Study · Sleep · Work · Normal", AdColors.VioletLight, "modes"),
        SettingsItem("Safety & Extras", Icons.Rounded.Shield, "Phone Guardian", "Permission review & security checks", AdColors.Mint, "guard"),
        SettingsItem("Safety & Extras", Icons.Rounded.Visibility, "Screen Understanding", "On-device OCR with consent", AdColors.Violet, "screen_ai"),
        SettingsItem("Safety & Extras", Icons.Rounded.CameraAlt, "Visual & Gestures", "Camera Q&A & look-around", AdColors.Amber, "visual_ai"),
        SettingsItem("Safety & Extras", Icons.Rounded.BackHand, "Gesture Studio", "Optional air canvas & hand commands", AdColors.Teal, "gesture"),
        SettingsItem("Safety & Extras", Icons.Rounded.Lock, "Privacy & Security", "Permissions & local data controls", AdColors.Danger, "settings:privacy")
    )

    val q = search.trim()
    val filtered = if (q.isBlank()) items else items.filter {
        it.title.contains(q, true) || it.subtitle.contains(q, true) || it.group.contains(q, true)
    }
    val groups = listOf("Personalize", "Phone & Activity", "Assistant & Automation", "Safety & Extras")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Settings & Hub", onBack = { AdrianHub.screen = "home" })

        Row(
            Modifier
                .fillMaxWidth()
                .obsidianSurface(22.dp, highlighted = true)
                .clickable { AdrianHub.screen = "ai_setup" }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(AdColors.Teal.copy(alpha = 0.16f))
                    .border(1.dp, AdColors.Teal.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                LogoMark(24.dp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(displayName, style = MaterialTheme.typography.titleLarge, color = AdColors.TextPrimary)
                Text("Assistant: $botName · Tap to customize AI", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = AdColors.Teal)
        }

        Spacer(Modifier.height(12.dp))
        SearchBox(search, "Search settings, theme, steps, voice…") { search = it }

        groups.forEach { groupName ->
            val groupItems = filtered.filter { it.group == groupName }
            if (groupItems.isNotEmpty()) {
                SectionLabel(groupName)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    groupItems.forEach { item ->
                        SettingRow(item.icon, item.title, item.subtitle, item.tint) {
                            AdrianHub.screen = item.route
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Text(
                "No settings match “$q”.",
                style = MaterialTheme.typography.bodyMedium,
                color = AdColors.Muted,
                modifier = Modifier.padding(vertical = 18.dp, horizontal = 4.dp)
            )
        }

        Spacer(Modifier.height(12.dp))
        SettingRow(Icons.Rounded.Info, "About ADRIAN", "Version $version · ${AdrianAppearance.palette.name}", AdColors.Muted)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun StatusRow(title: String, ok: Boolean, okText: String, offText: String, buttonLabel: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().obsidianSurface(18.dp, highlighted = ok).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(if (ok) AdColors.Mint else AdColors.Amber, 9.dp)
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary, modifier = Modifier.weight(1f))
            Text(if (ok) okText else offText, style = MaterialTheme.typography.labelMedium, color = if (ok) AdColors.Mint else AdColors.Amber)
        }
        if (!ok) OutlineButton(buttonLabel, onClick, Modifier.fillMaxWidth().padding(top = 10.dp))
    }
}

@Composable
fun SettingsDetailScreen(page: String, actions: RootActions) {
    val ctx = LocalContext.current
    val resume = rememberResumeTick()
    val prefs = remember { ctx.getSharedPreferences("adrian_preferences", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val title = when (page) {
        "voice" -> "Voice & Language"
        "wake" -> "Wake Phrase"
        "notifications" -> "Notification Preferences"
        else -> "Privacy & Security"
    }
    val mic = remember(resume) { permissionGranted(ctx, Manifest.permission.RECORD_AUDIO) }
    val contacts = remember(resume) { permissionGranted(ctx, Manifest.permission.READ_CONTACTS) }
    val overlay = remember(resume) { Settings.canDrawOverlays(ctx) }
    val access = remember(resume) { AdrianAccessibilityService.isEnabled(ctx) }
    val listener = remember(resume) { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    val dnd = remember(resume) { QuickControls.hasDndAccess(ctx) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader(title, onBack = { AdrianHub.screen = "more" })
        when (page) {
            "voice" -> {
                var language by remember { mutableStateOf(prefs.getString("assistant_language", "Auto") ?: "Auto") }
                Text("Choose recognition & speech language. Auto follows your device language.", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Auto", "English", "Kiswahili").forEach { option ->
                        FilterChip(
                            selected = language == option,
                            onClick = { language = option; prefs.edit().putString("assistant_language", option).apply() },
                            label = { Text(option) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdColors.Teal.copy(alpha = 0.2f),
                                selectedLabelColor = AdColors.Teal
                            )
                        )
                    }
                }
                StatusRow("Microphone & contacts", mic && contacts, "Allowed", if (mic) "Contacts off" else "Off", "Allow permissions", actions.requestPermissions)
                StatusRow("Floating shortcut (bubble)", overlay, "On", "Off", "Allow display over apps") {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))
                }
                StatusRow("WhatsApp navigation", access, "On", "Off", "Open accessibility settings") {
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                Text(
                    "Turning this ON lets ${AdrianHub.assistantName} open WhatsApp chats, type your dictated message, and tap Send only after you say “yes”.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdColors.Muted
                )
            }
            "wake" -> {
                val onDevice = remember { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) }
                SwitchRow(
                    "ADRIAN active",
                    if (AdrianHub.active) "Listening for wake phrase" else "Off — zero microphone use",
                    AdrianHub.active
                ) { if (it) actions.startAssistant() else actions.stopAssistant() }
                Text(
                    if (onDevice) "Wake detection uses Android's on-device speech recognizer with a persistent notification."
                    else "On-device speech recognition isn't available on this device. Use the Talk button or bubble.",
                    style = MaterialTheme.typography.bodySmall, color = AdColors.Muted
                )
                OutlineButton("Advanced wake settings", { AdrianHub.screen = "wake" }, Modifier.fillMaxWidth())
            }
            "notifications" -> {
                var announce by remember { mutableStateOf(prefs.getBoolean("announce_notifications", false)) }
                var vip by remember { mutableStateOf(prefs.getString("vip_names", "").orEmpty()) }
                SwitchRow("Read notifications aloud", "Master switch for spoken alerts", announce) {
                    announce = it; prefs.edit().putBoolean("announce_notifications", it).apply()
                }
                var vipMode by remember { mutableStateOf(prefs.getBoolean("announce_vip_in_modes", false)) }
                SwitchRow("VIP alerts in Study/Work", "Only VIP contacts interrupt focus modes", vipMode) {
                    vipMode = it; prefs.edit().putBoolean("announce_vip_in_modes", it).apply()
                }
                Text("VIP names (comma separated)", style = MaterialTheme.typography.labelMedium, color = AdColors.Subtle)
                SearchBox(vip, "e.g. Mum, Bro John") { vip = it; prefs.edit().putString("vip_names", it).apply() }
                StatusRow("Notification access", listener, "On", "Off", "Open notification access") {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                Text("M-PESA balances, OTPs, and PINs are never spoken aloud.", style = MaterialTheme.typography.bodySmall, color = AdColors.Amber)
                SectionLabel("Spoken Apps")
                val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val appChoices = remember {
                    ctx.packageManager.queryIntentActivities(launchIntent, 0)
                        .mapNotNull { info ->
                            val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                            if (packageName == ctx.packageName) null else packageName to info.loadLabel(ctx.packageManager).toString()
                        }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
                }
                appChoices.forEach { (pkg, label) ->
                    val allowed = remember(pkg) { prefs.getBoolean("announce_app_$pkg", false) }
                    var appAllowed by remember(pkg) { mutableStateOf(allowed) }
                    SwitchRow(label, pkg, appAllowed) {
                        appAllowed = it
                        prefs.edit().putBoolean("announce_app_$pkg", it).apply()
                    }
                }
            }
            else -> {
                StatusRow("Microphone", mic, "Allowed", "Off", "Allow", actions.requestPermissions)
                StatusRow("Contacts", contacts, "Allowed", "Off", "Allow", actions.requestPermissions)
                StatusRow("Notification access", listener, "On", "Off", "Open notification access") {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                StatusRow("Do Not Disturb access", dnd, "On", "Off", "Grant access") { ctx.startActivity(QuickControls.dndAccessIntent()) }
                Text(
                    "ADRIAN keeps notifications, reminders, VAULT notes, and file indexes strictly on this phone. It never presses Send, Call, or Pay.",
                    style = MaterialTheme.typography.bodySmall, color = AdColors.Muted
                )
                OutlineButton("Clear notification history", {
                    scope.launch(Dispatchers.IO) { runCatching { AdrianDatabase.get(ctx).notificationDao().clear() } }
                }, Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
