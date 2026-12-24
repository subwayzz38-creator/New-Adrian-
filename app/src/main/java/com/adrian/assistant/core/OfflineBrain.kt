package com.adrian.assistant.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.pow
import kotlin.random.Random

/**
 * Rich offline conversational brain so the assistant feels responsive, friendly, and smart
 * even with zero internet connection. Supports English & Kiswahili, identity checks synced
 * to the custom AI Name in settings, live device info, safe math, unit conversions, jokes,
 * quotes, coin flip / dice roll, and warm spoken greetings.
 */
object OfflineBrain {
    private val jokes = listOf(
        "Why do programmers prefer dark mode? Because light attracts bugs.",
        "Why did the phone go to school? To become a smartphone.",
        "I tried to catch fog yesterday. I mist.",
        "Why don't scientists trust atoms? Because they make up everything.",
        "Why was the math book sad? It had too many problems.",
        "What do you call a fake noodle? An impasta."
    )

    private val quotes = listOf(
        "Small steps every day build extraordinary results.",
        "Focus on progress, not perfection. One calm step at a time.",
        "Consistency beats intensity when you're building something that lasts.",
        "Your future self will thank you for the discipline you show today.",
        "Start where you are, use what you have, do what you can."
    )

    private val swahiliPhrases = mapOf(
        "good morning" to "Habari za asubuhi",
        "good afternoon" to "Habari za mchana",
        "good evening" to "Habari za jioni",
        "thank you" to "Asante sana",
        "how are you" to "Habari yako",
        "welcome" to "Karibu sana",
        "i love you" to "Nakupenda",
        "good night" to "Lala salama",
        "friend" to "Rafiki",
        "water" to "Maji",
        "food" to "Chakula",
        "home" to "Nyumbani"
    )

