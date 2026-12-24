package com.adrian.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.adrian.assistant.core.ChoiceRequest
import com.adrian.assistant.core.PendingStep

class RootActions(
    val chooseFolder: () -> Unit,
    val requestPermissions: () -> Unit,
    val startAssistant: () -> Unit,
    val stopAssistant: () -> Unit,
    val startScreenShare: () -> Unit = {},
    val stopScreenShare: () -> Unit = {},
    val openPalette: () -> Unit = {}
)

fun parentOf(screen: String): String = when {
    screen == "chat" -> "home"
    screen == "voice" -> "home"
    screen == "gesture_map" -> "gesture"
    screen == "visual_cam" -> "visual_ai"
    screen.startsWith("settings:") -> "more"
    screen == "apps" || screen == "files" -> "guard"
    screen == "theme" -> "more"
    screen in setOf("insights", "modes", "ai_setup", "memory", "routines", "screen_ai", "visual_ai", "wake") -> "home"
    screen in setOf("workspace", "reminders", "volt", "vault", "guard", "gesture", "notify", "more") -> "home"
    else -> "home"
}

private fun tabFor(screen: String): String = when (screen) {
    "home" -> "home"
    "notify" -> "notify"
    "voice", "chat" -> "chat"
    "volt" -> "volt"
    else -> "more"
}

private data class NavTab(
    val key: String,
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector
)

private val primaryTabs = listOf(
    NavTab("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    NavTab("notify", "Alerts", Icons.Rounded.Notifications, Icons.Outlined.Notifications),
    NavTab("chat", "Chat", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    NavTab("volt", "VOLT", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    NavTab("more", "More", Icons.Rounded.GridView, Icons.Outlined.GridView)
)

@Composable
fun AdrianRoot(actions: RootActions) {
    var paletteOpen by remember { mutableStateOf(false) }
    val enrichedActions = remember(actions) {
        RootActions(
            chooseFolder = actions.chooseFolder,
            requestPermissions = actions.requestPermissions,
            startAssistant = actions.startAssistant,
            stopAssistant = actions.stopAssistant,
            startScreenShare = actions.startScreenShare,
            stopScreenShare = actions.stopScreenShare,
            openPalette = { paletteOpen = true }
        )
    }
    val screen = AdrianHub.screen
    BackHandler(enabled = screen != "home") { AdrianHub.screen = parentOf(screen) }

    AdrianTheme {
        AdrianBackground {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 720.dp
                if (wide) {
                    Row(
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        SideRail(screen)
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .widthIn(max = 840.dp)
                                .align(Alignment.CenterVertically)
                        ) {
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                ScreenContent(screen, enrichedActions)
                            }
                            AdrianHub.pending?.let { PendingCard(it) }
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    ) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            ScreenContent(screen, enrichedActions)
                        }
                        AdrianHub.pending?.let { PendingCard(it) }
                        if (screen != "chat") {
                            FloatingBottomBar(screen)
                        }
                    }
                }
            }
        }
        AdrianHub.choice?.let { ChoiceDialog(it) }
        if (paletteOpen) {
            CommandPaletteDialog(onDismiss = { paletteOpen = false })
        }
    }
}

@Composable
private fun ScreenContent(screen: String, actions: RootActions) {
    AnimatedContent(
        targetState = screen,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        label = "screen_nav"
    ) { target ->
        when (target) {
            "home" -> HomeScreen(actions)
            "voice" -> VoiceScreen(actions)
            "chat" -> ChatScreen()
            "notify" -> NotifyScreen()
            "gesture" -> GestureScreen()
            "guard" -> GuardScreen()
            "apps" -> AppsScreen()
            "files" -> FilesScreen(actions)
            "reminders" -> RemindersScreen()
            "modes" -> ModesScreen()
            "ai_setup" -> AiSetupScreen()
            "memory" -> MemoryScreen()
            "routines" -> RoutinesScreen()
            "workspace" -> WorkspaceScreen()
            "volt" -> VoltScreen()
            "vault" -> VaultScreen()
            "screen_ai" -> ScreenUnderstandingScreen(actions)
            "visual_ai" -> VisualIntelligenceScreen()
            "visual_cam" -> VisualCameraScreen()
            "gesture_map" -> GestureCommandsScreen()
            "wake" -> WakeAutomationScreen()
            "insights" -> PhoneInsightsScreen()
            "theme" -> ThemeSettingsScreen()
            "more" -> MoreScreen()
            else -> if (target.startsWith("settings:")) {
                SettingsDetailScreen(target.removePrefix("settings:"), actions)
            } else {
                HomeScreen(actions)
            }
        }
    }
}

