package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.security.configureAppCheck
import com.example.ui.DarkGptViewModel
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.DeviceControlScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.DarkObsidian
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceBright
import com.example.ui.theme.DarkGptTheme
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.SilverText

enum class DarkGptTab(val labelRes: Int, val icon: ImageVector) {
    ASSISTANT(R.string.nav_assistant, Icons.Rounded.GraphicEq),
    MESSAGES(R.string.nav_messages, Icons.Rounded.MailOutline),
    DEVICE(R.string.nav_device, Icons.Rounded.Tune),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Enable Edge-to-Edge and render Dark GPT UI
        enableEdgeToEdge()
        val launchedAsVoiceCommand = intent?.action == Intent.ACTION_VOICE_COMMAND

        setContent {
            DarkGptTheme {
                DarkGptApp(launchedAsVoiceCommand = launchedAsVoiceCommand)
            }
        }
    }
}

@Composable
fun DarkGptApp(
    launchedAsVoiceCommand: Boolean,
    vm: DarkGptViewModel = viewModel()
) {
    val context = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(DarkGptTab.ASSISTANT) }
    val snackbarHostState = remember { SnackbarHostState() }

    val messages by vm.messages.collectAsStateWithLifecycle()
    val shortcuts by vm.shortcuts.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()
    val capturedNotifications by vm.capturedNotifications.collectAsStateWithLifecycle()
    val isNotificationAccessEnabled by vm.isNotificationAccessEnabled.collectAsStateWithLifecycle()
    val voiceState by vm.voiceState.collectAsStateWithLifecycle()
    val rmsLevel by vm.rmsLevel.collectAsStateWithLifecycle()
    val partialTranscript by vm.partialTranscript.collectAsStateWithLifecycle()
    val voiceError by vm.voiceError.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val installedApps by vm.installedApps.collectAsStateWithLifecycle()
    val torchEnabled by vm.torchEnabled.collectAsStateWithLifecycle()
    val streamingReply by vm.streamingReply.collectAsStateWithLifecycle()
    val aiError by vm.aiError.collectAsStateWithLifecycle()
    val contactChoices by vm.contactChoices.collectAsStateWithLifecycle()
    val pendingPermission by vm.pendingPermission.collectAsStateWithLifecycle()
    val pendingSettingsIntent by vm.pendingSettingsIntent.collectAsStateWithLifecycle()
    val statusToast by vm.statusToast.collectAsStateWithLifecycle()
    val isDraftingReply by vm.isDraftingReply.collectAsStateWithLifecycle()
    val draftedReply by vm.draftedReply.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingPermission == Manifest.permission.RECORD_AUDIO) {
            vm.startVoiceListening()
        }
        vm.consumePendingPermission()
        vm.refreshSystemState()
    }

    LaunchedEffect(pendingPermission) {
        pendingPermission?.let { perm ->
            permissionLauncher.launch(perm)
        }
    }

    LaunchedEffect(pendingSettingsIntent) {
        pendingSettingsIntent?.let { settingsIntent ->
            try {
                context.startActivity(settingsIntent)
            } catch (_: Exception) {
            }
            vm.consumePendingSettingsIntent()
        }
    }

    LaunchedEffect(statusToast) {
        statusToast?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearStatusToast()
        }
    }

    var autoListenTriggered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(settings.autoListenOnLaunch, launchedAsVoiceCommand) {
        if (!autoListenTriggered && (settings.autoListenOnLaunch || launchedAsVoiceCommand)) {
            autoListenTriggered = true
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                vm.startVoiceListening()
            }
        }
    }

    BackHandler(enabled = currentTab != DarkGptTab.ASSISTANT) {
        currentTab = DarkGptTab.ASSISTANT
    }

    val unreadCount = capturedNotifications.count { !it.isRead }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = DarkObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = DarkSurface) {
                        DarkGptTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    currentTab = tab
                                    vm.refreshSystemState()
                                },
                                icon = {
                                    if (tab == DarkGptTab.MESSAGES && unreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text(unreadCount.toString()) } }) {
                                            Icon(tab.icon, contentDescription = stringResource(tab.labelRes))
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = stringResource(tab.labelRes))
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonViolet,
                                    selectedTextColor = NeonViolet,
                                    indicatorColor = DarkSurfaceBright,
                                    unselectedIconColor = MutedSilver,
                                    unselectedTextColor = MutedSilver
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = DarkSurface) {
                        DarkGptTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    currentTab = tab
                                    vm.refreshSystemState()
                                },
                                icon = {
                                    if (tab == DarkGptTab.MESSAGES && unreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text(unreadCount.toString()) } }) {
                                            Icon(tab.icon, contentDescription = stringResource(tab.labelRes))
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = stringResource(tab.labelRes))
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyberTeal,
                                    selectedTextColor = CyberTeal,
                                    indicatorColor = DarkSurfaceBright,
                                    unselectedIconColor = MutedSilver,
                                    unselectedTextColor = MutedSilver
                                ),
                                modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                when (currentTab) {
                    DarkGptTab.ASSISTANT -> AssistantScreen(
                        messages = messages,
                        streamingReply = streamingReply,
                        aiError = aiError,
                        voiceError = voiceError,
                        voiceState = voiceState,
                        rmsLevel = rmsLevel,
                        partialTranscript = partialTranscript,
                        isOnline = isOnline,
                        settings = settings,
                        contactChoices = contactChoices,
                        onOrbClick = vm::onOrbTapped,
                        onStopSpeaking = vm::stopSpeaking,
                        onSubmitText = vm::submitCommand,
                        onToggleTts = { vm.setTtsEnabled(!settings.ttsEnabled) },
                        onToggleOfflineOnly = { vm.setOfflineOnlyMode(!settings.offlineOnlyMode) },
                        onCallContact = vm::callContact,
                        onDismissContacts = vm::dismissContactChoices,
                        onDismissErrors = {
                            vm.clearAiError()
                            vm.clearVoiceError()
                        }
                    )

                    DarkGptTab.MESSAGES -> MessagesScreen(
                        messages = capturedNotifications,
                        notificationAccessEnabled = isNotificationAccessEnabled,
                        isDraftingReply = isDraftingReply,
                        draftedReply = draftedReply,
                        onOpenNotificationSettings = {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            )
                        },
                        onReadAllAloud = vm::readMessagesAloud,
                        onReadSingleAloud = vm::readSingleMessageAloud,
                        onDraftAiReply = vm::draftAiReply,
                        onSendDirectReply = vm::sendDirectReply,
                        onComposeSms = vm::composeSms,
                        onShareComment = vm::shareComment,
                        onClearDraft = vm::clearDraftedReply
                    )

                    DarkGptTab.DEVICE -> DeviceControlScreen(
                        telemetry = telemetry,
                        torchEnabled = torchEnabled,
                        installedApps = installedApps,
                        shortcuts = shortcuts,
                        onRefresh = vm::refreshSystemState,
                        onSpeakReport = vm::speakFullDeviceReport,
                        onToggleTorch = vm::toggleTorch,
                        onSetVolumePercent = vm::setVolumePercent,
                        onSetBrightnessPercent = vm::adjustBrightness,
                        onCycleRinger = vm::toggleRingerQuickCycle,
                        onOpenPanel = vm::openSystemPanel,
                        onOpenCamera = vm::openCamera,
                        onQuickAlarm = vm::quickAlarm,
                        onQuickTimer = vm::quickTimer,
                        onLaunchApp = vm::launchApp,
                        onAddShortcut = vm::addVoiceShortcut,
                        onDeleteShortcut = vm::deleteVoiceShortcut
                    )

                    DarkGptTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        isNotificationAccessEnabled = isNotificationAccessEnabled,
                        onAutoListenChange = vm::setAutoListenOnLaunch,
                        onTtsChange = vm::setTtsEnabled,
                        onOfflineOnlyChange = vm::setOfflineOnlyMode,
                        onDirectCallChange = vm::setDirectCallEnabled,
                        onLocaleChange = vm::setVoiceLocale,
                        onGenderChange = vm::setVoiceGender,
                        onRequestPermission = { perm -> permissionLauncher.launch(perm) },
                        onOpenNotificationSettings = {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            )
                        },
                        onClearHistory = vm::clearHistory
                    )
                }
            }
        }
    }
}
