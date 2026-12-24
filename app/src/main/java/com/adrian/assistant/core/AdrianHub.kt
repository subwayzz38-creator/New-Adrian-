package com.adrian.assistant.core

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.adrian.assistant.AdrianDocument
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

data class ChatMsg(
    val fromUser: Boolean,
    val text: String,
    val time: Long = System.currentTimeMillis(),
    val audioPath: String? = null,
    val id: Long = nextChatId(),
    val isStreaming: Boolean = false
)

private val chatIdGen = AtomicLong(1L)
private fun nextChatId(): Long = chatIdGen.getAndIncrement()

data class ChoiceRequest(val title: String, val labels: List<String>, val onPick: (Int) -> Unit)
data class PendingStep(val prompt: String, val confirmLabel: String, val run: () -> Unit)

/** Single shared state for the app UI, the floating assistant and the command brain. */
object AdrianHub {
    val chat = mutableStateListOf<ChatMsg>()
    var choice by mutableStateOf<ChoiceRequest?>(null)
        private set
    var pending by mutableStateOf<PendingStep?>(null)
        private set
    var status by mutableStateOf("Tap the mic to speak")
        private set
    var listening by mutableStateOf(false)
        private set
    var active by mutableStateOf(false)
    var mode by mutableStateOf("Normal")
    var assistantName by mutableStateOf("Adrian")
    var aiThinking by mutableStateOf(false)
    var lastAiError by mutableStateOf<String?>(null)
    var documents by mutableStateOf<List<AdrianDocument>>(emptyList())
    var screen by mutableStateOf("home")
    @Volatile var folderQuery: String? = null
    @Volatile var activityVisible = false

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    fun notifyChanged() { main.post { listeners.forEach { it() } } }

    fun addChat(fromUser: Boolean, text: String) {
        main.post {
            chat.add(ChatMsg(fromUser, text))
            while (chat.size > 100) chat.removeAt(0)
            notifyChanged()
        }
    }

    /** Creates an empty streaming assistant bubble and returns its stable id. */
    fun beginAssistantStream(): Long {
        val id = nextChatId()
        main.post {
            aiThinking = true
            lastAiError = null
            chat.add(ChatMsg(fromUser = false, text = "", id = id, isStreaming = true))
            while (chat.size > 100) chat.removeAt(0)
            notifyChanged()
        }
        return id
    }

    fun updateStreamMessage(id: Long, text: String, stillStreaming: Boolean) {
        main.post {
            val idx = chat.indexOfFirst { it.id == id }
            if (idx >= 0) {
                chat[idx] = chat[idx].copy(text = text, isStreaming = stillStreaming)
            } else {
                chat.add(ChatMsg(fromUser = false, text = text, id = id, isStreaming = stillStreaming))
            }
            if (!stillStreaming) aiThinking = false
            notifyChanged()
        }
    }

    fun removeStreamPlaceholder(id: Long) {
        main.post {
            val idx = chat.indexOfFirst { it.id == id }
            if (idx >= 0 && chat[idx].isStreaming && chat[idx].text.isBlank()) {
                chat.removeAt(idx)
            }
            aiThinking = false
            notifyChanged()
        }
    }

    fun addAudioChat(path: String) {
        main.post {
            chat.add(ChatMsg(true, "Voice note", audioPath = path))
            while (chat.size > 100) chat.removeAt(0)
            notifyChanged()
        }
    }

    fun updateChoice(c: ChoiceRequest?) { main.post { choice = c; notifyChanged() } }
    fun updatePending(p: PendingStep?) { main.post { pending = p; notifyChanged() } }
    fun updateStatus(s: String) { main.post { status = s; notifyChanged() } }
    fun updateListening(b: Boolean) { main.post { listening = b; notifyChanged() } }
}
