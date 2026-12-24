package com.adrian.assistant.core

import android.content.Context
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.KeyStore

/** Stores API credentials encrypted with an Android Keystore AES key. */
internal object AdrianSecretVault {
    private const val ALIAS = "adrian_phase7_ai_key"
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
    fun encrypt(value: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
        val payload = c.iv + c.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }
    fun decrypt(value: String): String = runCatching {
        val payload = Base64.decode(value, Base64.NO_WRAP); val iv = payload.copyOfRange(0, 12)
        val data = payload.copyOfRange(12, payload.size); val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)); String(c.doFinal(data), Charsets.UTF_8)
    }.getOrDefault("")
}

/** OpenAI-compatible cloud endpoint with an offline local fallback handled by AdrianBrain. */
object HybridAiEngine {
    private const val PREFS = "adrian_ai_settings"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun configured(context: Context): Boolean {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return p.getBoolean("cloud_enabled", true) && AdrianSecretVault.decrypt(p.getString("api_key", "") ?: "").isNotBlank()
    }
    fun saveSettings(context: Context, endpoint: String, model: String, apiKey: String, enabled: Boolean, shareMemory: Boolean) {
        val clean = endpoint.trim().ifBlank { "https://api.openai.com/v1/chat/completions" }
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().putString("endpoint", clean).putString("model", model.trim().ifBlank { "gpt-4o-mini" })
            .putBoolean("cloud_enabled", enabled).putBoolean("share_memory", shareMemory)
            .putString("api_key", if (apiKey.isBlank()) p.getString("api_key", "") else AdrianSecretVault.encrypt(apiKey.trim())).apply()
    }
    fun settings(context: Context): Triple<String, String, Boolean> {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Triple(p.getString("endpoint", "https://api.openai.com/v1/chat/completions") ?: "https://api.openai.com/v1/chat/completions",
            p.getString("model", "gpt-4o-mini") ?: "gpt-4o-mini", p.getBoolean("cloud_enabled", true))
    }
    fun shareMemory(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("share_memory", false)
    fun clearKey(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("api_key").apply() }

    fun ask(context: Context, prompt: String, history: List<ChatMsg>, onResult: (String?) -> Unit) {
        val app = context.applicationContext
        scope.launch {
            val result = runCatching { request(app, prompt, history) }.getOrNull()
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    /** Host of the configured endpoint, for consent dialogs ("this will be sent to api.openai.com"). */
    fun endpointHost(context: Context): String = runCatching { URL(settings(context).first).host }.getOrDefault("your AI provider")

    /**
     * Sends ONE user-chosen image with a question. Only call this after an explicit confirmation.
     * Chat history and saved memory are never attached to image requests.
     */
    fun askWithImage(context: Context, prompt: String, image: Bitmap, onResult: (String?) -> Unit) {
        val app = context.applicationContext
        val jpeg = runCatching {
            val maxSide = 1280f
            val scale = minOf(1f, maxSide / maxOf(image.width, image.height))
            val scaled = if (scale < 1f) Bitmap.createScaledBitmap(image, (image.width * scale).toInt(), (image.height * scale).toInt(), true) else image
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 72, out)
            if (scaled !== image) scaled.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
        if (jpeg == null) { onResult(null); return }
        scope.launch {
            val result = runCatching { request(app, prompt, emptyList(), jpeg) }.getOrNull()
            withContext(Dispatchers.Main) { onResult(result) }
        }
    }

    private fun request(context: Context, prompt: String, history: List<ChatMsg>, imageBase64: String? = null): String? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.getBoolean("cloud_enabled", true)) return null
        val key = AdrianSecretVault.decrypt(p.getString("api_key", "") ?: "")
        if (key.isBlank()) return null
        val endpoint = p.getString("endpoint", "https://api.openai.com/v1/chat/completions") ?: return null
        val model = p.getString("model", "gpt-4o-mini") ?: "gpt-4o-mini"
        val shareContext = imageBase64 == null && p.getBoolean("share_memory", false)
        val memory = if (shareContext && AdrianMemoryStore.get(context).enabled)
            AdrianMemoryStore.get(context).all().takeLast(20).joinToString("\n") else ""
        val profile = if (shareContext) AdrianProfileStore.get(context) else null
        val profileText = profile?.let {
            val name = it.displayName.takeIf { name -> name.isNotBlank() }?.let { n -> "The user's preferred name is $n." }.orEmpty()
            "$name Preferred response style: ${it.responseStyle}."
        }.orEmpty()
        val assistantName = WakeSettings.wakeName(context)
        val systemPrompt = """
            You are $assistantName, a helpful Android personal assistant.
            When asked your name, always say $assistantName.
            Be accurate, natural, concise, and friendly without pretending to be human.
            Follow the language used in the latest user message. If the user mixes English and Kiswahili,
            understand the mix and reply naturally in the same mix unless they request one language.
            Explain unfamiliar ideas simply and use examples when helpful.
            Maintain continuity using only the conversation context provided.
            Never claim to have performed a phone action unless the app confirms it.
            Do not invent device access, contacts, files, reminders, or completed actions.
            Ask for confirmation before consequential or sensitive actions.
            $profileText
            User-approved saved memory (only when sharing is enabled): $memory
        """.trimIndent()
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.filter { it.text.isNotBlank() && it.audioPath == null }.takeLast(16).forEach {
            messages.put(JSONObject().put("role", if (it.fromUser) "user" else "assistant").put("content", it.text))
        }
        if (imageBase64 == null) messages.put(JSONObject().put("role", "user").put("content", prompt))
        else messages.put(JSONObject().put("role", "user").put("content", JSONArray()
            .put(JSONObject().put("type", "text").put("text", prompt))
            .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64")))))
        val body = JSONObject().put("model", model).put("messages", messages).put("temperature", 0.5)
        require(URL(endpoint).protocol.equals("https", ignoreCase = true)) { "Cloud AI endpoints must use HTTPS." }
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 15000; readTimeout = 30000; doOutput = true
            setRequestProperty("Authorization", "Bearer $key"); setRequestProperty("Content-Type", "application/json")
        }
        return try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            if (connection.responseCode !in 200..299) return null
            JSONObject(response).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.takeIf { it.isNotBlank() }
        } finally { connection.disconnect() }
    }
}
