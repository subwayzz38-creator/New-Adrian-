package com.adrian.assistant.core

/** Detects one-time codes, PINs and card numbers so ADRIAN can warn, hide and never read them aloud. */
object SafetyGuard {
    const val REDACTED = "🔒 Sensitive code hidden"
    private val digits = Regex("""\b\d{4,8}\b""")
    private val keywords = Regex(
        """\b(otp|one[- ]?time|verification code|security code|passcode|password|pin|cvv|login code|confirmation code|authentication code|auth code|2fa)\b""",
        RegexOption.IGNORE_CASE
    )
    private val codeNear = Regex("""\b(code|otp|pin)\b\D{0,24}\b\d{4,8}\b""", RegexOption.IGNORE_CASE)
    private val longRun = Regex("""(?:\d[ -]?){13,19}""")

    fun isSensitiveNotification(title: String, text: String): Boolean {
        val c = "$title $text"
        return (keywords.containsMatchIn(c) && digits.containsMatchIn(c)) || codeNear.containsMatchIn(c)
    }

    fun looksSensitiveOutgoing(text: String): Boolean =
        (keywords.containsMatchIn(text) && digits.containsMatchIn(text)) ||
            codeNear.containsMatchIn(text) || hasCardNumber(text)

    private fun hasCardNumber(text: String): Boolean = longRun.findAll(text).any { m ->
        val d = m.value.filter { it.isDigit() }
        d.length in 13..19 && luhn(d)
    }

    private fun luhn(d: String): Boolean {
        var sum = 0
        var alt = false
        for (i in d.length - 1 downTo 0) {
            var n = d[i] - '0'
            if (alt) { n *= 2; if (n > 9) n -= 9 }
            sum += n
            alt = !alt
        }
        return sum % 10 == 0
    }
}
