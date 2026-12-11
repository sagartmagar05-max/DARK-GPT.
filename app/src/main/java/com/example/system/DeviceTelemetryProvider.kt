package com.example.system

import android.Manifest
import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

data class DeviceTelemetry(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val batteryTempCelsius: Float = 0f,
    val ramUsedGb: Float = 0f,
    val ramTotalGb: Float = 0f,
    val storageUsedGb: Float = 0f,
    val storageTotalGb: Float = 0f,
    val wifiConnected: Boolean = false,
    val cellularConnected: Boolean = false,
    val bluetoothEnabled: Boolean? = null,
    val airplaneModeOn: Boolean = false,
    val mediaVolumePercent: Int = 0,
    val ringVolumePercent: Int = 0,
    val ringerModeLabel: String = "Normal",
    val brightnessPercent: Int = 50,
    val hasFlashlight: Boolean = false,
    val deviceModel: String = Build.MODEL,
    val androidVersion: String = Build.VERSION.RELEASE,
    val uptimeFormatted: String = "",
    val currentTimeFormatted: String = "",
    val currentDateFormatted: String = ""
)

class DeviceTelemetryProvider(private val context: Context) {

    fun snapshot(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024f * 1024f * 1024f)
        val availRamGb = memInfo.availMem / (1024f * 1024f * 1024f)
        val usedRamGb = (totalRamGb - availRamGb).coerceAtLeast(0f)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorage = stat.totalBytes / (1024f * 1024f * 1024f)
        val availStorage = stat.availableBytes / (1024f * 1024f * 1024f)
        val usedStorage = (totalStorage - availStorage).coerceAtLeast(0f)

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val wifiOn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cellOn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true

        val btEnabled = readBluetoothState()

        val airplaneOn = Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0
        ) == 1

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val mediaMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val mediaCur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val ringMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
        val ringCur = audioManager.getStreamVolume(AudioManager.STREAM_RING)
        val ringerLabel = when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Normal"
        }

        val brightnessRaw = try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (_: Exception) {
            128
        }
        val brightnessPct = ((brightnessRaw / 255f) * 100).toInt().coerceIn(0, 100)

        val hasFlash = try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cameraManager.cameraIdList.any { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            false
        }

        val uptimeMinutes = SystemClock.elapsedRealtime() / 60_000L
        val uptimeHours = uptimeMinutes / 60L
        val uptimeRemMins = uptimeMinutes % 60L
        val uptimeStr = if (uptimeHours > 0) "${uptimeHours}h ${uptimeRemMins}m" else "${uptimeRemMins}m"

        val now = Date()
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
        val dateFmt = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(now)

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempCelsius = tempTenths / 10f,
            ramUsedGb = usedRamGb,
            ramTotalGb = totalRamGb,
            storageUsedGb = usedStorage,
            storageTotalGb = totalStorage,
            wifiConnected = wifiOn,
            cellularConnected = cellOn,
            bluetoothEnabled = btEnabled,
            airplaneModeOn = airplaneOn,
            mediaVolumePercent = (mediaCur * 100) / mediaMax,
            ringVolumePercent = (ringCur * 100) / ringMax,
            ringerModeLabel = ringerLabel,
            brightnessPercent = brightnessPct,
            hasFlashlight = hasFlash,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE}",
            uptimeFormatted = uptimeStr,
            currentTimeFormatted = timeFmt,
            currentDateFormatted = dateFmt
        )
    }

    private fun readBluetoothState(): Boolean? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return null
            }
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            manager?.adapter?.isEnabled
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun getInstalledLauncherApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList = pm.queryIntentActivities(intent, 0)
        return resolveList
            .asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .map {
                InstalledAppInfo(
                    label = it.loadLabel(pm).toString(),
                    packageName = it.activityInfo.packageName
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    fun formatSpokenReport(t: DeviceTelemetry, nepaliStyle: Boolean): String {
        val chargeNote = if (t.isCharging) "charging" else "on battery"
        val netNote = when {
            t.wifiConnected -> "Wi-Fi connected"
            t.cellularConnected -> "Mobile data connected"
            else -> "Offline"
        }
        val btNote = when (t.bluetoothEnabled) {
            true -> "Bluetooth on"
            false -> "Bluetooth off"
            null -> "Bluetooth permission not granted"
        }
        return if (nepaliStyle) {
            "Tapai ko ${t.deviceModel} ma battery ${t.batteryPercent} percent cha ($chargeNote). " +
                "RAM ${String.format(Locale.US, "%.1f", t.ramUsedGb)} of ${String.format(Locale.US, "%.1f", t.ramTotalGb)} GB, " +
                "Storage ${String.format(Locale.US, "%.1f", t.storageUsedGb)} of ${String.format(Locale.US, "%.1f", t.storageTotalGb)} GB use bhayeko cha. " +
                "Network: $netNote, $btNote. Volume ${t.mediaVolumePercent} percent ra ringer ${t.ringerModeLabel} mode ma cha. " +
                "Ahile samaya ${t.currentTimeFormatted} bhayo."
        } else {
            "Your ${t.deviceModel} running ${t.androidVersion} is at ${t.batteryPercent}% battery ($chargeNote, ${t.batteryTempCelsius}°C). " +
                "RAM: ${String.format(Locale.US, "%.1f", t.ramUsedGb)}/${String.format(Locale.US, "%.1f", t.ramTotalGb)} GB. " +
                "Storage: ${String.format(Locale.US, "%.1f", t.storageUsedGb)}/${String.format(Locale.US, "%.1f", t.storageTotalGb)} GB used. " +
                "Network: $netNote, $btNote. Media volume ${t.mediaVolumePercent}%, ringer ${t.ringerModeLabel}, brightness ${t.brightnessPercent}%."
        }
    }
}
