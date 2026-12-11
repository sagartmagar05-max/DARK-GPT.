package com.example.ui.screens

import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.VoiceShortcutEntity
import com.example.system.DeviceTelemetry
import com.example.system.InstalledAppInfo
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.DarkObsidian
import com.example.ui.theme.DarkOutline
import com.example.ui.theme.DarkSurfaceBright
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SilverText
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.util.Locale

@Composable
fun DeviceControlScreen(
    telemetry: DeviceTelemetry,
    torchEnabled: Boolean,
    installedApps: List<InstalledAppInfo>,
    shortcuts: List<VoiceShortcutEntity>,
    onRefresh: () -> Unit,
    onSpeakReport: () -> Unit,
    onToggleTorch: () -> Unit,
    onSetVolumePercent: (Int) -> Unit,
    onSetBrightnessPercent: (Int) -> Unit,
    onCycleRinger: () -> Unit,
    onOpenPanel: (String) -> Unit,
    onOpenCamera: () -> Unit,
    onQuickAlarm: (Int, Int) -> Unit,
    onQuickTimer: (Int) -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onAddShortcut: (String, String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var volumeSlider by remember(telemetry.mediaVolumePercent) {
        mutableFloatStateOf(telemetry.mediaVolumePercent.toFloat())
    }
    var brightnessSlider by remember(telemetry.brightnessPercent) {
        mutableFloatStateOf(telemetry.brightnessPercent.toFloat())
    }
    var appFilter by rememberSaveable { mutableStateOf("") }
    var triggerInput by rememberSaveable { mutableStateOf("") }
    var commandInput by rememberSaveable { mutableStateOf("") }

    val filteredApps = remember(installedApps, appFilter) {
        if (appFilter.isBlank()) installedApps.take(12)
        else installedApps.filter { it.label.contains(appFilter, ignoreCase = true) }.take(12)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Device & Controls",
                            style = MaterialTheme.typography.headlineMedium,
                            color = SilverText
                        )
                        Text(
                            text = "${telemetry.deviceModel} • ${telemetry.androidVersion}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyberTeal
                        )
                    }
                    Row {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("refresh_telemetry_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry", tint = MutedSilver)
                        }
                        Button(
                            onClick = onSpeakReport,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonViolet,
                                contentColor = DarkObsidian
                            ),
                            modifier = Modifier.testTag("speak_device_report_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Hear All")
                        }
                    }
                }
            }

            // Live Telemetry Diagnostics Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkOutline),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        TelemetryMeter(
                            icon = Icons.Rounded.BatteryChargingFull,
                            title = "Battery (${if (telemetry.isCharging) "Charging" else "On Battery"} • ${telemetry.batteryTempCelsius}°C)",
                            valueText = "${telemetry.batteryPercent}%",
                            progress = telemetry.batteryPercent / 100f,
                            accent = if (telemetry.batteryPercent > 20) StatusSuccess else StatusWarning
                        )
                        TelemetryMeter(
                            icon = Icons.Rounded.Memory,
                            title = "Memory (RAM)",
                            valueText = "${String.format(Locale.US, "%.1f", telemetry.ramUsedGb)} / ${String.format(Locale.US, "%.1f", telemetry.ramTotalGb)} GB",
                            progress = (telemetry.ramUsedGb / telemetry.ramTotalGb.coerceAtLeast(0.1f)).coerceIn(0f, 1f),
                            accent = NeonViolet
                        )
                        TelemetryMeter(
                            icon = Icons.Rounded.Storage,
                            title = "Internal Storage",
                            valueText = "${String.format(Locale.US, "%.1f", telemetry.storageUsedGb)} / ${String.format(Locale.US, "%.1f", telemetry.storageTotalGb)} GB",
                            progress = (telemetry.storageUsedGb / telemetry.storageTotalGb.coerceAtLeast(0.1f)).coerceIn(0f, 1f),
                            accent = CyberTeal
                        )
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Uptime: ${telemetry.uptimeFormatted}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MutedSilver
                            )
                            Text(
                                text = "${telemetry.currentTimeFormatted} • ${telemetry.currentDateFormatted}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MutedSilver
                            )
                        }
                    }
                }
            }

            // Hardware Quick Control Grid
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ControlTile(
                        icon = if (torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                        title = "Flashlight",
                        subtitle = if (torchEnabled) "ON" else "OFF",
                        active = torchEnabled,
                        onClick = onToggleTorch,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_flashlight")
                    )
                    ControlTile(
                        icon = Icons.Rounded.NotificationsOff,
                        title = "Ringer",
                        subtitle = telemetry.ringerModeLabel,
                        active = telemetry.ringerModeLabel != "Normal",
                        onClick = onCycleRinger,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_ringer")
                    )
                    ControlTile(
                        icon = Icons.Rounded.Wifi,
                        title = "Wi-Fi",
                        subtitle = if (telemetry.wifiConnected) "Connected" else "Panel",
                        active = telemetry.wifiConnected,
                        onClick = { onOpenPanel("wifi") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_wifi")
                    )
                }
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ControlTile(
                        icon = Icons.Rounded.Bluetooth,
                        title = "Bluetooth",
                        subtitle = when (telemetry.bluetoothEnabled) {
                            true -> "ON"
                            false -> "OFF"
                            null -> "Settings"
                        },
                        active = telemetry.bluetoothEnabled == true,
                        onClick = { onOpenPanel("bluetooth") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_bluetooth")
                    )
                    ControlTile(
                        icon = Icons.Rounded.LocationOn,
                        title = "Location",
                        subtitle = "GPS",
                        active = false,
                        onClick = { onOpenPanel("location") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_location")
                    )
                    ControlTile(
                        icon = Icons.Rounded.CameraAlt,
                        title = "Camera",
                        subtitle = "Launch",
                        active = false,
                        onClick = onOpenCamera,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_camera")
                    )
                }
            }

            // Volume & Brightness Sliders
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkOutline),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Media Volume", color = SilverText, fontWeight = FontWeight.SemiBold)
                            Text("${volumeSlider.toInt()}%", style = MaterialTheme.typography.labelMedium, color = CyberTeal)
                        }
                        Slider(
                            value = volumeSlider,
                            onValueChange = { volumeSlider = it },
                            onValueChangeFinished = { onSetVolumePercent(volumeSlider.toInt()) },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = CyberTeal,
                                activeTrackColor = CyberTeal
                            ),
                            modifier = Modifier.testTag("volume_slider")
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Brightness6, contentDescription = null, tint = NeonViolet, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Screen Brightness", color = SilverText, fontWeight = FontWeight.SemiBold)
                            }
                            Text("${brightnessSlider.toInt()}%", style = MaterialTheme.typography.labelMedium, color = NeonViolet)
                        }
                        Slider(
                            value = brightnessSlider,
                            onValueChange = { brightnessSlider = it },
                            onValueChangeFinished = { onSetBrightnessPercent(brightnessSlider.toInt()) },
                            valueRange = 5f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = NeonViolet,
                                activeTrackColor = NeonViolet
                            ),
                            modifier = Modifier.testTag("brightness_slider")
                        )
                    }
                }
            }

            // Quick Alarm, Timer & Settings Actions
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { onQuickAlarm(7, 0) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_alarm_button")
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("7:00 AM")
                    }
                    OutlinedButton(
                        onClick = { onQuickTimer(5) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_timer_button")
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("5m Timer")
                    }
                    OutlinedButton(
                        onClick = { onOpenPanel("internet") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("internet_panel_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Net Panel")
                    }
                }
            }

            // Offline Custom Voice Shortcuts
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkOutline),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Offline Voice Shortcuts",
                            style = MaterialTheme.typography.titleMedium,
                            color = PlasmaMagenta
                        )
                        Text(
                            text = "Map your own phrase (e.g. “Batti bal”) to any action.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSilver
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = triggerInput,
                                onValueChange = { triggerInput = it },
                                label = { Text("Say phrase") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeonViolet,
                                    unfocusedBorderColor = DarkOutline,
                                    focusedTextColor = SilverText,
                                    unfocusedTextColor = SilverText
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shortcut_trigger_input")
                            )
                            OutlinedTextField(
                                value = commandInput,
                                onValueChange = { commandInput = it },
                                label = { Text("Runs command") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeonViolet,
                                    unfocusedBorderColor = DarkOutline,
                                    focusedTextColor = SilverText,
                                    unfocusedTextColor = SilverText
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shortcut_command_input")
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                onAddShortcut(triggerInput, commandInput, "CUSTOM")
                                triggerInput = ""
                                commandInput = ""
                            },
                            enabled = triggerInput.isNotBlank() && commandInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonViolet,
                                contentColor = DarkObsidian
                            ),
                            modifier = Modifier.testTag("add_shortcut_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Offline Shortcut")
                        }

                        shortcuts.forEach { sc ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DarkSurfaceBright)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("“${sc.triggerPhrase}”", color = SilverText, fontWeight = FontWeight.SemiBold)
                                    Text("-> ${sc.commandText}", style = MaterialTheme.typography.labelMedium, color = CyberTeal)
                                }
                                IconButton(onClick = { onDeleteShortcut(sc.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete shortcut", tint = MutedSilver)
                                }
                            }
                        }
                    }
                }
            }

            // Installed Apps Quick Launcher
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkOutline),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Apps, contentDescription = null, tint = CyberTeal)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Quick App Launcher (${installedApps.size})", style = MaterialTheme.typography.titleMedium, color = SilverText)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = appFilter,
                            onValueChange = { appFilter = it },
                            placeholder = { Text("Search installed apps…") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyberTeal,
                                unfocusedBorderColor = DarkOutline,
                                focusedTextColor = SilverText,
                                unfocusedTextColor = SilverText
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        filteredApps.chunked(2).forEach { rowApps ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                rowApps.forEach { app ->
                                    OutlinedButton(
                                        onClick = { onLaunchApp(app) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = app.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (rowApps.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryMeter(
    icon: ImageVector,
    title: String,
    valueText: String,
    progress: Float,
    accent: Color
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SilverText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = accent,
            trackColor = DarkSurfaceBright,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
        )
    }
}

@Composable
private fun ControlTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (active) NeonViolet.copy(alpha = 0.2f) else DarkSurfaceElevated
    val borderColor = if (active) NeonViolet else DarkOutline
    val tint = if (active) NeonViolet else CyberTeal

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(26.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = title, style = MaterialTheme.typography.labelLarge, color = SilverText, maxLines = 1)
        Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = if (active) NeonViolet else MutedSilver, maxLines = 1)
    }
}
