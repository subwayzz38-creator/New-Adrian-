package com.adrian.assistant.ui

import android.content.Context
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adrian.assistant.core.AdrianBrain
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.MpesaParser
import com.adrian.assistant.core.SafetyGuard
import com.adrian.assistant.data.AdrianDatabase
import com.adrian.assistant.data.NotificationRecord
import com.adrian.assistant.notifications.NotificationIntelligence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun NotifyScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("adrian_preferences", Context.MODE_PRIVATE) }
    val flow = remember { AdrianDatabase.get(ctx).notificationDao().observeRecent() }
    val records by flow.collectAsState(initial = emptyList())
    var tab by remember { mutableStateOf("All") }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selectedNotification by remember { mutableStateOf<NotificationRecord?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lastSeen = remember { prefs.getLong("notif_last_seen", 0L) }
    DisposableEffect(Unit) { onDispose { prefs.edit().putLong("notif_last_seen", System.currentTimeMillis()).apply() } }
    val vipNames = remember {
        prefs.getString("vip_names", "").orEmpty().split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
    val unread = records.count { it.receivedAt > lastSeen }
    val visible = records.filter {
        when (tab) {
            "Unread" -> it.receivedAt > lastSeen
            "VIP" -> NotificationIntelligence.importance(it.sender, it.message, vipNames) == "VIP"
            else -> true
        }
    }.filter { query.isBlank() || (it.appName + " " + it.sender + " " + it.message).contains(query, ignoreCase = true) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("Notifications", onBack = { AdrianHub.screen = "home" }) {
            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                Icon(Icons.Rounded.Search, "Search notifications", tint = if (searching) AdColors.Teal else AdColors.Muted)
            }
        }

        if (searching) {
            SearchBox(query, "Search sender, app, or message…") { query = it }
            Spacer(Modifier.height(10.dp))
        }

        // Summary + actions banner
        Row(
            Modifier
                .fillMaxWidth()
                .obsidianSurface(20.dp, highlighted = unread > 0)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(AdColors.Teal.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.VolumeUp, null, tint = AdColors.Teal, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (unread == 0) "All caught up" else "$unread unread alert${if (unread == 1) "" else "s"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = AdColors.TextPrimary
                )
                Text("Tap to hear summary · OTPs are auto-redacted", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
            }
            IconButton(onClick = { AdrianBrain.get(ctx).speakOnly("You have $unread new notifications.") }) {
                Icon(Icons.Rounded.VolumeUp, "Read summary", tint = AdColors.Teal)
            }
        }

        Spacer(Modifier.height(12.dp))

        // Filter Chips
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Unread", "VIP", "History").forEach { name ->
                val on = tab == name
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (on) AdColors.Teal.copy(alpha = 0.16f) else AdColors.Panel)
                        .border(1.dp, if (on) AdColors.Teal.copy(alpha = 0.55f) else AdColors.Hairline, RoundedCornerShape(13.dp))
                        .clickable { tab = name },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        name,
                        fontFamily = BodyFont,
                        color = if (on) AdColors.TextPrimary else AdColors.Muted,
                        fontSize = 12.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (visible.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Box(
                        Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(AdColors.PanelElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.NotificationsNone, null, tint = AdColors.Subtle, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (tab == "All") "No notifications captured yet" else "Nothing under $tab",
                        style = MaterialTheme.typography.titleMedium,
                        color = AdColors.TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (tab == "All") "Turn on notification access in Preferences so ADRIAN can summarize alerts privately."
                        else "Try switching filters or clearing your search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdColors.Muted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.id }) { r ->
                    val isVip = NotificationIntelligence.importance(r.sender, r.message, vipNames) == "VIP"
                    NotificationItem(r, tab == "History", isVip) { selectedNotification = r }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlineButton(
                "Preferences",
                { AdrianHub.screen = "settings:notifications" },
                Modifier.weight(1f),
                Icons.Rounded.Tune
            )
            OutlineButton(
                "Clear history",
                { confirmClear = true },
                Modifier.weight(1f),
                Icons.Rounded.DeleteOutline
            )
        }
    }

    selectedNotification?.let { r ->
        val detail = when {
            r.message == SafetyGuard.REDACTED -> SafetyGuard.REDACTED
            MpesaParser.parse(r.message) != null -> MpesaParser.notificationSummary(r.message)
            else -> listOf(r.sender, r.message).filter { it.isNotBlank() }.joinToString(": ")
        }
        val stamp = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.receivedAt))
        AlertDialog(
            onDismissRequest = { selectedNotification = null },
            containerColor = AdColors.Panel,
            titleContentColor = AdColors.TextPrimary,
            textContentColor = AdColors.Muted,
            title = { Text(r.appName, fontFamily = DisplayFont) },
            text = {
                Column {
                    Text(stamp, style = MaterialTheme.typography.labelSmall, color = AdColors.Teal)
                    Spacer(Modifier.height(8.dp))
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedNotification = null }) { Text("Close", color = AdColors.Teal) }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = AdColors.Panel,
            titleContentColor = AdColors.TextPrimary,
            textContentColor = AdColors.Muted,
            title = { Text("Clear saved notifications?") },
            text = { Text("This clears notification history stored inside ADRIAN. Your system notification shade is not touched.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch(Dispatchers.IO) { runCatching { AdrianDatabase.get(ctx).notificationDao().clear() } }
                }) { Text("Clear", color = AdColors.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = AdColors.Muted) }
            }
        )
    }
}

@Composable
private fun NotificationItem(r: NotificationRecord, withDate: Boolean, isVip: Boolean, onTap: () -> Unit) {
    val hidden = r.message == SafetyGuard.REDACTED
    val fmt = remember(withDate) {
        if (withDate) DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        else DateFormat.getTimeInstance(DateFormat.SHORT)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .obsidianSurface(18.dp, highlighted = isVip)
            .clickable(onClick = onTap)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(r.packageName, 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    r.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = AdColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isVip) {
                    Text(
                        "VIP",
                        style = MaterialTheme.typography.labelSmall,
                        color = AdColors.Amber,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(AdColors.Amber.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(fmt.format(Date(r.receivedAt)), style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
            }
            Spacer(Modifier.height(2.dp))
            val preview = if (hidden) SafetyGuard.REDACTED
            else listOf(r.sender, r.message).filter { it.isNotBlank() }.joinToString(": ")
            Text(
                preview,
                style = MaterialTheme.typography.bodySmall,
                color = if (hidden) AdColors.Amber else AdColors.Muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
