package com.example.wheretogo

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper

internal class FeedbackService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val requestId = intent?.getStringExtra(EXTRA_REQUEST)
        val feedback = intent?.getStringExtra(EXTRA_TEXT)?.trim()
        if (requestId.isNullOrBlank() || feedback.isNullOrBlank() || feedback.length > MAX_LENGTH) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        ProjectRecords.feedback(this, FeedbackNote(requestId, feedback, System.currentTimeMillis())) { saved ->
            Handler(Looper.getMainLooper()).post {
                sendBroadcast(Intent(ACTION_COMPLETE)
                    .setPackage(packageName)
                    .putExtra(EXTRA_REQUEST, requestId)
                    .putExtra(EXTRA_SAVED, saved))
                stopSelfResult(startId)
            }
        }
        return START_NOT_STICKY
    }

    companion object {
        const val ACTION_COMPLETE = "com.example.wheretogo.FEEDBACK_SAVED"
        const val EXTRA_REQUEST = "feedback_request"
        const val EXTRA_TEXT = "feedback_text"
        const val EXTRA_SAVED = "feedback_saved"
        const val MAX_LENGTH = 1000
    }
}
