package com.adrian.assistant.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import java.util.Locale

/** Shared text-to-speech and one-shot speech recognition, usable from the app and the floating assistant. */
object AdrianVoice {
    private val main = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var tts: TextToSpeech? = null
    private var ready = false
    private var queuedText: String? = null
    private var queuedDone: (() -> Unit)? = null
    private val callbacks = HashMap<String, () -> Unit>()
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var lastSpokeAt = 0L

    /** True while ADRIAN is talking (and briefly after) so the wake loop doesn't hear its own voice. */
    fun isSpeaking(): Boolean = tts?.isSpeaking == true
    fun isBusy(): Boolean = isSpeaking() || SystemClock.elapsedRealtime() - lastSpokeAt < 1500

    fun init(context: Context) {
        if (tts != null) return
        appContext = context.applicationContext
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val preferred = speechLocale(context)
                val available = tts?.isLanguageAvailable(preferred) ?: TextToSpeech.LANG_NOT_SUPPORTED
                tts?.language = if (available >= TextToSpeech.LANG_AVAILABLE) preferred else Locale.getDefault()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { finish(utteranceId) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { finish(utteranceId) }
                })
                ready = true
                val t = queuedText
                if (t != null) {
                    val d = queuedDone
                    queuedText = null
                    queuedDone = null
                    speakNow(t, d)
                }
            }
        }
    }

    private fun finish(id: String?) {
        lastSpokeAt = SystemClock.elapsedRealtime()
        if (id == null) return
        main.post { callbacks.remove(id)?.invoke() }
    }

    private fun speakNow(text: String, onDone: (() -> Unit)?) {
        runCatching {
            appContext?.let { c ->
                val preferred = speechLocale(c, text)
                val available = tts?.isLanguageAvailable(preferred) ?: TextToSpeech.LANG_NOT_SUPPORTED
                tts?.language = if (available >= TextToSpeech.LANG_AVAILABLE) preferred else Locale.getDefault()
            }
        }
        lastSpokeAt = SystemClock.elapsedRealtime()
        callbacks.clear()
        val id = "adrian_" + System.nanoTime()
        if (onDone != null) callbacks[id] = onDone
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun speak(context: Context, text: String, onDone: (() -> Unit)? = null) {
        init(context)
        main.post {
            if (ready) speakNow(text, onDone) else { queuedText = text; queuedDone = onDone }
        }
    }

    fun stopSpeaking() { tts?.stop() }

    private fun speechLocale(context: Context, text: String? = null): Locale {
        return when (context.applicationContext.getSharedPreferences("adrian_preferences", Context.MODE_PRIVATE)
            .getString("assistant_language", "Auto")) {
            "English" -> Locale.forLanguageTag("en-KE")
            "Kiswahili" -> Locale.forLanguageTag("sw-KE")
            else -> {
                val swahiliHints = listOf("habari", "asante", "karibu", "tafadhali", "niko", "poa", "ungependa", "nikusaidie", "ndiyo", "hapana", "sawa", "yangu", "yako", "nzuri", "nini", "leo", "mimi", "una")
                val words = text.orEmpty().lowercase(Locale.ROOT).split(Regex("\\W+"))
                if (words.count { it in swahiliHints } >= 2) Locale.forLanguageTag("sw-KE") else Locale.getDefault()
            }
        }
    }

    private fun release(sr: SpeechRecognizer) {
        runCatching { sr.cancel() }
        runCatching { sr.destroy() }
        if (recognizer === sr) recognizer = null
        AdrianHub.updateListening(false)
    }

    fun stopListening() {
        val sr = recognizer ?: return
        main.post { release(sr) }
    }

    /** Listens once and returns the best transcript (or null). Safe to call from any thread. */
    fun listenOnce(context: Context, onResult: (String?) -> Unit) {
        val app = context.applicationContext
        main.post { start(app, true, onResult) }
    }

    private fun start(app: Context, preferOnDevice: Boolean, onResult: (String?) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(app)) {
            AdrianHub.updateStatus("Speech recognition isn't available on this phone.")
            onResult(null); return
        }
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            AdrianHub.updateStatus("Allow microphone permission to talk to ADRIAN.")
            onResult(null); return
        }
        recognizer?.let { release(it) }
        val onDevice = preferOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(app)
        val sr = if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(app) else SpeechRecognizer.createSpeechRecognizer(app)
        recognizer = sr
        var delivered = false
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { AdrianHub.updateStatus("Listening…") }
            override fun onBeginningOfSpeech() { AdrianHub.updateStatus("Hearing you…") }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { AdrianHub.updateStatus("Processing…") }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onError(error: Int) {
                if (delivered) return
                delivered = true
                main.post { release(sr) }
                if (onDevice && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)) {
                    main.post { start(app, false, onResult) }
                    return
                }
                AdrianHub.updateStatus("Didn't catch that. Tap to try again.")
                onResult(null)
            }
            override fun onResults(results: Bundle?) {
                if (delivered) return
                delivered = true
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                main.post { release(sr) }
                AdrianHub.updateStatus(if (text.isBlank()) "No speech detected." else "Heard: $text")
                onResult(text.ifBlank { null })
            }
        })
        AdrianHub.updateListening(true)
        val language = app.getSharedPreferences("adrian_preferences", Context.MODE_PRIVATE)
            .getString("assistant_language", "Auto") ?: "Auto"
        sr.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            when (language) {
                "English" -> putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-KE")
                "Kiswahili" -> putExtra(RecognizerIntent.EXTRA_LANGUAGE, "sw-KE")
            }
        })
    }
}
