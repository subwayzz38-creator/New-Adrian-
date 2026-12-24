package com.adrian.assistant.screen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.adrian.assistant.MainActivity
import com.adrian.assistant.core.SafetyGuard
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Observable state for the Screen Understanding UI. Frames live in memory only and are cleared on stop. */
object ScreenShare {
    var sharing by mutableStateOf(false)
    var status by mutableStateOf("Screen sharing is off.")
    var lastText by mutableStateOf("")
    @Volatile var lastBitmap: Bitmap? = null

    fun setCapture(bitmap: Bitmap?, text: String) {
        lastBitmap?.let { if (it !== bitmap && !it.isRecycled) it.recycle() }
        lastBitmap = bitmap
        lastText = text
    }

    fun discard() { setCapture(null, ""); status = if (sharing) "Sharing is on. Nothing captured." else "Screen sharing is off." }
}

/** On-device OCR (ML Kit bundled Latin model). Works offline; nothing leaves the phone. */
object ScreenOcr {
    fun recognize(bitmap: Bitmap, onDone: (String?) -> Unit) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { onDone(it.text); recognizer.close() }
            .addOnFailureListener { onDone(null); recognizer.close() }
    }
}

/** Masks codes/PINs/card numbers before any screen text is spoken or sent to a cloud model. */
object ScreenPrivacy {
    private val digitRun = Regex("""\d[\d \-]{3,}\d""")
    private val sensitiveWord = Regex("""\b(otp|pin|password|passcode|cvv|cvc|security code|verification code)\b""", RegexOption.IGNORE_CASE)

    fun redact(text: String): String = text.lines().joinToString("\n") { line ->
        when {
            sensitiveWord.containsMatchIn(line) -> "[line hidden: possible secret]"
            else -> digitRun.replace(line, "••••")
        }
    }.trim()

    fun looksSensitive(text: String) = SafetyGuard.looksSensitiveOutgoing(text) || sensitiveWord.containsMatchIn(text)
}

/**
 * Release 7.2: MediaProjection foreground service. Started only after the system consent dialog.
 * A persistent notification with a Stop button shows while sharing. The screen is read only when
 * [captureNow] is called from an explicit user action (button, voice command or the floating Screen tile).
 */
class ScreenCaptureService : Service() {
    companion object {
        const val ACTION_START = "com.adrian.assistant.SCREEN_START"
        const val ACTION_STOP = "com.adrian.assistant.SCREEN_STOP"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"
        private const val CHANNEL = "adrian_screen"
        private const val NOTIFICATION_ID = 4102
        @Volatile var instance: ScreenCaptureService? = null

        fun startIntent(context: Context, resultCode: Int, data: Intent): Intent =
            Intent(context, ScreenCaptureService::class.java).setAction(ACTION_START).putExtra(EXTRA_CODE, resultCode).putExtra(EXTRA_DATA, data)

        fun stop(context: Context) { context.startService(Intent(context, ScreenCaptureService::class.java).setAction(ACTION_STOP)) }
    }

    private val main = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var width = 0
    private var height = 0
    private var capturing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopSharing(); return START_NOT_STICKY }
            ACTION_START -> {
                val code = intent.getIntExtra(EXTRA_CODE, 0)
                @Suppress("DEPRECATION")
                val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java) else intent.getParcelableExtra(EXTRA_DATA)
                if (data == null || !begin(code, data)) { stopSharing(); return START_NOT_STICKY }
            }
        }
        return START_NOT_STICKY
    }

    private fun begin(code: Int, data: Intent): Boolean {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Screen sharing", NotificationManager.IMPORTANCE_LOW))
        return try {
            // Android 14+: the foreground service (type mediaProjection) must be running before getMediaProjection.
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0)
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val p = mgr.getMediaProjection(code, data)
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { main.post { stopSharing() } }
            }, main)
            projection = p
            instance = this
            ScreenShare.sharing = true
            ScreenShare.status = "Sharing is on. ADRIAN reads the screen only when you ask."
            true
        } catch (e: Exception) {
            ScreenShare.status = "Couldn't start screen sharing: " + (e.message ?: "unknown error")
            false
        }
    }

    private fun buildNotification(): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), flags)
        val stop = PendingIntent.getService(this, 11, Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP), flags)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("ADRIAN is sharing your screen")
            .setContentText("It reads the screen only when you ask. Tap Stop sharing to end.")
            .setContentIntent(open)
            .addAction(0, "Stop sharing", stop)
            .setOngoing(true).setOnlyAlertOnce(true).build()
    }

    @Suppress("DEPRECATION")
    private fun realSize(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dpi = resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            Triple(b.width(), b.height(), dpi)
        } else {
            val m = android.util.DisplayMetrics()
            wm.defaultDisplay.getRealMetrics(m)
            Triple(m.widthPixels, m.heightPixels, dpi)
        }
    }

    /** One explicit capture. Calls [onDone] on the main thread with a bitmap, or null on failure. */
    fun captureNow(onDone: (Bitmap?) -> Unit) {
        val p = projection
        if (p == null || capturing) { onDone(null); return }
        capturing = true
        try {
            val (w, h, dpi) = realSize()
            if (reader == null || w != width || h != height) {
                reader?.close()
                width = w; height = h
                val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
                reader = r
                val d = display
                if (d == null) display = p.createVirtualDisplay("adrian-capture", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, main)
                else { d.resize(w, h, dpi); d.surface = r.surface }
            } else {
                display?.surface = reader?.surface
            }
        } catch (e: Exception) {
            capturing = false
            ScreenShare.status = "Capture failed: " + (e.message ?: "unknown")
            onDone(null); return
        }
        poll(0, onDone)
    }

    private fun poll(attempt: Int, onDone: (Bitmap?) -> Unit) {
        val image = runCatching { reader?.acquireLatestImage() }.getOrNull()
        if (image == null) {
            if (attempt >= 14) { finishCapture(); onDone(null) } else main.postDelayed({ poll(attempt + 1, onDone) }, 120)
            return
        }
        val bmp = runCatching {
            val plane = image.planes[0]
            val pixelStride = plane.pixelStride
            val rowPadding = plane.rowStride - pixelStride * width
            val padded = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer)
            val out = Bitmap.createBitmap(padded, 0, 0, width, height)
            if (out !== padded) padded.recycle()
            out
        }.getOrNull()
        image.close()
        finishCapture()
        onDone(bmp)
    }

    /** Pause the virtual display between captures so frames aren't produced unless you ask. */
    private fun finishCapture() {
        capturing = false
        runCatching { display?.surface = null }
    }

    private fun stopSharing() {
        runCatching { display?.release() }
        display = null
        runCatching { reader?.close() }
        reader = null
        runCatching { projection?.stop() }
        projection = null
        instance = null
        ScreenShare.sharing = false
        ScreenShare.setCapture(null, "")
        ScreenShare.status = "Screen sharing is off."
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        if (instance === this) {
            runCatching { display?.release() }
            runCatching { reader?.close() }
            runCatching { projection?.stop() }
            instance = null
            ScreenShare.sharing = false
            ScreenShare.setCapture(null, "")
        }
        super.onDestroy()
    }
}
