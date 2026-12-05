package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.R
import com.example.media.IncomingCallAlertPlayer
import com.example.model.CallStatus
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra(ChatNotificationHelper.EXTRA_CALL_ID) ?: return
        val action = intent.action ?: return
        val pendingResult = goAsync()

        IncomingCallAlertPlayer.stopRinging()
        ChatNotificationHelper.cancelCallNotification(context, callId)

        val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

        when (action) {
            ACTION_DECLINE_CALL -> {
                db.collection("calls").document(callId)
                    .update(
                        mapOf(
                            "callStatus" to CallStatus.DECLINED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .addOnCompleteListener { pendingResult.finish() }
            }

            ACTION_ANSWER_CALL -> {
                val launchIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(ChatNotificationHelper.EXTRA_CALL_ID, callId)
                }
                context.startActivity(launchIntent)
                db.collection("calls").document(callId)
                    .update(
                        mapOf(
                            "callStatus" to CallStatus.ACTIVE.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .addOnCompleteListener { pendingResult.finish() }
            }

            else -> pendingResult.finish()
        }
    }

    companion object {
        const val ACTION_ANSWER_CALL = "com.example.notifications.ACTION_ANSWER_CALL"
        const val ACTION_DECLINE_CALL = "com.example.notifications.ACTION_DECLINE_CALL"
    }
}
