package com.adrian.assistant.ui

import android.Manifest
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.adrian.assistant.core.*
import com.adrian.assistant.screen.ScreenCaptureService
import com.adrian.assistant.screen.ScreenOcr
import com.adrian.assistant.screen.ScreenPrivacy
import com.adrian.assistant.screen.ScreenShare
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import java.util.concurrent.Executors

/** Consent-first screen understanding with on-device OCR + built-in Gemini AI / Custom vision. */
@Composable
fun ScreenUnderstandingScreen(actions: RootActions) {
    val ctx = LocalContext.current
    val brain = remember { AdrianBrain.get(ctx) }
    val profile = remember { AdrianProfileStore.get(ctx) }
    val main = remember { Handler(Looper.getMainLooper()) }
    val sharing = ScreenShare.sharing
    val text = ScreenShare.lastText
    var countdown by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val aiMode = profile.aiEngineMode
    val canUseAi = (aiMode == "gemini") || (aiMode == "custom" && HybridAiEngine.configured(ctx))
    val destLabel = if (aiMode == "gemini") "built-in Gemini AI" else HybridAiEngine.endpointHost(ctx)
    val botName = AdrianHub.assistantName

    fun doCapture() {
        val service = ScreenCaptureService.instance
        if (service == null) { answer = "Screen sharing isn't running. Start it first."; return }
        service.captureNow { bmp ->
            if (bmp == null) { answer = "Couldn't capture the screen. Try again."; return@captureNow }
            ScreenOcr.recognize(bmp) { raw ->
                ScreenShare.setCapture(bmp, raw.orEmpty())
                ScreenShare.status = "Captured. Open $botName to review it."
                brain.speakOnly("Screen captured.")
            }
        }
    }
    fun tick(left: Int) {
        if (left <= 0) { countdown = 0; doCapture() } else { countdown = left; main.postDelayed({ tick(left - 1) }, 1000) }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Screen Understanding", onBack = { AdrianHub.screen = "modes" })
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp, highlighted = sharing).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(if (sharing) AdColors.Mint else AdColors.Muted, 9.dp)
                Spacer(Modifier.width(8.dp))
                Text(if (sharing) "Sharing is ON" else "Sharing is OFF", style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
            }
            Spacer(Modifier.height(4.dp))
            Text(ScreenShare.status, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "$botName reads your screen only when you ask. Android shows its own permission prompt every time you start sharing, and nothing is sent to AI unless you confirm below.",
            style = MaterialTheme.typography.bodySmall,
            color = AdColors.Muted
        )
        Spacer(Modifier.height(12.dp))
        if (!sharing) {
            GradientButton("Start screen sharing", { actions.startScreenShare() }, Modifier.fillMaxWidth())
        } else {
            GradientButton(
                if (countdown > 0) "Capturing in $countdown… switch screen now" else "Capture in 5 seconds",
                { if (countdown == 0) tick(5) },
                Modifier.fillMaxWidth()
            )
            Text(
                "Tap, then switch to the screen you want read. You can also say “Hey $botName, what's on my screen”.",
                style = MaterialTheme.typography.bodySmall,
                color = AdColors.Muted,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            OutlineButton("Stop sharing", { actions.stopScreenShare() }, Modifier.fillMaxWidth())
        }

        if (text.isNotBlank() || ScreenShare.lastBitmap != null) {
            SectionLabel("Captured text (on-device OCR)")
            Column(Modifier.fillMaxWidth().obsidianSurface(18.dp).padding(14.dp)) {
                Text(text.ifBlank { "No readable text was found." }.take(1500), style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary)
            }
            if (ScreenPrivacy.looksSensitive(text)) {
                Text(
                    "This may contain codes or private details. Text is masked before AI use; images are not.",
                    color = AdColors.Amber,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            if (canUseAi) {
                if (text.isNotBlank()) OutlineButton("Ask $destLabel about this text", { confirm = "text" }, Modifier.fillMaxWidth())
                if (ScreenShare.lastBitmap != null) OutlineButton("Send screenshot to $destLabel", { confirm = "image" }, Modifier.fillMaxWidth().padding(top = 8.dp))
            } else {
                Text(
                    "Enable Gemini Built-in or add a custom key in Identity & AI to explain captures.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdColors.Muted
                )
            }
            OutlineButton("Discard capture", { ScreenShare.discard(); answer = "" }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        if (busy || answer.isNotBlank()) {
            SectionLabel("AI Analysis")
            Column(Modifier.fillMaxWidth().obsidianSurface(18.dp, highlighted = busy).padding(14.dp)) {
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AdColors.Teal)
                        Spacer(Modifier.width(10.dp))
                        Text("Analyzing with $destLabel…", style = MaterialTheme.typography.bodyMedium, color = AdColors.Teal)
                    }
                } else {
                    Text(answer, style = MaterialTheme.typography.bodyMedium, color = AdColors.TextPrimary)
                }
            }
        }
        Text(
            "Stop sharing before opening banking, password, or payment screens.",
            color = AdColors.Amber,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 12.dp, bottom = 20.dp)
        )
    }

    if (confirm.isNotEmpty()) {
        val isImage = confirm == "image"
        AlertDialog(
            onDismissRequest = { confirm = "" },
            containerColor = AdColors.Panel,
            titleContentColor = AdColors.TextPrimary,
            textContentColor = AdColors.Muted,
            title = { Text(if (isImage) "Send screenshot to $destLabel?" else "Send masked text to $destLabel?") },
            text = {
                Text(
                    if (isImage) "The whole screenshot is sent as an image. Codes, PINs, and private messages visible on it are NOT masked. Only continue if safe to share."
                    else "Codes, PINs, and long numbers are masked on your phone first before sending."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = ""
                    busy = true
                    answer = ""
                    val promptText = "Explain what is on this phone screen, including any error and the next step. Keep it concise."
                    if (isImage) {
                        val bmp = ScreenShare.lastBitmap
                        if (bmp == null) {
                            busy = false; answer = "No capture to send."
                        } else if (aiMode == "gemini") {
                            GeminiAiEngine.askWithImage(
                                ctx, promptText, bmp,
                                onComplete = { busy = false; answer = it },
                                onError = { busy = false; answer = "Gemini error: $it" }
                            )
                        } else {
                            HybridAiEngine.askWithImage(ctx, promptText, bmp) { ans ->
                                busy = false
                                answer = ans ?: "The custom AI didn't answer. Check your key and network."
                            }
                        }
                    } else {
                        val masked = ScreenPrivacy.redact(text)
                        if (aiMode == "gemini") {
                            GeminiAiEngine.streamChat(
                                ctx,
                                "$promptText\n\nScreen text:\n$masked",
                                emptyList(),
                                onDelta = { answer = it },
                                onComplete = { busy = false; answer = it },
                                onError = { busy = false; answer = "Gemini error: $it" }
                            )
                        } else {
                            HybridAiEngine.ask(ctx, "$promptText\n\nScreen text:\n$masked", emptyList()) { ans ->
                                busy = false
                                answer = ans ?: "The custom AI didn't answer. Check your key and network."
                            }
                        }
                    }
                }) { Text("Send", color = AdColors.Teal) }
            },
            dismissButton = { TextButton(onClick = { confirm = "" }) { Text("Cancel", color = AdColors.Muted) } }
        )
    }
}

