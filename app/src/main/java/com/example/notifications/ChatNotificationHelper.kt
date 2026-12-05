package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.CallRecord
import com.example.model.CallType
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.MessageType

object ChatNotificationHelper {
    const val CHANNEL_MESSAGES = "sta_sohan_messages"
    const val CHANNEL_CALLS = "sta_sohan_calls_v2"
    const val CHANNEL_SERVICE = "sta_sohan_realtime_service"
    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val EXTRA_CALL_ID = "extra_call_id"
    const val EXTRA_CALL_ANSWER = "extra_call_answer"

    private const val PREFS_NAME = "sta_sohan_notif_prefs"
    private const val KEY_LAST_NOTIFIED_MS = "last_notified_ms"
    private val notifiedMessageKeys = LinkedHashSet<String>()

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                context.getString(R.string.notification_channel_messages),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming chats, photos, videos, and voice notes"
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val callChannel = NotificationChannel(
                CHANNEL_CALLS,
                context.getString(R.string.notification_channel_calls),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming audio and video call alerts"
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 700L, 400L, 700L, 400L)
                setBypassDnd(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .build()
                )
            }
            val serviceChannel = NotificationChannel(
                CHANNEL_SERVICE,
                context.getString(R.string.notification_channel_service),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Keeps incoming calls and messages connected in background"
                enableVibration(false)
                setShowBadge(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(msgChannel)
            nm.createNotificationChannel(callChannel)
            nm.createNotificationChannel(serviceChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canUseFullScreenCalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openFullScreenIntentSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                )
            }
        }
    }

    @Synchronized
    fun getLastNotifiedMs(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_LAST_NOTIFIED_MS, 0L)
    }

    @Synchronized
    fun updateLastNotifiedMs(context: Context, timestampMs: Long) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getLong(KEY_LAST_NOTIFIED_MS, 0L)
        if (timestampMs > current) {
            prefs.edit().putLong(KEY_LAST_NOTIFIED_MS, timestampMs).apply()
        }
    }

    @Synchronized
    fun shouldNotifyForChat(
        context: Context,
        chatId: String,
        msgTimeMs: Long,
        fallbackBaselineMs: Long
    ): Boolean {
        if (msgTimeMs <= 0L) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val perChatKey = "chat_ts_$chatId"
        val storedChatTs = prefs.getLong(perChatKey, 0L)
        val effectiveBaseline = if (storedChatTs > 0L) storedChatTs else fallbackBaselineMs
        if (msgTimeMs <= effectiveBaseline) return false
        if (!markMessageNotified(chatId, msgTimeMs)) return false
        prefs.edit().putLong(perChatKey, msgTimeMs).apply()
        updateLastNotifiedMs(context, msgTimeMs)
        return true
    }

    @Synchronized
    fun markMessageNotified(chatId: String, timestampMs: Long): Boolean {
        val key = "${chatId}_$timestampMs"
        if (!notifiedMessageKeys.add(key)) {
            return false
        }
        if (notifiedMessageKeys.size > 200) {
            val first = notifiedMessageKeys.firstOrNull()
            if (first != null) notifiedMessageKeys.remove(first)
        }
        return true
    }

    fun buildServiceForegroundNotification(context: Context): Notification {
        ensureChannels(context)
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            4091,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_launcher_art)
            .setContentTitle(context.getString(R.string.service_running_title))
            .setContentText(context.getString(R.string.service_running_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun showMessageNotification(
        context: Context,
        room: ChatRoom,
        message: ChatMessage,
        currentUid: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val previewText = when (message.resolvedType()) {
            MessageType.TEXT -> message.text
            MessageType.IMAGE -> "Photo" + if (message.text.isNotBlank()) ": ${message.text}" else ""
            MessageType.VIDEO -> "Video" + if (!message.mediaName.isNullOrBlank()) " (${message.mediaName})" else ""
            MessageType.VOICE -> "Voice message (${message.mediaDurationSec ?: 0}s)"
            MessageType.DOCUMENT -> message.mediaName ?: "Document"
        }

        val title = if (room.groupChat && room.title.isNotBlank()) {
            "${room.title} • ${message.senderName}"
        } else {
            message.senderName.ifBlank { room.displayTitleFor(currentUid) }
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CHAT_ID, room.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            room.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_art)
            .setContentTitle(title)
            .setContentText(previewText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(previewText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(room.id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    fun showIncomingCallNotification(context: Context, call: CallRecord) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val callerName = call.callerName.ifBlank { "Friend" }
        val label = if (call.resolvedType() == CallType.VIDEO) "Incoming Video Call" else "Incoming Audio Call"

        val fullScreenIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CALL_ID, call.id)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            call.id.hashCode(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CALL_ID, call.id)
            putExtra(EXTRA_CALL_ANSWER, true)
        }
        val answerPendingIntent = PendingIntent.getActivity(
            context,
            call.id.hashCode() * 31 + 2,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = CallActionReceiver.ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, call.id)
        }
        val declinePendingIntent = PendingIntent.getBroadcast(
            context,
            call.id.hashCode() * 31 + 1,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callerPerson = Person.Builder()
            .setName(callerName)
            .setImportant(true)
            .build()

        val callStyle = NotificationCompat.CallStyle.forIncomingCall(
            callerPerson,
            declinePendingIntent,
            answerPendingIntent
        ).setIsVideo(call.resolvedType() == CallType.VIDEO)

        val notification = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_launcher_art)
            .setContentTitle(callerName)
            .setContentText(label)
            .setStyle(callStyle)
            .addPerson(callerPerson)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(call.id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        if (callId.isBlank()) return
        try {
            NotificationManagerCompat.from(context).cancel(callId.hashCode())
        } catch (_: Exception) {
        }
    }
}
