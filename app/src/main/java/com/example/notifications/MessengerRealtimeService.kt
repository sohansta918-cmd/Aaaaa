package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.R
import com.example.media.IncomingCallAlertPlayer
import com.example.model.CallRecord
import com.example.model.CallStatus
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Persistent remoteMessaging Foreground Service that keeps real-time Firestore listeners
 * AND a Source.SERVER watchdog loop alive for instant incoming calls and message notifications,
 * even when the app UI is swiped away or the device screen is locked.
 */
class MessengerRealtimeService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var callsRegistration: ListenerRegistration? = null
    private var chatsRegistration: ListenerRegistration? = null
    private var watchdogJob: Job? = null
    private var activeListeningUid: String? = null
    private val notifiedRingingCallIds = mutableSetOf<String>()
    private var serviceStartedAtMs: Long = 0L
    private var callWakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        serviceStartedAtMs = System.currentTimeMillis()
        ChatNotificationHelper.ensureChannels(this)
        promoteToForeground()

        val auth = Firebase.auth
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val uid = firebaseAuth.currentUser?.uid
            if (uid.isNullOrBlank()) {
                detachFirestoreListeners()
                releaseCallWakeLock()
                stopSelf()
            } else if (uid != activeListeningUid) {
                attachFirestoreListeners(uid)
            }
        }
        authListener = listener
        auth.addAuthStateListener(listener)

        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank()) {
            stopSelf()
        } else {
            attachFirestoreListeners(currentUid)
            schedulePeriodicWatchdog(applicationContext)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground()
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (uid != activeListeningUid) {
            attachFirestoreListeners(uid)
        }
        schedulePeriodicWatchdog(applicationContext)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (Firebase.auth.currentUser != null) {
            scheduleRestartWatchdog(applicationContext)
            MessageSyncWorker.triggerImmediateSync(applicationContext)
        }
    }

    override fun onDestroy() {
        authListener?.let { Firebase.auth.removeAuthStateListener(it) }
        authListener = null
        detachFirestoreListeners()
        releaseCallWakeLock()
        serviceScope.cancel()
        if (Firebase.auth.currentUser != null) {
            scheduleRestartWatchdog(applicationContext)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteToForeground() {
        val notification = ChatNotificationHelper.buildServiceForegroundNotification(this)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID_SERVICE,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                )
            } else {
                startForeground(NOTIFICATION_ID_SERVICE, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "startForeground warning: ${e.message}")
        }
    }

    private fun acquireCallWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (callWakeLock == null) {
                callWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "staSohan:IncomingCallLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (callWakeLock?.isHeld == false) {
                callWakeLock?.acquire(70_000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseCallWakeLock() {
        try {
            if (callWakeLock?.isHeld == true) {
                callWakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun attachFirestoreListeners(uid: String) {
        detachFirestoreListeners()
        activeListeningUid = uid
        val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))

        callsRegistration = db.collection("calls")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val calls = snapshot.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                handleCallsSnapshot(uid, calls)
            }

        chatsRegistration = db.collection("chats")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val rooms = snapshot.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                handleChatsSnapshot(uid, rooms)
            }

        // Active Source.SERVER watchdog loop so Doze/background socket stalls cannot miss calls or messages
        watchdogJob = serviceScope.launch {
            while (isActive) {
                delay(6_000L)
                if (Firebase.auth.currentUser?.uid != uid) break
                try {
                    val callSnap = db.collection("calls")
                        .whereArrayContains("memberUids", uid)
                        .get(Source.SERVER)
                        .await()
                    val calls = callSnap.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    handleCallsSnapshot(uid, calls)
                } catch (_: Exception) {
                }

                try {
                    val chatSnap = db.collection("chats")
                        .whereArrayContains("memberUids", uid)
                        .get(Source.SERVER)
                        .await()
                    val rooms = chatSnap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    handleChatsSnapshot(uid, rooms)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun handleCallsSnapshot(uid: String, calls: List<CallRecord>) {
        val incomingRinging = calls
            .filter { it.calleeUid == uid && it.resolvedStatus() == CallStatus.RINGING }
            .maxByOrNull { (it.createdAt ?: it.updatedAt)?.toDate()?.time ?: Long.MAX_VALUE }

        if (incomingRinging != null) {
            acquireCallWakeLock()
            if (notifiedRingingCallIds.add(incomingRinging.id)) {
                ChatNotificationHelper.showIncomingCallNotification(this, incomingRinging)
            }
            IncomingCallAlertPlayer.startRinging(this, incomingRinging.id)
        } else {
            releaseCallWakeLock()
            IncomingCallAlertPlayer.stopRinging()
            if (notifiedRingingCallIds.isNotEmpty()) {
                notifiedRingingCallIds.forEach { oldCallId ->
                    ChatNotificationHelper.cancelCallNotification(this, oldCallId)
                }
                notifiedRingingCallIds.clear()
            }
        }
    }

    private fun handleChatsSnapshot(uid: String, rooms: List<ChatRoom>) {
        val storedGlobal = ChatNotificationHelper.getLastNotifiedMs(this)
        val fallbackBaseline = if (storedGlobal > 0L) {
            storedGlobal
        } else {
            (serviceStartedAtMs - 60_000L).also {
                ChatNotificationHelper.updateLastNotifiedMs(this, it)
            }
        }

        rooms.forEach { room ->
            val msgTimeMs = (room.lastMessageAt ?: room.updatedAt)?.toDate()?.time ?: 0L
            val viewingSameChat = AppForegroundState.isActivityVisible &&
                AppForegroundState.activeChatId == room.id
            if (room.lastMessageSenderId.isNotBlank() &&
                room.lastMessageSenderId != uid &&
                uid !in room.mutedBy &&
                !viewingSameChat &&
                ChatNotificationHelper.shouldNotifyForChat(this, room.id, msgTimeMs, fallbackBaseline)
            ) {
                val syntheticMsg = ChatMessage(
                    id = "svc_${room.id}_$msgTimeMs",
                    chatId = room.id,
                    senderId = room.lastMessageSenderId,
                    senderName = room.memberNames[room.lastMessageSenderId] ?: room.displayTitleFor(uid),
                    messageType = room.lastMessageType,
                    text = room.lastMessageText,
                    createdAt = room.lastMessageAt ?: room.updatedAt
                )
                ChatNotificationHelper.showMessageNotification(this, room, syntheticMsg, uid)
            }
        }
    }

    private fun detachFirestoreListeners() {
        watchdogJob?.cancel()
        watchdogJob = null
        callsRegistration?.remove()
        callsRegistration = null
        chatsRegistration?.remove()
        chatsRegistration = null
        activeListeningUid = null
    }

    companion object {
        private const val TAG = "MessengerRealtimeSvc"
        private const val NOTIFICATION_ID_SERVICE = 4091
        private const val WATCHDOG_REQUEST_CODE = 4092
        private const val PERIODIC_WATCHDOG_REQUEST_CODE = 4093
        private const val PERIODIC_WATCHDOG_INTERVAL_MS = 180_000L

        fun scheduleRestartWatchdog(context: Context) {
            scheduleWatchdogAlarm(context, WATCHDOG_REQUEST_CODE, 1_200L)
        }

        fun schedulePeriodicWatchdog(context: Context) {
            scheduleWatchdogAlarm(context, PERIODIC_WATCHDOG_REQUEST_CODE, PERIODIC_WATCHDOG_INTERVAL_MS)
        }

        private fun scheduleWatchdogAlarm(context: Context, requestCode: Int, delayMs: Long) {
            if (Firebase.auth.currentUser == null) return
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, ServiceWatchdogReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                appCtx,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val triggerAt = SystemClock.elapsedRealtime() + delayMs
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                } else {
                    am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                }
            } catch (_: Exception) {
            }
        }

        fun startIfSignedIn(context: Context) {
            if (Firebase.auth.currentUser == null) return
            val appCtx = context.applicationContext
            schedulePeriodicWatchdog(appCtx)
            val intent = Intent(appCtx, MessengerRealtimeService::class.java)
            try {
                ContextCompat.startForegroundService(appCtx, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start foreground service: ${e.message}")
                MessageSyncWorker.triggerImmediateSync(appCtx)
                scheduleRestartWatchdog(appCtx)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            listOf(WATCHDOG_REQUEST_CODE, PERIODIC_WATCHDOG_REQUEST_CODE).forEach { code ->
                val pi = PendingIntent.getBroadcast(
                    appCtx,
                    code,
                    Intent(appCtx, ServiceWatchdogReceiver::class.java),
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) {
                    am?.cancel(pi)
                }
            }
            appCtx.stopService(Intent(appCtx, MessengerRealtimeService::class.java))
        }
    }
}
