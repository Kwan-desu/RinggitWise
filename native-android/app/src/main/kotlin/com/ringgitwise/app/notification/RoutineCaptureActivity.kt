package com.ringgitwise.app.notification

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast

/**
 * Headless translucent activity for manual capture triggers:
 *  - App shortcut ("Auto-Log Payment")
 *  - Deep links: ringgitwise://capture or ringgitwise://log?amount=...&title=...&source=...
 *  - Android Share Sheet (ACTION_SEND text/plain)
 *
 * Runs in an isolated task (empty taskAffinity, singleInstance, excludeFromRecents, no animation)
 * so manual invocations never clobber or close the main RinggitWise task.
 * Automatic background capture is handled by PaymentNotificationListener and RoutineCaptureReceiver.
 */
class RoutineCaptureActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        disableTransitions()
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        finish()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
        finish()
    }

    override fun finish() {
        super.finish()
        disableTransitions()
    }

    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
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
