package com.adrian.assistant.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import com.adrian.assistant.core.ReplyStore
import com.adrian.assistant.core.SafetyGuard
import com.adrian.assistant.core.MpesaParser
import com.adrian.assistant.core.VoltStore
import com.adrian.assistant.data.AdrianDatabase
import com.adrian.assistant.data.NotificationRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

class AdrianNotificationListener : NotificationListenerService(), TextToSpeech.OnInitListener {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale.getDefault()
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appName = runCatching {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(sbn.packageName)

        val prefs = getSharedPreferences("adrian_preferences", MODE_PRIVATE)
        val vipNames = prefs.getString("vip_names", "").orEmpty()
            .split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
        val mpesa = MpesaParser.parse(text)
        val isMpesa = mpesa != null || title.contains("M-PESA", true) || title.contains("Safaricom", true)
        if (mpesa != null) serviceScope.launch { runCatching { VoltStore.get(applicationContext).add(mpesa) } }

        val importance = NotificationIntelligence.importance(title, text, vipNames)
        val mode = prefs.getString("mode", "Normal") ?: "Normal"
        val announcementsEnabled = prefs.getBoolean("announce_notifications", false)
        val appAllowed = prefs.getBoolean("announce_app_${sbn.packageName}", false)
        val vipAnnouncements = prefs.getBoolean("announce_vip_in_modes", false)
        val shouldAnnounce = announcementsEnabled && appAllowed && !isMpesa && mode != "Sleep" &&
            if (mode == "Study" || mode == "Work") (importance == "VIP" && vipAnnouncements)
            else true

        val sensitive = SafetyGuard.isSensitiveNotification(title, text)

        // Remember messaging notifications that can be answered with "reply ..."
        if (sbn.notification.category == Notification.CATEGORY_MESSAGE && !sensitive) {
            val replyAction = sbn.notification.actions?.firstOrNull { !it.remoteInputs.isNullOrEmpty() }
            if (replyAction != null) ReplyStore.put(ReplyStore.Target(sbn.key, title, text, replyAction))
        }

        val record = NotificationRecord(
            packageName = sbn.packageName,
            appName = appName,
            sender = if (sensitive) appName else title,
            message = when {
                sensitive -> SafetyGuard.REDACTED
                mpesa != null -> MpesaParser.notificationSummary(text)
                isMpesa -> "M-PESA transaction notification. Open VOLT for recorded transaction details."
                else -> text
            },
            receivedAt = sbn.postTime,
            notificationKey = sbn.key
        )

        serviceScope.launch {
            runCatching { AdrianDatabase.get(applicationContext).notificationDao().insert(record) }
        }

        if (shouldAnnounce) {
            val spoken = when {
                sensitive -> "$appName sent a security code. I won't read it aloud."
                text.isBlank() -> "$appName notification from $title"
                else -> "$appName. $title. $text"
            }
            if (ttsReady) tts?.speak(spoken, TextToSpeech.QUEUE_ADD, null, "adrian_${sbn.postTime}")
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}
