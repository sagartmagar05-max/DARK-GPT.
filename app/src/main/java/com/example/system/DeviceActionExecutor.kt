package com.example.system

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat

private const val TAG = "DeviceActionExecutor"

data class ContactMatch(
    val name: String,
    val phoneNumber: String
)

sealed interface ActionExecutionResult {
    data class Success(val message: String) : ActionExecutionResult
    data class NeedsPermission(val permission: String, val rationale: String) : ActionExecutionResult
    data class NeedsSpecialSettings(val intent: Intent, val message: String) : ActionExecutionResult
    data class Failure(val message: String) : ActionExecutionResult
}

class DeviceActionExecutor(
    private val context: Context,
    private val telemetryProvider: DeviceTelemetryProvider
) {
    private var torchEnabled = false

    fun isTorchEnabled(): Boolean = torchEnabled

    fun setTorch(enable: Boolean): ActionExecutionResult {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ActionExecutionResult.Failure("No flashlight hardware detected on this device.")
            cm.setTorchMode(cameraId, enable)
            torchEnabled = enable
            ActionExecutionResult.Success(
                if (enable) "Flashlight turned on." else "Flashlight turned off."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to toggle torch", e)
            ActionExecutionResult.Failure("Unable to control flashlight: ${e.localizedMessage ?: "hardware busy"}")
        }
    }

    fun adjustVolume(direction: Int): ActionExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            am.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val pct = (current * 100) / max
            ActionExecutionResult.Success("Media volume is now $pct%.")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("Could not adjust volume: ${e.localizedMessage}")
        }
    }

    fun setVolumePercent(percent: Int): ActionExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val clamped = percent.coerceIn(0, 100)
        return try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            ActionExecutionResult.Success("Media volume set to $clamped%.")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("Could not set volume: ${e.localizedMessage}")
        }
    }

    fun setRingerMode(mode: Int): ActionExecutionResult {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (mode == AudioManager.RINGER_MODE_SILENT && !nm.isNotificationPolicyAccessGranted) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return ActionExecutionResult.NeedsSpecialSettings(
                intent = intent,
                message = "Do Not Disturb access is needed for silent mode. Opening settings."
            )
        }
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            am.ringerMode = mode
            val label = when (mode) {
                AudioManager.RINGER_MODE_SILENT -> "Silent"
                AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                else -> "Normal Ring"
            }
            ActionExecutionResult.Success("Phone ringer set to $label mode.")
        } catch (e: SecurityException) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ActionExecutionResult.NeedsSpecialSettings(
                intent = intent,
                message = "Please grant Do Not Disturb permission to change ringer mode."
            )
        }
    }

    fun adjustBrightness(deltaPercent: Int? = null, targetPercent: Int? = null): ActionExecutionResult {
        if (!Settings.System.canWrite(context)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return ActionExecutionResult.NeedsSpecialSettings(
                intent = intent,
                message = "Allow Modify System Settings so Dark GPT can adjust screen brightness."
            )
        }
        return try {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val current = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                128
            )
            val currentPct = ((current / 255f) * 100).toInt()
            val newPct = (targetPercent ?: (currentPct + (deltaPercent ?: 0))).coerceIn(5, 100)
            val raw = ((newPct / 100f) * 255f).toInt().coerceIn(10, 255)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, raw)
            ActionExecutionResult.Success("Screen brightness set to $newPct%.")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("Unable to adjust brightness: ${e.localizedMessage}")
        }
    }

    fun findContact(query: String): List<ContactMatch> {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return emptyList()

        val matches = mutableListOf<ContactMatch>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$cleaned%")

        try {
            context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && matches.size < 5) {
                    val name = cursor.getString(nameIdx).orEmpty()
                    val num = cursor.getString(numIdx).orEmpty()
                    if (name.isNotBlank() && num.isNotBlank()) {
                        matches.add(ContactMatch(name, num))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Contact query failed", e)
        }
        return matches
    }

    fun placeCall(phoneNumber: String, directCallPreferred: Boolean): ActionExecutionResult {
        val cleanNum = phoneNumber.replace(Regex("[^+0-9*#]"), "")
        if (cleanNum.isBlank()) {
            return ActionExecutionResult.Failure("No valid phone number found.")
        }
        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val intent = if (directCallPreferred && hasCallPermission) {
            Intent(Intent.ACTION_CALL, Uri.parse("tel:$cleanNum"))
        } else {
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanNum"))
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            if (directCallPreferred && hasCallPermission) {
                ActionExecutionResult.Success("Calling $cleanNum now.")
            } else {
                ActionExecutionResult.Success("Opened dialer with $cleanNum ready to call.")
            }
        } catch (e: Exception) {
            ActionExecutionResult.Failure("No phone dialer app available on this device.")
        }
    }

    fun composeSms(phoneNumber: String?, messageBody: String): ActionExecutionResult {
        val target = phoneNumber?.replace(Regex("[^+0-9*#]"), "").orEmpty()
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:$target")
            putExtra("sms_body", messageBody)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ActionExecutionResult.Success("Opened SMS composer${if (target.isNotBlank()) " for $target" else ""}.")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("No messaging app found to compose SMS.")
        }
    }

    fun shareCommentText(commentText: String): ActionExecutionResult {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, commentText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(sendIntent, "Post Comment / Share via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            ActionExecutionResult.Success("Ready to post your comment or message.")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("Could not open share sheet.")
        }
    }

    fun launchAppByName(appQuery: String): ActionExecutionResult {
        val normalized = appQuery.trim().lowercase()
        val apps = telemetryProvider.getInstalledLauncherApps()
        val exact = apps.firstOrNull { it.label.lowercase() == normalized }
        val startsWith = apps.firstOrNull { it.label.lowercase().startsWith(normalized) }
        val contains = apps.firstOrNull { it.label.lowercase().contains(normalized) }
        val match = exact ?: startsWith ?: contains
            ?: return ActionExecutionResult.Failure("Couldn't find an installed app matching \"$appQuery\".")

        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return ActionExecutionResult.Failure("Unable to launch ${match.label}.")

        return try {
            context.startActivity(launchIntent)
            ActionExecutionResult.Success("Opening ${match.label}.")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("Failed to open ${match.label}: ${e.localizedMessage}")
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Dark GPT Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ActionExecutionResult.Success(String.format("Alarm configured for %02d:%02d.", hour, minute))
        } catch (e: Exception) {
            ActionExecutionResult.Failure("No clock app available to set alarms.")
        }
    }

    fun setTimer(seconds: Int, label: String): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Dark GPT Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            val mins = seconds / 60
            val rem = seconds % 60
            val desc = if (mins > 0) "${mins}m ${rem}s" else "${rem}s"
            ActionExecutionResult.Success("Timer set for $desc.")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("No clock app available to set timers.")
        }
    }

    fun openCamera(): ActionExecutionResult {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ActionExecutionResult.Success("Opening Camera.")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("Could not open Camera.")
        }
    }

    fun searchWeb(query: String): ActionExecutionResult {
        val encoded = Uri.encode(query.trim())
        val searchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(searchIntent)
            ActionExecutionResult.Success("Searching Google for \"$query\".")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("No web browser available to search \"$query\".")
        }
    }

    fun searchYouTube(query: String): ActionExecutionResult {
        val encoded = Uri.encode(query.trim())
        val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(ytIntent)
            ActionExecutionResult.Success("Searching YouTube for \"$query\".")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("Could not open YouTube search.")
        }
    }

    fun openSystemPanelOrSettings(target: String): ActionExecutionResult {
        val intent = when (target) {
            "wifi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_WIFI)
            } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }
            "internet" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            } else {
                Intent(Settings.ACTION_WIRELESS_SETTINGS)
            }
            "volume" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_VOLUME)
            } else {
                Intent(Settings.ACTION_SOUND_SETTINGS)
            }
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "location" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "display" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "battery" -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            "notifications" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "airplane" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            ActionExecutionResult.Success("Opened ${target.replaceFirstChar { it.uppercase() }} controls.")
        } catch (e: Exception) {
            val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallback)
            ActionExecutionResult.Success("Opened device Settings.")
        }
    }

    fun dispatchMediaKey(keyCode: Int, label: String): ActionExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            ActionExecutionResult.Success("Media command: $label.")
        } catch (e: Exception) {
            ActionExecutionResult.Failure("Could not send media control.")
        }
    }
}
