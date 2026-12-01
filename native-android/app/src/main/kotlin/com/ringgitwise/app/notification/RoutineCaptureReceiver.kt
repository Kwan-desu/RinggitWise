package com.ringgitwise.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Exported broadcast receiver for Samsung Good Lock Routines+, Tasker, or MacroDroid.
 *
 * Action: com.ringgitwise.app.action.ROUTINE_CAPTURE
 * Optional extras: amount (Double/String), title/merchant (String), text/raw_text (String),
 * source (String), category (String), method (String), note (String), instant (Boolean),
 * tolong_beli (Boolean).
 * If no extras are passed, scans active status-bar payment notifications and logs the latest one.
 */
class RoutineCaptureReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null || intent.action != RoutineCaptureHelper.ACTION_ROUTINE_CAPTURE) return
        val amount = if (intent.hasExtra("amount")) {
            intent.getDoubleExtra("amount", -1.0).takeIf { it > 0 }
                ?: intent.getStringExtra("amount")?.toDoubleOrNull()
        } else null

        RoutineCaptureHelper.handlePayload(
            context = context.applicationContext,
            amount = amount,
            title = intent.getStringExtra("title") ?: intent.getStringExtra("merchant"),
            text = intent.getStringExtra("text") ?: intent.getStringExtra("raw_text"),
            sourceIdOrName = intent.getStringExtra("source"),
            category = intent.getStringExtra("category"),
            method = intent.getStringExtra("method"),
            note = intent.getStringExtra("note"),
            instant = intent.getBooleanExtra("instant", AutoCaptureStore.isInstantMode(context.applicationContext)),
            tolongBeli = intent.getBooleanExtra("tolong_beli", false)
        )
    }
}
