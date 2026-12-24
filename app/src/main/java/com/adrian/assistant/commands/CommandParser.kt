package com.adrian.assistant.commands

/** Turns a spoken/typed sentence into a structured command. Pure Kotlin, no Android dependencies. */
sealed class AdrianCommand {
    data class OpenApp(val name: String) : AdrianCommand()
    data class FindFile(val query: String) : AdrianCommand()
    data class GreetPerson(val name: String, val phrase: String, val swahili: Boolean = false) : AdrianCommand()
    data class WhatsAppOpenAndDictate(val contact: String) : AdrianCommand()
    data class WhatsAppMessage(val contact: String, val text: String) : AdrianCommand()
    data class WhatsAppChat(val name: String, val group: Boolean) : AdrianCommand()
    data class CallContact(val name: String) : AdrianCommand()
    data class DialNumber(val number: String) : AdrianCommand()
    data class SmsMessage(val contact: String, val text: String?) : AdrianCommand()
    data class Reply(val text: String, val to: String?) : AdrianCommand()
    data class Flashlight(val on: Boolean?) : AdrianCommand()
    data class Wifi(val on: Boolean?) : AdrianCommand()
    data class Dnd(val on: Boolean?) : AdrianCommand()
    data class Volume(val action: String, val percent: Int?) : AdrianCommand()
    data class SetMode(val mode: String) : AdrianCommand()
    object AnalyzePhone : AdrianCommand()
    object ShowSteps : AdrianCommand()
    object ShowThemes : AdrianCommand()
    object OpenSettings : AdrianCommand()
    object SimToolkit : AdrianCommand()
    object ReadMessages : AdrianCommand()
    object ReadNotifications : AdrianCommand()
    object ListApps : AdrianCommand()
    object Confirm : AdrianCommand()
    object Cancel : AdrianCommand()
    data class Unknown(val raw: String) : AdrianCommand()
}

object CommandParser {
    private val opts = setOf(RegexOption.IGNORE_CASE)
    private const val PREFIX = """(?:(?:in|on)\s+whatsapp[,\s]+)?"""
    private val fillerWords = setOf("my", "the", "a", "an", "file", "files", "document", "documents", "called", "named", "for", "folder")

    private val confirm = Regex("""^(?:yes[,\s]*)?(?:send it|send anyway|send|confirm|go ahead|do it|yes|yeah|yep|sure|okay|ok|please send|ndio|tuma)$""", opts)
    private val cancel = Regex("""^(?:cancel|no|nope|don'?t send|never ?mind|forget it|discard|stop|hapana)$""", opts)
    private val sim = Regex("""\b(sim\s?tool\s?kit|simtoolkit|stk|m[\s-]?pesa|send money|make a payment|transact|pay a bill|pay bill)\b""", opts)
    private val mode = Regex("""^(?:please\s+)?(?:switch to |activate |turn on |start |enable |go to |set )?(?:the\s+)?(study|sleep|work|normal)\s+mode$""", opts)

    // Insights / Phone analysis / Steps / Themes / Settings
    private val analyzePhone = Regex("""^(?:analy[sz]e(?:\s+my)?\s+phone|phone\s+(?:analysis|diagnostics|health|stats|status|report|insights)|device\s+(?:status|info|health)|check\s+(?:my\s+)?(?:storage|ram|memory|phone))$""", opts)
    private val stepsCmd = Regex("""^(?:how\s+many\s+steps|my\s+steps|step\s+count|steps\s+today|walking\s+distance|how\s+far\s+(?:did|have)\s+i\s+walk(?:ed)?|fitness|activity|hatua)$""", opts)
    private val themeCmd = Regex("""^(?:change\s+(?:the\s+)?theme|themes?|appearance|outlook|dark\s+mode|light\s+mode|change\s+look|customize\s+look)$""", opts)
    private val settingsCmd = Regex("""^(?:open\s+)?settings$""", opts)

    // Multi-step WhatsApp dictation: "open whatsapp, text mum" or "text mum" / "message mum" (no body yet)
    private val waOpenThenText = Regex(
        """^(?:open\s+whatsapp[\s,]+(?:and\s+)?(?:text|message|dm|chat|msg|write\s+to)\s+(.+)|(?:whatsapp|text|message|msg)\s+([a-zA-Z0-9][a-zA-Z0-9' .-]{0,24}))$""",
        opts
    )
    private val chatGroup = Regex("""^(?:go to|open|find|search for|search|show)\s+(?:the\s+)?(?:whatsapp\s+)?(chat|group|conversation)\s+(?:with\s+|called\s+|named\s+|for\s+)?(.+)$""", opts)
    private val chatSuffix = Regex("""^(?:go to|open)\s+(.+?)\s+(?:in|on)\s+whatsapp$""", opts)

