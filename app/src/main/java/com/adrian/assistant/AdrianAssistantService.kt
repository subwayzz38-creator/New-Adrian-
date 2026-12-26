package com.adrian.assistant

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.adrian.assistant.core.AdrianBrain
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianVoice
import com.adrian.assistant.core.WakeSettings
import com.adrian.assistant.ui.AdrianAvatarView
import kotlin.math.abs
import kotlin.math.sin

/**
 * ADRIAN is "active" while this foreground service runs. It shows the floating bubble (tap to speak),
 * listens for the user-configured wake name (optionally preceded by a greeting in strict mode) when on-device recognition is available, and never stops listening for the
 * wake phrase after one command (it resumes automatically).
 */
class AdrianAssistantService : Service() {
    companion object {
        const val ACTION_STOP = "com.adrian.assistant.STOP"
        const val ACTION_SPEAK = "com.adrian.assistant.SPEAK"
        private const val CHANNEL = "adrian_active"
        private const val NOTIFICATION_ID = 4101

        fun start(context: Context): Boolean {
            if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
            return try {
                ContextCompat.startForegroundService(context, Intent(context, AdrianAssistantService::class.java))
                true
            } catch (e: Exception) { false }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AdrianAssistantService::class.java))
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var panel: View? = null
    private var panelStatus: TextView? = null
    private var panelReply: TextView? = null
    private var wave: WaveView? = null
    private var choiceBox: LinearLayout? = null
    private var pendingBox: LinearLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var wakeRecognizer: SpeechRecognizer? = null
    private var wakeSupported = false
    private var wakePaused = false
    private var stopped = false
    private var wakeTriggered = false
    private var latestAfter = ""
    private val partialWake = Runnable { onWake(latestAfter) }

