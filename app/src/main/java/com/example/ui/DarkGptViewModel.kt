package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.assistant.GeminiAssistantClient
import com.example.assistant.OfflineCommandEngine
import com.example.assistant.OfflineCommandResult
import com.example.data.local.AssistantDatabase
import com.example.data.local.AssistantPreferences
import com.example.data.local.AssistantSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.local.VoiceGenderOption
import com.example.data.local.VoiceLocaleOption
import com.example.data.local.VoiceShortcutEntity
import com.example.service.CapturedMessage
import com.example.service.NotificationInboxRepository
import com.example.system.ActionExecutionResult
import com.example.system.ContactMatch
import com.example.system.DeviceActionExecutor
import com.example.system.DeviceTelemetry
import com.example.system.DeviceTelemetryProvider
import com.example.system.InstalledAppInfo
import com.example.system.NetworkMonitor
import com.example.voice.VoiceEngine
import com.example.voice.VoiceState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "DarkGptViewModel"

class DarkGptViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val database = AssistantDatabase.getInstance(appContext)
    private val chatDao = database.chatMessageDao()
    private val shortcutDao = database.voiceShortcutDao()
    private val preferences = AssistantPreferences(appContext)
    private val networkMonitor = NetworkMonitor(appContext)
    private val telemetryProvider = DeviceTelemetryProvider(appContext)
    private val actionExecutor = DeviceActionExecutor(appContext, telemetryProvider)
    private val offlineEngine = OfflineCommandEngine(appContext, telemetryProvider, actionExecutor)
    private val geminiClient = GeminiAssistantClient()
    private val voiceEngine = VoiceEngine(appContext)

    val messages: StateFlow<List<ChatMessageEntity>> = chatDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortcuts: StateFlow<List<VoiceShortcutEntity>> = shortcutDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AssistantSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantSettings())

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val capturedNotifications: StateFlow<List<CapturedMessage>> = NotificationInboxRepository.messages
    val isListenerConnected: StateFlow<Boolean> = NotificationInboxRepository.isListenerConnected

    val voiceState: StateFlow<VoiceState> = voiceEngine.voiceState
    val rmsLevel: StateFlow<Float> = voiceEngine.rmsLevel
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val voiceError: StateFlow<String?> = voiceEngine.voiceError

    private val _telemetry = MutableStateFlow(telemetryProvider.snapshot())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _torchEnabled = MutableStateFlow(false)
    val torchEnabled: StateFlow<Boolean> = _torchEnabled.asStateFlow()

    private val _isNotificationAccessEnabled = MutableStateFlow(
        NotificationInboxRepository.isNotificationAccessEnabled(appContext)
    )
    val isNotificationAccessEnabled: StateFlow<Boolean> = _isNotificationAccessEnabled.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _contactChoices = MutableStateFlow<List<ContactMatch>>(emptyList())
    val contactChoices: StateFlow<List<ContactMatch>> = _contactChoices.asStateFlow()

    private val _pendingPermission = MutableStateFlow<String?>(null)
    val pendingPermission: StateFlow<String?> = _pendingPermission.asStateFlow()

    private val _pendingSettingsIntent = MutableStateFlow<Intent?>(null)
    val pendingSettingsIntent: StateFlow<Intent?> = _pendingSettingsIntent.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _isDraftingReply = MutableStateFlow(false)
    val isDraftingReply: StateFlow<Boolean> = _isDraftingReply.asStateFlow()

    private val _draftedReply = MutableStateFlow<String?>(null)
    val draftedReply: StateFlow<String?> = _draftedReply.asStateFlow()

    init {
        refreshSystemState()
        viewModelScope.launch {
            settings.collectLatest { s ->
                voiceEngine.setLocale(s.voiceLocale)
                voiceEngine.setVoiceGender(s.voiceGender)
            }
        }
    }

    fun refreshSystemState() {
        viewModelScope.launch(Dispatchers.IO) {
            val snap = telemetryProvider.snapshot()
            val apps = telemetryProvider.getInstalledLauncherApps()
            val notifEnabled = NotificationInboxRepository.isNotificationAccessEnabled(appContext)
            withContext(Dispatchers.Main) {
                _telemetry.value = snap
                _installedApps.value = apps
                _isNotificationAccessEnabled.value = notifEnabled
                _torchEnabled.value = actionExecutor.isTorchEnabled()
            }
        }
    }

    fun onOrbTapped() {
        when (voiceState.value) {
            VoiceState.LISTENING -> voiceEngine.stopListening()
            VoiceState.SPEAKING -> voiceEngine.stopSpeaking()
            VoiceState.PROCESSING -> Unit
            VoiceState.IDLE -> startVoiceListening()
        }
    }

    fun startVoiceListening() {
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            _pendingPermission.value = Manifest.permission.RECORD_AUDIO
            return
        }
        val preferOffline = !networkMonitor.isCurrentlyOnline() || settings.value.offlineOnlyMode
        voiceEngine.startListening(preferOffline = preferOffline) { transcript ->
            submitCommand(transcript)
        }
    }

    fun consumePendingPermission() {
        _pendingPermission.value = null
    }

    fun consumePendingSettingsIntent() {
        _pendingSettingsIntent.value = null
    }

    fun clearVoiceError() {
        voiceEngine.clearError()
    }

    fun clearAiError() {
        _aiError.value = null
    }

    fun clearStatusToast() {
        _statusToast.value = null
    }

    fun dismissContactChoices() {
        _contactChoices.value = emptyList()
    }

    fun clearDraftedReply() {
        _draftedReply.value = null
    }

    fun submitCommand(input: String) {
        val text = input.trim()
        if (text.isBlank()) {
            voiceEngine.setIdle()
            return
        }
        _aiError.value = null
        _contactChoices.value = emptyList()

        viewModelScope.launch {
            val currentSettings = settings.value
            chatDao.insert(
                ChatMessageEntity(
                    isUser = true,
                    text = text,
                    sourceLabel = "USER"
                )
            )

            val savedShortcuts = shortcutDao.getAllOnce()
            val offlineResult = offlineEngine.tryExecute(
                rawInput = text,
                directCallPreferred = currentSettings.directCallEnabled,
                shortcuts = savedShortcuts
            )

            if (offlineResult is OfflineCommandResult.Executed) {
                _torchEnabled.value = actionExecutor.isTorchEnabled()
                refreshSystemState()

                if (offlineResult.matchedContacts.isNotEmpty()) {
                    _contactChoices.value = offlineResult.matchedContacts
                }
                if (offlineResult.missingPermission != null) {
                    _pendingPermission.value = offlineResult.missingPermission
                }
                if (offlineResult.pendingSettingsIntent != null) {
                    _pendingSettingsIntent.value = offlineResult.pendingSettingsIntent
                }

                chatDao.insert(
                    ChatMessageEntity(
                        isUser = false,
                        text = offlineResult.replyText,
                        sourceLabel = offlineResult.sourceLabel,
                        actionType = offlineResult.actionData?.type,
                        actionTitle = offlineResult.actionData?.title,
                        actionPayload = offlineResult.actionData?.payload
                    )
                )
                voiceEngine.setIdle()
                if (currentSettings.ttsEnabled) {
                    voiceEngine.speak(offlineResult.replyText)
                }
                return@launch
            }

            // Not a deterministic offline command -> route to Gemini AI if online & allowed
            val canUseOnline = networkMonitor.isCurrentlyOnline() && !currentSettings.offlineOnlyMode
            if (!canUseOnline) {
                val offlineMsg = if (currentSettings.offlineOnlyMode) {
                    "Offline Mode is locked. Try device commands like 'Call Mom', 'Read messages', 'Flashlight on', 'Phone status', 'Volume up', 'Open Settings', or math like '45 * 12'."
                } else {
                    "You are currently offline. Dark GPT's local engine can still call contacts, read notifications, toggle flashlight, adjust volume/brightness, open apps, set alarms, and check full phone status."
                }
                chatDao.insert(
                    ChatMessageEntity(
                        isUser = false,
                        text = offlineMsg,
                        sourceLabel = "OFFLINE"
                    )
                )
                voiceEngine.setIdle()
                if (currentSettings.ttsEnabled) {
                    voiceEngine.speak(offlineMsg)
                }
                return@launch
            }

            // Stream Gemini AI response
            voiceEngine.setProcessing()
            _streamingReply.value = ""
            try {
                val snap = withContext(Dispatchers.IO) { telemetryProvider.snapshot() }
                val historyPairs = messages.value.takeLast(10).map { it.isUser to it.text }
                val buffer = StringBuilder()

                geminiClient.streamAssistantReply(
                    userPrompt = text,
                    telemetry = snap,
                    recentMessages = capturedNotifications.value,
                    historyPairs = historyPairs
                ).collect { accumulated ->
                    buffer.clear()
                    buffer.append(accumulated)
                    _streamingReply.value = accumulated
                        .replace(Regex("\\[\\[ACTION:[^\\]]*\\]?\\]?"), "")
                        .trim()
                }

                val rawFinalReply = buffer.toString().trim()
                _streamingReply.value = null
                if (rawFinalReply.isNotBlank()) {
                    val cleanReply = executeAndStripAiActionTag(rawFinalReply, currentSettings.directCallEnabled)
                    chatDao.insert(
                        ChatMessageEntity(
                            isUser = false,
                            text = cleanReply,
                            sourceLabel = "GEMINI AI"
                        )
                    )
                    voiceEngine.setIdle()
                    if (currentSettings.ttsEnabled && cleanReply.isNotBlank()) {
                        voiceEngine.speak(cleanReply)
                    }
                } else {
                    _aiError.value = "Gemini returned an empty response."
                    voiceEngine.setIdle()
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini request timed out", e)
                _streamingReply.value = null
                _aiError.value = "Gemini request timed out. Please try again."
                voiceEngine.setIdle()
            } catch (e: CancellationException) {
                _streamingReply.value = null
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini inference failed", e)
                _streamingReply.value = null
                _aiError.value = e.localizedMessage ?: "Failed to reach Gemini AI."
                voiceEngine.setIdle()
            }
        }
    }

    fun callContact(contact: ContactMatch) {
        _contactChoices.value = emptyList()
        val res = actionExecutor.placeCall(contact.phoneNumber, settings.value.directCallEnabled)
        handleDirectActionResult(res, "CALL", "Calling ${contact.name}", contact.phoneNumber)
    }

    fun toggleTorch() {
        val next = !actionExecutor.isTorchEnabled()
        val res = actionExecutor.setTorch(next)
        _torchEnabled.value = actionExecutor.isTorchEnabled()
        handleDirectActionResult(res, "CONTROL", if (next) "Flashlight ON" else "Flashlight OFF", "")
    }

    fun adjustVolume(direction: Int) {
        val res = actionExecutor.adjustVolume(direction)
        refreshSystemState()
        handleDirectActionResult(res, "CONTROL", "Volume", "")
    }

    fun setVolumePercent(percent: Int) {
        val res = actionExecutor.setVolumePercent(percent)
        refreshSystemState()
        handleDirectActionResult(res, "CONTROL", "Volume $percent%", "")
    }

    fun setRingerMode(mode: Int) {
        val res = actionExecutor.setRingerMode(mode)
        refreshSystemState()
        handleDirectActionResult(res, "CONTROL", "Ringer Mode", "")
    }

    fun adjustBrightness(targetPercent: Int) {
        val res = actionExecutor.adjustBrightness(targetPercent = targetPercent)
        refreshSystemState()
        handleDirectActionResult(res, "CONTROL", "Brightness $targetPercent%", "")
    }

    fun openSystemPanel(target: String) {
        val res = actionExecutor.openSystemPanelOrSettings(target)
        handleDirectActionResult(res, "CONTROL", target, "")
    }

    fun launchApp(app: InstalledAppInfo) {
        val res = actionExecutor.launchAppByName(app.label)
        handleDirectActionResult(res, "APP", "Open ${app.label}", app.packageName)
    }

    fun openCamera() {
        val res = actionExecutor.openCamera()
        handleDirectActionResult(res, "APP", "Camera", "")
    }

    fun quickAlarm(hour: Int, minute: Int) {
        val res = actionExecutor.setAlarm(hour, minute, "Dark GPT Alarm")
        handleDirectActionResult(res, "CONTROL", "Alarm", "")
    }

    fun quickTimer(minutes: Int) {
        val res = actionExecutor.setTimer(minutes * 60, "Dark GPT Timer")
        handleDirectActionResult(res, "CONTROL", "Timer", "")
    }

    fun speakFullDeviceReport() {
        val snap = telemetryProvider.snapshot()
        _telemetry.value = snap
        val report = telemetryProvider.formatSpokenReport(
            snap,
            settings.value.voiceLocale == VoiceLocaleOption.NEPALI
        )
        _statusToast.value = "Reading full device diagnostics"
        if (settings.value.ttsEnabled) {
            voiceEngine.speak(report)
        } else {
            viewModelScope.launch {
                chatDao.insert(
                    ChatMessageEntity(
                        isUser = false,
                        text = report,
                        sourceLabel = "DEVICE",
                        actionType = "TELEMETRY",
                        actionTitle = "Device Report"
                    )
                )
            }
        }
    }

    fun readMessagesAloud() {
        val msgs = capturedNotifications.value
        if (msgs.isEmpty()) {
            val msg = "No captured messages yet."
            _statusToast.value = msg
            if (settings.value.ttsEnabled) voiceEngine.speak(msg)
            return
        }
        val spoken = buildString {
            append("Reading ${msgs.take(5).size} recent messages. ")
            msgs.take(5).forEachIndexed { idx, m ->
                append("From ${m.sender} on ${m.appName}: ${m.body.take(140)}. ")
            }
        }
        NotificationInboxRepository.markAllRead()
        _statusToast.value = "Reading ${msgs.take(5).size} messages aloud"
        if (settings.value.ttsEnabled) {
            voiceEngine.speak(spoken)
        }
    }

    fun readSingleMessageAloud(msg: CapturedMessage) {
        val spoken = "Message on ${msg.appName} from ${msg.sender}: ${msg.body}"
        if (settings.value.ttsEnabled) {
            voiceEngine.speak(spoken)
        }
        _statusToast.value = "Reading message from ${msg.sender}"
    }

    fun sendDirectReply(msg: CapturedMessage, replyText: String) {
        if (replyText.isBlank()) return
        val ok = NotificationInboxRepository.sendDirectReply(appContext, msg, replyText)
        if (ok) {
            _statusToast.value = "Sent reply to ${msg.sender}"
            if (settings.value.ttsEnabled) {
                voiceEngine.speak("Reply sent to ${msg.sender}.")
            }
        } else {
            val res = actionExecutor.shareCommentText(replyText)
            handleDirectActionResult(res, "SMS", "Share Reply", replyText)
        }
    }

    fun composeSms(phoneOrEmpty: String?, body: String) {
        val res = actionExecutor.composeSms(phoneOrEmpty, body)
        handleDirectActionResult(res, "SMS", "Compose SMS", body)
    }

    fun shareComment(commentText: String) {
        val res = actionExecutor.shareCommentText(commentText)
        handleDirectActionResult(res, "SMS", "Post Comment", commentText)
    }

    fun draftAiReply(msg: CapturedMessage, hint: String) {
        if (!isOnline.value || settings.value.offlineOnlyMode) {
            _draftedReply.value = "Thanks for your message, ${msg.sender}! I'll get back to you shortly."
            _statusToast.value = "Offline quick reply template inserted"
            return
        }
        viewModelScope.launch {
            _isDraftingReply.value = true
            _aiError.value = null
            try {
                val draft = geminiClient.draftReplyOrComment(
                    sender = msg.sender,
                    appName = msg.appName,
                    originalBody = msg.body,
                    userHint = hint.ifBlank { "Polite, friendly, concise reply" }
                )
                _draftedReply.value = draft
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Drafting AI reply failed", e)
                _aiError.value = e.localizedMessage ?: "Failed to draft reply with Gemini."
            } finally {
                _isDraftingReply.value = false
            }
        }
    }

    private fun handleDirectActionResult(
        res: ActionExecutionResult,
        actionType: String,
        title: String,
        payload: String
    ) {
        when (res) {
            is ActionExecutionResult.Success -> _statusToast.value = res.message
            is ActionExecutionResult.NeedsPermission -> {
                _pendingPermission.value = res.permission
                _statusToast.value = res.rationale
            }
            is ActionExecutionResult.NeedsSpecialSettings -> {
                _pendingSettingsIntent.value = res.intent
                _statusToast.value = res.message
            }
            is ActionExecutionResult.Failure -> _statusToast.value = res.message
        }
    }

    fun addVoiceShortcut(triggerPhrase: String, commandText: String, category: String) {
        if (triggerPhrase.isBlank() || commandText.isBlank()) return
        viewModelScope.launch {
            shortcutDao.insert(
                VoiceShortcutEntity(
                    triggerPhrase = triggerPhrase.trim(),
                    commandText = commandText.trim(),
                    category = category
                )
            )
            _statusToast.value = "Saved offline shortcut \"$triggerPhrase\""
        }
    }

    fun deleteVoiceShortcut(id: Long) {
        viewModelScope.launch {
            shortcutDao.deleteById(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            chatDao.clearAll()
            _statusToast.value = "Conversation history cleared"
        }
    }

    fun setAutoListenOnLaunch(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoListenOnLaunch(enabled) }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setTtsEnabled(enabled)
            if (!enabled) voiceEngine.stopSpeaking()
        }
    }

    fun setOfflineOnlyMode(enabled: Boolean) {
        viewModelScope.launch { preferences.setOfflineOnlyMode(enabled) }
    }

    fun setDirectCallEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setDirectCallEnabled(enabled) }
    }

    fun setVoiceLocale(option: VoiceLocaleOption) {
        viewModelScope.launch { preferences.setVoiceLocale(option) }
    }

    fun setVoiceGender(option: VoiceGenderOption) {
        viewModelScope.launch { preferences.setVoiceGender(option) }
    }

    private fun executeAndStripAiActionTag(rawText: String, directCallPreferred: Boolean): String {
        val tagRegex = Regex("\\[\\[ACTION:([A-Z]+):([^\\]]+)\\]\\]")
        val match = tagRegex.find(rawText)
        if (match != null) {
            val action = match.groupValues[1].uppercase()
            val arg = match.groupValues[2].trim()
            when (action) {
                "TORCH" -> {
                    val on = arg.equals("ON", ignoreCase = true)
                    actionExecutor.setTorch(on)
                    _torchEnabled.value = actionExecutor.isTorchEnabled()
                }
                "VOLUME" -> arg.toIntOrNull()?.let { actionExecutor.setVolumePercent(it) }
                "BRIGHTNESS" -> arg.toIntOrNull()?.let { actionExecutor.adjustBrightness(targetPercent = it) }
                "ALARM" -> {
                    val parts = arg.split(":")
                    val h = parts.getOrNull(0)?.toIntOrNull() ?: 7
                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    actionExecutor.setAlarm(h, m, "Dark GPT Alarm")
                }
                "TIMER" -> arg.toIntOrNull()?.let { mins ->
                    actionExecutor.setTimer(mins * 60, "Dark GPT Timer")
                }
                "OPEN" -> actionExecutor.launchAppByName(arg)
                "WEB" -> actionExecutor.searchWeb(arg)
                "YOUTUBE" -> actionExecutor.searchYouTube(arg)
                "CALL" -> {
                    val digits = arg.replace(Regex("[^+0-9]"), "")
                    if (digits.length >= 3) {
                        actionExecutor.placeCall(digits, directCallPreferred)
                    } else {
                        val contacts = actionExecutor.findContact(arg)
                        if (contacts.size == 1) {
                            actionExecutor.placeCall(contacts.first().phoneNumber, directCallPreferred)
                        } else if (contacts.size > 1) {
                            _contactChoices.value = contacts
                        }
                    }
                }
            }
        }
        return rawText.replace(tagRegex, "").trim()
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
    }

    fun toggleRingerQuickCycle() {
        val current = telemetry.value.ringerModeLabel
        val next = when (current) {
            "Normal" -> AudioManager.RINGER_MODE_VIBRATE
            "Vibrate" -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        setRingerMode(next)
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
        networkMonitor.unregister()
    }
}
