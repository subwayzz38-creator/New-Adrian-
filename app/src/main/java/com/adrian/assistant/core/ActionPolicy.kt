package com.adrian.assistant.core

/**
 * Release 7.4 confirmation policy. Gestures, routines and scheduled routines are "automation":
 * they may never place calls, send messages or touch payment flows, and settings changes need a tap.
 * (Voice commands you speak yourself keep their existing hand-off flows: you press Send / Call.)
 */
object ActionPolicy {
    private val blockedStarts = listOf(
        "call ", "phone ", "ring ", "dial ", "sms ", "text ", "send ", "reply", "message ",
        "whatsapp", "tell ", "say ", "write ", "compose ", "pay ", "transfer "
    )
    private val paymentWords = Regex(
        """\b(sim\s?tool\s?kit|simtoolkit|stk|m[\s-]?pesa|send money|make a payment|pay a bill|pay bill|transact)\b""",
        RegexOption.IGNORE_CASE
    )
    private val settingsChange = Regex(
        """\b(wi[\s-]?fi|do not disturb|don'?t disturb|dnd|silent mode|quiet mode)\b|\b(study|sleep|work|normal)\s+mode\b""",
        RegexOption.IGNORE_CASE
    )

    /** True when the command must never run from a gesture, routine or schedule. */
    fun blockedForAutomation(command: String): Boolean {
        val lower = command.trim().lowercase()
        if (lower.startsWith("@")) return false
        return blockedStarts.any { lower.startsWith(it) } || paymentWords.containsMatchIn(lower)
    }

    /** True when automation may run the command only after an on-screen confirmation tap. */
    fun needsConfirmation(command: String): Boolean = settingsChange.containsMatchIn(command)

    const val BLOCKED_MESSAGE =
        "Calls, messages, WhatsApp sends and payment-related commands can't be automated. You always do those yourself."
}