    private val renameRegex = Regex(
        """^(?:your\s+(?:new\s+)?name\s+is|call\s+yourself|change\s+your\s+name\s+to|rename\s+yourself\s+to|i'?ll\s+call\s+you|i\s+will\s+call\s+you|be\s+called|jina\s+lako\s+(?:ni|jipya\s+ni))\s+(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val identityRegex = Regex(
        """^(?:what(?:'s|\s+is)\s+your\s+name|who\s+are\s+you|tell\s+me\s+your\s+name|do\s+you\s+have\s+a\s+name|what\s+should\s+i\s+call\s+you|what\s+do\s+i\s+call\s+you|jina\s+lako\s+ni\s+nani|unaitwa\s+nani|wewe\s+ni\s+nani)$""",
        RegexOption.IGNORE_CASE
    )

    private val timeRegex = Regex(
        """^(?:what(?:'s|\s+is)\s+(?:the\s+)?time|what\s+time\s+is\s+it|tell\s+me\s+the\s+time|time\s+now|sa+\s+ngapi|ni\s+saa\s+ngapi)$""",
        RegexOption.IGNORE_CASE
    )

    private val dateRegex = Regex(
        """^(?:what(?:'s|\s+is)\s+(?:the\s+|today'?s\s+)?date|what\s+day\s+is\s+(?:it|today)|today'?s\s+date|leo\s+ni\s+(?:tarehe|siku)\s+gani)$""",
        RegexOption.IGNORE_CASE
    )

    private val batteryRegex = Regex(
        """^(?:what(?:'s|\s+is)\s+(?:my\s+)?battery|battery\s+(?:level|status|percentage|left)?|how\s+much\s+battery|charge\s+level)$""",
        RegexOption.IGNORE_CASE
    )

    private val unitRegex = Regex(
        """^(?:convert\s+)?(-?\d+(?:\.\d+)?)\s*(km|kilometers?|kilometres?|mi|miles?|kg|kilograms?|lb|lbs|pounds?|c|celsius|f|fahrenheit|cm|in|inches|m|meters?|metres?|ft|feet)\s+(?:to|in|into)\s+(km|kilometers?|kilometres?|mi|miles?|kg|kilograms?|lb|lbs|pounds?|c|celsius|f|fahrenheit|cm|in|inches|m|meters?|metres?|ft|feet)$""",
        RegexOption.IGNORE_CASE
    )

    private val translateSwRegex = Regex("""^how\s+do\s+(?:i|you)\s+say\s+(.+?)\s+in\s+(?:ki)?swahili$""", RegexOption.IGNORE_CASE)

    /** Returns an offline conversational reply, or null if the message should go to command parsing / Gemini AI. */
    fun respond(context: Context, raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val clean = text.trimEnd('.', '!', '?', ',').trim()
        val lower = clean.lowercase(Locale.ROOT)

        val assistantName = WakeSettings.wakeName(context)
        val userName = AdrianProfileStore.get(context).displayName.trim()
        val userSuffix = if (userName.isNotBlank()) " $userName" else ""

        // 1. Rename assistant directly by voice or chat
        renameRegex.find(clean)?.let { m ->
            val newName = m.groupValues[1].trim().trim('"', '“', '”', '\'').take(24)
            return if (newName.isNotBlank() && newName.matches(Regex("[\\p{L}0-9 -]+"))) {
                WakeSettings.setWakeName(context, newName)
                "Got it$userSuffix! My name is now $newName. You can change it anytime in Hub & Settings → Identity & AI."
            } else {
                "Please use letters, numbers, or spaces for my name."
            }
        }

        // 2. Ask assistant's name (always reads live setting!)
        if (identityRegex.matches(clean)) {
            return if (lower.contains("jina") || lower.contains("unaitwa") || lower.contains("wewe")) {
                "Jina langu ni $assistantName. Unaweza kunibadilisha jina kwenye Settings → Identity & AI."
            } else {
                "My name is $assistantName! You can rename me anytime in Hub & Settings → Identity & AI."
            }
        }

        // 3. Time, Date, Battery
        if (timeRegex.matches(clean)) {
            val now = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            return "It's $now."
        }
        if (dateRegex.matches(clean)) {
            val today = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
            return "Today is $today."
        }
        if (batteryRegex.matches(clean)) {
            return batterySummary(context)
        }

        // 4. Unit conversion (works offline!)
        unitRegex.find(clean)?.let { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: return@let
            val from = m.groupValues[2].lowercase(Locale.ROOT)
            val to = m.groupValues[3].lowercase(Locale.ROOT)
            convertUnit(value, from, to)?.let { return it }
        }

        // 5. Offline math evaluator
        tryEvaluateMath(clean)?.let { return it }

        // 6. Basic Kiswahili quick translations
        translateSwRegex.find(clean)?.let { m ->
            val phrase = m.groupValues[1].trim().lowercase(Locale.ROOT).trim('"', '“', '”', '\'')
            swahiliPhrases[phrase]?.let { return "In Kiswahili, “$phrase” is “$it.”" }
        }

        // 7. Fun & utility offline commands
        if (lower in setOf("flip a coin", "coin flip", "toss a coin", "heads or tails")) {
            val res = if (Random.nextBoolean()) "Heads" else "Tails"
            return "I flipped a coin — it landed on $res!"
        }
        if (lower in setOf("roll a dice", "roll dice", "roll a die", "throw a dice")) {
            val n = Random.nextInt(1, 7)
            return "You rolled a $n."
        }
        if (lower.startsWith("pick a number between ")) {
            val nums = Regex("""\d+""").findAll(lower).mapNotNull { it.value.toIntOrNull() }.toList()
            if (nums.size >= 2) {
                val a = minOf(nums[0], nums[1])
                val b = maxOf(nums[0], nums[1])
                if (b > a && b - a < 1_000_000) {
                    return "I picked ${Random.nextInt(a, b + 1)}."
                }
            }
        }
        if (lower in setOf("tell me a joke", "joke", "make me laugh", "another joke", "say a joke")) {
            return jokes.random()
        }
        if (lower in setOf("motivate me", "daily quote", "give me a quote", "quote", "inspire me")) {
            return quotes.random()
        }

        // 8. Natural offline greetings & everyday conversation (English + Kiswahili)
        val strippedName = lower
            .removeSuffix(" ${assistantName.lowercase(Locale.ROOT)}")
            .removeSuffix(" adrian")
            .trim()
            .trimEnd(',')
        val timeGreeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }

        return when (strippedName) {
            "hi", "hy", "hello", "helo", "hey", "yo", "sup", "howdy", "greetings", "hey there", "hi there", "hello there" ->
                "Hey$userSuffix! I'm $assistantName. How can I help you today?"
            "good morning", "morning" ->
                "$timeGreeting$userSuffix! Hope your morning is off to a great start. What can I help you with?"
            "good afternoon", "afternoon" ->
                "$timeGreeting$userSuffix! How is your day going?"
            "good evening", "evening" ->
                "$timeGreeting$userSuffix! Winding down or getting things done?"
            "good night", "goodnight", "night", "sweet dreams" ->
                "Good night$userSuffix! Sleep well and recharge."
            "habari", "habari yako", "habari za leo" ->
                "Nzuri sana$userSuffix! Mimi ni $assistantName. Nikusaidie nini leo?"
            "mambo", "niaje", "sasa", "vipi", "semaje", "sema" ->
                "Poa sana$userSuffix! Niko ready — nikusaidie nini?"
            "hujambo" ->
                "Sijambo$userSuffix! Habari yako?"
            "shikamoo" ->
                "Marahaba$userSuffix! Nikusaidie nini leo?"
            "salama" ->
                "Salama sana$userSuffix! Niko hapa kukusaidia."
            "uko aje", "unaendeleaje", "umeshindaje" ->
                "Niko poa kabisa, asante! Wewe je$userSuffix?"
            "how are you", "how are you doing", "how's it going", "how do you do", "you good", "are you okay" ->
                "I'm doing great and ready to help$userSuffix! How are you doing?"
            "what's up", "whats up", "wassup" ->
                "Not much — just here and ready to help$userSuffix! Need anything?"
            "i'm good", "im good", "i am good", "i'm fine", "im fine", "i am fine", "doing good", "doing great", "all good", "niko poa", "nzuri" ->
                "Glad to hear that$userSuffix! What would you like to do next?"
            "thanks", "thank you", "thank you so much", "thanks a lot", "ty", "appreciate it" ->
                "You're welcome$userSuffix! Anything else I can help with?"
            "asante", "asante sana", "shukran" ->
                "Karibu sana$userSuffix! Niko hapa wakati wowote."
            "sorry", "my bad", "pole", "samahani" ->
                "No worries at all$userSuffix! We're all good."
            "bye", "goodbye", "see you", "see ya", "later", "talk later", "kwaheri", "baadaye" ->
                "Take care$userSuffix! Talk to you soon."
            "lala salama" ->
                "Asante, lala salama$userSuffix!"
            "you are smart", "you're smart", "good job", "well done", "nice", "awesome", "cool", "you're the best", "great job" ->
                "Thank you$userSuffix! Happy to help."
            "who made you", "who created you", "what are you" ->
                "I'm $assistantName, your personal Android assistant — ready with both offline phone controls and Gemini AI when you're online."
            "help", "what can you do", "commands" ->
                "I can chat naturally, answer questions with built-in Gemini AI, greet people aloud (try “say hi to Mum”), open apps, search files, read notifications, manage tasks & reminders, track M-PESA in VOLT, do math, convert units, switch modes, and tell jokes even offline."
            else -> null
        }
    }

    /** Formats a warm, spoken-ready greeting when the user says "greet Mum" / "say hi to Mum". */
    fun formatSpokenGreeting(person: String, phrase: String, swahili: Boolean): String {
        val clean = person.trim()
        return if (swahili) {
            "$phrase $clean! Natumai uko salama na una siku njema."
        } else {
            val base = phrase.trim().trimEnd('!', '.')
            when (base.lowercase(Locale.ROOT)) {
                "hi", "hy", "hey", "hello", "helo" -> "Hi $clean! Wishing you a wonderful day."
                "good morning" -> "Good morning $clean! Hope you have a great day ahead."
                "good afternoon" -> "Good afternoon $clean! Hope your day is going smoothly."
                "good evening" -> "Good evening $clean! Hope you're having a relaxing evening."
                "good night" -> "Good night $clean! Sleep well."
                else -> "$base, $clean!"
            }
        }
    }

    /** Fallback message shown only when truly offline or Offline Only mode is selected. */
    fun offlineFallback(context: Context, raw: String): String {
        val name = WakeSettings.wakeName(context)
        val mode = AdrianProfileStore.get(context).aiEngineMode
        return if (mode == "offline") {
            "I'm $name in Offline Only mode, so I can't search the web for “$raw”. I can still handle greetings, math, unit conversions, jokes, time, battery, apps, reminders, and speaking greetings aloud. Switch to Gemini Built-in in Identity & AI anytime!"
        } else {
            "You look offline right now, so I couldn't reach Gemini for “$raw”. I can still help with greetings, math, time, battery, unit conversions, jokes, apps, reminders, and spoken greetings like “say hi to Mum”!"
        }
    }

    private fun batterySummary(context: Context): String = runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        if (pct < 0) "I couldn't read your battery level."
        else "Your battery is at $pct%" + if (charging) " and charging." else "."
    }.getOrDefault("I couldn't read your battery level.")

