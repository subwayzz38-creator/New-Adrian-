package com.adrian.assistant.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Built-in Gemini AI powered by Firebase AI Logic (`Firebase.ai`).
 * No user API key is required — authentication uses App Check attestation.
 * Uses `gemini-4-hydrogen` (ThinkingLevel.LOW) with automatic failover to
 * `gemini-3.5-flash-lite` (ThinkingLevel.MINIMAL) on transient errors/timeouts.
 */
object GeminiAiEngine {
    private const val TAG = "GeminiAiEngine"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded",
    )

    // Base lazy models for stateless calls (connection tests / vision)
    private val primaryVisionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackVisionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(systemInstructionText)
        }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun isNetworkAvailable(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

    private fun buildSystemPrompt(context: Context): String {
        val assistantName = WakeSettings.wakeName(context)
        val profile = AdrianProfileStore.get(context)
        val userName = profile.displayName.trim()
        val personality = profile.responseStyle.lowercase(Locale.ROOT)
        val toneGuide = when (personality) {
            "concise" -> "Keep replies crisp, direct, and easy to read aloud (1-3 short sentences unless more detail is asked)."
            "friendly" -> "Be warm, encouraging, conversational, and approachable like a helpful companion."
            "coach" -> "Be a motivating tutor/coach: explain clearly step-by-step, give practical examples, and offer one helpful next step."
            "swahili mix" -> "Naturally blend English and Kiswahili (Sheng-friendly when natural) unless the user sticks strictly to one language."
            else -> "Be balanced, thoughtful, clear, natural, and concise—like a sharp, capable personal assistant."
        }
        val memoryBlock = if (AdrianMemoryStore.get(context).enabled && profile.shareContext) {
            val items = AdrianMemoryStore.get(context).all().takeLast(20)
            if (items.isNotEmpty()) "\nUser-saved memories:\n" + items.joinToString("\n") { "- $it" } else ""
        } else ""

        val nowStr = SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", Locale.getDefault()).format(Date())
        val battery = runCatching {
            val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val lvl = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (lvl >= 0 && scale > 0) "${lvl * 100 / scale}%" else "unknown"
        }.getOrDefault("unknown")

        val userLine = if (userName.isNotBlank()) "The user's name is $userName." else "The user has not shared their name yet."

        return """
            You are $assistantName, a smart, helpful personal AI assistant inside an Android app.
            When asked your name or who you are, always identify yourself as $assistantName.
            $userLine
            Style: $toneGuide
            Current local device time: $nowStr. Battery level: $battery. Current phone mode: ${AdrianHub.mode}.
            Follow the language of the user's latest message (English, Kiswahili, or a natural mix).
            If the user asks to greet someone (e.g., "greet Mum" or "say hi to John"), deliver a warm, spoken-ready greeting to that person directly.
            Do not invent or falsely claim you changed phone settings, sent texts, placed calls, or accessed private files unless the app actually performed the action.
            Never use excessive markdown headers or clutter; keep text pleasant to both read on mobile and hear aloud.
            $memoryBlock
        """.trimIndent()
    }

    /**
     * Multi-turn streaming chat with split-timeout failover (`gemini-4-hydrogen` -> `gemini-3.5-flash-lite`).
     */
    fun streamChat(
        context: Context,
        prompt: String,
        history: List<ChatMsg>,
        onDelta: (String) -> Unit,
        onComplete: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val app = context.applicationContext
        val systemText = buildSystemPrompt(app)
        val chatHistory: List<Content> = history
            .filter { it.text.isNotBlank() && it.audioPath == null && !it.isStreaming }
            .takeLast(16)
            .map { msg ->
                content(role = if (msg.fromUser) "user" else "model") {
                    text(msg.text)
                }
            }

        scope.launch {
            try {
                val primary = createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemText)
                val fallback = createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemText)

                val fullText = runWithFallback(primary, fallback) { model ->
                    val chat = model.startChat(history = chatHistory)
                    val buffer = StringBuilder()
                    chat.sendMessageStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            val snapshot = buffer.toString()
                            withContext(Dispatchers.Main) { onDelta(snapshot) }
                        }
                    }
                    buffer.toString()
                }

                withContext(Dispatchers.Main) {
                    if (fullText.isNotBlank()) onComplete(fullText)
                    else onError("Gemini returned an empty response. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat streaming timed out after fallback attempt", e)
                withContext(Dispatchers.Main) {
                    onError("Request timed out. Check your connection and try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini streaming chat failed", e)
                withContext(Dispatchers.Main) {
                    onError(e.localizedMessage ?: "Gemini request failed.")
                }
            }
        }
    }

    /** Multimodal Q&A with a single user-approved image (no chat history or memories attached). */
    fun askWithImage(
        context: Context,
        prompt: String,
        image: Bitmap,
        onComplete: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val scaled = runCatching {
            val maxSide = 1280f
            val scale = minOf(1f, maxSide / maxOf(image.width, image.height))
            if (scale < 1f) Bitmap.createScaledBitmap(
                image,
                (image.width * scale).toInt().coerceAtLeast(1),
                (image.height * scale).toInt().coerceAtLeast(1),
                true
            ) else image
        }.getOrElse { image }

        scope.launch {
            try {
                val inputContent = content {
                    image(scaled)
                    text(prompt.ifBlank { "Describe clearly what you see in this image." })
                }
                val text = runWithFallback(primaryVisionModel, fallbackVisionModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(inputContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) buffer.append(delta)
                    }
                    buffer.toString()
                }
                withContext(Dispatchers.Main) {
                    if (text.isNotBlank()) onComplete(text)
                    else onError("Gemini returned an empty vision response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Vision request timed out", e)
                withContext(Dispatchers.Main) { onError("Vision request timed out. Please try again.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini vision failed", e)
                withContext(Dispatchers.Main) { onError(e.localizedMessage ?: "Vision analysis failed.") }
            }
        }
    }

    /** Real diagnostic ping to verify Gemini AI Logic + App Check health. */
    fun testConnection(context: Context, onResult: (Result<String>) -> Unit) {
        val app = context.applicationContext
        val assistantName = WakeSettings.wakeName(app)
        scope.launch {
            try {
                val model = createChatModel(
                    modelName = PRIMARY_MODEL,
                    level = ThinkingLevel.LOW,
                    systemInstructionText = "You are $assistantName. Reply in one short friendly sentence confirming you are online."
                )
                val fallback = createChatModel(
                    modelName = FALLBACK_MODEL,
                    level = ThinkingLevel.MINIMAL,
                    systemInstructionText = "You are $assistantName. Reply in one short friendly sentence confirming you are online."
                )
                val response = runWithFallback(model, fallback) { m ->
                    m.generateContent("Ping check: say hello in one short sentence as $assistantName.")
                }
                val text = response.text.orEmpty().trim()
                withContext(Dispatchers.Main) {
                    if (text.isNotBlank()) onResult(Result.success(text))
                    else onResult(Result.failure(IllegalStateException("Gemini returned an empty response.")))
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Connection test timed out", e)
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(Exception("Connection timed out after checking primary & fallback models.")))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Connection test failed", e)
                withContext(Dispatchers.Main) { onResult(Result.failure(e)) }
            }
        }
    }
}
