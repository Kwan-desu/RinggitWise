package com.ringgitwise.app.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ringgitwise.app.MainActivity
import com.ringgitwise.app.R
import com.ringgitwise.app.data.NotificationTransactionParser
import com.ringgitwise.app.data.PaymentSourceRegistry
import com.ringgitwise.app.data.PendingCapturedTx
import com.ringgitwise.app.data.Transaction
import com.ringgitwise.app.data.WidgetBridge
import java.lang.ref.WeakReference
import java.util.Locale

class PaymentNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = WeakReference(this)
    }

    override fun onListenerDisconnected() {
        if (activeInstance?.get() === this) activeInstance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val ctx = applicationContext
        if (!AutoCaptureStore.isEnabled(ctx)) return
        processNotification(ctx, sbn, maxAgeMs = LIVE_MAX_AGE_MS)
    }

    companion object {
        const val CHANNEL_ID = "auto_capture_alerts"
        private const val LIVE_MAX_AGE_MS = 600_000L // 10 min: ignore stale replayed alerts on reconnect
        private const val ROUTINE_SCAN_MAX_AGE_MS = 900_000L // 15 min: ignore hours-old alerts in shade

        private val ignoredCategories = setOf(
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_PROMO,
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_CALL,
            Notification.CATEGORY_ALARM,
            Notification.CATEGORY_NAVIGATION,
            Notification.CATEGORY_SYSTEM
        )

        @Volatile
        private var activeInstance: WeakReference<PaymentNotificationListener>? = null

        /**
         * Unified notification processor for both live NotificationListenerService callbacks
         * and Samsung Modes & Routines active-notification scans.
         */
        private fun processNotification(
            ctx: Context,
            sbn: StatusBarNotification,
            maxAgeMs: Long,
            disabledSources: Set<String>? = null
        ): Transaction? {
            if (sbn.packageName == ctx.packageName) return null

            val notif = sbn.notification ?: return null
            val flags = notif.flags
            if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null
            if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return null
            if ((flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) return null
            if (notif.category != null && notif.category in ignoredCategories) return null

            val now = System.currentTimeMillis()
            if (maxAgeMs > 0L && sbn.postTime > 0L && now - sbn.postTime > maxAgeMs) {
                return null
            }

            val source = PaymentSourceRegistry.findByPackage(sbn.packageName) ?: return null
            val disabled = disabledSources ?: AutoCaptureStore.getDisabledSources(ctx)
            if (source.id in disabled) return null

            val extras = notif.extras ?: return null
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
            val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
            val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString()?.trim() }
                ?.filter { it.isNotBlank() }
                ?: emptyList()

            val eventTimeMs = sbn.postTime.takeIf { it > 0L } ?: now
            val captured = NotificationTransactionParser.parseWithSource(
                source = source,
                title = title,
                text = text,
                bigText = bigText,
                timestampMs = eventTimeMs,
                extraTextLines = textLines,
                subText = subText
            ) ?: return null

            val notifKey = sbn.key ?: "${sbn.packageName}:${sbn.id}"
            if (AutoCaptureStore.isDuplicateAndRecord(
                    context = ctx,
                    amount = captured.amount,
                    timestampMs = eventTimeMs,
                    notifKey = notifKey,
                    sourceId = source.id,
                    merchant = captured.title,
                    rawSnippet = captured.rawSnippet
                )
            ) {
                return null
            }

            val tx = captured.toTransaction()
            if (AutoCaptureStore.isInstantMode(ctx)) {
                AutoCaptureStore.recordLoggedTransaction(ctx, tx)
                WidgetBridge.requestRefresh(ctx)
                postInstantAlert(ctx, tx)
            } else {
                AutoCaptureStore.addPending(ctx, captured)
                postReviewAlert(ctx, captured)
            }
            return tx
        }

        /**
         * Called by Samsung Modes & Routines (via RoutineCaptureHelper) to immediately scan
         * currently active status-bar payment notifications and log the latest uncaptured one.
         */
        fun captureLatestActivePayment(ctx: Context): Transaction? {
            val service = activeInstance?.get() ?: return null
            val active = runCatching { service.activeNotifications }.getOrNull() ?: return null
            val disabled = AutoCaptureStore.getDisabledSources(ctx)

            val sorted = active.sortedByDescending { it.postTime }
            for (sbn in sorted) {
                val tx = processNotification(ctx, sbn, maxAgeMs = ROUTINE_SCAN_MAX_AGE_MS, disabledSources = disabled)
                if (tx != null) return tx
            }
            return null
        }

        fun postInstantAlert(ctx: Context, tx: Transaction) {
        if (!canPostAlerts(ctx)) return
        ensureChannel(ctx)

        val notifId = AutoCaptureStore.notifIdFor(tx.id)
        val tapIntent = PendingIntent.getActivity(
            ctx,
            notifId * 10 + 1,
            Intent(ctx, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_AUTO_CAPTURE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val undoIntent = PendingIntent.getBroadcast(
            ctx,
            notifId * 10 + 2,
            Intent(ctx, AutoCaptureActionReceiver::class.java)
                .setAction(AutoCaptureActionReceiver.ACTION_UNDO_LOG)
                .putExtra(AutoCaptureActionReceiver.EXTRA_TX_ID, tx.id)
                .putExtra(AutoCaptureActionReceiver.EXTRA_NOTIF_ID, notifId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val tolongIntent = PendingIntent.getBroadcast(
            ctx,
            notifId * 10 + 3,
            Intent(ctx, AutoCaptureActionReceiver::class.java)
                .setAction(AutoCaptureActionReceiver.ACTION_MARK_TOLONG_BELI)
                .putExtra(AutoCaptureActionReceiver.EXTRA_TX_ID, tx.id)
                .putExtra(AutoCaptureActionReceiver.EXTRA_NOTIF_ID, notifId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bill)
            .setContentTitle("Logged ${String.format(Locale.US, "RM %,.2f", tx.amount)} • ${tx.title}")
            .setContentText("${tx.category} • ${tx.method}")
            .setContentIntent(tapIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(0, "Undo", undoIntent)
            .addAction(0, "Tolong Beli", tolongIntent)

        try {
            NotificationManagerCompat.from(ctx).notify(notifId, builder.build())
        } catch (_: SecurityException) {}
    }

        fun postReviewAlert(ctx: Context, captured: PendingCapturedTx) {
        if (!canPostAlerts(ctx)) return
        ensureChannel(ctx)

        val notifId = AutoCaptureStore.notifIdFor(captured.id)
        val tapIntent = PendingIntent.getActivity(
            ctx,
            notifId * 10 + 1,
            Intent(ctx, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_AUTO_CAPTURE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val approveIntent = PendingIntent.getBroadcast(
            ctx,
            notifId * 10 + 2,
            Intent(ctx, AutoCaptureActionReceiver::class.java)
                .setAction(AutoCaptureActionReceiver.ACTION_APPROVE_PENDING)
                .putExtra(AutoCaptureActionReceiver.EXTRA_PENDING_ID, captured.id)
                .putExtra(AutoCaptureActionReceiver.EXTRA_NOTIF_ID, notifId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = PendingIntent.getBroadcast(
            ctx,
            notifId * 10 + 3,
            Intent(ctx, AutoCaptureActionReceiver::class.java)
                .setAction(AutoCaptureActionReceiver.ACTION_DISMISS_PENDING)
                .putExtra(AutoCaptureActionReceiver.EXTRA_PENDING_ID, captured.id)
                .putExtra(AutoCaptureActionReceiver.EXTRA_NOTIF_ID, notifId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bill)
            .setContentTitle("Detected ${String.format(Locale.US, "RM %,.2f", captured.amount)} • ${captured.title}")
            .setContentText("${captured.category} • ${captured.method}")
            .setContentIntent(tapIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Add Expense", approveIntent)
            .addAction(0, "Dismiss", dismissIntent)

        try {
            NotificationManagerCompat.from(ctx).notify(notifId, builder.build())
        } catch (_: SecurityException) {}
    }

    private fun canPostAlerts(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Auto-Capture Expense Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Confirms expenses detected from bank, eWallet, and Samsung Pay notifications"
        }
        mgr.createNotificationChannel(channel)
    }
    }
}
