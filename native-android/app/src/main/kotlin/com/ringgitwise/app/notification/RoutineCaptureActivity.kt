package com.ringgitwise.app.notification

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Headless translucent activity triggered by:
 *  - Samsung Modes & Routines ("Open an app or do an app action" -> "Auto-Log Payment")
 *  - Deep links: ringgitwise://capture or ringgitwise://log?amount=...&title=...&source=...
 *  - Android Share Sheet (ACTION_SEND text/plain)
 *
 * Captures the payment immediately and finishes without stealing focus.
 */
class RoutineCaptureActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        finish()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val outcome = when {
            intent.data != null -> RoutineCaptureHelper.handleUri(applicationContext, intent.data)
            intent.action == Intent.ACTION_SEND && intent.type == "text/plain" -> {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                RoutineCaptureHelper.handlePayload(
                    context = applicationContext,
                    title = subject,
                    text = shared,
                    instant = AutoCaptureStore.isInstantMode(applicationContext)
                )
            }
            else -> {
                val amount = if (intent.hasExtra("amount")) {
                    intent.getDoubleExtra("amount", -1.0).takeIf { it > 0 }
                        ?: intent.getStringExtra("amount")?.toDoubleOrNull()
                } else null
                RoutineCaptureHelper.handlePayload(
                    context = applicationContext,
                    amount = amount,
                    title = intent.getStringExtra("title") ?: intent.getStringExtra("merchant"),
                    text = intent.getStringExtra("text") ?: intent.getStringExtra("raw_text"),
                    sourceIdOrName = intent.getStringExtra("source"),
                    category = intent.getStringExtra("category"),
                    method = intent.getStringExtra("method"),
                    note = intent.getStringExtra("note"),
                    instant = intent.getBooleanExtra("instant", AutoCaptureStore.isInstantMode(applicationContext)),
                    tolongBeli = intent.getBooleanExtra("tolong_beli", false)
                )
            }
        }
        Toast.makeText(applicationContext, outcome.message, Toast.LENGTH_SHORT).show()
    }
}
