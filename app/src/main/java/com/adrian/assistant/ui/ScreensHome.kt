package com.adrian.assistant.ui

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adrian.assistant.core.AdrianBrain
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianProfileStore
import com.adrian.assistant.core.AdrianReminderStore
import com.adrian.assistant.core.AdrianWorkspaceStore
import com.adrian.assistant.core.HybridAiEngine
import com.adrian.assistant.core.QuickControls
import com.adrian.assistant.core.StepTracker
import com.adrian.assistant.core.VoltStore
import com.adrian.assistant.data.AdrianDatabase
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeScreen(actions: RootActions) {
    val ctx = LocalContext.current
    val brain = remember { AdrianBrain.get(ctx) }
    val prefs = remember { ctx.getSharedPreferences("adrian_preferences", Context.MODE_PRIVATE) }
    val flow = remember { AdrianDatabase.get(ctx).notificationDao().observeRecent() }
    val records by flow.collectAsState(initial = emptyList())
    val resume = rememberResumeTick()
    var toggleTick by remember { mutableIntStateOf(0) }
    var hideBalance by remember { mutableStateOf(prefs.getBoolean("volt_hide_balance", false)) }

    val lastSeen = prefs.getLong("notif_last_seen", 0L)
    val unread = records.count { it.receivedAt > lastSeen }
    val openTasks = remember(resume) { AdrianWorkspaceStore.get(ctx).tasks().count { !it.done } }
    val upcomingReminders = remember(resume) {
        val now = System.currentTimeMillis()
        AdrianReminderStore.get(ctx).all().count { it.triggerAt > now }
    }
    val latestBalance = remember(resume) { VoltStore.get(ctx).latestBalance() }
    val userName = remember(resume) { AdrianProfileStore.get(ctx).displayName }
    val aiEngineMode = remember(resume) { AdrianProfileStore.get(ctx).aiEngineMode }
    val botName = AdrianHub.assistantName
    val cloudReady = remember(resume) { HybridAiEngine.configured(ctx) }
    val torchOn = remember(toggleTick, resume) { QuickControls.isTorchOn(ctx) }
    val dndOn = remember(toggleTick, resume) { QuickControls.hasDndAccess(ctx) && QuickControls.isDndOn(ctx) }
    val battery = remember(resume) { readBatteryStatus(ctx) }
    val steps = remember(resume, toggleTick) { StepTracker.get(ctx).snapshot() }

    val active = AdrianHub.active
    val listening = AdrianHub.listening
    val mode = AdrianHub.mode

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        // ── Top Bar ──
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogoMark(26.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                botName.uppercase(),
                style = MaterialTheme.typography.titleLarge,
                color = AdColors.TextPrimary,
                letterSpacing = 2.4.sp
            )
            Spacer(Modifier.weight(1f))
            // Mode pill
            Row(
                Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(AdColors.PanelElevated)
                    .border(1.dp, AdColors.Hairline, RoundedCornerShape(50))
                    .clickable { AdrianHub.screen = "modes" }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusDot(if (mode == "Normal") AdColors.Teal else AdColors.Amber, 7.dp)
                Spacer(Modifier.width(6.dp))
                Text(mode, style = MaterialTheme.typography.labelMedium, color = AdColors.TextPrimary)
            }
            IconButton(
                onClick = actions.openPalette,
                modifier = Modifier.testTag("home_search_button")
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Command palette", tint = AdColors.Teal)
            }
            IconButton(
                onClick = { AdrianHub.screen = "theme" },
                modifier = Modifier.testTag("home_theme_button")
            ) {
                Icon(Icons.Rounded.Palette, contentDescription = "Theme & outlook", tint = AdColors.Muted)
            }
            IconButton(
                onClick = { AdrianHub.screen = "more" },
                modifier = Modifier.testTag("home_settings_button")
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = AdColors.Muted)
            }
        }

        // ── Personal Greeting + Device Status ──
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (userName.isNotBlank()) "$greeting, $userName" else greeting,
                    style = MaterialTheme.typography.displayMedium,
                    color = AdColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    when (aiEngineMode) {
                        "gemini" -> "Gemini AI built-in · Local privacy active"
                        "custom" -> if (cloudReady) "Custom AI online · Private controls" else "Custom AI needs key in Identity & AI"
                        else -> "Offline assistant active · Private & local"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AdColors.Muted
                )
            }
            if (battery.first >= 0) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(AdColors.Panel)
                        .border(1.dp, AdColors.Hairline, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (battery.second) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                        contentDescription = "Battery",
                        tint = if (battery.first <= 20) AdColors.Danger else AdColors.Mint,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("${battery.first}%", style = MaterialTheme.typography.labelMedium, color = AdColors.TextPrimary)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── Hero Interactive AI Core Card ──
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp * AdrianAppearance.radiusScale))
                .background(
                    Brush.linearGradient(
                        listOf(
                            if (active || listening) AdColors.Teal.copy(alpha = if (AdColors.IsLight) 0.14f else 0.20f) else AdColors.PanelElevated,
                            AdColors.Panel
                        )
                    )
                )
                .border(
                    1.dp,
                    if (active || listening) AdColors.Teal.copy(alpha = 0.45f) else AdColors.Hairline,
                    RoundedCornerShape(26.dp * AdrianAppearance.radiusScale)
                )
                .padding(16.dp)
        ) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AdrianCoreOrb(
                        size = 96.dp,
                        active = active,
                        listening = listening,
                        modifier = Modifier.clickable { AdrianHub.screen = "voice" }
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(
                                when {
                                    listening -> AdColors.Teal
                                    active -> AdColors.Mint
                                    else -> AdColors.Subtle
                                },
                                8.dp
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                when {
                                    listening -> "LISTENING"
                                    active -> "WAKE ACTIVE"
                                    else -> "STANDBY"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active || listening) AdColors.Teal else AdColors.Muted
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (active) "Ready for “Hey $botName”" else "Ask $botName anything",
                            style = MaterialTheme.typography.titleLarge,
                            color = AdColors.TextPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            AdrianHub.status,
                            style = MaterialTheme.typography.bodySmall,
                            color = AdColors.Muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GradientButton(
                        text = if (listening) "Listening…" else "Talk",
                        onClick = { AdrianHub.screen = "voice"; brain.listen() },
                        modifier = Modifier.weight(1f).testTag("home_talk_button"),
                        icon = Icons.Rounded.Mic
                    )
                    OutlineButton(
                        text = "Chat",
                        onClick = { AdrianHub.screen = "chat" },
                        modifier = Modifier.weight(1f).testTag("home_chat_button"),
                        icon = Icons.Rounded.ChatBubble
                    )
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) AdColors.Mint.copy(alpha = 0.18f) else AdColors.PanelElevated)
                            .border(
                                1.dp,
                                if (active) AdColors.Mint.copy(alpha = 0.55f) else AdColors.Hairline,
                                RoundedCornerShape(16.dp * AdrianAppearance.radiusScale)
                            )
                            .clickable { if (active) actions.stopAssistant() else actions.startAssistant() }
                            .testTag("home_wake_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.PowerSettingsNew,
                            contentDescription = if (active) "Stop wake assistant" else "Start wake assistant",
                            tint = if (active) AdColors.Mint else AdColors.Muted,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }

        // ── Quick Spotlight Search Bar ──
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .obsidianSurface(16.dp)
                .clickable(onClick = actions.openPalette)
                .testTag("home_palette_bar")
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Search, null, tint = AdColors.Teal, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                "Ask anything, jump to a tool, or launch an app…",
                style = MaterialTheme.typography.bodyMedium,
                color = AdColors.Subtle,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text("⌘K", style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
        }

        // ── Live Quick Toggles Strip ──
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickPill(
                icon = Icons.Rounded.FlashlightOn,
                label = if (torchOn) "Torch On" else "Torch",
                active = torchOn,
                tint = AdColors.Amber
            ) {
                QuickControls.setTorch(ctx, null)
                toggleTick++
            }
            QuickPill(
                icon = Icons.Rounded.DoNotDisturbOn,
                label = if (dndOn) "DND On" else "DND",
                active = dndOn,
                tint = AdColors.Violet
            ) {
                brain.handle("do not disturb")
                toggleTick++
            }
            QuickPill(
                icon = Icons.Rounded.AutoAwesome,
                label = "Brief Me",
                active = false,
                tint = AdColors.Teal
            ) {
                AdrianHub.screen = "chat"
                brain.handle("brief me")
            }
            QuickPill(
                icon = Icons.Rounded.Psychology,
                label = if (mode == "Study") "Normal" else "Study",
                active = mode == "Study",
                tint = AdColors.Mint
            ) {
                brain.setMode(if (mode == "Study") "Normal" else "Study")
                toggleTick++
            }
            QuickPill(
                icon = Icons.Rounded.Visibility,
                label = "Read Screen",
                active = false,
                tint = AdColors.VioletLight
            ) {
                AdrianHub.screen = "screen_ai"
            }
        }

        // ── At a Glance Metrics ──
        SectionLabel("At a Glance")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlanceStatCard(
                label = "STEPS",
                value = when {
                    !steps.sensorAvailable -> "—"
                    !steps.permissionGranted -> "Enable"
                    else -> String.format(Locale.US, "%,d", steps.todaySteps)
                },
                sub = when {
                    !steps.sensorAvailable -> "no sensor"
                    !steps.permissionGranted -> "tap to allow"
                    else -> "${"%.2f".format(Locale.US, steps.distanceKm)} km"
                },
                accent = if (steps.sensorAvailable && steps.permissionGranted) AdColors.Teal else AdColors.Amber,
                modifier = Modifier.weight(1f)
            ) { AdrianHub.screen = "insights" }
            GlanceStatCard(
                label = "ALERTS",
                value = unread.toString(),
                sub = if (openTasks > 0) "$openTasks tasks" else "all clear",
                accent = if (unread > 0) AdColors.Danger else AdColors.Mint,
                modifier = Modifier.weight(1f)
            ) { AdrianHub.screen = "notify" }
        }
        Spacer(Modifier.height(10.dp))
        // VOLT Mini Balance Strip with Privacy Toggle
        Row(
            Modifier
                .fillMaxWidth()
                .obsidianSurface(18.dp, highlighted = latestBalance != null)
                .clickable { AdrianHub.screen = "volt" }
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(AdColors.Mint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AccountBalanceWallet, null, tint = AdColors.Mint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("VOLT · M-PESA BALANCE", style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
                Text(
                    when {
                        hideBalance -> "KSh ••••••"
                        latestBalance != null -> "KSh ${String.format(Locale.US, "%,.2f", latestBalance)}"
                        else -> "No confirmations yet"
                    },
                    fontFamily = MonoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = AdColors.TextPrimary
                )
            }
            IconButton(
                onClick = {
                    hideBalance = !hideBalance
                    prefs.edit().putBoolean("volt_hide_balance", hideBalance).apply()
                },
                modifier = Modifier.testTag("home_balance_visibility")
            ) {
                Icon(
                    if (hideBalance) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = if (hideBalance) "Show balance" else "Hide balance",
                    tint = AdColors.Muted
                )
            }
        }

        // ── Intelligence Hub Bento Grid ──
        SectionLabel("Intelligence & Control")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoTile(Icons.AutoMirrored.Rounded.DirectionsWalk, "Phone Insights", "Steps · RAM · Battery", AdColors.Teal, 0, Modifier.weight(1f)) { AdrianHub.screen = "insights" }
            BentoTile(Icons.Rounded.Mic, "Voice", "Live orb & wake", AdColors.Violet, 0, Modifier.weight(1f)) { AdrianHub.screen = "voice" }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoTile(Icons.Rounded.Psychology, "AI & Modes", "$mode · Routines", AdColors.VioletLight, 0, Modifier.weight(1f)) { AdrianHub.screen = "modes" }
            BentoTile(Icons.Rounded.Palette, "Theme", AdrianAppearance.palette.name, AdColors.Amber, 0, Modifier.weight(1f)) { AdrianHub.screen = "theme" }
        }

        SectionLabel("Privacy, Finance & Work")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoTile(Icons.Rounded.Lock, "VAULT", "Encrypted notes", AdColors.Amber, 0, Modifier.weight(1f)) { AdrianHub.screen = "vault" }
            BentoTile(Icons.Rounded.Shield, "Guardian", "Security checks", AdColors.Mint, 0, Modifier.weight(1f)) { AdrianHub.screen = "guard" }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoTile(Icons.Rounded.FolderOpen, "Workspace", "$openTasks open tasks", AdColors.VioletLight, 0, Modifier.weight(1f)) { AdrianHub.screen = "workspace" }
            BentoTile(Icons.Rounded.Alarm, "Reminders", "$upcomingReminders scheduled", AdColors.Amber, 0, Modifier.weight(1f)) { AdrianHub.screen = "reminders" }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun QuickPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) tint.copy(alpha = 0.16f) else AdColors.Panel)
            .border(1.dp, if (active) tint.copy(alpha = 0.55f) else AdColors.Hairline, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (active) tint else AdColors.Muted, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            label,
            fontFamily = BodyFont,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) AdColors.TextPrimary else AdColors.Muted
        )
    }
}

@Composable
private fun GlanceStatCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .obsidianSurface(18.dp)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(accent, 7.dp)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                color = AdColors.TextPrimary
            )
            Spacer(Modifier.width(6.dp))
            Text(sub, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun BentoTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    badge: Int,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier
            .heightIn(min = 84.dp)
            .obsidianSurface(20.dp)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(tint.copy(alpha = 0.14f))
                        .border(1.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.weight(1f))
                if (badge > 0) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(AdColors.Danger)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (badge > 99) "99+" else badge.toString(),
                            fontFamily = MonoFont,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun readBatteryStatus(ctx: Context): Pair<Int, Boolean> {
    return runCatching {
        val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        pct to charging
    }.getOrDefault(-1 to false)
}
