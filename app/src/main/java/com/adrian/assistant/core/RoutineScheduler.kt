package com.adrian.assistant.core

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.adrian.assistant.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class RoutineSchedule(val routine: String, val hour: Int, val minute: Int, val days: Set<Int>)

/**
 * Release 7.4 routine scheduling. Explicit opt-in per routine, visible in the Routines screen, cancellable.
 * A schedule never runs commands by itself: at the chosen time it posts a notification, and tapping it
 * opens ADRIAN with a confirmation. Sensitive steps are confirmed one by one by [RoutineRunner].
 */
object RoutineScheduler {
    private const val PREFS = "adrian_routine_schedules"
    const val ACTION_FIRE = "com.adrian.assistant.ROUTINE_FIRE"
    const val EXTRA_ROUTINE = "routine"
    private const val CHANNEL = "adrian_routines"

    fun all(c: Context): List<RoutineSchedule> = runCatching {
        val a = JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("items", "[]") ?: "[]")
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val d = o.optJSONArray("days") ?: JSONArray()
            RoutineSchedule(o.optString("routine"), o.optInt("hour"), o.optInt("minute"), (0 until d.length()).map { d.optInt(it) }.toSet())
        }
    }.getOrDefault(emptyList())

    private fun save(c: Context, items: List<RoutineSchedule>) {
        val a = JSONArray()
        items.forEach { s -> a.put(JSONObject().put("routine", s.routine).put("hour", s.hour).put("minute", s.minute).put("days", JSONArray(s.days.toList()))) }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("items", a.toString()).apply()
    }

    fun add(c: Context, s: RoutineSchedule) {
        val others = all(c).filterNot { it.routine == s.routine }
        save(c, others + s)
        schedule(c, s)
    }

    fun remove(c: Context, routine: String) {
        cancel(c, routine)
        save(c, all(c).filterNot { it.routine == routine })
    }

    fun rescheduleAll(c: Context) = all(c).forEach { schedule(c, it) }

    fun nextTrigger(s: RoutineSchedule, from: Long = System.currentTimeMillis()): Long {
        val days = s.days.ifEmpty { (1..7).toSet() }
        for (offset in 0..7) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = from
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, s.hour); set(Calendar.MINUTE, s.minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis > from && cal.get(Calendar.DAY_OF_WEEK) in days) return cal.timeInMillis
        }
        return from + 24L * 3600_000L
    }

    fun describe(s: RoutineSchedule): String {
        val names = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        val days = if (s.days.isEmpty() || s.days.size == 7) "every day" else s.days.sorted().joinToString(" ") { names[it - 1] }
        return "%02d:%02d · %s".format(s.hour, s.minute, days)
    }

    private fun pending(c: Context, routine: String): PendingIntent {
        val i = Intent(c, RoutineAlarmReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_ROUTINE, routine)
        return PendingIntent.getBroadcast(c, routine.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun schedule(c: Context, s: RoutineSchedule) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger(s), pending(c, s.routine)) }
    }

    private fun cancel(c: Context, routine: String) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching { am.cancel(pending(c, routine)) }
    }

    fun notifyDue(c: Context, routine: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Scheduled routines", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(c, MainActivity::class.java).setAction(MainActivity.ACTION_RUN_ROUTINE)
            .putExtra(EXTRA_ROUTINE, routine).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(c, routine.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Routine ready: $routine")
            .setContentText("Tap to review and confirm. Nothing runs until you do.")
            .setContentIntent(pi).setAutoCancel(true).build()
        runCatching { nm.notify(routine.hashCode(), n) }
    }
}

/** Fires when a scheduled routine is due: posts a tap-to-confirm notification and arms the next occurrence. */
class RoutineAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RoutineScheduler.ACTION_FIRE) return
        val name = intent.getStringExtra(RoutineScheduler.EXTRA_ROUTINE) ?: return
        val schedule = RoutineScheduler.all(context).firstOrNull { it.routine == name } ?: return
        RoutineScheduler.notifyDue(context, name)
        RoutineScheduler.schedule(context, schedule)
    }
}

/** Re-arms schedules after a reboot. It does NOT start the microphone. */
class RoutineBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) RoutineScheduler.rescheduleAll(context)
    }
}

/** Runs a routine step by step. Blocked actions are skipped; settings changes ask before each step. */
object RoutineRunner {
    fun run(app: Context, routine: AdrianRoutine) = step(app.applicationContext, routine, 0)

    private fun step(app: Context, r: AdrianRoutine, i: Int) {
        if (i >= r.commands.size) return
        val brain = AdrianBrain.get(app)
        val cmd = r.commands[i]
        when {
            ActionPolicy.blockedForAutomation(cmd) -> { brain.reply("Skipped “$cmd”. ${ActionPolicy.BLOCKED_MESSAGE}"); step(app, r, i + 1) }
            ActionPolicy.needsConfirmation(cmd) ->
                AdrianHub.updatePending(PendingStep("${r.name}, step ${i + 1}: “$cmd”. Run it?", "Run step") { brain.handle(cmd); step(app, r, i + 1) })
            else -> { brain.handle(cmd); step(app, r, i + 1) }
        }
    }
}
