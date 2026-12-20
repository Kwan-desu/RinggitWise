package com.ringgitwise.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Exported background broadcast receiver for Tasker, MacroDroid, Samsung Good Lock Routines+,
 * and the in-app background capture test button.
 *
 * Runs purely in the background without launching any Activity or interrupting the foreground app.
 *
 * Action: com.ringgitwise.app.action.ROUTINE_CAPTURE
 * Optional extras: amount (Double/String), title/merchant (String), text/raw_text (String),
 * source (String), category (String), method (String), note (String), instant (Boolean),
 * tolong_beli (Boolean), silent (Boolean — suppress feedback Toast when true).
 * If no extras are passed, scans active status-bar payment notifications and logs the latest one.
 */
class RoutineCaptureReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null || intent.action != RoutineCaptureHelper.ACTION_ROUTINE_CAPTURE) return
        val amount = if (intent.hasExtra("amount")) {
            intent.getDoubleExtra("amount", -1.0).takeIf { it > 0 }
                ?: intent.getStringExtra("amount")?.toDoubleOrNull()
        } else null

        val outcome = RoutineCaptureHelper.handlePayload(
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
        if (!intent.getBooleanExtra(EXTRA_SILENT, false)) {
            Toast.makeText(context.applicationContext, outcome.message, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val EXTRA_SILENT = "silent"
    }
}
