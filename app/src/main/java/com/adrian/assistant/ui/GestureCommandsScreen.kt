package com.adrian.assistant.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adrian.assistant.core.*

/** Settings: choose which command each hand sign runs. */
@Composable
fun GestureCommandsScreen() {
    val ctx = LocalContext.current
    val store = remember { GestureMapStore.get(ctx) }
    val brain = remember { AdrianBrain.get(ctx) }
    var right by remember { mutableStateOf(true) }
    var refresh by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<GestureKind?>(null) }
    var holdMs by remember { mutableFloatStateOf(store.holdMs.toFloat()) }
    var commandMode by remember { mutableStateOf(store.commandMode) }
    var stats by remember { mutableStateOf(store.statsLine()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        ScreenHeader("Gesture Commands", onBack = { AdrianHub.screen = "gesture" })
        Text(
            "Pick a hand sign, then choose what it does: open an app, run a voice command, or use a preset. " +
                "Hold the sign steadily to run it. Gestures work while the Gesture screen is open (the camera never runs in the background).",
            color = AdColors.Muted, fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        SwitchRow("Commands mode", "Signs run commands instead of drawing and filters", commandMode) { commandMode = it; store.commandMode = it }
        Spacer(Modifier.height(8.dp))
        Text("Hold time: ${"%.1f".format(holdMs / 1000f)} s", color = Color.White, fontSize = 13.sp)
        Slider(value = holdMs, onValueChange = { holdMs = it }, onValueChangeFinished = { store.holdMs = holdMs.toLong() }, valueRange = 500f..2000f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (right) GradientButton("Right hand", {}, Modifier.weight(1f)) else OutlineButton("Right hand", { right = true }, Modifier.weight(1f))
            if (!right) GradientButton("Left hand", {}, Modifier.weight(1f)) else OutlineButton("Left hand", { right = false }, Modifier.weight(1f))
        }
        SectionLabel(if (right) "Right-hand signs" else "Left-hand signs")
        GestureKind.values().forEach { kind ->
            val binding = remember(refresh, right) { store.get(right, kind) }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 7.dp).neon(14.dp, 0.4f).clickable { editing = kind }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(kind.emoji, fontSize = 26.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(kind.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(kind.hint, color = AdColors.Muted, fontSize = 11.sp)
                    Text(binding?.label ?: "Not set", color = if (binding == null) AdColors.Muted else AdColors.Cyan, fontSize = 12.sp)
                }
            }
        }
        SectionLabel("Accuracy on this phone")
        Text(stats, color = Color.White, fontSize = 12.sp)
        Text("Tip: on the Gesture screen tap “That was wrong” after a mistaken trigger. If a sign misfires often, raise the hold time.", color = AdColors.Muted, fontSize = 11.sp)
        OutlineButton("Reset accuracy counters", { store.resetStats(); stats = store.statsLine() }, Modifier.fillMaxWidth().padding(top = 8.dp))
        Text(
            "Safety: calls, messages, WhatsApp sends and payment actions can't be mapped to gestures. Wi-Fi, Do Not Disturb and mode changes ask for a tap first.",
            color = AdColors.Amber, fontSize = 11.sp, modifier = Modifier.padding(vertical = 10.dp)
        )
    }

    editing?.let { kind ->
        EditGestureDialog(
            kind = kind, right = right, brain = brain, current = store.get(right, kind),
            onSave = { b -> store.set(right, kind, b); refresh++; editing = null },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun EditGestureDialog(kind: GestureKind, right: Boolean, brain: AdrianBrain, current: GestureBinding?, onSave: (GestureBinding?) -> Unit, onDismiss: () -> Unit) {
    var step by remember { mutableStateOf("menu") }
    var custom by remember { mutableStateOf(current?.command ?: "") }
    var filter by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val apps = remember { brain.loadApps() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AdColors.Panel,
        titleContentColor = Color.White,
        textContentColor = AdColors.Muted,
        title = { Text(kind.emoji + " " + kind.title + (if (right) " · right" else " · left")) },
        text = {
            when (step) {
                "apps" -> Column {
                    OutlinedTextField(value = filter, onValueChange = { filter = it }, label = { Text("Search apps") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), textStyle = TextStyle(color = Color.White, fontSize = 14.sp))
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(apps.filter { filter.isBlank() || it.second.contains(filter, ignoreCase = true) }) { app ->
                            TextButton(onClick = { onSave(GestureBinding("Open " + app.second, "open " + app.second)) }, modifier = Modifier.fillMaxWidth()) {
                                Text(app.second, color = AdColors.Cyan, fontSize = 14.sp, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
                "custom" -> Column {
                    Text("Type any command you could say to ADRIAN, for example “open calculator”, “flashlight”, “find budget”.", fontSize = 12.sp)
                    OutlinedTextField(value = custom, onValueChange = { custom = it; error = "" }, label = { Text("Command") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), textStyle = TextStyle(color = Color.White, fontSize = 14.sp))
                    if (error.isNotBlank()) Text(error, color = AdColors.Amber, fontSize = 12.sp)
                }
                else -> LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    item { TextButton(onClick = { step = "apps" }, modifier = Modifier.fillMaxWidth()) { Text("Open an app…", color = AdColors.Cyan, modifier = Modifier.fillMaxWidth()) } }
                    item { TextButton(onClick = { step = "custom" }, modifier = Modifier.fillMaxWidth()) { Text("Custom voice command…", color = AdColors.Cyan, modifier = Modifier.fillMaxWidth()) } }
                    items(GestureMapStore.PRESETS) { p ->
                        TextButton(onClick = { onSave(p) }, modifier = Modifier.fillMaxWidth()) { Text(p.label, color = Color.White, modifier = Modifier.fillMaxWidth()) }
                    }
                    if (current != null) item { TextButton(onClick = { onSave(null) }, modifier = Modifier.fillMaxWidth()) { Text("Clear this sign", color = AdColors.Amber, modifier = Modifier.fillMaxWidth()) } }
                }
            }
        },
        confirmButton = {
            if (step == "custom") TextButton(onClick = {
                val c = custom.trim()
                if (c.isBlank()) error = "Enter a command."
                else if (ActionPolicy.blockedForAutomation(c)) error = ActionPolicy.BLOCKED_MESSAGE
                else onSave(GestureBinding(c, c))
            }) { Text("Save", color = AdColors.Cyan) }
        },
        dismissButton = { TextButton(onClick = { if (step == "menu") onDismiss() else step = "menu" }) { Text(if (step == "menu") "Close" else "Back") } }
    )
}