    private val hubListener: () -> Unit = { refreshPanel() }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wakeSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        createChannel()
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, buildNotification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            )
        } catch (e: Exception) {
            stopSelf()
            return
        }
        AdrianVoice.init(this)
        AdrianBrain.get(this)
        WakeSettings.serviceStarted()
        AdrianHub.active = true
        AdrianHub.addListener(hubListener)
        showBubble()
        startWake()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_SPEAK -> main.post { listenCommand("") }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopped = true
        main.removeCallbacks(partialWake)
        WakeSettings.serviceStopped(this)
        AdrianHub.active = false
        AdrianHub.removeListener(hubListener)
        destroyWake()
        AdrianVoice.stopListening()
        removeView(panel); panel = null
        removeView(bubble); bubble = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    // ───────────────────────── notification ─────────────────────────

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "ADRIAN is active", NotificationManager.IMPORTANCE_LOW))
    }

    private fun buildNotification(): Notification {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), flags)
        val speak = PendingIntent.getService(this, 1, Intent(this, AdrianAssistantService::class.java).setAction(ACTION_SPEAK), flags)
        val stop = PendingIntent.getService(this, 2, Intent(this, AdrianAssistantService::class.java).setAction(ACTION_STOP), flags)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("ADRIAN is active")
            .setContentText(if (wakeSupported) "Say “Adrian” or tap the bubble" else "Tap the bubble or Speak to talk")
            .setContentIntent(open)
            .addAction(0, "Speak", speak)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    // ───────────────────────── wake word ─────────────────────────

    private fun startWake() {
        if (!wakeSupported || wakePaused || stopped) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        destroyWake()
        wakeTriggered = false
        val sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        wakeRecognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                // Wait briefly for more words so "Adrian, open WhatsApp" works in one breath.
                val after = wakeAfter(partialResults) ?: return
                latestAfter = after
                main.removeCallbacks(partialWake)
                main.postDelayed(partialWake, 750)
            }
            override fun onResults(results: Bundle?) {
                val after = wakeAfter(results)
                if (after != null) { main.removeCallbacks(partialWake); onWake(after) } else restartWake(250)
            }
            override fun onError(error: Int) {
                if (wakeTriggered || wakePaused) return
                if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) WakeSettings.recordRestart(this@AdrianAssistantService)
                restartWake(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1500 else 600)
            }
        })
        val preferredLanguage = getSharedPreferences("adrian_preferences", Context.MODE_PRIVATE)
            .getString("assistant_language", "Auto") ?: "Auto"
        sr.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            when (preferredLanguage) {
                "English" -> putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-KE")
                "Kiswahili" -> putExtra(RecognizerIntent.EXTRA_LANGUAGE, "sw-KE")
            }
        })
    }

    /** Returns the words spoken after the wake name ("" if none), or null when the wake name wasn't heard. */
    private fun wakeAfter(b: Bundle?): String? {
        if (AdrianVoice.isBusy()) return null
        val list = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return null
        val regex = if (WakeSettings.nameOnly(this)) WakeSettings.nameRegex(this) else WakeSettings.heyNameRegex(this)
        for (heard in list) {
            val t = heard.lowercase()
            val m = regex.find(t) ?: continue
            return t.substring(m.range.last + 1).trim().trimStart(',', '.', '!', '?', ':', ' ')
        }
        return null
    }

    private fun restartWake(delayMs: Long) {
        main.postDelayed({ startWake() }, delayMs)
    }

    private fun destroyWake() {
        wakeRecognizer?.let { r ->
            runCatching { r.cancel() }
            runCatching { r.destroy() }
        }
        wakeRecognizer = null
    }

    private fun onWake(after: String) {
        if (wakeTriggered) return
        wakeTriggered = true
        wakePaused = true
        main.removeCallbacks(partialWake)
        destroyWake()
        WakeSettings.recordWake(this)
        showPanel()
        if (after.length >= 3) {
            // The command came in the same breath: "Adrian, open WhatsApp".
            AdrianBrain.get(this).handle(after)
            main.postDelayed({ wakePaused = false; startWake() }, 2500)
        } else {
            AdrianVoice.speak(this, "Yes?") { listenCommand("", fromWake = true) }
        }
    }

    private fun listenCommand(prefix: String, fromWake: Boolean = false) {
        wakePaused = true
        destroyWake()
        showPanel()
        AdrianVoice.stopListening()
        AdrianBrain.get(this).listenReporting(prefix) { heard ->
            if (fromWake && !heard) WakeSettings.recordEmptyWake(this)
            main.postDelayed({ wakePaused = false; startWake() }, 2500)
        }
    }

    // ───────────────────────── floating bubble ─────────────────────────

    private fun removeView(v: View?) { if (v != null) runCatching { wm.removeView(v) } }

    private fun showBubble() {
        if (bubble != null || !Settings.canDrawOverlays(this)) return
        val size = dp(64)
        val frame = FrameLayout(this)
        frame.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xE6080B1E.toInt())
            setStroke(dp(3), 0xFF38D9F5.toInt())
        }
        frame.outlineProvider = ViewOutlineProvider.BACKGROUND
        frame.clipToOutline = true
        frame.elevation = dp(8).toFloat()
        frame.addView(AdrianAvatarView(this), FrameLayout.LayoutParams(size, size))

        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = resources.displayMetrics.widthPixels - size - dp(8)
        lp.y = (resources.displayMetrics.heightPixels * 0.62f).toInt()
        bubbleParams = lp

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        frame.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    if (moved) {
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        runCatching { wm.updateViewLayout(frame, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) { if (panel == null) showPanel() else hidePanel() }
                    true
                }
                else -> false
            }
        }
        runCatching { wm.addView(frame, lp); bubble = frame }
    }

    // ───────────────────────── floating panel ─────────────────────────

    private fun label(text: String, sp: Float, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
        this.text = text
        textSize = sp
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun pill(text: String, filled: Boolean, onClick: () -> Unit): TextView = label(text, 13f, 0xFFFFFFFF.toInt(), true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(12), dp(10), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(if (filled) 0xFF5B3BE0.toInt() else 0x33141B45)
            setStroke(dp(1), 0xFF7C4DFF.toInt())
        }
        setOnClickListener { onClick() }
    }

    private fun tile(text: String, onClick: () -> Unit): TextView = pill(text, false, onClick).apply {
        textSize = 11f
        setPadding(dp(6), dp(8), dp(6), dp(8))
        layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
            setMargins(dp(3), dp(3), dp(3), dp(3))
        }
    }

    /** Compact floating action dock. Conversation stays visible without covering the screen. */
    private fun showPanel() {
        if (panel != null || !Settings.canDrawOverlays(this)) return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(10))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xF2141948.toInt(), 0xF20A102A.toInt())
            ).apply {
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), 0xFF7656F5.toInt())
            }
            elevation = dp(12).toFloat()
        }

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(AdrianAvatarView(this), LinearLayout.LayoutParams(dp(30), dp(30)))
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(label("ADRIAN", 14f, 0xFFFFFFFF.toInt(), true))
        val statusView = label(AdrianHub.status, 10f, 0xFFB7C2E2.toInt())
        panelStatus = statusView
        titles.addView(statusView)
        header.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(8) })
        header.addView(label("—", 18f, 0xFFFFFFFF.toInt(), true).apply {
            setPadding(dp(8), dp(2), dp(8), dp(2)); setOnClickListener { hidePanel() }
        })
        header.addView(label("✕", 15f, 0xFFFFFFFF.toInt(), true).apply {
            setPadding(dp(8), dp(2), dp(2), dp(2)); setOnClickListener { hidePanel() }
        })
        root.addView(header)

        val w = WaveView(this)
        wave = w
        root.addView(w, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(25)).apply {
            topMargin = dp(3)
        })

        panelReply = label("Say “Adrian” or tap Talk to speak.", 10.5f, 0xFFE0E5FA.toInt()).apply {
            maxLines = 3
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(3), dp(5), dp(5))
        }
        root.addView(panelReply)

        val cb = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        choiceBox = cb
        root.addView(cb)
        val pb = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        pendingBox = pb
        root.addView(pb)

        val row1 = LinearLayout(this)
        row1.addView(tile("🎙 Talk") { listenCommand("") })
        row1.addView(tile("💬 Chat") { openApp("chat") })
        val row2 = LinearLayout(this)
        row2.addView(tile("▦ Apps") { openApp("apps") })
        row2.addView(tile("📁 Files") { openApp("files") })
        val row3 = LinearLayout(this)
        row3.addView(tile("🔔 Alerts") { AdrianBrain.get(this).handle("read notifications") })
        row3.addView(tile("⏰ Reminders") { openApp("reminders") })
        val row4 = LinearLayout(this)
        row4.addView(tile("🖥 Screen") { AdrianBrain.get(this).handle("what's on my screen") })
        row4.addView(tile("✋ Gestures") { openApp("gesture") })
        root.addView(row1)
        root.addView(row2)
        root.addView(row3)
        root.addView(row4)

        val dm = resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            minOf(dp(286), dm.widthPixels - dp(24)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.y = dp(82)
        runCatching { wm.addView(root, lp); panel = root }
        refreshPanel()
    }

    private fun hidePanel() {
        removeView(panel)
        panel = null; panelStatus = null; panelReply = null; wave = null; choiceBox = null; pendingBox = null
    }

    private fun openApp(screen: String) {
        AdrianHub.screen = screen
        hidePanel()
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }

    private fun refreshPanel() {
        val p = panel
        val choice = AdrianHub.choice
        val pending = AdrianHub.pending
        if (p == null) {
            if ((choice != null || pending != null) && !AdrianHub.activityVisible) showPanel()
            return
        }
        panelStatus?.text = AdrianHub.status
        wave?.live = AdrianHub.listening
        panelReply?.text = AdrianHub.chat.takeLast(4).joinToString("\n") {
            (if (it.fromUser) "You: " else "ADRIAN: ") + it.text
        }.ifBlank { "Say “Adrian” or tap Talk to speak." }.takeLast(240)

        val cb = choiceBox
        if (cb != null) {
            cb.removeAllViews()
            cb.visibility = if (choice == null) View.GONE else View.VISIBLE
            if (choice != null) {
                cb.addView(label(choice.title, 13f, 0xFFFFFFFF.toInt(), true).apply { setPadding(0, dp(8), 0, dp(4)) })
                choice.labels.forEachIndexed { i, text ->
                    cb.addView(pill(text, false) { AdrianHub.updateChoice(null); choice.onPick(i) }.apply {
                        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(3), 0, dp(3)) }
                    })
                }
            }
        }
        val pb = pendingBox
        if (pb != null) {
            pb.removeAllViews()
            pb.visibility = if (pending == null) View.GONE else View.VISIBLE
            if (pending != null) {
                val row = LinearLayout(this)
                row.addView(pill(pending.confirmLabel, true) { AdrianBrain.get(this).confirmFromUi() }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(4), dp(8), dp(4), dp(4)) }
                })
                row.addView(pill("Cancel", false) { AdrianBrain.get(this).cancelFromUi() }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(4), dp(8), dp(4), dp(4)) }
                })
                pb.addView(row)
            }
        }
    }
}