@Composable
private fun PendingCard(p: PendingStep) {
    val brain = AdrianBrain.get(LocalContext.current)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .obsidianSurface(20.dp, highlighted = true)
            .padding(14.dp)
    ) {
        Text(p.prompt, color = AdColors.TextPrimary, fontSize = 13.sp, fontFamily = BodyFont)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GradientButton(p.confirmLabel, { brain.confirmFromUi() }, Modifier.weight(1f).testTag("pending_confirm_button"))
            OutlineButton("Cancel", { brain.cancelFromUi() }, Modifier.weight(1f).testTag("pending_cancel_button"))
        }
    }
}

@Composable
private fun ChoiceDialog(c: ChoiceRequest) {
    AlertDialog(
        onDismissRequest = { AdrianHub.updateChoice(null) },
        title = { Text(c.title, fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold) },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                itemsIndexed(c.labels) { i, label ->
                    TextButton(
                        onClick = { AdrianHub.updateChoice(null); c.onPick(i) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(label, color = AdColors.Teal, fontSize = 14.sp, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { AdrianHub.updateChoice(null) }) { Text("Cancel", color = AdColors.Muted) } },
        containerColor = AdColors.Panel,
        titleContentColor = AdColors.TextPrimary,
        textContentColor = AdColors.Muted
    )
}

@Composable
private fun FloatingBottomBar(screen: String) {
    val selected = tabFor(screen)
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp * AdrianAppearance.radiusScale))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            AdColors.PanelElevated.copy(alpha = 0.96f),
                            AdColors.Panel.copy(alpha = 0.97f)
                        )
                    )
                )
                .border(1.dp, AdColors.Hairline, RoundedCornerShape(24.dp * AdrianAppearance.radiusScale))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            primaryTabs.forEach { t ->
                val on = t.key == selected
                val shape = RoundedCornerShape(18.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .padding(horizontal = 2.dp)
                        .clip(shape)
                        .background(if (on) AdColors.Teal.copy(alpha = 0.16f) else Color.Transparent)
                        .border(
                            if (on) 0.9.dp else 0.dp,
                            if (on) AdColors.Teal.copy(alpha = 0.42f) else Color.Transparent,
                            shape
                        )
                        .clickable { AdrianHub.screen = t.key }
                        .testTag("nav_tab_${t.key}")
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        if (on) t.activeIcon else t.inactiveIcon,
                        contentDescription = t.label,
                        tint = if (on) AdColors.Teal else AdColors.Muted,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        t.label,
                        fontFamily = BodyFont,
                        color = if (on) AdColors.TextPrimary else AdColors.Muted,
                        fontSize = 10.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SideRail(screen: String) {
    val selected = tabFor(screen)
    Column(
        Modifier
            .fillMaxHeight()
            .width(86.dp)
            .background(AdColors.Panel)
            .border(1.dp, AdColors.Hairline)
            .padding(vertical = 20.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LogoMark(28.dp)
        Spacer(Modifier.height(14.dp))
        primaryTabs.forEach { t ->
            val on = t.key == selected
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(shape)
                    .background(if (on) AdColors.Teal.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { AdrianHub.screen = t.key }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    if (on) t.activeIcon else t.inactiveIcon,
                    contentDescription = t.label,
                    tint = if (on) AdColors.Teal else AdColors.Muted,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    t.label,
                    fontFamily = BodyFont,
                    color = if (on) AdColors.TextPrimary else AdColors.Muted,
                    fontSize = 10.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}
