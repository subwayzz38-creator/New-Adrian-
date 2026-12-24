package com.adrian.assistant.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.adrian.assistant.core.AdrianBrain
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianProfileStore
import com.adrian.assistant.core.AdrianVoice
import com.adrian.assistant.core.GeminiAiEngine
import com.adrian.assistant.core.HybridAiEngine
import kotlinx.coroutines.delay
import java.io.File
import java.text.DateFormat
import java.util.Date

// ───────────────────────── VOICE ─────────────────────────

@Composable
fun VoiceScreen(actions: RootActions) {
    val ctx = LocalContext.current
    val brain = remember { AdrianBrain.get(ctx) }
    val listening = AdrianHub.listening
    val active = AdrianHub.active

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenHeader("Voice Assistant", onBack = { AdrianHub.screen = "home" }) {
            IconButton(onClick = { AdrianHub.screen = "chat" }) {
                Icon(Icons.Rounded.ChatBubble, "Open chat", tint = AdColors.Teal)
            }
        }
        Spacer(Modifier.height(10.dp))

        Box(
            Modifier
                .clip(CircleShape)
                .clickable { if (listening) AdrianVoice.stopListening() else brain.listen() }
                .testTag("voice_orb_trigger"),
            contentAlignment = Alignment.Center
        ) {
            AdrianCoreOrb(size = 228.dp, active = active, listening = listening)
        }

        Spacer(Modifier.height(14.dp))
        Text(
            if (listening) "I'm listening…" else "Tap the orb or say\n“Hey ${AdrianHub.assistantName}”",
            style = MaterialTheme.typography.headlineLarge,
            color = AdColors.TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            AdrianHub.status,
            style = MaterialTheme.typography.bodySmall,
            color = if (listening) AdColors.Teal else AdColors.Muted,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GradientButton(
                text = if (listening) "Stop" else "Tap to speak",
                onClick = { if (listening) AdrianVoice.stopListening() else brain.listen() },
                modifier = Modifier.weight(1f).testTag("voice_speak_button"),
                icon = if (listening) Icons.Rounded.Stop else Icons.Rounded.GraphicEq
            )
            OutlineButton(
                text = "Type chat",
                onClick = { AdrianHub.screen = "chat" },
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Keyboard
            )
        }

        Spacer(Modifier.height(18.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .obsidianSurface(22.dp)
                .padding(16.dp)
        ) {
            Text("TRY SAYING", style = MaterialTheme.typography.labelMedium, color = AdColors.Teal)
            Spacer(Modifier.height(10.dp))
            listOf(
                "“Open WhatsApp, text Mum”",
                "“Analyze my phone” or “My steps”",
                "“Say hi to Mum” — spoken greeting",
                "“Brief me” — tasks, balance & alerts",
                "“25% of 480” or “10 km to miles”",
                "“Tell me a joke” or “Flip a coin”"
            ).forEach { line ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Check, null, tint = AdColors.Mint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = actions.requestPermissions) {
            Text("Check microphone, contacts & alert permissions", color = AdColors.Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ───────────────────────── CHAT ─────────────────────────

@Composable
fun ChatScreen() {
    val ctx = LocalContext.current
    val brain = remember { AdrianBrain.get(ctx) }
    val clipboard = LocalClipboardManager.current
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val inputFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val chat = AdrianHub.chat
    var recording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var currentRecording by remember { mutableStateOf<File?>(null) }
    var recordError by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val profile = remember { AdrianProfileStore.get(ctx) }
    val botName = AdrianHub.assistantName
    val aiEngineMode = profile.aiEngineMode
    val online = remember(chat.size) { GeminiAiEngine.isNetworkAvailable(ctx) }
    val customReady = remember(chat.size) { HybridAiEngine.configured(ctx) }

    LaunchedEffect(recording) {
        if (recording) {
            recordSeconds = 0
            while (recording) {
                delay(1000)
                recordSeconds++
            }
        }
    }

    fun beginRecording() {
        runCatching {
            val dir = File(ctx.filesDir, "voice_notes").apply { mkdirs() }
            val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(ctx) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96000)
            r.setAudioSamplingRate(44100)
            r.setOutputFile(file.absolutePath)
            r.prepare(); r.start()
            recorder = r; currentRecording = file; recording = true; recordError = ""
        }.onFailure { recordError = "Couldn't start recording: ${it.message ?: "microphone unavailable"}" }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) beginRecording() else recordError = "Microphone permission is needed to record a voice note."
    }

    fun startRecording() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            beginRecording()
        } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun stopAndSendRecording() {
        val file = currentRecording
        val r = recorder
        recorder = null; recording = false; currentRecording = null
        val stopped = runCatching { r?.stop(); true }.getOrDefault(false)
        runCatching { r?.release() }
        val saved = stopped && file != null && file.exists() && file.length() > 1000L
        if (saved && file != null) AdrianHub.addAudioChat(file.absolutePath)
        else { file?.delete(); recordError = "The recording was too short or could not be saved." }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
        }
    }
    val lastLen = chat.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(chat.size, lastLen) { if (chat.isNotEmpty()) listState.animateScrollToItem(chat.size - 1) }

    val prompts = remember {
        listOf(
            "Open WhatsApp, text Mum",
            "Analyze my phone",
            "My steps",
            "Say hi to Mum",
            "What is your name?",
            "Brief me",
            "Tell me a joke"
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header
        Row(
            Modifier
                .fillMaxWidth()
                .background(AdColors.Panel.copy(alpha = 0.96f))
                .border(0.5.dp, AdColors.Hairline)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { AdrianHub.screen = "home" }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = AdColors.TextPrimary)
            }
            AdrianCoreOrb(size = 38.dp, active = AdrianHub.active, listening = AdrianHub.listening)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(botName.uppercase(), style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary, letterSpacing = 1.sp)
                Row(
                    Modifier.clickable { AdrianHub.screen = "ai_setup" },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusDot(
                        when {
                            recording -> AdColors.Danger
                            AdrianHub.aiThinking -> AdColors.VioletLight
                            aiEngineMode == "gemini" && online -> AdColors.Teal
                            aiEngineMode == "custom" && customReady -> AdColors.Teal
                            else -> AdColors.Mint
                        },
                        7.dp
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            recording -> "Recording 0:${"%02d".format(recordSeconds)}"
                            AdrianHub.listening -> "Listening…"
                            AdrianHub.aiThinking -> "Thinking…"
                            aiEngineMode == "gemini" && online -> "Gemini AI ready · Tap to rename"
                            aiEngineMode == "gemini" -> "Offline brain active"
                            aiEngineMode == "custom" && customReady -> "Custom AI ready"
                            else -> "Offline mode"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (recording) AdColors.Danger else AdColors.Muted
                    )
                }
            }
            IconButton(onClick = { AdrianHub.screen = "voice" }) {
                Icon(Icons.Rounded.GraphicEq, "Voice mode", tint = AdColors.Teal)
            }
            if (chat.isNotEmpty()) {
                IconButton(onClick = { confirmClear = true }) {
                    Icon(Icons.Rounded.DeleteOutline, "Clear chat", tint = AdColors.Muted)
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (chat.isEmpty()) {
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AdrianCoreOrb(size = 96.dp, active = true, listening = false)
                        Spacer(Modifier.height(14.dp))
                        Text("How can I help today?", style = MaterialTheme.typography.headlineMedium, color = AdColors.TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Ask $botName anything with built-in Gemini AI, greet someone aloud, run phone controls, or chat offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdColors.Muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
            }
            items(chat, key = { it.id }) { m ->
                val timeStr = remember(m.time) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(m.time)) }
                if (m.audioPath != null) VoiceNoteBubble(m.audioPath, timeStr)
                else if (m.fromUser) UserBubble(m.text, timeStr)
                else AdrianBubble(
                    text = m.text,
                    time = timeStr,
                    isStreaming = m.isStreaming,
                    onSpeak = { if (m.text.isNotBlank()) brain.speakOnly(m.text) },
                    onCopy = {
                        if (m.text.isNotBlank()) {
                            clipboard.setText(AnnotatedString(m.text))
                            Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }

        AdrianHub.lastAiError?.let { err ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .obsidianSurface(14.dp, highlighted = true)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    err,
                    style = MaterialTheme.typography.bodySmall,
                    color = AdColors.Danger,
                    modifier = Modifier.weight(1f),
                    maxLines = 2
                )
                TextButton(onClick = { AdrianHub.screen = "ai_setup" }) {
                    Text("Settings", color = AdColors.Teal, fontSize = 12.sp)
                }
                TextButton(onClick = { AdrianHub.lastAiError = null }) {
                    Text("Dismiss", color = AdColors.Muted, fontSize = 12.sp)
                }
            }
        }

        if (recordError.isNotBlank()) {
            Text(recordError, color = AdColors.Amber, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }

        // Quick Prompt Chips
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            prompts.forEach { p ->
                Box(
                    Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AdColors.Panel)
                        .border(1.dp, AdColors.Hairline, RoundedCornerShape(12.dp))
                        .clickable {
                            if (p.endsWith(" ")) {
                                input = p
                                inputFocus.requestFocus()
                                keyboard?.show()
                            } else {
                                brain.handle(p)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(p.trim(), style = MaterialTheme.typography.bodySmall, color = AdColors.Teal, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Composer
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(AdColors.Panel)
                    .border(1.dp, AdColors.Hairline, RoundedCornerShape(16.dp))
                    .clickable { inputFocus.requestFocus(); keyboard?.show() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Keyboard, "Type", tint = AdColors.Muted, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .obsidianSurface(22.dp, highlighted = input.isNotBlank())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = false,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(inputFocus)
                        .testTag("chat_input_field"),
                    textStyle = TextStyle(fontFamily = BodyFont, color = AdColors.TextPrimary, fontSize = 15.sp),
                    cursorBrush = SolidColor(AdColors.Teal),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (input.isNotBlank()) { brain.handle(input); input = "" } }),
                    decorationBox = { inner ->
                        if (input.isEmpty()) Text("Message $botName…", color = AdColors.Subtle, fontSize = 15.sp, fontFamily = BodyFont)
                        inner()
                    }
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            recording -> Brush.linearGradient(listOf(AdColors.Danger, Color(0xFFE11D48)))
                            else -> Brush.linearGradient(listOf(AdColors.Teal, AdColors.Teal.copy(alpha = 0.86f)))
                        }
                    )
                    .clickable {
                        if (input.isNotBlank()) { brain.handle(input); input = ""; keyboard?.hide() }
                        else if (recording) stopAndSendRecording() else startRecording()
                    }
                    .testTag("chat_send_or_mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (input.isNotBlank()) Icons.AutoMirrored.Rounded.Send
                    else if (recording) Icons.Rounded.Stop
                    else Icons.Rounded.Mic,
                    contentDescription = if (input.isNotBlank()) "Send" else if (recording) "Stop recording" else "Record voice note",
                    tint = if (recording) Color.White else AdColors.OnAccent,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = AdColors.Panel,
            titleContentColor = AdColors.TextPrimary,
            textContentColor = AdColors.Muted,
            title = { Text("Clear conversation?") },
            text = { Text("Removes all messages from this chat session. Saved memories and workspace items stay safe.") },
            confirmButton = {
                TextButton(onClick = { AdrianHub.chat.clear(); confirmClear = false }) {
                    Text("Clear", color = AdColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = AdColors.Muted) }
            }
        )
    }
}

@Composable
private fun VoiceNoteBubble(path: String, time: String) {
    var playing by remember(path) { mutableStateOf(false) }
    var player by remember(path) { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(path) { onDispose { runCatching { player?.release() }; player = null } }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Row(
            Modifier
                .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                .background(Brush.horizontalGradient(listOf(AdColors.Teal, AdColors.Teal.copy(alpha = 0.86f))))
                .border(1.dp, AdColors.Teal.copy(alpha = 0.35f), RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (playing) {
                    runCatching { player?.stop(); player?.release() }; player = null; playing = false
                } else {
                    runCatching {
                        val mp = MediaPlayer().apply {
                            setDataSource(path)
                            setOnCompletionListener { it.release(); player = null; playing = false }
                            prepare(); start()
                        }
                        player = mp; playing = true
                    }
                }
            }) {
                Icon(
                    if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    if (playing) "Stop voice note" else "Play voice note",
                    tint = AdColors.OnAccent
                )
            }
            Text("Voice note", color = AdColors.OnAccent, fontSize = 14.sp, modifier = Modifier.padding(end = 10.dp))
        }
        Text(time, style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle, modifier = Modifier.padding(top = 3.dp, end = 4.dp))
    }
}

@Composable
private fun UserBubble(text: String, time: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Box(
            Modifier
                .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                .background(Brush.horizontalGradient(listOf(AdColors.Teal, AdColors.Teal.copy(alpha = 0.88f))))
                .border(1.dp, AdColors.Teal.copy(alpha = 0.32f), RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = AdColors.OnAccent)
        }
        Text(time, style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle, modifier = Modifier.padding(top = 3.dp, end = 4.dp))
    }
}

@Composable
private fun AdrianBubble(
    text: String,
    time: String,
    isStreaming: Boolean,
    onSpeak: () -> Unit,
    onCopy: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 2.dp)
                .size(30.dp)
                .clip(CircleShape)
                .background(AdColors.PanelElevated)
                .border(1.dp, AdColors.Teal.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center
        ) { LogoMark(16.dp) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Box(
                Modifier
                    .obsidianSurface(18.dp, highlighted = isStreaming)
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                if (isStreaming && text.isBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = AdColors.Teal
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Thinking…", style = MaterialTheme.typography.bodyMedium, color = AdColors.Muted)
                    }
                } else {
                    Text(
                        if (isStreaming) "$text ▍" else text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = AdColors.TextPrimary
                    )
                }
            }
            if (!isStreaming) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(time, style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle, modifier = Modifier.padding(start = 4.dp))
                    IconButton(onClick = onSpeak) {
                        Icon(Icons.Rounded.VolumeUp, "Speak aloud", tint = AdColors.Subtle, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Rounded.ContentCopy, "Copy message", tint = AdColors.Subtle, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}