/** Hub for camera-based visual features. */
@Composable
fun VisualIntelligenceScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Visual Intelligence", onBack = { AdrianHub.screen = "modes" })
        Text(
            "The camera runs only while these screens are open. Frames stay on your phone unless you tap Ask AI and confirm.",
            style = MaterialTheme.typography.bodySmall,
            color = AdColors.Muted
        )
        Spacer(Modifier.height(14.dp))
        GradientButton("Look around (object & Gemini vision)", { AdrianHub.screen = "visual_cam" }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        OutlineButton("Gesture studio & commands", { AdrianHub.screen = "gesture" }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        OutlineButton("Customize gesture commands", { AdrianHub.screen = "gesture_map" }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(16.dp)) {
            Text("Capabilities", style = MaterialTheme.typography.titleMedium, color = AdColors.Teal)
            Spacer(Modifier.height(6.dp))
            Text(
                "• On-device object detection works offline (80 everyday object types).\n" +
                    "• Built-in Gemini multimodal vision answers any custom question about what the camera sees (no API key needed).\n" +
                    "• Gesture Studio tracks hand signs in real time while open.",
                style = MaterialTheme.typography.bodySmall,
                color = AdColors.TextPrimary
            )
        }
    }
}

/** On-demand object recognition + built-in Gemini multimodal visual Q&A. */
@Composable
fun VisualCameraScreen() {
    val ctx = LocalContext.current
    val brain = remember { AdrianBrain.get(ctx) }
    val profile = remember { AdrianProfileStore.get(ctx) }
    var granted by remember { mutableStateOf(permissionGranted(ctx, Manifest.permission.CAMERA)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var cameraOn by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("Describe clearly what you see.") }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val aiMode = profile.aiEngineMode
    val canUseAi = (aiMode == "gemini") || (aiMode == "custom" && HybridAiEngine.configured(ctx))
    val destLabel = if (aiMode == "gemini") "built-in Gemini AI" else HybridAiEngine.endpointHost(ctx)

    val previewView = remember {
        PreviewView(ctx).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val detector = remember {
        runCatching {
            val base = BaseOptions.builder().setModelAssetPath("object_detector.tflite").build()
            ObjectDetector.createFromOptions(
                ctx,
                ObjectDetector.ObjectDetectorOptions.builder().setBaseOptions(base).setRunningMode(RunningMode.IMAGE).setMaxResults(8).setScoreThreshold(0.35f).build()
            )
        }.getOrNull()
    }
    DisposableEffect(Unit) { onDispose { runCatching { detector?.close() }; executor.shutdown() } }

    if (granted && cameraOn) {
        DisposableEffect(owner) {
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                runCatching {
                    val provider = future.get()
                    val preview = Preview.Builder().build()
                    preview.setSurfaceProvider(previewView.surfaceProvider)
                    provider.unbindAll()
                    provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                }.onFailure { result = "Camera error: " + (it.message ?: "unknown") }
            }, ContextCompat.getMainExecutor(ctx))
            onDispose { runCatching { future.get().unbindAll() } }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeader("Look Around", onBack = { AdrianHub.screen = "visual_ai" })
        if (!granted) {
            Text("Camera permission is needed to look around. Video stays on this phone.", color = AdColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
            GradientButton("Allow camera", { launcher.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth(0.75f))
        } else {
            if (cameraOn) {
                Text("● Camera in use", color = AdColors.Amber, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(22.dp))) {
                    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.height(12.dp))
                GradientButton(if (busy) "Looking…" else "What do I see? (offline)", {
                    if (busy) return@GradientButton
                    val bmp = previewView.bitmap
                    if (bmp == null) { result = "The camera isn't ready yet."; return@GradientButton }
                    val d = detector
                    if (d == null) { result = "On-device model missing. Try Ask Gemini below instead!"; return@GradientButton }
                    busy = true
                    executor.execute {
                        val text = runCatching {
                            val names = d.detect(BitmapImageBuilder(bmp).build()).detections().mapNotNull { it.categories().firstOrNull()?.categoryName() }
                            if (names.isEmpty()) "I couldn't recognise any known objects offline."
                            else "I can see: " + names.groupingBy { it }.eachCount().entries.joinToString(", ") { (n, c) -> if (c > 1) "$c ${n}s" else "a $n" } + "."
                        }.getOrElse { "Recognition failed: " + (it.message ?: "unknown") }
                        main.post { result = text; busy = false; brain.reply(text) }
                    }
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = question, onValueChange = { question = it },
                    label = { Text("Ask about this view") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = AdColors.TextPrimary, fontSize = 14.sp)
                )
                Spacer(Modifier.height(8.dp))
                if (canUseAi) {
                    OutlineButton("Ask $destLabel about this view", { frame = previewView.bitmap }, Modifier.fillMaxWidth())
                } else {
                    Text("Switch to Gemini Built-in or add a custom key in Identity & AI.", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
                }
                Spacer(Modifier.height(8.dp))
                OutlineButton("Stop camera", { cameraOn = false }, Modifier.fillMaxWidth())
            } else {
                Text("The camera is off.", color = AdColors.Muted, modifier = Modifier.padding(16.dp))
                GradientButton("Start camera", { cameraOn = true }, Modifier.fillMaxWidth(0.75f))
            }
            if (result.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().obsidianSurface(18.dp).padding(14.dp)) {
                    Text(result, color = AdColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    frame?.let { bmp ->
        AlertDialog(
            onDismissRequest = { frame = null },
            containerColor = AdColors.Panel,
            titleContentColor = AdColors.TextPrimary,
            textContentColor = AdColors.Muted,
            title = { Text("Send this frame to $destLabel?") },
            text = { Text("One still image and your question are sent for analysis. Nothing else from the camera is uploaded.") },
            confirmButton = {
                TextButton(onClick = {
                    frame = null
                    busy = true
                    result = "Analyzing image…"
                    val q = question.ifBlank { "Describe clearly what you see." }
                    if (aiMode == "gemini") {
                        GeminiAiEngine.askWithImage(
                            ctx, q, bmp,
                            onComplete = { ans ->
                                busy = false; result = ans; brain.reply(ans)
                            },
                            onError = { err ->
                                busy = false; result = "Gemini error: $err"
                            }
                        )
                    } else {
                        HybridAiEngine.askWithImage(ctx, q, bmp) { ans ->
                            busy = false
                            result = ans ?: "The custom AI didn't answer. Check your key and network."
                            if (!ans.isNullOrBlank()) brain.reply(ans)
                        }
                    }
                }) { Text("Send", color = AdColors.Teal) }
            },
            dismissButton = { TextButton(onClick = { frame = null }) { Text("Cancel", color = AdColors.Muted) } }
        )
    }
}
