package com.adrian.assistant.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class VaultNote(val id: Long, val title: String, val body: String, val updatedAt: Long)

class AdrianVaultStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("adrian_private_vault", Context.MODE_PRIVATE)
    fun hasPassword() = prefs.contains("pin_hash") && prefs.contains("pin_salt")
    fun setPassword(pin: String) {
        require(pin.length >= 6) { "Use at least 6 characters." }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("pin_salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
            .putString("pin_hash", hash(pin, salt)).apply()
    }
    fun verify(pin: String): Boolean {
        val salt = runCatching { android.util.Base64.decode(prefs.getString("pin_salt", ""), android.util.Base64.NO_WRAP) }.getOrNull() ?: return false
        return MessageDigest.isEqual(hash(pin, salt).toByteArray(), prefs.getString("pin_hash", "").orEmpty().toByteArray())
    }
    private fun hash(value: String, salt: ByteArray): String {
        val spec = PBEKeySpec(value.toCharArray(), salt, 180_000, 256)
        return try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } finally { spec.clearPassword() }
    }
    fun notes(): List<VaultNote> = runCatching {
        val raw = AdrianSecretVault.decrypt(prefs.getString("notes", "").orEmpty())
        if (raw.isBlank()) emptyList() else {
            val a = JSONArray(raw)
            (0 until a.length()).map { i -> a.getJSONObject(i).let { VaultNote(it.getLong("id"), it.getString("title"), it.getString("body"), it.optLong("updatedAt")) } }
                .sortedByDescending { it.updatedAt }
        }
    }.getOrDefault(emptyList())
    fun save(title: String, body: String) {
        require(title.isNotBlank() || body.isNotBlank()) { "Enter a title or note." }
        val id = System.currentTimeMillis()
        val a = JSONArray()
        (notes() + VaultNote(id, title.ifBlank { "Private note" }, body, id)).forEach {
            a.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("updatedAt", it.updatedAt))
        }
        prefs.edit().putString("notes", AdrianSecretVault.encrypt(a.toString())).apply()
    }
    fun delete(id: Long) {
        val a = JSONArray()
        notes().filterNot { it.id == id }.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("updatedAt", it.updatedAt)) }
        prefs.edit().putString("notes", AdrianSecretVault.encrypt(a.toString())).apply()
    }
    companion object {
        @Volatile private var instance: AdrianVaultStore? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: AdrianVaultStore(context).also { instance = it } }
    }
}