    private fun convertUnit(value: Double, from: String, to: String): String? {
        fun norm(u: String) = when (u) {
            "km", "kilometer", "kilometers", "kilometre", "kilometres" -> "km"
            "mi", "mile", "miles" -> "mi"
            "kg", "kilogram", "kilograms" -> "kg"
            "lb", "lbs", "pound", "pounds" -> "lb"
            "c", "celsius" -> "c"
            "f", "fahrenheit" -> "f"
            "cm" -> "cm"
            "in", "inches" -> "in"
            "m", "meter", "meters", "metre", "metres" -> "m"
            "ft", "feet" -> "ft"
            else -> u
        }
        val f = norm(from)
        val t = norm(to)
        val result = when ("$f->$t") {
            "km->mi" -> value * 0.621371
            "mi->km" -> value / 0.621371
            "kg->lb" -> value * 2.20462
            "lb->kg" -> value / 2.20462
            "c->f" -> value * 9.0 / 5.0 + 32.0
            "f->c" -> (value - 32.0) * 5.0 / 9.0
            "cm->in" -> value / 2.54
            "in->cm" -> value * 2.54
            "m->ft" -> value * 3.28084
            "ft->m" -> value / 3.28084
            else -> return null
        }
        return "${fmt(value)} $f is about ${fmt(result)} $t."
    }

