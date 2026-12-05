package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Watchdog receiver invoked by AlarmManager (setAndAllowWhileIdle) after app swipe-removal
 * or process termination so incoming call and message listeners immediately resume.
 */
class ServiceWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appCtx = context.applicationContext
        ChatNotificationHelper.ensureChannels(appCtx)
        MessageSyncWorker.schedulePeriodicSync(appCtx)
        MessageSyncWorker.triggerImmediateSync(appCtx)
        MessengerRealtimeService.schedulePeriodicWatchdog(appCtx)
        MessengerRealtimeService.startIfSignedIn(appCtx)
    }
}
