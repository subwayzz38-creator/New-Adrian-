package com.adrian.assistant.core

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.documentfile.provider.DocumentFile
import com.adrian.assistant.AdrianAccessibilityService
import com.adrian.assistant.AdrianDocument
import com.adrian.assistant.FileSearch
import com.adrian.assistant.MainActivity
import com.adrian.assistant.actions.ContactLookup
import com.adrian.assistant.actions.ContactMatch
import com.adrian.assistant.actions.WhatsAppActions
import com.adrian.assistant.commands.AdrianCommand
import com.adrian.assistant.commands.CommandParser
import com.adrian.assistant.data.AdrianDatabase
import com.adrian.assistant.screen.ScreenCaptureService
import com.adrian.assistant.screen.ScreenOcr
import com.adrian.assistant.screen.ScreenPrivacy
import com.adrian.assistant.screen.ScreenShare
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Executes commands. Everything opens automatically; the only questions ADRIAN asks are
 * (1) which contact, when several have similar names, and (2) a safety confirmation before
 * sending a reply or a message that looks like it contains a PIN / OTP.
 * The user always presses Send / Call / Pay themselves.
 */
class AdrianBrain private constructor(private val app: Context) {
    companion object {
        @Volatile private var instance: AdrianBrain? = null
        fun get(context: Context): AdrianBrain = instance ?: synchronized(this) {
            instance ?: AdrianBrain(context.applicationContext).also { instance = it }
        }
    }

