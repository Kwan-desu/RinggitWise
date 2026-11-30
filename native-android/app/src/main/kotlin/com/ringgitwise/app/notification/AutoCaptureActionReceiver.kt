package com.ringgitwise.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

class AutoCaptureActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)

        when (intent.action) {
            ACTION_UNDO_LOG -> {
                val txId = intent.getStringExtra(EXTRA_TX_ID).orEmpty()
                if (txId.isNotBlank()) {
                    AutoCaptureStore.undoLoggedTransaction(context.applicationContext, txId)
                }
            }
            ACTION_MARK_TOLONG_BELI -> {
                val txId = intent.getStringExtra(EXTRA_TX_ID).orEmpty()
                if (txId.isNotBlank()) {
                    AutoCaptureStore.markLoggedAsTolongBeli(context.applicationContext, txId)
                }
            }
            ACTION_APPROVE_PENDING -> {
                val pendingId = intent.getStringExtra(EXTRA_PENDING_ID).orEmpty()
                if (pendingId.isNotBlank()) {
                    val removed = AutoCaptureStore.removePending(context.applicationContext, pendingId)
                    if (removed != null) {
                        AutoCaptureStore.recordLoggedTransaction(context.applicationContext, removed.toTransaction())
                    }
                }
            }
            ACTION_DISMISS_PENDING -> {
                val pendingId = intent.getStringExtra(EXTRA_PENDING_ID).orEmpty()
                if (pendingId.isNotBlank()) {
                    AutoCaptureStore.removePending(context.applicationContext, pendingId)
                }
            }
        }

        if (notifId > 0) {
            try {
                NotificationManagerCompat.from(context).cancel(notifId)
            } catch (_: Exception) {}
        }
    }

    companion object {
        const val ACTION_UNDO_LOG = "com.ringgitwise.app.action.UNDO_LOG"
        const val ACTION_MARK_TOLONG_BELI = "com.ringgitwise.app.action.MARK_TOLONG_BELI"
        const val ACTION_APPROVE_PENDING = "com.ringgitwise.app.action.APPROVE_PENDING"
        const val ACTION_DISMISS_PENDING = "com.ringgitwise.app.action.DISMISS_PENDING"

        const val EXTRA_TX_ID = "extra_tx_id"
        const val EXTRA_PENDING_ID = "extra_pending_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
