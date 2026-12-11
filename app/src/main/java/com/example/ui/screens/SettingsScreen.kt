package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.AssistantSettings
import com.example.data.local.VoiceGenderOption
import com.example.data.local.VoiceLocaleOption
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.DarkObsidian
import com.example.ui.theme.DarkOutline
import com.example.ui.theme.DarkSurfaceBright
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SilverText
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun SettingsScreen(
    settings: AssistantSettings,
    isNotificationAccessEnabled: Boolean,
    onAutoListenChange: (Boolean) -> Unit,
    onTtsChange: (Boolean) -> Unit,
    onOfflineOnlyChange: (Boolean) -> Unit,
    onDirectCallChange: (Boolean) -> Unit,
    onLocaleChange: (VoiceLocaleOption) -> Unit,
    onGenderChange: (VoiceGenderOption) -> Unit,
    onRequestPermission: (String) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val contactsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    val callGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.dark_gpt_logo),
                        contentDescription = stringResource(id = R.string.logo_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Dark GPT Settings",
                            style = MaterialTheme.typography.headlineMedium,
                            color = SilverText
                        )
                        Text(
                            text = "Siri-style Voice • Offline Control • Gemini AI",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberTeal
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkOutline),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("Voice & AI Preferences", style = MaterialTheme.typography.titleMedium, color = NeonViolet)

                        SettingToggleRow(
                            title = "Auto-Listen on App Launch",
                            subtitle = "Start listening immediately when Dark GPT opens",
                            checked = settings.autoListenOnLaunch,
                            onCheckedChange = onAutoListenChange,
                            testTag = "switch_auto_listen"
                        )
                        SettingToggleRow(
                            title = "Voice Responses (Text-to-Speech)",
                            subtitle = "Speak replies, messages, and phone telemetry aloud",
                            checked = settings.ttsEnabled,
                            onCheckedChange = onTtsChange,
                            testTag = "switch_tts"
                        )
                        SettingToggleRow(
                            title = "Lock Offline Mode",
                            subtitle = "Use local device control & math engine only without cloud AI",
                            checked = settings.offlineOnlyMode,
                            onCheckedChange = onOfflineOnlyChange,
                            testTag = "switch_offline_only"
                        )
                        SettingToggleRow(
                            title = "Direct Voice Calling",
                            subtitle = "Call directly when Call permission is granted (else opens dialer)",
                            checked = settings.directCallEnabled,
                            onCheckedChange = onDirectCallChange,
                            testTag = "switch_direct_call"
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Voice Recognition & Speech Language", style = MaterialTheme.typography.labelLarge, color = SilverText)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VoiceLocaleOption.entries.forEach { option ->
                                FilterChip(
                                    selected = settings.voiceLocale == option,
                                    onClick = { onLocaleChange(option) },
                                    label = { Text(option.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NeonViolet,
                                        selectedLabelColor = DarkObsidian,
                                        containerColor = DarkSurfaceBright,
                                        labelColor = SilverText
                                    ),
                                    modifier = Modifier.testTag("locale_chip_${option.name.lowercase()}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text("AI Voice Style", style = MaterialTheme.typography.labelLarge, color = SilverText)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VoiceGenderOption.entries.forEach { option ->
                                FilterChip(
                                    selected = settings.voiceGender == option,
                                    onClick = { onGenderChange(option) },
                                    label = { Text(option.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyberTeal,
                                        selectedLabelColor = DarkObsidian,
                                        containerColor = DarkSurfaceBright,
                                        labelColor = SilverText
                                    ),
                                    modifier = Modifier.testTag("gender_chip_${option.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkOutline),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("Assistant Permissions", style = MaterialTheme.typography.titleMedium, color = CyberTeal)

                        PermissionRow(
                            title = "Microphone (Voice Input)",
                            granted = micGranted,
                            onAction = { onRequestPermission(Manifest.permission.RECORD_AUDIO) }
                        )
                        PermissionRow(
                            title = "Contacts (Call by Name)",
                            granted = contactsGranted,
                            onAction = { onRequestPermission(Manifest.permission.READ_CONTACTS) }
                        )
                        PermissionRow(
                            title = "Phone Call (Direct Dial)",
                            granted = callGranted,
                            onAction = { onRequestPermission(Manifest.permission.CALL_PHONE) }
                        )
                        PermissionRow(
                            title = "Notification Access (Read & Reply Messages)",
                            granted = isNotificationAccessEnabled,
                            onAction = onOpenNotificationSettings
                        )
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onClearHistory,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clear_history_button")
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Clear Local Conversation History")
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = SilverText)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedSilver)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = DarkObsidian,
                checkedTrackColor = NeonViolet,
                uncheckedTrackColor = DarkSurfaceBright
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (granted) StatusSuccess else StatusWarning,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = SilverText)
        }
        if (!granted) {
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = DarkSurfaceBright,
                    contentColor = CyberTeal
                )
            ) {
                Text("Grant")
            }
        } else {
            Text("Ready", style = MaterialTheme.typography.labelMedium, color = StatusSuccess)
        }
    }
}