    private fun tryEvaluateMath(raw: String): String? {
        var s = raw.lowercase(Locale.ROOT)
            .replace(Regex("""^(?:what(?:'s|\s+is)|calculate|solve|compute|eval)\s+"""), "")
            .replace("multiplied by", "*")
            .replace("divided by", "/")
            .replace("times", "*")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace(" x ", " * ")
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("percent of", "%*")
            .replace(" ", "")
        if (s.isEmpty()) return null
        // Must contain at least one digit and an operator so we don't trigger on plain numbers/words
        if (!s.any { it.isDigit() } || !s.any { it in "+-*/^%" }) return null
        if (!s.all { it.isDigit() || it in "+-*/^().%" }) return null

        val value = runCatching {
            // Handle simple "20%*150" pattern
            val pctMatch = Regex("""^(-?\d+(?:\.\d+)?)%\*(-?\d+(?:\.\d+)?)$""").matchEntire(s)
            if (pctMatch != null) {
                (pctMatch.groupValues[1].toDouble() / 100.0) * pctMatch.groupValues[2].toDouble()
            } else {
                MathParser(s).parse()
            }
        }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return "The answer is ${fmt(value)}."
    }

    private fun fmt(v: Double): String {
        val rounded = if (v == kotlin.math.floor(v) && kotlin.math.abs(v) < 1e12) v.toLong().toString()
        else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
        return rounded
    }

    private class MathParser(private val str: String) {
        private var pos = -1
        private var ch = 0

        private fun nextChar() { ch = if (++pos < str.length) str[pos].code else -1 }
        private fun eat(c: Int): Boolean {
            if (ch == c) { nextChar(); return true }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            require(pos >= str.length) { "Unexpected char" }
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*'.code) -> x * parseFactor()
                    eat('/'.code) -> x / parseFactor()
                    eat('%'.code) -> x % parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            if (eat('('.code)) {
                x = parseExpression()
                require(eat(')'.code)) { "Missing )" }
            } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                x = str.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("Unexpected")
            }
            if (eat('^'.code)) x = x.pow(parseFactor())
            return x
        }
    }
}
