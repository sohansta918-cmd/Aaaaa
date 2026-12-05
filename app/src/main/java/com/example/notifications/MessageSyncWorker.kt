package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.ChatRepository
import com.example.media.IncomingCallAlertPlayer
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

class MessageSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val currentUser = Firebase.auth.currentUser ?: return Result.success()
        val uid = currentUser.uid
        ChatNotificationHelper.ensureChannels(applicationContext)
        MessengerRealtimeService.startIfSignedIn(applicationContext)

        val repo = ChatRepository(applicationContext)

        // 1. Check any active ringing incoming calls missed while disconnected
        val ringingCalls = repo.fetchIncomingRingingCalls(uid)
        val latestRinging = ringingCalls.firstOrNull()
        if (latestRinging != null) {
            ChatNotificationHelper.showIncomingCallNotification(applicationContext, latestRinging)
            IncomingCallAlertPlayer.startRinging(applicationContext, latestRinging.id)
        }

        // 2. Check missed messages while offline or killed
        val storedSinceMs = ChatNotificationHelper.getLastNotifiedMs(applicationContext)
        val sinceMs = if (storedSinceMs > 0L) storedSinceMs else (System.currentTimeMillis() - 60_000L)
        val unreadItems = repo.fetchRecentUnreadSummaries(uid, (sinceMs - 60_000L).coerceAtLeast(0L))
        unreadItems.forEach { (room, msg) ->
            val msgMs = msg.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            val viewingSameChat = AppForegroundState.isActivityVisible &&
                AppForegroundState.activeChatId == room.id
            if (!viewingSameChat &&
                ChatNotificationHelper.shouldNotifyForChat(applicationContext, room.id, msgMs, sinceMs)
            ) {
                ChatNotificationHelper.showMessageNotification(applicationContext, room, msg, uid)
            }
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "sta_sohan_periodic_msg_sync"
        private const val IMMEDIATE_WORK_NAME = "sta_sohan_immediate_msg_sync"

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<MessageSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun triggerImmediateSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<MessageSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
