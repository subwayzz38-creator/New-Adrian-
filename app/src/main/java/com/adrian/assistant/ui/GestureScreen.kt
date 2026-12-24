package com.adrian.assistant.ui

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.os.Handler
import android.os.Looper
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.GestureKind
import com.adrian.assistant.core.GestureMapStore
import com.adrian.assistant.core.GestureRunner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun GestureScreen() {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(permissionGranted(ctx, Manifest.permission.CAMERA)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var status by remember { mutableStateOf("Show your hand to control ADRIAN") }
    var note by remember { mutableStateOf("") }
    val overlay = remember { AirCanvasView(ctx) }
    val store = remember { GestureMapStore.get(ctx) }
    val commandFlag = remember { AtomicBoolean(store.commandMode) }
    var commandMode by remember { mutableStateOf(store.commandMode) }
    var lastFired by remember { mutableStateOf<Pair<Boolean, GestureKind>?>(null) }
    var stats by remember { mutableStateOf(store.statsLine()) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val previewView = remember {
        PreviewView(ctx).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val owner = LocalLifecycleOwner.current

    if (granted) {
        DisposableEffect(owner) {
            val executor = Executors.newSingleThreadExecutor()
            val callbacks = GestureCallbacks(
                commandMode = { commandFlag.get() },
                holdMs = { store.holdMs },
                onFire = { right, kind ->
                    mainHandler.post {
                        val binding = store.get(right, kind)
                        if (binding == null) {
                            note = kind.emoji + " has no command yet. Set one in Gesture Commands."
                        } else {
                            store.recordFired(right, kind)
                            lastFired = right to kind
                            stats = store.statsLine()
                            note = kind.emoji + " → " + binding.label
                            GestureRunner.run(ctx, binding)
                        }
                    }
                }
            )
            val analyzer = GestureAnalyzer(ctx, overlay, callbacks) { status = it }
            val future = ProcessCameraProvider.getInstance(ctx)
            val listener = Runnable {
                runCatching {
                    val provider = future.get()
                    val preview = Preview.Builder().build()
                    preview.setSurfaceProvider(previewView.surfaceProvider)
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                    analysis.setAnalyzer(executor, analyzer)
                    provider.unbindAll()
                    provider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
                }.onFailure { status = "Camera error: " + (it.message ?: "unknown") }
            }
            future.addListener(listener, ContextCompat.getMainExecutor(ctx))
            onDispose {
                runCatching { future.get().unbindAll() }
                analyzer.close()
                executor.shutdown()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenHeader("Gesture Control", onBack = { AdrianHub.screen = "home" })
        if (!granted) {
            Text("ADRIAN needs the camera to see your hands. Video never leaves this phone.", color = AdColors.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
            GradientButton("Allow camera", { launcher.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth(0.7f), Icons.Rounded.CameraAlt)
        } else {
            Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(20.dp))) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                AndroidView(factory = { overlay }, modifier = Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize()) {
                    val len = 30.dp.toPx()
                    val pad = 10.dp.toPx()
                    val sw = 3.dp.toPx()
                    val w = this.size.width
                    val h = this.size.height
                    val c = AdColors.Cyan
                    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                        drawLine(c, Offset(x, y), Offset(x + dx * len, y), sw, StrokeCap.Round)
                        drawLine(c, Offset(x, y), Offset(x, y + dy * len), sw, StrokeCap.Round)
                    }
                    corner(pad, pad, 1f, 1f)
                    corner(w - pad, pad, -1f, 1f)
                    corner(pad, h - pad, 1f, -1f)
                    corner(w - pad, h - pad, -1f, -1f)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(status, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!commandMode) GradientButton("Studio", {}, Modifier.weight(1f)) else OutlineButton("Studio", { commandMode = false; commandFlag.set(false); store.commandMode = false }, Modifier.weight(1f))
                if (commandMode) GradientButton("Commands", {}, Modifier.weight(1f)) else OutlineButton("Commands", { commandMode = true; commandFlag.set(true); store.commandMode = true }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton("Clear", { overlay.clear() }, Modifier.weight(1f), Icons.Rounded.Clear)
                OutlineButton("Filter", { overlay.nextFilter() }, Modifier.weight(1f), Icons.Rounded.Face)
                OutlineButton("Snap", { note = saveSnapshot(ctx, previewView, overlay) }, Modifier.weight(1f), Icons.Rounded.CameraAlt)
            }
            if (note.isNotEmpty()) Text(note, color = AdColors.Mint, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            if (commandMode) {
                val lf = lastFired
                if (lf != null) {
                    OutlineButton("That was wrong ${lf.second.emoji}", {
                        store.recordWrong(lf.first, lf.second); stats = store.statsLine(); lastFired = null
                    }, Modifier.fillMaxWidth().padding(top = 6.dp))
                }
                Text(stats, color = AdColors.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
            OutlineButton("Customize gesture commands", { AdrianHub.screen = "gesture_map" }, Modifier.fillMaxWidth().padding(top = 8.dp))
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).neon(18.dp, 0.6f).padding(14.dp)) {
                Text("Available Gestures:", color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("✍️  Right hand, index finger only → write in the air", color = AdColors.Muted, fontSize = 13.sp)
                Text("🤏  Left hand, pinch thumb + index → change the face filter", color = AdColors.Muted, fontSize = 13.sp)
                Text("🖐  Right open palm, hold 1 second → clear the writing", color = AdColors.Muted, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Text("Commands mode: hold any mapped sign (☝️ ✌️ 🖐 ✊ 👍 👌 🤘 🤙…) to run its command. Camera works only while this screen is open.", color = AdColors.Muted, fontSize = 12.sp)
            }
            Text("Camera active • Keep good lighting", color = AdColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 10.dp))
        }
    }
}

private fun saveSnapshot(ctx: Context, previewView: PreviewView, overlay: AirCanvasView): String {
    val base = previewView.bitmap ?: return "The camera isn't ready yet."
    val bmp = base.copy(Bitmap.Config.ARGB_8888, true)
    overlay.render(android.graphics.Canvas(bmp), bmp.width.toFloat(), bmp.height.toFloat())
    return runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "ADRIAN_" + System.currentTimeMillis() + ".png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ADRIAN")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("no uri")
        ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        "Saved to Pictures/ADRIAN."
    }.getOrDefault("Couldn't save the snapshot on this Android version.")
}