    private val prefs = app.getSharedPreferences("adrian_preferences", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var indexing = false
    private var queuedSearch: String? = null
    private var awaitingDictationContact: String? = null
    private var awaitingDictationPkg: String? = null
    private var awaitingDictationMatch: ContactMatch? = null

    init {
        AdrianVoice.init(app)
        AdrianHub.mode = prefs.getString("mode", "Normal") ?: "Normal"
        AdrianHub.assistantName = WakeSettings.wakeName(app)
    }

    // ───────────────────────── entry points ─────────────────────────

    /** Listen once, then run what was said (optionally prefixed, e.g. "open "). */
    fun listen(prefix: String = "", onFinished: () -> Unit = {}) {
        AdrianVoice.listenOnce(app) { text ->
            if (!text.isNullOrBlank()) handle(prefix + text)
            onFinished()
        }
    }

    /** Like [listen] but tells the caller whether anything was heard (used for wake-word statistics). */
    fun listenReporting(prefix: String = "", onFinished: (heard: Boolean) -> Unit) {
        AdrianVoice.listenOnce(app) { text ->
            val heard = !text.isNullOrBlank()
            if (heard) handle(prefix + text)
            onFinished(heard)
        }
    }

    fun handle(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        AdrianHub.addChat(true, text)
        AdrianHub.lastAiError = null
        val lower = text.lowercase(Locale.getDefault())
        val memory = AdrianMemoryStore.get(app)
        val profile = AdrianProfileStore.get(app)
        val botName = WakeSettings.wakeName(app)
        AdrianHub.assistantName = botName

        val nameMatch = Regex("""^(?:my name is|call me|jina langu ni|niite)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)
        if (nameMatch != null) {
            val chosen = nameMatch.groupValues[1].trim().trimEnd('.', '!', '?')
            if (chosen.isNotBlank() && chosen.length <= 60) {
                profile.displayName = chosen
                reply("Nice to meet you, $chosen! I'll remember to call you $chosen.")
            } else reply("Please give me a shorter name to use.")
            return
        }
        if (lower in setOf("what is my name", "what's my name", "who am i", "jina langu ni nani")) {
            reply(if (profile.displayName.isBlank()) "You haven't told me your name yet. Say “call me” followed by your name, or set it in Identity & AI." else "You asked me to call you ${profile.displayName}.")
            return
        }
        if (lower in setOf("forget my name", "clear my profile", "sahau jina langu")) {
            profile.displayName = ""
            reply("I've cleared your saved name from $botName.")
            return
        }
        if (lower == "memory on" || lower == "enable memory") { memory.enabled = true; reply("Memory is enabled. I will only save items when you ask me to remember them."); return }
        if (lower == "memory off" || lower == "disable memory") { memory.enabled = false; reply("Memory is off. Your saved items stay until you delete them."); return }
        if (lower == "what do you remember" || lower == "show my memories") { reply(if (!memory.enabled) "Memory is currently off. You can enable it in AI & Modes → Memory." else memory.all().takeLast(20).joinToString("\n").ifBlank { "I don't have any saved memories yet." }); return }
        if (lower in setOf("clear all memories", "forget all memories", "delete all memories")) {
            memory.clear()
            reply("Your saved memories have been cleared from this phone.")
            return
        }
        if (lower.startsWith("remember that ") || lower.startsWith("remember ")) {
            val item = text.substringAfter("remember", "").trim().removePrefix("that ").trim()
            reply(if (memory.remember(item)) "I'll remember that." else if (!memory.enabled) "Memory is off. Enable it in AI & Modes → Memory before saving information." else "I couldn't save that item.")
            return
        }

        if (handleExtras(text)) return

        // Handle 2-step WhatsApp dictation (e.g. after "open WhatsApp, text Mum" -> user says "hi mum")
        val waitingFor = awaitingDictationContact
        if (waitingFor != null) {
            val parsedCheck = CommandParser.parse(text)
            if (parsedCheck is AdrianCommand.Cancel) {
                awaitingDictationContact = null
                awaitingDictationPkg = null
                awaitingDictationMatch = null
                AdrianAccessibilityService.clearPending()
                reply("Okay, cancelled the message to $waitingFor.")
                return
            }
            val pkg = awaitingDictationPkg
            val match = awaitingDictationMatch
            awaitingDictationContact = null
            awaitingDictationPkg = null
            awaitingDictationMatch = null
            if (pkg != null) {
                draftAndConfirmWhatsApp(pkg, waitingFor, match, text, confirmedSensitive = false)
            } else {
                whatsAppMessage(waitingFor, text, false)
            }
            return
        }

        // Handle explicit device & spoken-greeting commands BEFORE generic chat fallback
        val cmd = CommandParser.parse(text)
        if (cmd !is AdrianCommand.Confirm && cmd !is AdrianCommand.Cancel) AdrianHub.updatePending(null)
        AdrianHub.updateChoice(null)
        when (cmd) {
            AdrianCommand.Confirm -> confirmPending()
            AdrianCommand.Cancel -> {
                AdrianHub.updatePending(null)
                awaitingDictationContact = null
                awaitingDictationPkg = null
                awaitingDictationMatch = null
                AdrianAccessibilityService.clearPending()
                reply("Okay, cancelled.")
            }
            AdrianCommand.AnalyzePhone -> {
                AdrianHub.screen = "insights"
                val report = DeviceAnalyzer.analyze(app)
                reply("Phone analysis: " + DeviceAnalyzer.formatBriefSummary(report))
                bringAppToFront()
            }
            AdrianCommand.ShowSteps -> {
                AdrianHub.screen = "insights"
                val s = StepTracker.get(app).snapshot()
                if (!s.sensorAvailable) {
                    reply("This device doesn't have a hardware step sensor, so I can't count live steps here. I opened Phone Insights for battery, storage, RAM, and network.")
                } else if (!s.permissionGranted) {
                    reply("Allow Activity Recognition in Phone Insights so I can count your steps and walking distance.")
                } else {
                    reply("Today you've walked ${s.todaySteps} steps — about ${String.format(Locale.US, "%.2f", s.distanceKm)} kilometers and roughly ${s.calories} calories.")
                }
                bringAppToFront()
            }
            AdrianCommand.ShowThemes -> {
                AdrianHub.screen = "theme"
                reply("Opened Theme and Outlook settings.")
                bringAppToFront()
            }
            AdrianCommand.OpenSettings -> {
                AdrianHub.screen = "more"
                reply("Opened Settings.")
                bringAppToFront()
            }
            is AdrianCommand.GreetPerson -> {
                val spoken = OfflineBrain.formatSpokenGreeting(cmd.name, cmd.phrase, cmd.swahili)
                reply(spoken)
            }
            AdrianCommand.SimToolkit -> openSimToolkit()
            is AdrianCommand.SetMode -> setMode(cmd.mode)
            is AdrianCommand.FindFile -> findFiles(cmd.query)
            is AdrianCommand.WhatsAppOpenAndDictate -> startWhatsAppDictation(cmd.contact)
            is AdrianCommand.WhatsAppMessage -> whatsAppMessage(cmd.contact, cmd.text, false)
            is AdrianCommand.WhatsAppChat -> whatsAppChat(cmd.name, cmd.group)
            is AdrianCommand.CallContact -> callContact(cmd.name)
            is AdrianCommand.DialNumber -> dial(cmd.number, cmd.number)
            is AdrianCommand.SmsMessage -> sms(cmd.contact, cmd.text, false)
            is AdrianCommand.Reply -> replyToNotification(cmd.text, cmd.to, false)
            AdrianCommand.ReadMessages -> readMessages(true)
            AdrianCommand.ReadNotifications -> readMessages(false)
            AdrianCommand.ListApps -> {
                AdrianHub.screen = "apps"
                reply("Here are your apps.")
                bringAppToFront()
            }
            is AdrianCommand.Flashlight -> reply(QuickControls.setTorch(app, cmd.on))
            is AdrianCommand.Wifi -> {
                startSafe(QuickControls.wifiIntent(), "the Wi-Fi panel")
                reply("Android doesn't let apps flip Wi-Fi directly, so I opened the Wi-Fi panel. Tap the switch.")
            }
            is AdrianCommand.Dnd -> dnd(cmd.on)
            is AdrianCommand.Volume -> reply(QuickControls.volume(app, cmd.action, cmd.percent))
            is AdrianCommand.OpenApp -> openApp(cmd.name)
            is AdrianCommand.Unknown -> {
                val localReply = OfflineBrain.respond(app, cmd.raw)
                if (localReply != null) {
                    reply(localReply)
                } else {
                    askCloudOrFallback(cmd.raw)
                }
            }
        }
    }

    /** Routes open-ended prompts to Built-in Gemini AI (streaming), Custom HTTPS API, or Offline fallback. */
    fun askCloudOrFallback(prompt: String) {
        val profile = AdrianProfileStore.get(app)
        when (profile.aiEngineMode) {
            "offline" -> reply(OfflineBrain.offlineFallback(app, prompt))
            "custom" -> {
                if (HybridAiEngine.configured(app)) {
                    AdrianHub.aiThinking = true
                    AdrianHub.updateStatus("Thinking…")
                    HybridAiEngine.ask(app, prompt, AdrianHub.chat.toList().dropLast(1)) { answer ->
                        AdrianHub.aiThinking = false
                        AdrianHub.updateStatus("Ready")
                        if (answer.isNullOrBlank()) {
                            val msg = "Custom AI didn't respond. Check your endpoint, key, and internet connection."
                            AdrianHub.lastAiError = msg
                            AdrianHub.addChat(false, msg)
                        } else {
                            reply(answer)
                        }
                    }
                } else {
                    val msg = "Custom HTTPS API isn't configured yet. Add a key in Identity & AI, or switch to Gemini Built-in."
                    AdrianHub.lastAiError = msg
                    reply(msg)
                }
            }
            else -> {
                // Default: Built-in Gemini AI via Firebase AI Logic (no API key needed)
                if (!GeminiAiEngine.isNetworkAvailable(app)) {
                    reply(OfflineBrain.offlineFallback(app, prompt))
                    return
                }
                val historySnapshot = AdrianHub.chat.toList().dropLast(1)
                val streamId = AdrianHub.beginAssistantStream()
                AdrianHub.updateStatus("Thinking…")
                GeminiAiEngine.streamChat(
                    context = app,
                    prompt = prompt,
                    history = historySnapshot,
                    onDelta = { partial ->
                        AdrianHub.updateStreamMessage(streamId, partial, stillStreaming = true)
                    },
                    onComplete = { full ->
                        AdrianHub.updateStreamMessage(streamId, full, stillStreaming = false)
                        AdrianHub.updateStatus("Ready")
                        if (profile.speakReplies) {
                            // Keep TTS pleasant by speaking the concise/clean version
                            AdrianVoice.speak(app, cleanForSpeech(full))
                        }
                    },
                    onError = { errorMsg ->
                        AdrianHub.removeStreamPlaceholder(streamId)
                        AdrianHub.lastAiError = errorMsg
                        AdrianHub.updateStatus("AI error")
                        AdrianHub.addChat(false, "I couldn't reach Gemini right now: $errorMsg")
                    }
                )
            }
        }
    }

    private fun cleanForSpeech(raw: String): String =
        raw.replace(Regex("""[*_`#]+"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(650)

    // ───────────────────────── quick capture, brief, screen ─────────────────────────

    private val addTask = Regex("""^(?:add (?:a )?task|new task|task|add to my tasks?|todo|to-do)[:,]?\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val addNote = Regex("""^(?:take a note|make a note|add a note|new note|note)[:,]?\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val brief = Regex("""^(?:brief me|daily brief|morning brief|my brief|what(?:'s| is) my day|what are my tasks|my tasks|show my tasks)$""", RegexOption.IGNORE_CASE)
    private val screenAsk = Regex("""^(?:what(?:'s| is) on (?:my )?screen|read (?:my |the )?screen|explain (?:this|my|the) screen|look at (?:my |the )?screen|screen understanding)$""", RegexOption.IGNORE_CASE)

    private fun handleExtras(text: String): Boolean {
        val store = AdrianWorkspaceStore.get(app)
        val clean = text.trimEnd('.', '!', '?')
        addTask.find(text)?.let {
            store.add(it.groupValues[1])
            reply("Added to your tasks: ${it.groupValues[1].trim()}.")
            return true
        }
        addNote.find(text)?.let {
            store.addNote("", it.groupValues[1])
            reply("Note saved.")
            return true
        }
        if (brief.matches(clean)) { dailyBrief(); return true }
        if (screenAsk.matches(clean)) { askAboutScreen(); return true }
        return false
    }

    private fun dailyBrief() {
        val open = AdrianWorkspaceStore.get(app).tasks().filterNot { it.done }
        val user = AdrianProfileStore.get(app).displayName.trim()
        val now = System.currentTimeMillis()
        val upcomingReminders = AdrianReminderStore.get(app).all().count { it.triggerAt > now }
        val hideBalance = prefs.getBoolean("volt_hide_balance", false)
        val balance = VoltStore.get(app).latestBalance()
        val parts = mutableListOf<String>()
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val salutation = when (hour) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
        parts += if (user.isNotBlank()) "$salutation, $user." else "$salutation."
        parts += if (open.isEmpty()) "You have no open tasks."
        else "You have ${open.size} open task${if (open.size == 1) "" else "s"}: " + open.take(4).joinToString(", ") { it.title } + "."
        if (upcomingReminders > 0) parts += "You have $upcomingReminders upcoming reminder${if (upcomingReminders == 1) "" else "s"}."
        if (!hideBalance && balance != null) parts += "Latest VOLT balance is KSh ${String.format(Locale.US, "%,.2f", balance)}."
        parts += "Mode is ${AdrianHub.mode}."
        parts += "Say read notifications to hear alerts."
        reply(parts.joinToString(" "))
    }

    /** Voice / floating-tile entry for Release 7.2 screen understanding. Capture needs live consent, never silent. */
    fun askAboutScreen() {
        if (!ScreenShare.sharing) {
            AdrianHub.screen = "screen_ai"
            reply("Screen sharing is off. I opened ${WakeSettings.wakeName(app)} so you can start it with your permission.")
            bringAppToFront()
            return
        }
        reply("Reading your screen now.")
        val service = ScreenCaptureService.instance
        if (service == null) { reply("Screen sharing isn't ready. Start it again."); return }
        service.captureNow { bmp ->
            if (bmp == null) { reply("I couldn't capture the screen. Try again."); return@captureNow }
            ScreenOcr.recognize(bmp) { raw ->
                val text = raw.orEmpty()
                ScreenShare.setCapture(bmp, text)
                val safe = ScreenPrivacy.redact(text)
                if (safe.isBlank()) { reply("I didn't find any readable text on the screen."); return@recognize }
                reply("I read ${text.length} characters. It begins: " + safe.take(220).replace("\n", " "))
                val aiMode = AdrianProfileStore.get(app).aiEngineMode
                val canAskAi = (aiMode == "gemini" && GeminiAiEngine.isNetworkAvailable(app)) ||
                    (aiMode == "custom" && HybridAiEngine.configured(app))
                if (canAskAi) {
                    val dest = if (aiMode == "gemini") "built-in Gemini AI" else HybridAiEngine.endpointHost(app)
                    val warn = if (ScreenPrivacy.looksSensitive(text)) "This screen may contain codes or private details; they are masked. " else ""
                    AdrianHub.updatePending(PendingStep("${warn}Send the masked text to $dest for an explanation?", "Explain") {
                        askCloudOrFallback("Explain what is on this phone screen briefly and suggest the next step. Screen text:\n$safe")
                    })
                }
            }
        }
    }

    fun reply(text: String) {
        AdrianHub.addChat(false, text)
        if (AdrianProfileStore.get(app).speakReplies) {
            AdrianVoice.speak(app, cleanForSpeech(text))
        }
    }

    fun speakOnly(text: String) { AdrianVoice.speak(app, cleanForSpeech(text)) }

    private fun confirmPending() {
        val p = AdrianHub.pending
        AdrianHub.updatePending(null)
        if (p == null) reply("There's nothing waiting for confirmation.") else p.run()
    }

    fun confirmFromUi() = confirmPending()
    fun cancelFromUi() { AdrianHub.updatePending(null); AdrianHub.addChat(false, "Cancelled.") }

    private fun startSafe(intent: Intent, what: String): Boolean = try {
        app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        reply("I couldn't open $what.")
        false
    }

    private fun bringAppToFront() {
        startSafe(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), "ADRIAN")
    }

    // ───────────────────────── apps & SIM Toolkit ─────────────────────────

    fun loadApps(): List<Pair<String, String>> {
        val pm = app.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase(Locale.getDefault()) }
    }

    fun launchPackage(pkg: String, label: String) {
        val intent = app.packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) { reply("I couldn't open $label. It may have been removed or disabled."); return }
        reply("Opening $label")
        startSafe(intent, label)
    }

    private fun openApp(name: String) {
        val t = name.lowercase(Locale.getDefault()).trim()
        val apps = loadApps()
        val match = apps.firstOrNull { it.second.equals(t, ignoreCase = true) }
            ?: apps.filter { it.second.lowercase(Locale.getDefault()).startsWith(t) }.minByOrNull { it.second.length }
            ?: apps.filter { it.second.lowercase(Locale.getDefault()).contains(t) }.minByOrNull { it.second.length }
        when {
            match != null -> launchPackage(match.first, match.second)
            t == "settings" || t == "phone settings" || t == "system settings" -> {
                reply("Opening settings")
                startSafe(Intent(Settings.ACTION_SETTINGS), "settings")
            }
            else -> reply("I couldn't find an app called $name.")
        }
    }

    private fun openSimToolkit() {
        val apps = loadApps()
        val known = listOf("com.android.stk", "com.android.stk2")
        val pkg = known.firstOrNull { app.packageManager.getLaunchIntentForPackage(it) != null }
            ?: apps.firstOrNull { (_, label) ->
                val l = label.lowercase(Locale.getDefault())
                l.contains("sim toolkit") || l.contains("sim tool kit") || l == "stk" || l.contains("m-pesa") || l.contains("mpesa")
            }?.first
        if (pkg == null) {
            reply("I couldn't find a SIM Toolkit app on this phone. Look under your phone's SIM card settings.")
            return
        }
        val label = apps.firstOrNull { it.first == pkg }?.second ?: "SIM Toolkit"
        val intent = app.packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) { reply("I couldn't open $label."); return }
        reply("Opening $label. You choose the option and enter your PIN yourself.")
        startSafe(intent, label)
    }

    // ───────────────────────── contacts ─────────────────────────

    private fun withMatches(name: String, onResult: (List<ContactMatch>) -> Unit) {
        scope.launch {
            val matches = withContext(Dispatchers.IO) { ContactLookup.find(app, name) }
            onResult(matches)
        }
    }

    /** One match → straight through. Several similar names → ask which one. */
    private fun pickContact(name: String, matches: List<ContactMatch>, onPicked: (ContactMatch) -> Unit) {
        if (matches.size == 1) { onPicked(matches[0]); return }
        val shown = matches.take(8)
        reply("I found ${matches.size} contacts like $name. Which one?")
        AdrianHub.updateChoice(ChoiceRequest("Which “$name”?", shown.map { "${it.name} · ${it.number}" }) { i -> onPicked(shown[i]) })
    }

    private fun needContacts(forWhat: String): Boolean {
        if (ContactLookup.hasPermission(app)) return false
        reply("Allow Contacts in More, Privacy and Security, so I can $forWhat.")
        return true
    }

    // ───────────────────────── WhatsApp ─────────────────────────

    private fun startWhatsAppDictation(name: String) {
        val pkg = WhatsAppActions.installedPackage(app.packageManager)
        if (pkg == null) { reply("WhatsApp is not installed on this phone."); return }
        if (!ContactLookup.hasPermission(app)) {
            awaitingDictationContact = name
            awaitingDictationPkg = pkg
            awaitingDictationMatch = null
            if (AdrianAccessibilityService.isEnabled(app)) {
                AdrianAccessibilityService.request(name, null)
                WhatsAppActions.homeIntent(app.packageManager, pkg)?.let { startSafe(it, "WhatsApp") }
            } else {
                WhatsAppActions.homeIntent(app.packageManager, pkg)?.let { startSafe(it, "WhatsApp") }
            }
            reply("Opening WhatsApp for $name. What would you like me to say?")
            return
        }
        withMatches(name) { matches ->
            if (matches.isEmpty()) {
                awaitingDictationContact = name
                awaitingDictationPkg = pkg
                awaitingDictationMatch = null
                if (AdrianAccessibilityService.isEnabled(app)) {
                    AdrianAccessibilityService.request(name, null)
                }
                WhatsAppActions.homeIntent(app.packageManager, pkg)?.let { startSafe(it, "WhatsApp") }
                reply("Opening WhatsApp for $name. What would you like me to say?")
            } else {
                pickContact(name, matches) { c ->
                    awaitingDictationContact = c.name
                    awaitingDictationPkg = pkg
                    awaitingDictationMatch = c
                    val number = ContactLookup.toWhatsAppNumber(app, c.number)
                    if (number != null) {
                        startSafe(WhatsAppActions.chatIntent(pkg, number, null), "WhatsApp")
                    } else if (AdrianAccessibilityService.isEnabled(app)) {
                        AdrianAccessibilityService.request(c.name, null)
                        WhatsAppActions.homeIntent(app.packageManager, pkg)?.let { startSafe(it, "WhatsApp") }
                    }
                    reply("Opened ${c.name}'s chat on WhatsApp. What would you like me to say?")
                }
            }
        }
    }

    private fun draftAndConfirmWhatsApp(
        pkg: String,
        contactLabel: String,
        match: ContactMatch?,
        text: String,
        confirmedSensitive: Boolean
    ) {
        if (!confirmedSensitive && SafetyGuard.looksSensitiveOutgoing(text)) {
            warnThen("Careful: that message looks like it contains a PIN, OTP or card number. Never share these.") {
                draftAndConfirmWhatsApp(pkg, contactLabel, match, text, true)
            }
            return
        }
        val canAutoSend = AdrianAccessibilityService.isEnabled(app)
        val number = match?.let { ContactLookup.toWhatsAppNumber(app, it.number) }
        if (number != null) {
            startSafe(WhatsAppActions.chatIntent(pkg, number, text), "WhatsApp")
        } else if (canAutoSend) {
            AdrianAccessibilityService.request(contactLabel, text)
            WhatsAppActions.homeIntent(app.packageManager, pkg)?.let { startSafe(it, "WhatsApp") }
        } else {
            startSafe(WhatsAppActions.shareTextIntent(pkg, text), "WhatsApp")
        }

        if (canAutoSend) {
            val prompt = "I typed “$text” for $contactLabel. Should I send it? Say yes to send, or cancel."
            AdrianHub.updatePending(PendingStep(prompt, "Yes, Send") {
                if (number != null) {
                    startSafe(WhatsAppActions.chatIntent(pkg, number, text), "WhatsApp")
                } else {
                    WhatsAppActions.homeIntent(app.packageManager, pkg)?.let { startSafe(it, "WhatsApp") }
                }
                AdrianAccessibilityService.triggerSend(expectedText = text) { sent ->
                    if (sent) reply("Sent your message to $contactLabel!")
                    else reply("I couldn't tap Send automatically. Please tap Send in WhatsApp.")
                }
            })
            reply(prompt)
        } else {
            reply("WhatsApp is open on $contactLabel with “$text” typed in. Tap Send — or turn on WhatsApp Navigation in Settings → Voice & Automation so I can send after you say yes.")
        }
    }

    private fun whatsAppMessage(name: String, text: String, confirmed: Boolean) {
        val pkg = WhatsAppActions.installedPackage(app.packageManager)
        if (pkg == null) { reply("WhatsApp is not installed on this phone."); return }
        if (!confirmed && SafetyGuard.looksSensitiveOutgoing(text)) {
            warnThen("Careful: that message looks like it contains a PIN, OTP or card number. Never share these.") {
                whatsAppMessage(name, text, true)
            }
            return
        }
        if (!ContactLookup.hasPermission(app)) {
            draftAndConfirmWhatsApp(pkg, name, null, text, confirmedSensitive = true)
            return
        }
        withMatches(name) { matches ->
            if (matches.isEmpty()) draftAndConfirmWhatsApp(pkg, name, null, text, confirmedSensitive = true)
            else pickContact(name, matches) { c -> draftAndConfirmWhatsApp(pkg, c.name, c, text, confirmedSensitive = true) }
        }
    }

    private fun openWhatsAppChat(pkg: String, c: ContactMatch, text: String?) {
        val number = ContactLookup.toWhatsAppNumber(app, c.number)
        if (number == null) { reply("I couldn't turn ${c.name}'s number into an international number."); return }
        if (startSafe(WhatsAppActions.chatIntent(pkg, number, text), "WhatsApp")) {
            reply(if (text != null) "WhatsApp is open on ${c.name} with your message typed in." else "Opening your chat with ${c.name}.")
        }
    }

    private fun messageWithoutContact(pkg: String, name: String, text: String) {
        val hint = if (ContactLookup.hasPermission(app)) "" else " Allow Contacts in More to find people by name."
        if (AdrianAccessibilityService.isEnabled(app)) {
            AdrianAccessibilityService.request(name, text)
            WhatsAppActions.homeIntent(app.packageManager, pkg)?.let { startSafe(it, "WhatsApp") }
            reply("Searching WhatsApp for $name. Your message will be typed in; you press Send.$hint")
        } else {
            if (startSafe(WhatsAppActions.shareTextIntent(pkg, text), "WhatsApp")) {
                reply("I couldn't find $name in your contacts, so I opened WhatsApp's chat picker with your message. Pick $name and press Send.$hint")
            }
        }
    }

    private fun whatsAppChat(name: String, group: Boolean) {
        val pkg = WhatsAppActions.installedPackage(app.packageManager)
        if (pkg == null) { reply("WhatsApp is not installed on this phone."); return }
        if (group || !ContactLookup.hasPermission(app)) { navigateInWhatsApp(pkg, name); return }
        withMatches(name) { matches ->
            if (matches.isEmpty()) navigateInWhatsApp(pkg, name)
            else pickContact(name, matches) { c -> openWhatsAppChat(pkg, c, null) }
        }
    }

    private fun navigateInWhatsApp(pkg: String, name: String) {
        if (AdrianAccessibilityService.isEnabled(app)) {
            AdrianAccessibilityService.request(name, null)
            WhatsAppActions.homeIntent(app.packageManager, pkg)?.let { startSafe(it, "WhatsApp") }
            reply("Looking for $name in WhatsApp.")
        } else {
            WhatsAppActions.homeIntent(app.packageManager, pkg)?.let { startSafe(it, "WhatsApp") }
            reply("I opened WhatsApp. To search chats and groups by name, turn on WhatsApp navigation in More, Voice and Language.")
        }
    }

    // ───────────────────────── call & SMS ─────────────────────────

    private fun callContact(name: String) {
        if (needContacts("find $name")) return
        withMatches(name) { matches ->
            if (matches.isEmpty()) reply("I couldn't find $name in your contacts.")
            else pickContact(name, matches) { c -> dial(c.name, c.number) }
        }
    }

    private fun dial(label: String, number: String) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
        if (startSafe(intent, "the dialer")) reply("The dialer is ready for $label. If your phone has more than one SIM, choose the preferred SIM in the dialer prompt, then confirm the call.")
    }

    private fun sms(name: String, text: String?, confirmed: Boolean) {
        if (!confirmed && text != null && SafetyGuard.looksSensitiveOutgoing(text)) {
            warnThen("Careful: that SMS looks like it contains a PIN, OTP or card number. Never share these.") { sms(name, text, true) }
            return
        }
        if (needContacts("find $name")) return
        withMatches(name) { matches ->
            if (matches.isEmpty()) reply("I couldn't find $name in your contacts.")
            else pickContact(name, matches) { c ->
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(c.number)))
                if (text != null) intent.putExtra("sms_body", text)
                if (startSafe(intent, "your messages app")) {
                    reply(if (text != null) "Your SMS to ${c.name} is typed in. Press Send." else "Opening messages for ${c.name}.")
                }
            }
        }
    }

    // ───────────────────────── notifications: read & reply ─────────────────────────

    private fun readMessages(whatsAppOnly: Boolean) {
        scope.launch {
            val dao = AdrianDatabase.get(app).notificationDao()
            val rows = withContext(Dispatchers.IO) {
                if (whatsAppOnly) dao.recentFor(listOf("com.whatsapp", "com.whatsapp.w4b"), 3) else dao.recent(4)
            }
            if (rows.isEmpty()) {
                reply(if (whatsAppOnly) "I have no saved WhatsApp messages yet." else "You have no saved notifications.")
                return@launch
            }
            val spoken = rows.joinToString(" ") { r ->
                when {
                    r.message == SafetyGuard.REDACTED -> "${r.appName} sent a security code. I won't read it aloud."
                    whatsAppOnly -> "${r.sender} says ${r.message.take(140)}."
                    else -> "${r.appName}: ${r.sender}. ${r.message.take(100)}."
                }
            }
            reply(spoken)
        }
    }

    private fun replyToNotification(text: String, to: String?, confirmed: Boolean) {
        val target = if (to != null) ReplyStore.find(to) else ReplyStore.latest()
        if (target == null) {
            reply(if (to != null) "I have no recent message from $to to reply to." else "I have no recent message to reply to. Make sure notification access is on.")
            return
        }
        val sensitive = SafetyGuard.looksSensitiveOutgoing(text)
        val warning = if (sensitive) "Careful: that reply looks like it contains a PIN, OTP or card number. " else ""
        val prompt = "${warning}Reply to ${target.sender}: “$text”. Say send it to confirm, or cancel."
        AdrianHub.updatePending(PendingStep(prompt, "Send") {
            if (ReplyStore.send(app, target, text)) reply("Sent your reply to ${target.sender}.")
            else reply("I couldn't send that reply. Open the chat instead.")
        })
        reply(prompt)
    }

    private fun warnThen(warning: String, proceed: () -> Unit) {
        val prompt = "$warning Say send anyway to continue, or cancel."
        AdrianHub.updatePending(PendingStep(prompt, "Send anyway", proceed))
        reply(prompt)
    }

    // ───────────────────────── quick toggles & modes ─────────────────────────

    private fun dnd(on: Boolean?) {
        if (!QuickControls.hasDndAccess(app)) {
            startSafe(QuickControls.dndAccessIntent(), "Do Not Disturb access")
            reply("I need Do Not Disturb access first. Turn it on for ADRIAN, then ask again.")
            return
        }
        val target = on ?: !QuickControls.isDndOn(app)
        QuickControls.setDnd(app, if (target) "priority" else "off")
        reply(if (target) "Do Not Disturb on, priority only." else "Do Not Disturb off.")
    }

    fun setMode(mode: String) {
        AdrianHub.mode = mode
        prefs.edit().putString("mode", mode).apply()
        reply(QuickControls.applyMode(app, mode))
    }

    // ───────────────────────── files ─────────────────────────

    fun roots(): Set<String> = prefs.getStringSet("file_roots", emptySet()) ?: emptySet()

    fun addRoot(uri: Uri) {
        prefs.edit().putStringSet("file_roots", roots() + uri.toString()).apply()
    }

    fun findFiles(query: String) {
        if (roots().isEmpty()) {
            AdrianHub.folderQuery = query.ifBlank { null }
            reply("Choose the folder you want me to search. I will only access that folder.")
            startSafe(Intent(app, MainActivity::class.java).setAction(MainActivity.ACTION_PICK_FOLDER)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), "ADRIAN")
            return
        }
        if (query.isBlank()) { reply("What file should I look for? Say find, then part of the name."); return }
        if (indexing) { queuedSearch = query; reply("Still reading your files. One moment."); return }
        runFileSearch(query)
    }

    fun runFileSearch(query: String) {
        val hits = FileSearch.search(AdrianHub.documents, query)
        when {
            hits.isEmpty() -> reply("I couldn't find a file matching $query in your chosen folders.")
            hits.size == 1 -> { reply("Found ${hits[0].name}. Choose the app to open it with."); openDocument(hits[0]) }
            else -> {
                reply("I found ${hits.size} files matching $query. Choose one.")
                val shown = hits.take(10)
                AdrianHub.updateChoice(ChoiceRequest("Files matching “$query”", shown.map { it.name }) { i -> openDocument(shown[i]) })
            }
        }
    }

    fun openDocument(doc: AdrianDocument) {
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(doc.uri, doc.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(view, "Open ${doc.name} with").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("", doc.uri)
        }
        startSafe(chooser, doc.name)
    }

    fun reindexFiles(announce: Boolean, thenSearch: String? = null) {
        val roots = roots()
        if (roots.isEmpty()) return
        indexing = true
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                roots.flatMap { runCatching { scan(Uri.parse(it)) }.getOrDefault(emptyList()) }
            }
            AdrianHub.documents = found.sortedBy { it.name.lowercase(Locale.getDefault()) }
            indexing = false
            if (announce) reply("I indexed ${found.size} files.")
            val q = queuedSearch ?: thenSearch
            queuedSearch = null
            if (!q.isNullOrBlank()) runFileSearch(q)
        }
    }

    private fun scan(treeUri: Uri): List<AdrianDocument> {
        val root = DocumentFile.fromTreeUri(app, treeUri) ?: return emptyList()
        val found = mutableListOf<AdrianDocument>()
        fun visit(folder: DocumentFile, depth: Int) {
            if (depth > 8 || found.size >= 3000) return
            folder.listFiles().forEach { file ->
                if (file.isDirectory) visit(file, depth + 1)
                else if (file.isFile) found += AdrianDocument(file.name ?: "Unnamed file", file.uri, file.type ?: "*/*")
            }
        }
        visit(root, 0)
        return found
    }

    private fun localFallback(raw: String): String =
        "I heard “$raw”. My offline assistant can open apps, find files, manage reminders, read supported notifications, control available phone settings and run routines. For open-ended AI conversations, add a cloud AI key in AI Intelligence → Hybrid AI Setup."

}
