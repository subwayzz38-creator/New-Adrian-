package com.adrian.assistant.core

import android.content.Context
import android.os.SystemClock

/** Wake-word options and the on-device reliability counters required by Release 7.4. */
object WakeSettings {
    private const val PREFS = "adrian_wake"

    /** User-configurable wake name. Recognition still depends on Android speech recognition support. */
    fun wakeName(c: Context) = p(c).getString("wake_name", "Adrian")?.trim().orEmpty().ifBlank { "Adrian" }
    fun setWakeName(c: Context, name: String) {
        val clean = name.trim().take(24)
        if (clean.isNotBlank() && clean.matches(Regex("[\\p{L}0-9 -]+"))) {
            p(c).edit().putString("wake_name", clean).apply()
            AdrianHub.assistantName = clean
        }
    }
    fun nameRegex(c: Context): Regex = Regex("\\b" + Regex.escape(wakeName(c)) + "\\b", RegexOption.IGNORE_CASE)
    fun heyNameRegex(c: Context): Regex = Regex("\\b(hey|hi|hello|ok|okay|yo)\\s+" + Regex.escape(wakeName(c)) + "\\b", RegexOption.IGNORE_CASE)

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun nameOnly(c: Context) = p(c).getBoolean("name_only", true)
    fun setNameOnly(c: Context, v: Boolean) { p(c).edit().putBoolean("name_only", v).apply() }
    fun autoStart(c: Context) = p(c).getBoolean("auto_start", false)
    fun setAutoStart(c: Context, v: Boolean) { p(c).edit().putBoolean("auto_start", v).apply() }

    private fun bump(c: Context, k: String) { p(c).edit().putInt(k, p(c).getInt(k, 0) + 1).apply() }
    fun recordWake(c: Context) = bump(c, "wakes")
    fun recordEmptyWake(c: Context) = bump(c, "empty_wakes")
    fun recordMissed(c: Context) = bump(c, "missed")
    fun recordRestart(c: Context) = bump(c, "restarts")

    @Volatile private var startedAt = 0L
    fun serviceStarted() { startedAt = SystemClock.elapsedRealtime() }
    fun serviceStopped(c: Context) {
        if (startedAt == 0L) return
        val add = SystemClock.elapsedRealtime() - startedAt
        startedAt = 0L
        p(c).edit().putLong("listen_ms", p(c).getLong("listen_ms", 0L) + add).apply()
    }

    fun summary(c: Context): String {
        val q = p(c)
        val wakes = q.getInt("wakes", 0)
        val empty = q.getInt("empty_wakes", 0)
        val missed = q.getInt("missed", 0)
        val mins = (q.getLong("listen_ms", 0L) + (if (startedAt != 0L) SystemClock.elapsedRealtime() - startedAt else 0L)) / 60000
        val falseRate = if (wakes == 0) 0 else empty * 100 / wakes
        val missRate = if (wakes + missed == 0) 0 else missed * 100 / (wakes + missed)
        return "Wake activations: $wakes\nEmpty activations (likely false): $empty ($falseRate%)\n" +
            "Missed wakes you logged: $missed ($missRate%)\nRecognizer restarts: ${q.getInt("restarts", 0)}\n" +
            "Total listening time: ${mins} min (compare with Android's battery screen)"
    }

    fun reset(c: Context) { p(c).edit().remove("wakes").remove("empty_wakes").remove("missed").remove("restarts").remove("listen_ms").apply() }
}