    // Spoken greetings (checked BEFORE WhatsApp/sayToName so "say hi to mum" speaks aloud!)
    private val greetVerb = Regex("""^(?:please\s+)?(?:greet|great|wave to|welcome)\s+(.+)$""", opts)
    private val sayGreetingTo = Regex(
        """^(?:please\s+)?(?:say|tell|give)\s+(hi|hy|hey|hello|helo|howdy|greetings|good\s+morning|good\s+afternoon|good\s+evening|good\s+night|habari|mambo|niaje|sasa|hujambo|salama|shikamoo|happy\s+birthday|congrats|congratulations|thank\s+you|thanks|asante)\s+(?:to\s+)?(.+)$""",
        opts
    )
    private val greetSwahili = Regex("""^(?:tafadhali\s+)?(?:salimia|msalimie|wasalimie|mwambie\s+habari)\s+(.+)$""", opts)

    private val smsBody = Regex("""^(?:send\s+(?:an?\s+)?)?(?:sms|text message)\s+(?:to\s+)?(.+?)\s+(?:saying|that says|that|say|:)\s+(.+)$""", opts)
    private val smsOnly = Regex("""^(?:send\s+(?:an?\s+)?)?(?:sms|text message)\s+(?:to\s+)?(.+)$""", opts)
    private val waFullOpen = Regex("""^open\s+whatsapp[\s,]+(?:and\s+)?(?:text|message|whatsapp|send(?:\s+a\s+message)?\s+to)\s+(.+?)\s+(?:saying|that says|that|say|:)\s+(.+)$""", opts)
    private val sendTo = Regex(PREFIX + """(?:send|write|compose)\s+(?:a\s+)?(?:whatsapp\s+)?(?:message|text)\s+to\s+(.+?)\s+(?:saying|that says|that|say)\s+(.+)$""", opts)
    private val explicitWaSaying = Regex("""^(?:(?:in|on)\s+whatsapp[,\s]+)?(?:whatsapp|text|message)\s+(.+?)\s+(?:saying|to say|that says|that|say)\s+(.+)$""", opts)
    private val explicitTellSaying = Regex(PREFIX + """tell\s+(.+?)\s+(?:saying|to say|that says|that)\s+(.+)$""", opts)
    private val sendTextTo = Regex(PREFIX + """(?:send|text|write|type)\s+(.+)\s+to\s+(.+)$""", opts)
    private val waSayTo = Regex("""^(?:in|on)\s+whatsapp[,\s]+say\s+(.+)\s+to\s+(.+)$""", opts)
    private val explicitMsgShort = Regex(PREFIX + """(?:text|message|whatsapp)\s+(\S+)\s+(.+)$""", opts)

    private val call = Regex("""^(?:call|phone|ring|dial)\s+(.+)$""", opts)
    private val numberLike = Regex("""^[+\d][\d\s\-()#*]{4,}$""")
    private val replyTo = Regex("""^reply\s+to\s+(.+?)\s+(?:saying|with|that says|that|say)\s+(.+)$""", opts)
    private val replyPlain = Regex("""^reply\s+(?:with\s+|saying\s+|say\s+)?(.+)$""", opts)
    private val readMsgs = Regex("""^(?:read|check)\s+(?:my\s+|the\s+)?(?:new\s+|latest\s+|unread\s+)?(?:whatsapp(?:\s+messages?)?|messages?)$""", opts)
    private val flash = Regex("""\b(flash ?light|torch)\b""", opts)
    private val wifi = Regex("""\bwi[\s-]?fi\b""", opts)
    private val dnd = Regex("""\b(do not disturb|don'?t disturb|dnd|silent mode|quiet mode)\b""", opts)
    private val offWord = Regex("""\b(off|disable|stop|kill|deactivate)\b""", opts)
    private val onWord = Regex("""\b(on|enable|start|activate)\b""", opts)
    private val volSet = Regex("""\bvolume\s+(?:to\s+|at\s+)?(\d{1,3})\s*(?:%|percent)?""", opts)
    private val volMax = Regex("""^(?:max(?:imum)?|full)\s+volume$|^volume\s+(?:max|full)$""", opts)
    private val volMute = Regex("""^(un)?mute(?:\s+(?:the\s+)?(?:phone|volume|sound))?$""", opts)
    private val volDir = Regex("""^(?:turn\s+|put\s+)?(?:the\s+)?(?:volume|sound)\s+(up|down)$""", opts)
    private val volVerb = Regex("""^(?:turn\s+)?(increase|raise|lower|decrease|reduce)\s+(?:the\s+)?volume$""", opts)
    private val anyFileWord = Regex("""^(?:open|find|search)\s+(?:a\s+|my\s+)?(?:documents?|files?)$""", opts)
    private val find = Regex("""^(?:find|search(?:\s+for)?|look\s+for|locate)\s+(.+)$""", opts)
    private val open = Regex("""^(?:open|launch|start)\s+(.+)$""", opts)

