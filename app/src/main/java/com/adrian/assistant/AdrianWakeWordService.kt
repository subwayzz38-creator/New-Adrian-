package com.adrian.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import java.util.Locale

/** Explicitly user-started experimental wake phrase listener. */
class AdrianWakeWordService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var stopped = false
    private var listening = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(4101, buildNotification("Listening for “Hey Adrian” or “Hi Adrian” — tap Stop to end"))
        if (!SpeechRecognizer.isRecognitionAvailable(this) || Build.VERSION.SDK_INT < 31 ||
            !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            updateNotification("On-device speech recognition unavailable. Listener stopped.")
            stopSelf()
            return
        }
        startRecognition()
    }

    private fun startRecognition() {
        if (stopped || listening) return
        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this).also { sr ->
                    sr.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) { listening = true }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() { listening = false }
                        override fun onError(error: Int) {
                            listening = false
                            if (!stopped) handler.postDelayed({ startRecognition() }, 700)
                        }
                        override fun onResults(results: Bundle?) {
                            listening = false
                            val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull().orEmpty().lowercase(Locale.ROOT)
                            if (heard.contains("hey adrian") || heard.contains("hi adrian")) {
                                updateNotification("Wake phrase detected. Opening ADRIAN conversation.")
                                if (android.provider.Settings.canDrawOverlays(this@AdrianWakeWordService)) {
                                    startService(Intent(this@AdrianWakeWordService, AdrianFloatingAssistantService::class.java))
                                } else {
                                    val open = Intent(this@AdrianWakeWordService, MainActivity::class.java).apply {
                                        action = "com.adrian.assistant.WAKE"
                                        putExtra("wake_phrase", heard)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    }
                                    startActivity(open)
                                }
                                stopRecognition()
                            } else if (!stopped) {
                                handler.postDelayed({ startRecognition() }, 350)
                            }
                        }
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            listening = false
            if (!stopped) handler.postDelayed({ startRecognition() }, 1500)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("adrian_wake", "ADRIAN wake listener", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(message: String): Notification {
        val stopIntent = PendingIntent.getService(
            this, 4102, Intent(this, AdrianWakeWordService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = PendingIntent.getActivity(
            this, 4103, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, "adrian_wake")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("ADRIAN wake listener")
            .setContentText(message)
            .setContentIntent(openIntent)
            .setOngoing(!stopped)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(4101, buildNotification(message))
    }

    private fun stopRecognition() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") stopRecognition()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.destroy() }
        recognizer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
