package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val TAG = "DarkGptNotif"

data class CapturedMessage(
    val key: String,
    val packageName: String,
    val appName: String,
    val sender: String,
    val body: String,
    val timestampMillis: Long,
    val canDirectReply: Boolean,
    val replyAction: Notification.Action?,
    val contentIntent: PendingIntent?,
    val isRead: Boolean = false
)

object NotificationInboxRepository {
    private val _messages = MutableStateFlow<List<CapturedMessage>>(emptyList())
    val messages: StateFlow<List<CapturedMessage>> = _messages.asStateFlow()

    private val _isListenerConnected = MutableStateFlow(false)
    val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()

    fun setConnected(connected: Boolean) {
        _isListenerConnected.value = connected
    }

    fun upsertMessage(message: CapturedMessage) {
        _messages.update { current ->
            val filtered = current.filterNot { it.key == message.key }
            (listOf(message) + filtered).take(40)
        }
    }

    fun removeByKey(key: String) {
        _messages.update { current -> current.filterNot { it.key == key } }
    }

    fun markAllRead() {
        _messages.update { list -> list.map { it.copy(isRead = true) } }
    }

    fun clearAll() {
        _messages.value = emptyList()
    }

    fun sendDirectReply(context: Context, message: CapturedMessage, replyText: String): Boolean {
        val action = message.replyAction ?: return false
        val remoteInput = action.remoteInputs?.firstOrNull() ?: return false
        return try {
            val intent = Intent()
            val bundle = Bundle().apply {
                putCharSequence(remoteInput.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(action.remoteInputs, intent, bundle)
            action.actionIntent.send(context, 0, intent)
            _messages.update { list ->
                list.map { if (it.key == message.key) it.copy(isRead = true) else it }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send direct reply via RemoteInput", e)
            false
        }
    }

    fun isNotificationAccessEnabled(context: Context): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val cn = ComponentName(context, DarkGptNotificationListenerService::class.java)
        return enabledListeners.contains(cn.flattenToString()) ||
            enabledListeners.contains(cn.flattenToShortString())
    }
}

class DarkGptNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationInboxRepository.setConnected(true)
        try {
            activeNotifications?.forEach { processSbn(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading active notifications", e)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NotificationInboxRepository.setConnected(false)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        processSbn(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.key?.let { NotificationInboxRepository.removeByKey(it) }
    }

    private fun processSbn(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.isOngoing) return
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val body = (bigText?.takeIf { it.isNotBlank() } ?: text).orEmpty()

        if (title.isBlank() && body.isBlank()) return

        val appLabel = try {
            val appInfo = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            sbn.packageName.substringAfterLast('.')
        }

        val replyAction = notification.actions?.firstOrNull { action ->
            !action.remoteInputs.isNullOrEmpty()
        }

        NotificationInboxRepository.upsertMessage(
            CapturedMessage(
                key = sbn.key,
                packageName = sbn.packageName,
                appName = appLabel,
                sender = title.ifBlank { appLabel },
                body = body.ifBlank { "(Notification with no text body)" },
                timestampMillis = sbn.postTime,
                canDirectReply = replyAction != null,
                replyAction = replyAction,
                contentIntent = notification.contentIntent
            )
        )
    }
}
