package com.adrian.assistant

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Optional helper the user enables manually in Android Accessibility settings.
 * Acts ONLY inside WhatsApp / WhatsApp Business and ONLY after an explicit user request
 * (auto-expires after 60 s):
 *  - Opens a chat/group by name
 *  - Types dictated text into the message box
 *  - Sends ONLY after the user explicitly confirms ("yes" / "send it" / taps Send button)
 */
class AdrianAccessibilityService : AccessibilityService() {

    companion object {
        private const val TIMEOUT_MS = 60_000L
        private val waPackages = setOf("com.whatsapp", "com.whatsapp.w4b")
        @Volatile private var chatName: String? = null
        @Volatile private var draft: String? = null
        @Volatile private var requestedAt = 0L
        @Volatile private var stage = 0
        @Volatile private var clickedAt = 0L
        @Volatile private var pendingSend = false
        @Volatile private var pendingSendText: String? = null
        @Volatile private var sendRequestedAt = 0L
        @Volatile private var onDraftTyped: ((String, String) -> Unit)? = null
        @Volatile private var onSendResult: ((Boolean) -> Unit)? = null
        @Volatile private var instance: AdrianAccessibilityService? = null

        /** Open [name] (optional) and type [text] into the box WITHOUT sending yet. */
        fun request(
            name: String,
            text: String?,
            onTyped: ((contact: String, typedText: String) -> Unit)? = null
        ) {
            chatName = name
            draft = text
            stage = 0
            clickedAt = 0L
            pendingSend = false
            pendingSendText = null
            onDraftTyped = onTyped
            requestedAt = SystemClock.elapsedRealtime()
        }

        /** Called ONLY after the user explicitly confirms sending ("yes" / "send it" / Send button). */
        fun triggerSend(expectedText: String? = null, onResult: ((sent: Boolean) -> Unit)? = null) {
            pendingSend = true
            pendingSendText = expectedText
            onSendResult = onResult
            sendRequestedAt = SystemClock.elapsedRealtime()
            instance?.tryClickSendIfReady()
        }

        /** Cancels any pending navigation or send action immediately. */
        fun clearPending() {
            chatName = null
            draft = null
            pendingSend = false
            pendingSendText = null
            onDraftTyped = null
            onSendResult = null
        }

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?.lowercase().orEmpty()
            val cn = ComponentName(context, AdrianAccessibilityService::class.java)
            return enabled.contains(cn.flattenToString().lowercase()) || enabled.contains(cn.flattenToShortString().lowercase())
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg !in waPackages) return

        // 1. Handle user-confirmed send first
        if (pendingSend) {
            if (SystemClock.elapsedRealtime() - sendRequestedAt > 15_000L) {
                val cb = onSendResult
                clearPending()
                cb?.invoke(false)
                return
            }
            if (tryClickSendIfReady()) return
        }

        // 2. Handle chat search / typing draft
        val name = chatName ?: return
        if (SystemClock.elapsedRealtime() - requestedAt > TIMEOUT_MS) {
            clearPending()
            return
        }
        val root = rootInActiveWindow ?: return
        when (stage) {
            0 -> {
                // If already inside a chat with an editable message box (not search), type directly!
                val directDraft = draft
                if (!directDraft.isNullOrBlank()) {
                    val chatBox = findChatMessageBox(root)
                    if (chatBox != null) {
                        typeText(chatBox, name, directDraft)
                        return
                    }
                }
                if (find(root) { it.isEditable } != null) {
                    stage = 1
                    handleSearchField(root, name)
                    return
                }
                val search = find(root) { n ->
                    val d = n.contentDescription?.toString()?.lowercase().orEmpty()
                    d == "search" || d.startsWith("search")
                }
                if (search != null && clickNode(search)) stage = 1
            }
            1 -> handleSearchField(root, name)
            2 -> {
                val hit = find(root) { n ->
                    !n.isEditable && n.text?.toString()?.contains(name, ignoreCase = true) == true
                }
                if (hit != null && clickNode(hit)) {
                    clickedAt = SystemClock.elapsedRealtime()
                    if (draft.isNullOrBlank()) {
                        chatName = null
                        draft = null
                        onDraftTyped = null
                    } else {
                        stage = 3
                    }
                }
            }
            3 -> {
                if (SystemClock.elapsedRealtime() - clickedAt < 550) return
                val box = findChatMessageBox(root) ?: find(root) { n ->
                    n.isEditable && !n.text?.toString().equals(name, true)
                }
                val text = draft ?: return
                if (box != null) {
                    typeText(box, name, text)
                }
            }
        }
    }

    private fun typeText(box: AccessibilityNodeInfo, name: String, text: String) {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            val cb = onDraftTyped
            chatName = null
            draft = null
            onDraftTyped = null
            cb?.invoke(name, text)
        }
    }

    private fun tryClickSendIfReady(): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString() ?: return false
        if (pkg !in waPackages) return false

        // If text wasn't typed yet (e.g. came back from our app via wa.me), type it first
        val expected = pendingSendText
        if (!expected.isNullOrBlank()) {
            val box = findChatMessageBox(root)
            if (box != null) {
                val current = box.text?.toString().orEmpty()
                if (current.isBlank() || current.equals("Message", true)) {
                    val args = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, expected)
                    }
                    box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                }
            }
        }

        val sendBtn = find(root) { n ->
            val desc = n.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            val id = n.viewIdResourceName?.lowercase().orEmpty()
            (desc == "send" || id.endsWith(":id/send")) && n.isEnabled
        }
        if (sendBtn != null && clickNode(sendBtn)) {
            val cb = onSendResult
            pendingSend = false
            pendingSendText = null
            onSendResult = null
            cb?.invoke(true)
            return true
        }
        return false
    }

    private fun findChatMessageBox(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        find(root) { n ->
            val id = n.viewIdResourceName?.lowercase().orEmpty()
            val hint = n.hintText?.toString()?.lowercase().orEmpty()
            n.isEditable && (id.endsWith(":id/entry") || hint.contains("message"))
        }

    private fun handleSearchField(root: AccessibilityNodeInfo, name: String) {
        val field = find(root) { it.isEditable } ?: return
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, name)
        }
        if (field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) stage = 2
    }

    private fun find(node: AccessibilityNodeInfo?, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node == null) return null
        if (match(node)) return node
        for (i in 0 until node.childCount) find(node.getChild(i), match)?.let { return it }
        return null
    }

    private fun clickNode(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            n = n.parent
        }
        return false
    }

    override fun onInterrupt() {}
}
