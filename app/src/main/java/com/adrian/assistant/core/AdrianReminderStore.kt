package com.adrian.assistant.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.adrian.assistant.AdrianReminderReceiver
import org.json.JSONArray
import org.json.JSONObject

data class AdrianReminder(
    val id: Int,
    val title: String,
    val triggerAt: Long
)

/** Local reminder registry so users can view, manage, and cancel scheduled alarms. */
class AdrianReminderStore private constructor(private val app: Context) {
    private val prefs = app.applicationContext.getSharedPreferences("adrian_reminders_store", Context.MODE_PRIVATE)

    fun all(): List<AdrianReminder> = runCatching {
        val arr = JSONArray(prefs.getString("items", "[]") ?: "[]")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            AdrianReminder(o.getInt("id"), o.getString("title"), o.getLong("triggerAt"))
        }.sortedBy { it.triggerAt }
    }.getOrDefault(emptyList())

    fun schedule(title: String, triggerAt: Long): AdrianReminder {
        val message = title.trim().ifBlank { "Time for your reminder" }
        val id = ((System.currentTimeMillis() xor message.hashCode().toLong()) and 0x3FFFFFFFL).toInt()
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            app, id,
            Intent(app, AdrianReminderReceiver::class.java)
                .putExtra("title", "ADRIAN reminder")
                .putExtra("message", message),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi) }
                .onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi) }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
        val reminder = AdrianReminder(id, message, triggerAt)
        save(all().filterNot { it.id == id } + reminder)
        return reminder
    }

    fun cancel(id: Int) {
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            app, id,
            Intent(app, AdrianReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        )
        if (pi != null) {
            runCatching { am.cancel(pi) }
            runCatching { pi.cancel() }
        }
        save(all().filterNot { it.id == id })
    }

    fun clearPast() {
        val now = System.currentTimeMillis()
        save(all().filter { it.triggerAt > now })
    }

    private fun save(items: List<AdrianReminder>) {
        val arr = JSONArray()
        items.takeLast(100).forEach { r ->
            arr.put(JSONObject().put("id", r.id).put("title", r.title).put("triggerAt", r.triggerAt))
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    companion object {
        @Volatile private var instance: AdrianReminderStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: AdrianReminderStore(context.applicationContext).also { instance = it }
        }
    }
}
