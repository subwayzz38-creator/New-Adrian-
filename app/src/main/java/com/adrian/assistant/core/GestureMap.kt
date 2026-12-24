package com.adrian.assistant.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject

/** Hand signs ADRIAN can recognise in Command mode. */
enum class GestureKind(val key: String, val emoji: String, val title: String, val hint: String) {
    POINT("point", "☝️", "One finger", "Only the index finger up"),
    PEACE("peace", "✌️", "Two fingers", "Index + middle up"),
    THREE("three", "3️⃣", "Three fingers", "Index, middle and ring up"),
    FOUR("four", "4️⃣", "Four fingers", "Four fingers up, thumb tucked in"),
    OPEN_PALM("palm", "🖐", "Open palm", "All five fingers spread"),
    FIST("fist", "✊", "Fist", "All fingers closed"),
    THUMBS_UP("thumb", "👍", "Thumbs up", "Thumb up, other fingers closed"),
    OK("ok", "👌", "OK sign", "Thumb + index circle, other three up"),
    ROCK("rock", "🤘", "Rock sign", "Index + little finger up"),
    CALL_ME("callme", "🤙", "Call-me sign", "Thumb + little finger out");
}

data class GestureBinding(val label: String, val command: String)

/** The user's gesture → command mapping, edited in Gesture Commands. Stored on this device only. */
class GestureMapStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("adrian_gestures", Context.MODE_PRIVATE)

    var commandMode: Boolean
        get() = prefs.getBoolean("command_mode", false)
        set(v) { prefs.edit().putBoolean("command_mode", v).apply() }

    /** How long a sign must be held (ms) before it fires. */
    var holdMs: Long
        get() = prefs.getLong("hold_ms", 900L).coerceIn(500L, 2000L)
        set(v) { prefs.edit().putLong("hold_ms", v.coerceIn(500L, 2000L)).apply() }

    private fun slot(right: Boolean, kind: GestureKind) = (if (right) "R_" else "L_") + kind.key

    private fun load(): JSONObject = runCatching { JSONObject(prefs.getString("map", "{}") ?: "{}") }.getOrDefault(JSONObject())

    fun get(right: Boolean, kind: GestureKind): GestureBinding? {
        val o = load().optJSONObject(slot(right, kind)) ?: return null
        val cmd = o.optString("command")
        return if (cmd.isBlank()) null else GestureBinding(o.optString("label", cmd), cmd)
    }

    fun set(right: Boolean, kind: GestureKind, binding: GestureBinding?) {
        val m = load()
        if (binding == null) m.remove(slot(right, kind))
        else m.put(slot(right, kind), JSONObject().put("label", binding.label).put("command", binding.command))
        prefs.edit().putString("map", m.toString()).apply()
    }

    // ── on-device accuracy tracking (Release 7.3 acceptance) ──
    fun recordFired(right: Boolean, kind: GestureKind) = bump("fired_" + slot(right, kind))
    fun recordWrong(right: Boolean, kind: GestureKind) = bump("wrong_" + slot(right, kind))
    private fun bump(k: String) { prefs.edit().putInt(k, prefs.getInt(k, 0) + 1).apply() }

    fun totalFired(): Int = prefs.all.filterKeys { it.startsWith("fired_") }.values.sumOf { (it as? Int) ?: 0 }
    fun totalWrong(): Int = prefs.all.filterKeys { it.startsWith("wrong_") }.values.sumOf { (it as? Int) ?: 0 }
    fun statsLine(): String {
        val f = totalFired()
        val w = totalWrong()
        return if (f == 0) "No gesture commands fired yet." else "Fired $f times · marked wrong $w (${(w * 100) / f}% false positives)"
    }
    fun resetStats() {
        val e = prefs.edit()
        prefs.all.keys.filter { it.startsWith("fired_") || it.startsWith("wrong_") }.forEach { e.remove(it) }
        e.apply()
    }

    companion object {
        @Volatile private var instance: GestureMapStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: GestureMapStore(context).also { instance = it }
        }
        val PRESETS: List<GestureBinding> = listOf(
            GestureBinding("Start listening", "@listen"),
            GestureBinding("Stop talking", "@stop_speaking"),
            GestureBinding("Flashlight on/off", "flashlight"),
            GestureBinding("Read my WhatsApp messages", "read my messages"),
            GestureBinding("Read notifications", "read notifications"),
            GestureBinding("Daily brief", "brief me"),
            GestureBinding("What's on my screen", "what's on my screen"),
            GestureBinding("Volume up", "volume up"),
            GestureBinding("Volume down", "volume down"),
            GestureBinding("Mute", "mute"),
            GestureBinding("Study mode (asks first)", "study mode"),
            GestureBinding("Work mode (asks first)", "work mode"),
            GestureBinding("Sleep mode (asks first)", "sleep mode"),
            GestureBinding("Do Not Disturb (asks first)", "do not disturb")
        )
    }
}

/** Runs a gesture's command on the main thread, applying the 7.4 confirmation policy. */
object GestureRunner {
    private val main = Handler(Looper.getMainLooper())

    fun run(context: Context, binding: GestureBinding) {
        val app = context.applicationContext
        main.post {
            val brain = AdrianBrain.get(app)
            val cmd = binding.command
            when {
                cmd == "@listen" -> brain.listen()
                cmd == "@stop_speaking" -> AdrianVoice.stopSpeaking()
                ActionPolicy.blockedForAutomation(cmd) -> brain.reply(ActionPolicy.BLOCKED_MESSAGE)
                ActionPolicy.needsConfirmation(cmd) -> {
                    AdrianHub.updatePending(PendingStep("Gesture asked to run “${binding.label}”. Allow it?", "Run") { brain.handle(cmd) })
                }
                else -> brain.handle(cmd)
            }
        }
    }
}