/** Animated purple/blue equaliser bars shown while ADRIAN is listening. */
private class WaveView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private var phase = 0f
    private var animator: ValueAnimator? = null

    var live: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value) startAnim() else stopAnim()
            invalidate()
        }

    private fun startAnim() {
        if (animator != null) return
        val a = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat())
        a.duration = 900
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = LinearInterpolator()
        a.addUpdateListener { phase = it.animatedValue as Float; invalidate() }
        a.start()
        animator = a
    }

    private fun stopAnim() { animator?.cancel(); animator = null }

    override fun onDetachedFromWindow() { stopAnim(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val n = 25
        val w = width.toFloat()
        val h = height.toFloat()
        val gap = w / n
        paint.strokeWidth = gap * 0.45f
        for (i in 0 until n) {
            val center = 1f - abs(i - n / 2f) / (n / 2f)
            val amp = if (live) 0.35f + 0.65f * ((sin(phase + i * 0.7f) + 1f) / 2f) else 0.3f
            val len = h * (0.12f + 0.85f * center * amp)
            paint.color = ColorUtils.blendARGB(0xFF5B3BE0.toInt(), 0xFFB69CFF.toInt(), center)
            val x = gap * i + gap / 2f
            canvas.drawLine(x, h / 2f - len / 2f, x, h / 2f + len / 2f, paint)
        }
    }
}
