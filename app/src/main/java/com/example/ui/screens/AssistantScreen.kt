package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AssistantSettings
import com.example.data.local.ChatMessageEntity
import com.example.system.ContactMatch
import com.example.ui.components.SiriVoiceOrb
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.DarkObsidian
import com.example.ui.theme.DarkOutline
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceBright
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.DeepViolet
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SilverText
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.voice.VoiceState

private val QUICK_PROMPTS = listOf(
    "Ask Gemini" to "Tell me a fun space fact",
    "Phone status" to "Mobile ko sabi jankari deu",
    "Read messages" to "Read my messages",
    "Flashlight" to "Flashlight on",
    "Call someone" to "Call ",
    "Search Google" to "Search Google for ",
    "Volume up" to "Volume up",
    "Set alarm" to "Set alarm for 6:30 AM",
    "Open Camera" to "Open Camera"
)

@Composable
fun AssistantScreen(
    messages: List<ChatMessageEntity>,
    streamingReply: String?,
    aiError: String?,
    voiceError: String?,
    voiceState: VoiceState,
    rmsLevel: Float,
    partialTranscript: String,
    isOnline: Boolean,
    settings: AssistantSettings,
    contactChoices: List<ContactMatch>,
    onOrbClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSubmitText: (String) -> Unit,
    onToggleTts: () -> Unit,
    onToggleOfflineOnly: () -> Unit,
    onCallContact: (ContactMatch) -> Unit,
    onDismissContacts: () -> Unit,
    onDismissErrors: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingReply) {
        val total = messages.size + (if (streamingReply != null) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0E081C),
                        DarkObsidian,
                        DarkObsidian
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp)
        ) {
            // Top Status Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "DARK GPT",
                        style = MaterialTheme.typography.titleLarge,
                        color = SilverText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    StatusModeBadge(
                        isOnline = isOnline,
                        offlineOnly = settings.offlineOnlyMode,
                        onClick = onToggleOfflineOnly
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (voiceState == VoiceState.SPEAKING) {
                        IconButton(
                            onClick = onStopSpeaking,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stop_speaking_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop speaking",
                                tint = PlasmaMagenta
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleTts,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_tts_button")
                    ) {
                        Icon(
                            imageVector = if (settings.ttsEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = if (settings.ttsEnabled) {
                                "Mute voice responses"
                            } else {
                                "Enable voice responses"
                            },
                            tint = if (settings.ttsEnabled) CyberTeal else MutedSilver
                        )
                    }
                }
            }

            // Error / Voice Notice Banner
            val bannerError = aiError ?: voiceError
            AnimatedVisibility(visible = bannerError != null, enter = fadeIn(), exit = fadeOut()) {
                bannerError?.let { err ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = StatusError.copy(alpha = 0.14f)
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            StatusError.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SilverText,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissErrors,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = SilverText
                                )
                            }
                        }
                    }
                }
            }

            // Contact Disambiguation Picker when multiple contacts match a voice call
            AnimatedVisibility(visible = contactChoices.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonViolet.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Choose Contact to Call",
                                style = MaterialTheme.typography.titleMedium,
                                color = NeonViolet
                            )
                            IconButton(onClick = onDismissContacts, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MutedSilver)
                            }
                        }
                        contactChoices.forEach { contact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onCallContact(contact) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = "Call ${contact.name}",
                                    tint = StatusSuccess
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(text = contact.name, color = SilverText, fontWeight = FontWeight.SemiBold)
                                    Text(text = contact.phoneNumber, style = MaterialTheme.typography.labelMedium, color = MutedSilver)
                                }
                            }
                        }
                    }
                }
            }

            // Hero Voice Orb (compact when conversation has messages, tall when empty)
            val orbSize = if (messages.isEmpty() && streamingReply == null) 188.dp else 120.dp
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (messages.isEmpty()) 16.dp else 6.dp)
            ) {
                SiriVoiceOrb(
                    voiceState = voiceState,
                    rmsLevel = rmsLevel,
                    onClick = onOrbClick,
                    size = orbSize
                )
                Spacer(modifier = Modifier.height(8.dp))
                val statePrompt = when {
                    voiceState == VoiceState.LISTENING && partialTranscript.isNotBlank() ->
                        "“$partialTranscript”"
                    voiceState == VoiceState.LISTENING -> stringResource(R.string.orb_listening)
                    voiceState == VoiceState.PROCESSING -> stringResource(R.string.orb_thinking)
                    voiceState == VoiceState.SPEAKING -> stringResource(R.string.orb_speaking)
                    else -> stringResource(R.string.orb_tap_to_speak)
                }
                Text(
                    text = statePrompt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (voiceState == VoiceState.LISTENING) CyberTeal else MutedSilver,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // Conversation Feed or Empty Welcome Cards
            if (messages.isEmpty() && streamingReply == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkOutline),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "Voice-First Mobile Control",
                                style = MaterialTheme.typography.titleMedium,
                                color = SilverText
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Try saying or typing:\n• “Ram lai phone gara” or “Call Mom”\n• “Read my messages” / “Message padha”\n• “Mobile ko sabi jankari deu”\n• “Flashlight on”, “Volume 80%”, “Open YouTube”",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSilver
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatBubble(msg = msg)
                    }
                    if (streamingReply != null) {
                        item(key = "streaming_item") {
                            ChatBubble(
                                msg = ChatMessageEntity(
                                    isUser = false,
                                    text = streamingReply.ifBlank { "Thinking…" },
                                    sourceLabel = "GEMINI AI"
                                )
                            )
                        }
                    }
                }
            }

            // Quick Bilingual Action Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QUICK_PROMPTS.forEach { (label, command) ->
                    AssistChip(
                        onClick = {
                            if (command.endsWith(" ")) {
                                inputText = command
                            } else {
                                onSubmitText(command)
                            }
                        },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = DarkSurfaceElevated,
                            labelColor = SilverText
                        ),
                        border = AssistChipDefaults.assistChipBorder(
                            enabled = true,
                            borderColor = DarkOutline
                        ),
                        modifier = Modifier.testTag("quick_chip_${label.lowercase().replace(" ", "_")}")
                    )
                }
            }

            // Bottom Input & Mic Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.input_placeholder),
                            color = MutedSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = DarkSurfaceElevated,
                        unfocusedContainerColor = DarkSurface,
                        focusedBorderColor = NeonViolet,
                        unfocusedBorderColor = DarkOutline,
                        focusedTextColor = SilverText,
                        unfocusedTextColor = SilverText,
                        cursorColor = CyberTeal
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSubmitText(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input")
                )

                Surface(
                    shape = CircleShape,
                    color = if (inputText.isNotBlank()) NeonViolet else DarkSurfaceBright,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (inputText.isNotBlank()) {
                                onSubmitText(inputText)
                                inputText = ""
                            } else {
                                onOrbClick()
                            }
                        }
                        .testTag("send_or_mic_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                inputText.isNotBlank() -> Icons.AutoMirrored.Rounded.Send
                                voiceState == VoiceState.LISTENING -> Icons.Rounded.GraphicEq
                                else -> Icons.Rounded.Mic
                            },
                            contentDescription = if (inputText.isNotBlank()) {
                                stringResource(R.string.send_cd)
                            } else {
                                stringResource(R.string.mic_cd)
                            },
                            tint = if (inputText.isNotBlank()) DarkObsidian else CyberTeal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusModeBadge(
    isOnline: Boolean,
    offlineOnly: Boolean,
    onClick: () -> Unit
) {
    val (label, dotColor, icon) = when {
        offlineOnly -> Triple(
            stringResource(R.string.status_offline_forced),
            NeonViolet,
            Icons.Rounded.WifiOff
        )
        isOnline -> Triple(
            stringResource(R.string.status_online),
            StatusSuccess,
            Icons.Rounded.AutoAwesome
        )
        else -> Triple(
            stringResource(R.string.status_offline),
            CyberTeal,
            Icons.Rounded.Bolt
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(DarkSurfaceElevated)
            .border(1.dp, DarkOutline, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("mode_toggle_badge")
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = dotColor,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = dotColor
        )
    }
}

@Composable
private fun ChatBubble(msg: ChatMessageEntity) {
    val alignment = if (msg.isUser) Alignment.CenterEnd else Alignment.CenterStart
    val bubbleBrush = if (msg.isUser) {
        Brush.linearGradient(listOf(DeepViolet, Color(0xFF4C1D95)))
    } else {
        Brush.linearGradient(listOf(DarkSurfaceElevated, DarkSurface))
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = alignment
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (msg.isUser) 20.dp else 6.dp,
                        bottomEnd = if (msg.isUser) 6.dp else 20.dp
                    )
                )
                .background(bubbleBrush)
                .border(
                    width = 1.dp,
                    color = if (msg.isUser) NeonViolet.copy(alpha = 0.5f) else DarkOutline,
                    shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (msg.isUser) 20.dp else 6.dp,
                        bottomEnd = if (msg.isUser) 6.dp else 20.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (!msg.isUser) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val badgeColor = when (msg.sourceLabel) {
                        "GEMINI AI" -> NeonViolet
                        "DEVICE" -> CyberTeal
                        else -> StatusSuccess
                    }
                    Text(
                        text = msg.sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor
                    )
                    if (!msg.actionTitle.isNullOrBlank()) {
                        val icon = when (msg.actionType) {
                            "CALL" -> Icons.Rounded.Call
                            "SMS" -> Icons.Rounded.Sms
                            else -> Icons.Rounded.PhoneAndroid
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = msg.actionTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSilver,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Text(
                text = msg.text,
                style = MaterialTheme.typography.bodyLarge,
                color = SilverText
            )
        }
    }
}
