package com.adrian.assistant.notifications

/**
 * Offline heuristic classification. This is not a generative AI model;
 * it uses transparent keyword rules and can be replaced by an on-device model later.
 */
object NotificationIntelligence {
    fun importance(title: String, message: String, vipNames: Set<String>): String {
        val combined = "$title $message".lowercase()
        if (vipNames.any { it.isNotBlank() && combined.contains(it.lowercase()) }) return "VIP"
        val urgent = listOf("urgent", "emergency", "otp", "verification code", "security alert",
            "missed call", "payment", "transaction", "deadline", "appointment")
        if (urgent.any { combined.contains(it) }) return "Important"
        val social = listOf("mentioned you", "tagged you", "replied", "direct message", "sent you")
        if (social.any { combined.contains(it) }) return "Normal"
        return "Low"
    }

    fun summary(lines: List<String>): String {
        if (lines.isEmpty()) return "There are no saved notifications."
        val apps = lines.groupingBy { it.substringBefore(":") }.eachCount()
        val appText = apps.entries.sortedByDescending { it.value }
            .take(3).joinToString { "${it.key}: ${it.value}" }
        return "${lines.size} recent notifications. $appText."
    }
}
