package com.adrian.assistant.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianMemoryStore
import com.adrian.assistant.core.AdrianProfileStore
import com.adrian.assistant.core.GeminiAiEngine
import com.adrian.assistant.core.HybridAiEngine
import com.adrian.assistant.core.WakeSettings

@Composable
fun Phase7NavRow(title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .obsidianSurface(18.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = AdColors.Subtle, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun AiSetupScreen() {
    val ctx = LocalContext.current
    val profile = remember { AdrianProfileStore.get(ctx) }
    val saved = remember { HybridAiEngine.settings(ctx) }

    var aiName by remember { mutableStateOf(WakeSettings.wakeName(ctx)) }
    var userName by remember { mutableStateOf(profile.displayName) }
    var style by remember { mutableStateOf(profile.responseStyle) }
    var engineMode by remember { mutableStateOf(profile.aiEngineMode) }
    var shareContext by remember { mutableStateOf(profile.shareContext) }
    var speakReplies by remember { mutableStateOf(profile.speakReplies) }

    var endpoint by remember { mutableStateOf(saved.first) }
    var model by remember { mutableStateOf(saved.second) }
    var key by remember { mutableStateOf("") }
    var customEnabled by remember { mutableStateOf(saved.third) }
    var shareMemory by remember { mutableStateOf(HybridAiEngine.shareMemory(ctx)) }

    var status by remember { mutableStateOf("") }
    var statusError by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }

    val styles = remember {
        listOf(
            "balanced" to "Balanced",
            "concise" to "Concise",
            "friendly" to "Friendly",
            "coach" to "Coach",
            "swahili mix" to "Swahili Mix"
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ScreenHeader("Identity & AI", onBack = { AdrianHub.screen = "more" })

        // ── Identity Card: Name your AI & yourself ──
        SectionLabel("Assistant Identity")
        Column(Modifier.fillMaxWidth().obsidianSurface(22.dp, highlighted = true).padding(16.dp)) {
            Phase7Input("AI Assistant Name", aiName, { aiName = it.take(24) }, tag = "ai_name_input")
            Phase7Input("Your Name (optional)", userName, { userName = it.take(40) }, tag = "user_name_input")
            Text(
                "Ask “what is your name?” anytime — your assistant will answer using the name saved here.",
                style = MaterialTheme.typography.bodySmall,
                color = AdColors.Muted
            )
            Spacer(Modifier.height(10.dp))
            Text("PERSONALITY & TONE", style = MaterialTheme.typography.labelSmall, color = AdColors.Teal)
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                styles.forEach { (id, label) ->
                    Chip(label, style.equals(id, ignoreCase = true)) { style = id }
                }
            }
            Spacer(Modifier.height(12.dp))
            GradientButton(
                text = "Save identity",
                onClick = {
                    val cleanAi = aiName.trim()
                    if (cleanAi.isNotBlank() && cleanAi.matches(Regex("[\\p{L}0-9 -]+"))) {
                        WakeSettings.setWakeName(ctx, cleanAi)
                        aiName = WakeSettings.wakeName(ctx)
                    }
                    profile.displayName = userName
                    profile.responseStyle = style
                    statusError = false
                    status = "Saved! Your assistant is now named ${AdrianHub.assistantName}."
                },
                modifier = Modifier.fillMaxWidth().testTag("save_identity_button"),
                icon = Icons.Rounded.Check
            )
        }

        // ── Voice & Privacy Toggles ──
        SwitchRow("Speak replies aloud", "Read chat answers out loud with voice", speakReplies) {
            speakReplies = it
            profile.speakReplies = it
        }
        SwitchRow(
            "Share saved memory & context",
            "Lets Gemini use your name and opt-in saved memories",
            shareContext
        ) {
            shareContext = it
            profile.shareContext = it
        }

        // ── AI Engine Selector ──
        SectionLabel("AI Brain")
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Chip("Gemini Built-in", engineMode == "gemini") {
                engineMode = "gemini"
                profile.aiEngineMode = "gemini"
                statusError = false
                status = "Using built-in Gemini AI (no API key needed)."
            }
            Chip("Custom HTTPS", engineMode == "custom") {
                engineMode = "custom"
                profile.aiEngineMode = "custom"
            }
            Chip("Offline Only", engineMode == "offline") {
                engineMode = "offline"
                profile.aiEngineMode = "offline"
                statusError = false
                status = "Offline mode active. Greetings, math, jokes, and controls still work."
            }
        }

        if (engineMode == "gemini") {
            Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = AdColors.Teal, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Built-in Gemini AI", style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Powered by Firebase AI Logic with no API key required. Uses fast streaming replies, multilingual English & Kiswahili understanding, and multimodal screen/camera vision. When offline, your assistant seamlessly handles greetings, math, time, battery, jokes, and spoken greetings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdColors.Muted
                )
                Spacer(Modifier.height(12.dp))
                OutlineButton(
                    text = if (testing) "Testing Gemini…" else "Test Gemini connection",
                    onClick = {
                        if (testing) return@OutlineButton
                        testing = true
                        status = "Pinging built-in Gemini AI…"
                        statusError = false
                        GeminiAiEngine.testConnection(ctx) { res ->
                            testing = false
                            res.onSuccess { reply ->
                                statusError = false
                                status = "Online! Gemini says: “$reply”"
                            }.onFailure { err ->
                                statusError = true
                                status = "Connection failed: ${err.localizedMessage ?: err.message ?: "Unknown error"}"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("test_gemini_button"),
                    icon = Icons.Rounded.NetworkCheck
                )
                if (testing) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AdColors.Teal)
                        Spacer(Modifier.width(8.dp))
                        Text("Checking Firebase AI Logic…", style = MaterialTheme.typography.bodySmall, color = AdColors.Teal)
                    }
                }
            }
        } else if (engineMode == "custom") {
            Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(14.dp)) {
                Text(
                    "Advanced: connect your own OpenAI-compatible HTTPS endpoint. Keys are encrypted via Android Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdColors.Muted
                )
                Spacer(Modifier.height(8.dp))
                SwitchRow("Custom endpoint enabled", "Send open questions to your HTTPS URL", customEnabled) { customEnabled = it }
                SwitchRow("Include memory with custom API", "Off by default for privacy", shareMemory) { shareMemory = it }
                Spacer(Modifier.height(8.dp))
                Phase7Input("OpenAI-compatible chat completions URL", endpoint, { endpoint = it })
                Phase7Input("Model name", model, { model = it })
                OutlinedTextField(
                    value = key, onValueChange = { key = it },
                    label = { Text("API key (blank keeps saved key)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = TextStyle(color = AdColors.TextPrimary, fontSize = 14.sp)
                )
                Spacer(Modifier.height(12.dp))
                GradientButton("Save custom API", {
                    runCatching {
                        HybridAiEngine.saveSettings(ctx, endpoint, model, key, customEnabled, shareMemory)
                        key = ""
                        statusError = false
                        status = if (HybridAiEngine.configured(ctx)) "Custom HTTPS AI configured." else "Saved. Add an API key to enable."
                    }.onFailure {
                        statusError = true
                        status = "Could not save: ${it.message}"
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlineButton("Remove saved API key", {
                    HybridAiEngine.clearKey(ctx); key = ""; statusError = false; status = "Saved API key removed."
                }, Modifier.fillMaxWidth())
            }
        } else {
            Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(16.dp)) {
                Text("Offline Assistant Active", style = MaterialTheme.typography.titleMedium, color = AdColors.Mint)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Nothing leaves your phone. Greetings (English & Kiswahili), “what is your name?”, “say hi to Mum”, time, date, battery, math, unit conversions, coin flip, dice roll, jokes, quotes, reminders, and app controls all work instantly offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdColors.Muted
                )
            }
        }

        if (status.isNotBlank()) {
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = if (statusError) AdColors.Danger else AdColors.Teal,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        Text(
            "Never send passwords, PINs, OTPs, or sensitive payment data to any AI service.",
            style = MaterialTheme.typography.bodySmall,
            color = AdColors.Amber
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun MemoryScreen() {
    val ctx = LocalContext.current
    val store = remember { AdrianMemoryStore.get(ctx) }
    var enabled by remember { mutableStateOf(store.enabled) }
    var value by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    val items = remember(refresh) { store.all() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("${AdrianHub.assistantName} Memory", onBack = { AdrianHub.screen = "modes" })
        SwitchRow(
            "Allow saved memory",
            "Off by default. Items are only saved when you ask.",
            enabled
        ) { enabled = it; store.enabled = it }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(14.dp)) {
            Phase7Input("Remember something useful…", value, { value = it })
            GradientButton("Save memory", { if (store.remember(value)) { value = ""; refresh++ } }, Modifier.fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Saved items (${items.size})")
            if (items.isNotEmpty()) {
                TextButton(onClick = { store.clear(); refresh++ }) { Text("Clear all", color = AdColors.Danger, fontSize = 12.sp) }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items) { item ->
                Row(
                    Modifier.fillMaxWidth().obsidianSurface(16.dp).padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(item, style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { store.delete(item); refresh++ }) {
                        Icon(Icons.Rounded.DeleteOutline, "Delete memory", tint = AdColors.Danger, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun Phase7Input(label: String, value: String, onChange: (String) -> Unit, tag: String = "") {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label) },
        modifier = if (tag.isNotBlank()) Modifier.fillMaxWidth().testTag(tag) else Modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = TextStyle(color = AdColors.TextPrimary, fontSize = 14.sp)
    )
    Spacer(Modifier.height(8.dp))
}
