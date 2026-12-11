package com.example.assistant

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.data.local.VoiceShortcutEntity
import com.example.service.CapturedMessage
import com.example.service.NotificationInboxRepository
import com.example.system.ActionExecutionResult
import com.example.system.ContactMatch
import com.example.system.DeviceActionExecutor
import com.example.system.DeviceTelemetryProvider
import java.util.Locale

data class AssistantActionData(
    val type: String, // "CALL", "SMS", "TELEMETRY", "CONTROL", "APP"
    val title: String,
    val payload: String
)

sealed interface OfflineCommandResult {
    data class Executed(
        val replyText: String,
        val sourceLabel: String = "OFFLINE",
        val actionData: AssistantActionData? = null,
        val missingPermission: String? = null,
        val pendingSettingsIntent: android.content.Intent? = null,
        val matchedContacts: List<ContactMatch> = emptyList(),
        val unreadMessages: List<CapturedMessage> = emptyList()
    ) : OfflineCommandResult

    data object NotMatched : OfflineCommandResult
}

class OfflineCommandEngine(
    private val context: Context,
    private val telemetryProvider: DeviceTelemetryProvider,
    private val actionExecutor: DeviceActionExecutor
) {

    fun tryExecute(
        rawInput: String,
        directCallPreferred: Boolean,
        shortcuts: List<VoiceShortcutEntity>
    ): OfflineCommandResult {
        val trimmed = stripWakePrefix(rawInput.trim())
        if (trimmed.isBlank()) return OfflineCommandResult.NotMatched
        val lower = trimmed.lowercase(Locale.ROOT)

        // 0. Check user-defined custom offline voice shortcuts first
        shortcuts.firstOrNull { shortcut ->
            lower == shortcut.triggerPhrase.lowercase(Locale.ROOT).trim()
        }?.let { matchedShortcut ->
            if (!matchedShortcut.commandText.equals(trimmed, ignoreCase = true)) {
                return tryExecute(matchedShortcut.commandText, directCallPreferred, emptyList())
            }
        }

        val isNepaliCue = containsNepaliCue(lower)

        // Let general AI questions (why/how/explain/write/etc.) flow to Gemini AI when online
        if (isConversationalAiPrompt(lower)) {
            return OfflineCommandResult.NotMatched
        }

        // Online web & YouTube search voice commands
        if (lower.startsWith("search google for ") ||
            lower.startsWith("google ") ||
            lower.startsWith("search web for ") ||
            lower.startsWith("search for ") ||
            (lower.contains("google ma ") && lower.contains("khoj"))
        ) {
            val query = trimmed
                .replace(Regex("^(search google for|search web for|search for|google)\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("google ma\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*(khoja|khojnus|khoj)$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (query.isNotBlank()) {
                return wrapExecution(actionExecutor.searchWeb(query), "APP", "Google Search", query)
            }
        }

        if ((lower.contains("youtube") && (lower.contains("play ") || lower.contains("search ") || lower.contains("bajau") || lower.contains("khoj")))) {
            val query = trimmed
                .replace(Regex("\\b(on youtube|in youtube|youtube ma|youtube|play|search for|search|bajau|bajaunus|khoja|khoj)\\b", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (query.isNotBlank()) {
                return wrapExecution(actionExecutor.searchYouTube(query), "APP", "YouTube Search", query)
            }
        }

        // 1. Help / Capabilities
        if (lower in listOf("help", "commands", "what can you do") ||
            lower.contains("ke garna sakchau") ||
            lower.contains("k garna sakchau") ||
            lower.contains("sabi feature")
        ) {
            return OfflineCommandResult.Executed(
                replyText = if (isNepaliCue) {
                    "Ma Dark GPT hu. Offline ma pani tapai ko phone call garna ('Sagar lai phone gara'), message padhna ra reply/comment garna ('message padha'), torch balna ('flashlight on'), volume/brightness/silent control garna, app kholna ('YouTube khol'), alarm lagna, ra mobile ko sabi jankari dina sakchu. Online ma Gemini AI bata sabi prasna ko uttar dinchu."
                } else {
                    "I am Dark GPT. Even completely offline, I can call contacts ('Call Mom'), read and reply/comment on messages ('Read messages'), toggle flashlight, adjust volume/brightness/ringer, open any app ('Open YouTube'), set alarms/timers, run math, and report full phone diagnostics. When online, Gemini AI handles deep questions and smart drafting."
                },
                sourceLabel = "OFFLINE"
            )
        }

        // 2. Flashlight / Torch
        if (matchesAny(lower, "flashlight", "torch", "flash light", "batti", "light on", "light off", "टर्च", "फ्ल्यास", "बत्ती")) {
            val turnOff = matchesAny(lower, "off", "banda", "niva", "close", "disable", "stop", "बन्द", "निभाऊ")
            val turnOn = matchesAny(lower, "on", "bal", "khol", "start", "enable", "बाल", "खोल", "अन")
            val target = when {
                turnOff && !turnOn -> false
                turnOn && !turnOff -> true
                else -> !actionExecutor.isTorchEnabled()
            }
            return wrapExecution(
                actionExecutor.setTorch(target),
                actionType = "CONTROL",
                actionTitle = if (target) "Flashlight ON" else "Flashlight OFF",
                actionPayload = if (target) "torch_on" else "torch_off"
            )
        }

        // 3. Phone Calls ("phone gardinea" / "call ...")
        if (isCallCommand(lower)) {
            val targetQuery = extractCallTarget(trimmed, lower)
            if (targetQuery.isBlank()) {
                return OfflineCommandResult.Executed(
                    replyText = if (isNepaliCue) {
                        "Kaslai phone garne? Naam wa number bhannus, jastai 'Ram lai phone gara'."
                    } else {
                        "Who would you like to call? Say a contact name or phone number."
                    },
                    sourceLabel = "DEVICE"
                )
            }

            // Check if raw digits / phone number
            val digitsOnly = targetQuery.replace(Regex("[^+0-9]"), "")
            if (digitsOnly.length >= 3 && digitsOnly.count { it.isDigit() } >= 3) {
                val res = actionExecutor.placeCall(digitsOnly, directCallPreferred)
                return wrapExecution(
                    res,
                    actionType = "CALL",
                    actionTitle = "Call $digitsOnly",
                    actionPayload = digitsOnly
                )
            }

            // Look up contact
            val hasContactsPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasContactsPerm) {
                return OfflineCommandResult.Executed(
                    replyText = "Please grant Contacts permission so Dark GPT can find \"$targetQuery\" and call them.",
                    sourceLabel = "DEVICE",
                    missingPermission = Manifest.permission.READ_CONTACTS
                )
            }

            val matches = actionExecutor.findContact(targetQuery)
            return when {
                matches.isEmpty() -> OfflineCommandResult.Executed(
                    replyText = "No contact found matching \"$targetQuery\". Try saying the full name or phone number.",
                    sourceLabel = "DEVICE"
                )
                matches.size == 1 -> {
                    val contact = matches.first()
                    val res = actionExecutor.placeCall(contact.phoneNumber, directCallPreferred)
                    wrapExecution(
                        res,
                        actionType = "CALL",
                        actionTitle = "Calling ${contact.name}",
                        actionPayload = contact.phoneNumber
                    )
                }
                else -> OfflineCommandResult.Executed(
                    replyText = "Found ${matches.size} contacts for \"$targetQuery\". Tap the one you want to call.",
                    sourceLabel = "DEVICE",
                    matchedContacts = matches
                )
            }
        }

        // 4. Read Messages / Notifications ("massage hearnea")
        if (isReadMessagesCommand(lower)) {
            val accessEnabled = NotificationInboxRepository.isNotificationAccessEnabled(context)
            val msgs = NotificationInboxRepository.messages.value
            if (!accessEnabled) {
                val intent = android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return OfflineCommandResult.Executed(
                    replyText = if (isNepaliCue) {
                        "Message haru padhna Notification Access permission chahincha. Tapai le permission diye pachi SMS, WhatsApp ra aru message haru ma sunauna sakchu."
                    } else {
                        "To read incoming SMS, WhatsApp, and social notifications aloud, enable Notification Access for Dark GPT."
                    },
                    sourceLabel = "DEVICE",
                    pendingSettingsIntent = intent,
                    actionData = AssistantActionData("SMS", "Enable Notification Access", "open_notif_settings")
                )
            }

            if (msgs.isEmpty()) {
                return OfflineCommandResult.Executed(
                    replyText = if (isNepaliCue) {
                        "Ahile kunai naya message aayeko chaina."
                    } else {
                        "You have no new messages or notifications right now."
                    },
                    sourceLabel = "DEVICE"
                )
            }

            val summary = buildString {
                val top = msgs.take(4)
                append("You have ${msgs.size} recent ${if (msgs.size == 1) "message" else "messages"}. ")
                top.forEachIndexed { index, msg ->
                    append("Message ${index + 1} on ${msg.appName} from ${msg.sender}: ${msg.body.take(140)}. ")
                }
            }
            return OfflineCommandResult.Executed(
                replyText = summary.trim(),
                sourceLabel = "DEVICE",
                unreadMessages = msgs.take(5),
                actionData = AssistantActionData("SMS", "${msgs.size} Captured Messages", "view_messages")
            )
        }

        // 5. Reply / Comment / Send Message ("massage comment gardinea" / "send message")
        if (isSendOrCommentCommand(lower)) {
            val extracted = extractMessageAndRecipient(trimmed, lower)
            if (lower.contains("comment") && extracted.recipient.isBlank()) {
                val latest = NotificationInboxRepository.messages.value.firstOrNull { it.canDirectReply }
                val body = extracted.body.ifBlank { "Nice!" }
                if (latest != null) {
                    val sent = NotificationInboxRepository.sendDirectReply(context, latest, body)
                    if (sent) {
                        return OfflineCommandResult.Executed(
                            replyText = "Commented \"$body\" on ${latest.appName} to ${latest.sender}.",
                            sourceLabel = "DEVICE",
                            actionData = AssistantActionData("SMS", "Replied to ${latest.sender}", body)
                        )
                    }
                }
                val res = actionExecutor.shareCommentText(body)
                return wrapExecution(res, "SMS", "Post Comment", body)
            }

            if (extracted.recipient.isNotBlank()) {
                val digits = extracted.recipient.replace(Regex("[^+0-9]"), "")
                val number = if (digits.length >= 3) {
                    digits
                } else {
                    actionExecutor.findContact(extracted.recipient).firstOrNull()?.phoneNumber
                }
                val body = extracted.body
                val res = actionExecutor.composeSms(number, body)
                return wrapExecution(res, "SMS", "Message ${extracted.recipient}", body)
            } else {
                val res = actionExecutor.composeSms(null, extracted.body)
                return wrapExecution(res, "SMS", "Compose Message", extracted.body)
            }
        }

        // 6. Full Mobile Status / Diagnostics ("mobile ko sabi kura haru")
        if (matchesAny(
                lower,
                "phone status",
                "device info",
                "mobile info",
                "system info",
                "all info",
                "everything about my phone",
                "mobile ko sabi",
                "mobile ko jankari",
                "phone ko status",
                "phone ko jankari"
            )
        ) {
            val snap = telemetryProvider.snapshot()
            return OfflineCommandResult.Executed(
                replyText = telemetryProvider.formatSpokenReport(snap, isNepaliCue),
                sourceLabel = "DEVICE",
                actionData = AssistantActionData(
                    type = "TELEMETRY",
                    title = "${snap.deviceModel} • ${snap.batteryPercent}%",
                    payload = "RAM ${String.format(Locale.US, "%.1f", snap.ramUsedGb)}/${String.format(Locale.US, "%.1f", snap.ramTotalGb)} GB • Storage ${String.format(Locale.US, "%.1f", snap.storageUsedGb)}/${String.format(Locale.US, "%.1f", snap.storageTotalGb)} GB"
                )
            )
        }

        // 7. Battery / RAM / Storage / Time / Date quick checks
        if (matchesAny(lower, "battery", "charge", "charging")) {
            val snap = telemetryProvider.snapshot()
            val state = if (snap.isCharging) "charging" else "not charging"
            return OfflineCommandResult.Executed(
                replyText = if (isNepaliCue) {
                    "Battery ahile ${snap.batteryPercent} percent cha ra phone $state cha."
                } else {
                    "Battery is at ${snap.batteryPercent}%, currently $state at ${snap.batteryTempCelsius}°C."
                },
                sourceLabel = "DEVICE",
                actionData = AssistantActionData("TELEMETRY", "Battery ${snap.batteryPercent}%", state)
            )
        }

        if (matchesAny(lower, "storage", "space", "memory", "ram")) {
            val snap = telemetryProvider.snapshot()
            return OfflineCommandResult.Executed(
                replyText = "RAM used: ${String.format(Locale.US, "%.1f", snap.ramUsedGb)} of ${String.format(Locale.US, "%.1f", snap.ramTotalGb)} GB. Storage used: ${String.format(Locale.US, "%.1f", snap.storageUsedGb)} of ${String.format(Locale.US, "%.1f", snap.storageTotalGb)} GB.",
                sourceLabel = "DEVICE",
                actionData = AssistantActionData("TELEMETRY", "Memory & Storage", "${snap.ramUsedGb.toInt()}/${snap.ramTotalGb.toInt()}GB RAM")
            )
        }

        if (matchesAny(lower, "what time", "time is it", "samaya", "kati bajyo", "time kati")) {
            val snap = telemetryProvider.snapshot()
            return OfflineCommandResult.Executed(
                replyText = if (isNepaliCue) {
                    "Ahile samaya ${snap.currentTimeFormatted} bhayo."
                } else {
                    "It is ${snap.currentTimeFormatted}."
                },
                sourceLabel = "OFFLINE"
            )
        }

        if (matchesAny(lower, "what date", "today's date", "date k ho", "aaja k gate", "today date")) {
            val snap = telemetryProvider.snapshot()
            return OfflineCommandResult.Executed(
                replyText = "Today is ${snap.currentDateFormatted}.",
                sourceLabel = "OFFLINE"
            )
        }

        // 8. Volume Controls
        if (matchesAny(lower, "volume", "sound", "awaj", "aawaj", "mute", "unmute")) {
            val numMatch = Regex("(\\d{1,3})\\s*%?").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val res = when {
                numMatch != null -> actionExecutor.setVolumePercent(numMatch)
                matchesAny(lower, "mute", "zero", "banda") -> actionExecutor.setVolumePercent(0)
                matchesAny(lower, "max", "full", "100") -> actionExecutor.setVolumePercent(100)
                matchesAny(lower, "up", "increase", "badha", "high", "louder") ->
                    actionExecutor.adjustVolume(AudioManager.ADJUST_RAISE)
                matchesAny(lower, "down", "decrease", "ghata", "low", "quieter") ->
                    actionExecutor.adjustVolume(AudioManager.ADJUST_LOWER)
                else -> actionExecutor.openSystemPanelOrSettings("volume")
            }
            return wrapExecution(res, "CONTROL", "Volume Control", lower)
        }

        // 9. Ringer Mode
        if (matchesAny(lower, "silent mode", "mute phone", "vibrate mode", "ring mode", "normal mode", "chup")) {
            val mode = when {
                matchesAny(lower, "silent", "chup") -> AudioManager.RINGER_MODE_SILENT
                matchesAny(lower, "vibrate") -> AudioManager.RINGER_MODE_VIBRATE
                else -> AudioManager.RINGER_MODE_NORMAL
            }
            return wrapExecution(actionExecutor.setRingerMode(mode), "CONTROL", "Ringer Mode", lower)
        }

        // 10. Brightness Controls
        if (matchesAny(lower, "brightness", "ujyalo", "dim screen")) {
            val numMatch = Regex("(\\d{1,3})\\s*%?").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val res = when {
                numMatch != null -> actionExecutor.adjustBrightness(targetPercent = numMatch)
                matchesAny(lower, "max", "full") -> actionExecutor.adjustBrightness(targetPercent = 100)
                matchesAny(lower, "min", "low", "dim") -> actionExecutor.adjustBrightness(targetPercent = 15)
                matchesAny(lower, "up", "increase", "badha") -> actionExecutor.adjustBrightness(deltaPercent = 25)
                matchesAny(lower, "down", "decrease", "ghata") -> actionExecutor.adjustBrightness(deltaPercent = -25)
                else -> actionExecutor.openSystemPanelOrSettings("display")
            }
            return wrapExecution(res, "CONTROL", "Screen Brightness", lower)
        }

        // 11. Connectivity / Settings Panels (Wi-Fi, Bluetooth, Internet, Location, Airplane)
        if (matchesAny(lower, "wifi", "wi-fi", "internet", "mobile data", "bluetooth", "location", "gps", "airplane", "settings")) {
            val target = when {
                lower.contains("wifi") || lower.contains("wi-fi") -> "wifi"
                lower.contains("internet") || lower.contains("data") -> "internet"
                lower.contains("bluetooth") -> "bluetooth"
                lower.contains("location") || lower.contains("gps") -> "location"
                lower.contains("airplane") -> "airplane"
                else -> "settings"
            }
            return wrapExecution(
                actionExecutor.openSystemPanelOrSettings(target),
                "CONTROL",
                "Open ${target.replaceFirstChar { it.uppercase() }}",
                target
            )
        }

        // 12. Media Playback Controls
        if (matchesAny(lower, "pause music", "play music", "resume music", "next song", "next track", "previous song", "geet rok", "geet bajau")) {
            val key = when {
                matchesAny(lower, "next", "skip") -> KeyEvent.KEYCODE_MEDIA_NEXT
                matchesAny(lower, "previous", "back") -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            }
            return wrapExecution(actionExecutor.dispatchMediaKey(key, lower), "CONTROL", "Media Control", lower)
        }

        // 13. Alarm & Timer
        if (lower.contains("alarm")) {
            val timeMatch = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(lower)
            var hour = timeMatch?.groupValues?.get(1)?.toIntOrNull() ?: 7
            val minute = timeMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0
            val amPm = timeMatch?.groupValues?.get(3).orEmpty()
            if (amPm == "pm" && hour < 12) hour += 12
            if (amPm == "am" && hour == 12) hour = 0
            return wrapExecution(
                actionExecutor.setAlarm(hour, minute, "Dark GPT Alarm"),
                "CONTROL",
                String.format(Locale.US, "Alarm %02d:%02d", hour, minute),
                "$hour:$minute"
            )
        }

        if (lower.contains("timer")) {
            val num = Regex("(\\d+)").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 5
            val seconds = if (lower.contains("second")) num else num * 60
            return wrapExecution(
                actionExecutor.setTimer(seconds, "Dark GPT Timer"),
                "CONTROL",
                "Timer ${seconds}s",
                seconds.toString()
            )
        }

        // 14. Camera
        if (matchesAny(lower, "take photo", "take a picture", "open camera", "camera khol", "photo khich")) {
            return wrapExecution(actionExecutor.openCamera(), "APP", "Camera", "camera")
        }

        // 15. Open Any Installed App ("open youtube", "youtube khol")
        if (lower.startsWith("open ") || lower.startsWith("launch ") || lower.endsWith(" khol") || lower.endsWith(" kholnus")) {
            val appName = trimmed
                .replace(Regex("^(open|launch)\\s+", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+(kholnus|khol)$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (appName.isNotBlank()) {
                return wrapExecution(actionExecutor.launchAppByName(appName), "APP", "Open $appName", appName)
            }
        }

        // 16. Offline Math Calculator
        val mathResult = tryEvaluateMath(lower)
        if (mathResult != null) {
            return OfflineCommandResult.Executed(
                replyText = "The answer is $mathResult.",
                sourceLabel = "OFFLINE"
            )
        }

        return OfflineCommandResult.NotMatched
    }

    private fun wrapExecution(
        res: ActionExecutionResult,
        actionType: String,
        actionTitle: String,
        actionPayload: String
    ): OfflineCommandResult.Executed {
        return when (res) {
            is ActionExecutionResult.Success -> OfflineCommandResult.Executed(
                replyText = res.message,
                sourceLabel = "DEVICE",
                actionData = AssistantActionData(actionType, actionTitle, actionPayload)
            )
            is ActionExecutionResult.NeedsPermission -> OfflineCommandResult.Executed(
                replyText = res.rationale,
                sourceLabel = "DEVICE",
                missingPermission = res.permission
            )
            is ActionExecutionResult.NeedsSpecialSettings -> OfflineCommandResult.Executed(
                replyText = res.message,
                sourceLabel = "DEVICE",
                pendingSettingsIntent = res.intent
            )
            is ActionExecutionResult.Failure -> OfflineCommandResult.Executed(
                replyText = res.message,
                sourceLabel = "DEVICE"
            )
        }
    }

    private fun stripWakePrefix(text: String): String {
        return text
            .replace(Regex("^(hey dark gpt|ok dark gpt|dark gpt|hey siri|suno|sunnus)[,\\s]+", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun containsNepaliCue(lower: String): Boolean {
        return listOf(
            "gara", "khol", "padha", "bhana", "cha", "bhayo", "kati", "deu", "bal", "pathau", "lai",
            "गर", "खोल", "पढ", "भन", "छ", "भयो", "कति", "देऊ", "बाल", "पठाउ", "लाई"
        ).any { lower.contains(it) }
    }

    private fun isConversationalAiPrompt(lower: String): Boolean {
        if (matchesAny(lower, "what time", "time is it", "what date", "today's date", "what can you do")) {
            return false
        }
        return lower.startsWith("why ") ||
            lower.startsWith("how ") ||
            lower.startsWith("explain ") ||
            lower.startsWith("describe ") ||
            lower.startsWith("write ") ||
            lower.startsWith("tell me about ") ||
            lower.startsWith("who is ") ||
            lower.startsWith("who was ") ||
            lower.startsWith("what are ") ||
            lower.startsWith("summarize ") ||
            lower.startsWith("translate ") ||
            lower.contains("kina ") ||
            lower.contains("kasari ") ||
            lower.contains("किन ") ||
            lower.contains("कसरी ")
    }

    private fun matchesAny(text: String, vararg tokens: String): Boolean =
        tokens.any { text.contains(it) }

    private fun isCallCommand(lower: String): Boolean {
        return lower.startsWith("call ") ||
            lower.startsWith("dial ") ||
            lower.startsWith("phone ") ||
            lower.contains("lai phone") ||
            lower.contains("lai call") ||
            lower.contains("phone gara") ||
            lower.contains("call gara") ||
            lower.contains("फोन गर") ||
            lower.contains("कल गर")
    }

    private fun extractCallTarget(original: String, lower: String): String {
        val cleaned = original
            .replace(Regex("\\b(call|dial|phone|gara|garnus|lagau|lagaunus|lai|please|hey|dark gpt)\\b", RegexOption.IGNORE_CASE), " ")
            .replace("फोन", " ")
            .replace("कल", " ")
            .replace("गर", " ")
            .replace("लाई", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned
    }

    private fun isReadMessagesCommand(lower: String): Boolean {
        return matchesAny(
            lower,
            "read message",
            "read my message",
            "read notifications",
            "check message",
            "new message",
            "message padha",
            "message sunau",
            "message her",
            "naya message",
            "kati message",
            "म्यासेज पढ",
            "म्यासेज सुनाउ",
            "नयाँ म्यासेज"
        )
    }

    private fun isSendOrCommentCommand(lower: String): Boolean {
        return lower.startsWith("send message") ||
            lower.startsWith("text ") ||
            lower.startsWith("sms ") ||
            lower.startsWith("reply ") ||
            lower.startsWith("comment ") ||
            lower.contains("message pathau") ||
            lower.contains("comment gara") ||
            lower.contains("म्यासेज पठाउ") ||
            lower.contains("कमेन्ट गर")
    }

    private data class ParsedMessage(val recipient: String, val body: String)

    private fun extractMessageAndRecipient(original: String, lower: String): ParsedMessage {
        // Pattern: "send message to Mom saying I am coming"
        val englishPattern = Regex(
            "(?:send message to|text|sms)\\s+(.+?)\\s+(?:saying|that|:)\\s+(.+)",
            RegexOption.IGNORE_CASE
        )
        englishPattern.find(original)?.let { m ->
            return ParsedMessage(m.groupValues[1].trim(), m.groupValues[2].trim())
        }

        // Pattern: "Ram lai message pathau hello"
        val nepaliPattern = Regex(
            "(.+?)\\s+lai\\s+(?:message|sms)\\s+(?:pathau|gara)\\s*(.*)",
            RegexOption.IGNORE_CASE
        )
        nepaliPattern.find(original)?.let { m ->
            return ParsedMessage(m.groupValues[1].trim(), m.groupValues[2].trim())
        }

        val cleaned = original
            .replace(Regex("^(send message|text|sms|reply|comment|message pathau|comment gara)\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        return ParsedMessage("", cleaned)
    }

    private fun tryEvaluateMath(lower: String): String? {
        val normalized = lower
            .replace("what is", "")
            .replace("calculate", "")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("times", "*")
            .replace("multiplied by", "*")
            .replace("x", "*")
            .replace("divided by", "/")
            .trim()
        val match = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/])\\s*(-?\\d+(?:\\.\\d+)?)$").find(normalized)
            ?: return null
        val a = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDoubleOrNull() ?: return null
        val res = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else return "undefined (division by zero)"
            else -> return null
        }
        return if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale.US, "%.2f", res)
    }
}
