package com.adrian.assistant.core

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import java.util.concurrent.CopyOnWriteArrayList

/** Keeps the latest messaging notifications that have an inline "Reply" action. */
object ReplyStore {
    data class Target(val key: String, val sender: String, val text: String, val action: Notification.Action)

    private val targets = CopyOnWriteArrayList<Target>()

    fun put(t: Target) {
        targets.removeAll { it.key == t.key }
        targets.add(t)
        while (targets.size > 12) targets.removeAt(0)
    }

    fun latest(): Target? = targets.lastOrNull()

    fun find(name: String): Target? = targets.lastOrNull { it.sender.contains(name, ignoreCase = true) }

    fun send(context: Context, target: Target, text: String): Boolean {
        val inputs = target.action.remoteInputs ?: return false
        val results = Bundle()
        inputs.forEach { results.putCharSequence(it.resultKey, text) }
        val fill = Intent()
        RemoteInput.addResultsToIntent(inputs, fill, results)
        return try {
            target.action.actionIntent.send(context, 0, fill)
            true
        } catch (e: PendingIntent.CanceledException) {
            false
        }
    }
}
