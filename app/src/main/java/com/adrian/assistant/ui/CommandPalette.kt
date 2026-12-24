package com.adrian.assistant.ui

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.adrian.assistant.core.AdrianBrain
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianWorkspaceStore

private data class PaletteAction(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val run: () -> Unit
)

/** Global Spotlight-style Command Palette: search features, apps, tasks, or send any command. */
@Composable
fun CommandPaletteDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val brain = remember { AdrianBrain.get(ctx) }
    val apps = remember { brain.loadApps() }
    val tasks = remember { AdrianWorkspaceStore.get(ctx).tasks().filterNot { it.done } }
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val navActions = remember {
        listOf(
            PaletteAction("Phone Insights & Steps", "Steps, distance, battery, storage & RAM", Icons.AutoMirrored.Rounded.DirectionsWalk, AdColors.Teal) { AdrianHub.screen = "insights" },
            PaletteAction("Theme & Outlook", "Themes, Light Mode, accent & card shape", Icons.Rounded.Palette, AdColors.Amber) { AdrianHub.screen = "theme" },
            PaletteAction("Voice Assistant", "Speak or listen for wake phrase", Icons.Rounded.Mic, AdColors.Teal) { AdrianHub.screen = "voice" },
            PaletteAction("AI Chat", "Text, voice notes & built-in Gemini AI", Icons.Rounded.ChatBubble, AdColors.Violet) { AdrianHub.screen = "chat" },
            PaletteAction("VOLT Money", "M-PESA tracker, analytics & export", Icons.Rounded.AccountBalanceWallet, AdColors.Mint) { AdrianHub.screen = "volt" },
            PaletteAction("VAULT Private", "Encrypted password-protected notes", Icons.Rounded.Lock, AdColors.Amber) { AdrianHub.screen = "vault" },
            PaletteAction("Workspace", "Projects, tasks & JSON backup", Icons.Rounded.FolderOpen, AdColors.VioletLight) { AdrianHub.screen = "workspace" },
            PaletteAction("Reminders", "Schedule & manage local alarms", Icons.Rounded.Alarm, AdColors.Amber) { AdrianHub.screen = "reminders" },
            PaletteAction("Smart Routines", "Manual & scheduled automations", Icons.Rounded.Bolt, AdColors.Teal) { AdrianHub.screen = "routines" },
            PaletteAction("Notifications", "Inbox, VIP alerts & summaries", Icons.Rounded.Notifications, AdColors.Violet) { AdrianHub.screen = "notify" },
            PaletteAction("Phone Guardian", "Permission review & security checks", Icons.Rounded.Shield, AdColors.Mint) { AdrianHub.screen = "guard" },
            PaletteAction("Gesture Control", "Air canvas & hand-sign commands", Icons.Rounded.BackHand, AdColors.VioletLight) { AdrianHub.screen = "gesture" },
            PaletteAction("Screen Understanding", "On-device OCR & explanations", Icons.Rounded.Visibility, AdColors.Teal) { AdrianHub.screen = "screen_ai" },
            PaletteAction("Visual Intelligence", "Look Around object recognition", Icons.Rounded.CameraAlt, AdColors.Amber) { AdrianHub.screen = "visual_cam" },
            PaletteAction("Identity & AI", "Rename AI, Gemini built-in & tone", Icons.Rounded.Psychology, AdColors.Violet) { AdrianHub.screen = "ai_setup" },
            PaletteAction("Saved Memory", "Opt-in personal preferences", Icons.Rounded.AutoAwesome, AdColors.Teal) { AdrianHub.screen = "memory" },
            PaletteAction("Find Files", "Search indexed local folders", Icons.Rounded.Search, AdColors.Muted) { AdrianHub.screen = "files" },
            PaletteAction("All Apps", "Quick launcher directory", Icons.Rounded.Apps, AdColors.Muted) { AdrianHub.screen = "apps" },
            PaletteAction("Privacy & Security", "Permissions & local data controls", Icons.Rounded.Security, AdColors.Danger) { AdrianHub.screen = "settings:privacy" }
        )
    }

    val quickCommands = remember {
        listOf(
            "Open WhatsApp, text Mum",
            "Analyze my phone",
            "How many steps today",
            "Change theme",
            "Say hi to Mum",
            "Brief me",
            "Tell me a joke"
        )
    }

    val q = query.trim()
    val filteredNav = if (q.isBlank()) navActions.take(8) else navActions.filter {
        it.title.contains(q, true) || it.subtitle.contains(q, true)
    }
    val filteredApps = if (q.length < 2) emptyList() else apps.filter {
        it.second.contains(q, true)
    }.take(5)
    val filteredTasks = if (q.isBlank()) emptyList() else tasks.filter {
        it.title.contains(q, true)
    }.take(4)

    fun sendToBrain(cmd: String) {
        onDismiss()
        AdrianHub.screen = "chat"
        brain.handle(cmd)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xD805070A))
                .clickable(onClick = onDismiss)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(AdColors.Panel)
                    .border(1.dp, AdColors.Teal.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
                    .clickable(enabled = false) {}
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(AdColors.Teal.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = AdColors.Teal, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f)) {
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focus)
                                .testTag("command_palette_input"),
                            textStyle = TextStyle(fontFamily = BodyFont, color = AdColors.TextPrimary, fontSize = 16.sp),
                            cursorBrush = SolidColor(AdColors.Teal),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { if (q.isNotBlank()) sendToBrain(q) }),
                            decorationBox = { inner ->
                                if (query.isEmpty()) {
                                    Text(
                                        "Jump, search apps, or ask ${AdrianHub.assistantName}…",
                                        color = AdColors.Muted,
                                        fontSize = 15.sp,
                                        fontFamily = BodyFont
                                    )
                                }
                                inner()
                            }
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("command_palette_close")) {
                        Icon(Icons.Rounded.Close, "Close", tint = AdColors.Muted)
                    }
                }

                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(AdColors.Hairline))
                Spacer(Modifier.height(12.dp))

                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickCommands.forEach { cmd ->
                        Box(
                            Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(AdColors.PanelElevated)
                                .border(1.dp, AdColors.Hairline, RoundedCornerShape(14.dp))
                                .clickable { sendToBrain(cmd) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(cmd, color = AdColors.Teal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = BodyFont)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (q.isNotBlank()) {
                        item {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AdColors.Teal.copy(alpha = 0.14f))
                                    .border(1.dp, AdColors.Teal.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                    .clickable { sendToBrain(q) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = AdColors.Teal, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Ask ${AdrianHub.assistantName}: “$q”", color = AdColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text("Run command or chat with AI", color = AdColors.Teal, fontSize = 11.sp)
                                }
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = AdColors.Teal, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    if (filteredNav.isNotEmpty()) {
                        item { SectionLabel("Destinations") }
                        items(filteredNav) { act ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onDismiss(); act.run() }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(act.tint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) { Icon(act.icon, null, tint = act.tint, modifier = Modifier.size(19.dp)) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(act.title, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
                                    Text(act.subtitle, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
                                }
                            }
                        }
                    }
                    if (filteredApps.isNotEmpty()) {
                        item { SectionLabel("Apps") }
                        items(filteredApps) { (pkg, label) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onDismiss(); brain.launchPackage(pkg, label) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppIcon(pkg, 34.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("Open $label", style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
                            }
                        }
                    }
                    if (filteredTasks.isNotEmpty()) {
                        item { SectionLabel("Open Tasks") }
                        items(filteredTasks) { task ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onDismiss(); AdrianHub.screen = "workspace" }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusDot(AdColors.Amber, 8.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(task.title, style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary, modifier = Modifier.weight(1f))
                                Text(task.project, style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
                            }
                        }
                    }
                }
            }
        }
    }
}
