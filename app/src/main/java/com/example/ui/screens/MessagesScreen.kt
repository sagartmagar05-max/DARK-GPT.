package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.service.CapturedMessage
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.DarkObsidian
import com.example.ui.theme.DarkOutline
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SilverText
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MessagesScreen(
    messages: List<CapturedMessage>,
    notificationAccessEnabled: Boolean,
    isDraftingReply: Boolean,
    draftedReply: String?,
    onOpenNotificationSettings: () -> Unit,
    onReadAllAloud: () -> Unit,
    onReadSingleAloud: (CapturedMessage) -> Unit,
    onDraftAiReply: (CapturedMessage, String) -> Unit,
    onSendDirectReply: (CapturedMessage, String) -> Unit,
    onComposeSms: (String?, String) -> Unit,
    onShareComment: (String) -> Unit,
    onClearDraft: () -> Unit,
    modifier: Modifier = Modifier
) {
    var quickRecipient by rememberSaveable { mutableStateOf("") }
    var quickBody by rememberSaveable { mutableStateOf("") }
    var activeReplyTarget by remember { mutableStateOf<CapturedMessage?>(null) }
    var replyDraftText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(draftedReply) {
        if (!draftedReply.isNullOrBlank()) {
            replyDraftText = draftedReply
            onClearDraft()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkObsidian),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Messages & Comments",
                            style = MaterialTheme.typography.headlineMedium,
                            color = SilverText
                        )
                        Text(
                            text = "Listen to incoming alerts & reply by voice or AI",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSilver
                        )
                    }
                    Button(
                        onClick = onReadAllAloud,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonViolet,
                            contentColor = DarkObsidian
                        ),
                        modifier = Modifier.testTag("read_all_messages_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Read all messages aloud",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Read All")
                    }
                }
            }

            if (!notificationAccessEnabled) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = StatusWarning.copy(alpha = 0.12f)
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            StatusWarning.copy(alpha = 0.45f)
                        ),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = StatusWarning
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Enable Notification Access",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SilverText
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Grant Notification Access so Dark GPT can read incoming SMS, WhatsApp, Messenger, and social comments aloud and reply directly.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSilver
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onOpenNotificationSettings,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StatusWarning,
                                    contentColor = DarkObsidian
                                ),
                                modifier = Modifier.testTag("grant_notification_access_button")
                            ) {
                                Text("Open Notification Settings")
                            }
                        }
                    }
                }
            }

            // Quick SMS & Social Comment Composer (works offline & online)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkOutline),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Compose Message or Comment",
                            style = MaterialTheme.typography.titleMedium,
                            color = CyberTeal
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = quickRecipient,
                            onValueChange = { quickRecipient = it },
                            label = { Text("Phone number (optional for SMS)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonViolet,
                                unfocusedBorderColor = DarkOutline,
                                focusedTextColor = SilverText,
                                unfocusedTextColor = SilverText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sms_recipient_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = quickBody,
                            onValueChange = { quickBody = it },
                            label = { Text("Message or comment text") },
                            minLines = 2,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonViolet,
                                unfocusedBorderColor = DarkOutline,
                                focusedTextColor = SilverText,
                                unfocusedTextColor = SilverText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sms_body_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    onComposeSms(quickRecipient.ifBlank { null }, quickBody)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonViolet,
                                    contentColor = DarkObsidian
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("send_sms_button")
                            ) {
                                Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Send SMS")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (quickBody.isNotBlank()) onShareComment(quickBody)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("post_comment_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Post Comment")
                            }
                        }
                    }
                }
            }

            // Inline Reply Box when user picks a notification to reply/comment
            activeReplyTarget?.let { target ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonViolet),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Reply / Comment to ${target.sender} (${target.appName})",
                                style = MaterialTheme.typography.titleMedium,
                                color = NeonViolet
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = replyDraftText,
                                onValueChange = { replyDraftText = it },
                                placeholder = { Text("Write reply or tap AI Draft…") },
                                minLines = 2,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyberTeal,
                                    unfocusedBorderColor = DarkOutline,
                                    focusedTextColor = SilverText,
                                    unfocusedTextColor = SilverText
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("direct_reply_input")
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = { onDraftAiReply(target, replyDraftText) },
                                    enabled = !isDraftingReply,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_draft_reply_button")
                                ) {
                                    if (isDraftingReply) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("AI Draft")
                                }
                                Button(
                                    onClick = {
                                        onSendDirectReply(target, replyDraftText)
                                        activeReplyTarget = null
                                        replyDraftText = ""
                                    },
                                    enabled = replyDraftText.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StatusSuccess,
                                        contentColor = DarkObsidian
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("send_direct_reply_button")
                                ) {
                                    Text("Send Reply")
                                }
                            }
                        }
                    }
                }
            }

            if (messages.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkOutline),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MutedSilver,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No Incoming Messages Captured Yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = SilverText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "When notifications arrive from SMS, WhatsApp, or social apps, they appear here so you can hear them aloud and reply.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSilver
                            )
                        }
                    }
                }
            } else {
                items(messages, key = { it.key }) { msg ->
                    CapturedMessageCard(
                        msg = msg,
                        onReadAloud = { onReadSingleAloud(msg) },
                        onReplyClick = {
                            activeReplyTarget = msg
                            replyDraftText = ""
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CapturedMessageCard(
    msg: CapturedMessage,
    onReadAloud: () -> Unit,
    onReplyClick: () -> Unit
) {
    val timeStr = remember(msg.timestampMillis) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(msg.timestampMillis))
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (msg.isRead) DarkOutline else NeonViolet.copy(alpha = 0.6f)
        ),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = msg.appName.uppercase(Locale.ROOT),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberTeal
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = msg.sender,
                        style = MaterialTheme.typography.titleMedium,
                        color = SilverText,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSilver
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = msg.body,
                style = MaterialTheme.typography.bodyMedium,
                color = SilverText
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onReadAloud,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Read message from ${msg.sender}",
                        tint = CyberTeal
                    )
                }
                OutlinedButton(
                    onClick = onReplyClick,
                    modifier = Modifier.testTag("reply_msg_${msg.sender.lowercase().replace(" ", "_")}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (msg.canDirectReply) "Reply / Comment" else "Draft & Share")
                }
            }
        }
    }
}
