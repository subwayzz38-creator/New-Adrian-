package com.adrian.assistant.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.WakeSettings

/** Wake-word options, reliability counters and automation entry points. */
@Composable
fun WakeAutomationScreen() {
    val ctx = LocalContext.current
    var nameOnly by remember { mutableStateOf(WakeSettings.nameOnly(ctx)) }
    var autoStart by remember { mutableStateOf(WakeSettings.autoStart(ctx)) }
    var summary by remember { mutableStateOf(WakeSettings.summary(ctx)) }
    var customName by remember { mutableStateOf(WakeSettings.wakeName(ctx)) }
    val savedName = AdrianHub.assistantName

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Wake & Automation", onBack = { AdrianHub.screen = "modes" })
        SectionLabel("Custom Assistant Name")
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp, highlighted = true).padding(14.dp)) {
            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it.take(24) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Assistant / wake name") },
                placeholder = { Text("e.g. Adrian") },
                textStyle = TextStyle(color = AdColors.TextPrimary, fontSize = 14.sp)
            )
            Spacer(Modifier.height(6.dp))
            Text("Use a short name your phone's speech recognizer understands clearly. Asking “what is your name?” always reads this setting.", color = AdColors.Muted, style = MaterialTheme.typography.bodySmall)
            if (customName.isNotBlank() && customName.trim() != savedName) {
                Spacer(Modifier.height(10.dp))
                GradientButton("Save assistant name", {
                    WakeSettings.setWakeName(ctx, customName)
                    customName = WakeSettings.wakeName(ctx)
                    AdrianHub.updateStatus("Assistant renamed to $customName.")
                }, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(6.dp))
            Text("Current name: $savedName", color = AdColors.Teal, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(10.dp))
        SwitchRow("Wake on just “$savedName”", "On: name alone wakes it. Off: requires Hey / Hi / OK before the name.", nameOnly) {
            nameOnly = it; WakeSettings.setNameOnly(ctx, it)
        }
        Spacer(Modifier.height(8.dp))
        SwitchRow("Start listening on open", "Android allows starting the mic service while the app is visible.", autoStart) {
            autoStart = it; WakeSettings.setAutoStart(ctx, it)
        }
        SectionLabel("Reliability on This Phone")
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(14.dp)) {
            Text(summary, color = AdColors.TextPrimary, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton("Log missed wake", { WakeSettings.recordMissed(ctx); summary = WakeSettings.summary(ctx) }, Modifier.weight(1f))
                OutlineButton("Refresh", { summary = WakeSettings.summary(ctx) }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            OutlineButton("Reset counters", { WakeSettings.reset(ctx); summary = WakeSettings.summary(ctx) }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlineButton("Battery settings", {
                runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, Modifier.fillMaxWidth())
        }
        SectionLabel("Automation")
        Phase7NavRow("Gesture Commands", "Choose what each hand sign does") { AdrianHub.screen = "gesture_map" }
        Phase7NavRow("Scheduled routines", "Get a tap-to-confirm notification at a set time") { AdrianHub.screen = "routines" }
        Text(
            "Uses Android's on-device speech recognizer (Android 12+) when available.",
            color = AdColors.Amber,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp)
        )
    }
}