    private val swahiliGreetings = setOf("habari", "mambo", "niaje", "sasa", "hujambo", "salama", "shikamoo", "asante")

    private fun onOff(t: String): Boolean? = when {
        offWord.containsMatchIn(t) -> false
        onWord.containsMatchIn(t) -> true
        else -> null
    }

    fun parse(raw: String): AdrianCommand {
        val text = raw.trim().trimEnd('.', '!', '?', ',').trim()
        if (text.isEmpty()) return AdrianCommand.Unknown(raw)
        val lower = text.lowercase()
        val mentionsWhatsapp = lower.contains("whatsapp") || lower.contains("sms") || lower.contains("text ") || lower.contains("message ")

        if (confirm.matches(text)) return AdrianCommand.Confirm
        if (cancel.matches(text)) return AdrianCommand.Cancel
        if (analyzePhone.matches(text)) return AdrianCommand.AnalyzePhone
        if (stepsCmd.matches(text)) return AdrianCommand.ShowSteps
        if (themeCmd.matches(text)) return AdrianCommand.ShowThemes
        if (settingsCmd.matches(text)) return AdrianCommand.OpenSettings
        if (sim.containsMatchIn(text)) return AdrianCommand.SimToolkit
        mode.find(text)?.let { return AdrianCommand.SetMode(it.groupValues[1].replaceFirstChar { c -> c.uppercase() }) }

        // "open whatsapp, text mum saying hi mum"
        waFullOpen.find(text)?.let {
            return AdrianCommand.WhatsAppMessage(cleanName(it.groupValues[1]), it.groupValues[2].trim())
        }

        chatGroup.find(text)?.let {
            return AdrianCommand.WhatsAppChat(cleanName(it.groupValues[2]), it.groupValues[1].equals("group", true))
        }
        chatSuffix.find(text)?.let {
            val name = it.groupValues[1]
            return AdrianCommand.WhatsAppChat(cleanName(name), name.contains("group", true))
        }

        // Check spoken greetings FIRST unless user explicitly asked to send on WhatsApp/SMS
        if (!mentionsWhatsapp) {
            greetSwahili.find(text)?.let {
                val target = cleanGreetingName(it.groupValues[1])
                if (target.isNotBlank()) return AdrianCommand.GreetPerson(target, "Habari", swahili = true)
            }
            greetVerb.find(text)?.let {
                val target = cleanGreetingName(it.groupValues[1])
                if (target.isNotBlank()) return AdrianCommand.GreetPerson(target, "Hi", swahili = false)
            }
            sayGreetingTo.find(text)?.let {
                val phraseRaw = it.groupValues[1].trim()
                val target = cleanGreetingName(it.groupValues[2])
                if (target.isNotBlank()) {
                    val normalizedPhrase = if (phraseRaw.equals("hy", true) || phraseRaw.equals("hi", true)) "Hi"
                    else phraseRaw.replaceFirstChar { c -> c.uppercase() }
                    return AdrianCommand.GreetPerson(
                        name = target,
                        phrase = normalizedPhrase,
                        swahili = phraseRaw.lowercase() in swahiliGreetings
                    )
                }
            }
        }

        smsBody.find(text)?.let { return AdrianCommand.SmsMessage(cleanName(it.groupValues[1]), it.groupValues[2].trim()) }
        smsOnly.find(text)?.let { return AdrianCommand.SmsMessage(cleanName(it.groupValues[1]), null) }

        sendTo.find(text)?.let { return AdrianCommand.WhatsAppMessage(cleanName(it.groupValues[1]), it.groupValues[2].trim()) }
        explicitWaSaying.find(text)?.let { return AdrianCommand.WhatsAppMessage(cleanName(it.groupValues[1]), it.groupValues[2].trim()) }
        explicitTellSaying.find(text)?.let { return AdrianCommand.WhatsAppMessage(cleanName(it.groupValues[1]), it.groupValues[2].trim()) }
        waSayTo.find(text)?.let { return AdrianCommand.WhatsAppMessage(cleanName(it.groupValues[2]), it.groupValues[1].trim()) }
        sendTextTo.find(text)?.let { return AdrianCommand.WhatsAppMessage(cleanName(it.groupValues[2]), it.groupValues[1].trim()) }

        // "open whatsapp, text mum" OR "text mum" (two-step dictation — no message body yet!)
        waOpenThenText.find(text)?.let { m ->
            val target = (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()
            if (target.isNotBlank() && !target.contains(" ") || m.groupValues[1].isNotBlank()) {
                return AdrianCommand.WhatsAppOpenAndDictate(cleanName(target))
            }
        }

        explicitMsgShort.find(text)?.let { return AdrianCommand.WhatsAppMessage(cleanName(it.groupValues[1]), it.groupValues[2].trim()) }

        call.find(text)?.let {
            val target = it.groupValues[1].trim()
            return if (numberLike.matches(target)) AdrianCommand.DialNumber(target.replace(Regex("[\\s\\-()]"), ""))
            else AdrianCommand.CallContact(cleanName(target))
        }

        replyTo.find(text)?.let { return AdrianCommand.Reply(it.groupValues[2].trim(), cleanName(it.groupValues[1])) }
        replyPlain.find(text)?.let { return AdrianCommand.Reply(it.groupValues[1].trim(), null) }

        if (readMsgs.matches(text)) return AdrianCommand.ReadMessages
        if (lower.contains("read notifications") || lower.contains("notification summary") || lower.contains("read my notifications")) return AdrianCommand.ReadNotifications
        if (lower.contains("list apps") || lower.contains("show apps") || lower.contains("which apps")) return AdrianCommand.ListApps

        parseVolume(lower)?.let { return it }
        if (flash.containsMatchIn(text)) return AdrianCommand.Flashlight(onOff(lower))
        if (wifi.containsMatchIn(text)) return AdrianCommand.Wifi(onOff(lower))
        if (dnd.containsMatchIn(text)) return AdrianCommand.Dnd(onOff(lower))

        if (anyFileWord.matches(text)) return AdrianCommand.FindFile("")
        find.find(text)?.let { return AdrianCommand.FindFile(cleanQuery(it.groupValues[1])) }

        open.find(text)?.let {
            val name = it.groupValues[1].trim().removeSuffix(" app").removeSuffix(" application").trim()
            if (name.isNotEmpty()) return AdrianCommand.OpenApp(name)
        }
        return AdrianCommand.Unknown(raw)
    }

    private fun parseVolume(l: String): AdrianCommand? {
        volSet.find(l)?.let { return AdrianCommand.Volume("set", it.groupValues[1].toInt().coerceIn(0, 100)) }
        if (volMax.matches(l)) return AdrianCommand.Volume("max", null)
        volMute.find(l)?.let { return AdrianCommand.Volume(if (it.groupValues[1].isNotEmpty()) "unmute" else "mute", null) }
        volDir.find(l)?.let { return AdrianCommand.Volume(it.groupValues[1], null) }
        volVerb.find(l)?.let {
            val up = it.groupValues[1] == "increase" || it.groupValues[1] == "raise"
            return AdrianCommand.Volume(if (up) "up" else "down", null)
        }
        if (l == "louder" || l == "turn it up") return AdrianCommand.Volume("up", null)
        if (l == "quieter" || l == "turn it down") return AdrianCommand.Volume("down", null)
        return null
    }

    private fun cleanName(s: String): String =
        s.trim().removePrefix("the ").removeSuffix(" group").removeSuffix(" chat").trim()

    private fun cleanGreetingName(s: String): String =
        s.trim()
            .removePrefix("my ")
            .removePrefix("the ")
            .removeSuffix(" for me")
            .removeSuffix(" please")
            .trim()
            .split(Regex("\\s+"))
            .joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } }

    private fun cleanQuery(s: String): String =
        s.split(Regex("\\s+")).filter { it.lowercase() !in fillerWords }.joinToString(" ").trim()
}
