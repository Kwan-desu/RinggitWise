package com.ringgitwise.app.notification

import android.content.Context
import android.net.Uri
import com.ringgitwise.app.data.NotificationTransactionParser
import com.ringgitwise.app.data.PaymentSourceRegistry
import com.ringgitwise.app.data.PendingCapturedTx
import com.ringgitwise.app.data.StatementParser
import com.ringgitwise.app.data.Transaction
import com.ringgitwise.app.data.WidgetBridge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared handler for Samsung Modes & Routines, deep links (ringgitwise://capture or ringgitwise://log),
 * Android App Shortcuts, and broadcast automation triggers.
 */
object RoutineCaptureHelper {

    const val ACTION_ROUTINE_CAPTURE = "com.ringgitwise.app.action.ROUTINE_CAPTURE"

    private const val MAX_AMOUNT = 500_000.0

    data class CaptureOutcome(val logged: Boolean, val message: String, val tx: Transaction? = null)

    fun handleUri(context: Context, uri: Uri?): CaptureOutcome {
        if (uri == null) return captureFromActiveNotifications(context)
        val amount = uri.getQueryParameter("amount")?.toDoubleOrNull()
        val title = uri.getQueryParameter("title") ?: uri.getQueryParameter("merchant")
        val text = uri.getQueryParameter("text") ?: uri.getQueryParameter("raw")
        val sourceParam = uri.getQueryParameter("source")
        val category = uri.getQueryParameter("category")
        val method = uri.getQueryParameter("method")
        val note = uri.getQueryParameter("note")
        val instant = uri.getQueryParameter("instant")?.lowercase(Locale.ROOT)?.let { it != "false" && it != "0" } ?: true
        val tolongBeli = uri.getQueryParameter("tolong_beli")?.lowercase(Locale.ROOT)?.let { it == "true" || it == "1" } ?: false

        return handlePayload(
            context = context,
            amount = amount,
            title = title,
            text = text,
            sourceIdOrName = sourceParam,
            category = category,
            method = method,
            note = note,
            instant = instant,
            tolongBeli = tolongBeli
        )
    }

    fun handlePayload(
        context: Context,
        amount: Double? = null,
        title: String? = null,
        text: String? = null,
        sourceIdOrName: String? = null,
        category: String? = null,
        method: String? = null,
        note: String? = null,
        instant: Boolean = true,
        tolongBeli: Boolean = false
    ): CaptureOutcome {
        val ctx = context.applicationContext
        val now = System.currentTimeMillis()

        // Any app or link can send an amount, so refuse ones that would break the totals
        if (amount != null && !(amount > 0.0 && amount <= MAX_AMOUNT)) return CaptureOutcome(false, "That amount isn't valid")

        // 1. Explicit amount provided (e.g. ringgitwise://log?amount=15.90&title=ZUS+COFFEE)
        if (amount != null) {
            val source = resolveSource(sourceIdOrName)
            val resolvedTitle = title?.trim()?.takeIf { it.isNotBlank() } ?: source?.displayName ?: "Samsung Routine Expense"
            val resolvedMethod = method?.trim()?.takeIf { it.isNotBlank() } ?: source?.methodLabel ?: "Samsung Pay"
            val resolvedCategory = when {
                tolongBeli -> "Tolong Beli (Help Buy)"
                !category.isNullOrBlank() -> category.trim()
                else -> StatementParser.autoCategorize(resolvedTitle, text.orEmpty())
            }
            val dedupKey = "routine:${source?.id ?: "direct"}:${resolvedTitle.lowercase(Locale.ROOT)}"
            if (AutoCaptureStore.isDuplicateAndRecord(
                    context = ctx,
                    amount = amount,
                    timestampMs = now,
                    notifKey = dedupKey,
                    sourceId = source?.id ?: "routine",
                    merchant = resolvedTitle,
                    rawSnippet = text.orEmpty()
                )
            ) {
                return CaptureOutcome(false, "Already logged recently")
            }
            val tx = Transaction(
                date = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date(now)),
                time = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(now)),
                title = resolvedTitle,
                amount = amount,
                type = "debit",
                category = resolvedCategory,
                method = resolvedMethod,
                note = note?.trim()?.takeIf { it.isNotBlank() } ?: "Auto-logged via Samsung Routine",
                isHelpBuy = tolongBeli,
                sourceId = source?.id.orEmpty(),
                sourceText = text.orEmpty().take(240)
            )
            return commitTransaction(ctx, tx, instant, source?.id ?: "routine", source?.displayName ?: "Samsung Routine", text.orEmpty())
        }

        // 2. Raw notification / shared text provided — parse with NotificationTransactionParser
        val combinedText = listOfNotNull(title?.trim(), text?.trim()).filter { it.isNotBlank() }.joinToString("\n")
        if (combinedText.isNotBlank()) {
            val source = resolveSource(sourceIdOrName)
                ?: PaymentSourceRegistry.sources.firstOrNull { it.id == "samsung_pay" }
                ?: PaymentSourceRegistry.sources.first()
            val parsed = NotificationTransactionParser.parseWithSource(
                source = source,
                title = title.orEmpty(),
                text = text ?: title.orEmpty(),
                bigText = text.orEmpty(),
                timestampMs = now
            )
            if (parsed != null) {
                val dedupKey = "routine:${source.id}:${parsed.title.lowercase(Locale.ROOT)}"
                if (AutoCaptureStore.isDuplicateAndRecord(
                        context = ctx,
                        amount = parsed.amount,
                        timestampMs = now,
                        notifKey = dedupKey,
                        sourceId = source.id,
                        merchant = parsed.title,
                        rawSnippet = parsed.rawSnippet
                    )
                ) {
                    return CaptureOutcome(false, "Already logged recently")
                }
                val tx = parsed.toTransaction(asTolongBeli = tolongBeli).copy(
                    category = if (!category.isNullOrBlank() && !tolongBeli) category.trim() else parsed.toTransaction(tolongBeli).category,
                    method = if (!method.isNullOrBlank()) method.trim() else parsed.method,
                    note = note?.trim()?.takeIf { it.isNotBlank() } ?: "Auto-logged via Samsung Routine (${source.displayName})"
                )
                return commitTransaction(ctx, tx, instant, source.id, source.displayName, combinedText)
            }
            // Fallback: try StatementParser on free-form text
            val fallbackTx = StatementParser.parseFinancialText(combinedText).firstOrNull { it.amount > 0 }
            if (fallbackTx != null) {
                val dedupKey = "routine:text:${fallbackTx.title.lowercase(Locale.ROOT)}"
                if (AutoCaptureStore.isDuplicateAndRecord(
                        context = ctx,
                        amount = fallbackTx.amount,
                        timestampMs = now,
                        notifKey = dedupKey,
                        sourceId = "routine",
                        merchant = fallbackTx.title,
                        rawSnippet = combinedText
                    )
                ) {
                    return CaptureOutcome(false, "Already logged recently")
                }
                val tx = fallbackTx.copy(
                    time = fallbackTx.time.ifBlank { SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(now)) },
                    method = if (fallbackTx.method == StatementParser.UNKNOWN_METHOD) lastMethod(ctx) else fallbackTx.method,
                    note = note?.trim()?.takeIf { it.isNotBlank() } ?: "Auto-logged via Samsung Routine",
                    isHelpBuy = tolongBeli
                )
                return commitTransaction(ctx, tx, instant, "routine", "Samsung Routine", combinedText)
            }
            return CaptureOutcome(false, "No RM payment amount found in text")
        }

        // 3. No payload (Samsung Routine App Action / ringgitwise://capture) — scan active payment notifications
        return captureFromActiveNotifications(ctx)
    }

    fun captureFromActiveNotifications(context: Context): CaptureOutcome {
        val ctx = context.applicationContext
        if (!AutoCaptureStore.isNotificationAccessGranted(ctx)) {
            return CaptureOutcome(false, "Enable Notification Access in RinggitWise Auto-Capture")
        }
        val capturedTx = PaymentNotificationListener.captureLatestActivePayment(ctx)
        return if (capturedTx != null) {
            CaptureOutcome(
                logged = true,
                message = "Logged ${String.format(Locale.US, "RM %,.2f", capturedTx.amount)} • ${capturedTx.title}",
                tx = capturedTx
            )
        } else {
            CaptureOutcome(false, "No new payment notification to log")
        }
    }

    private fun commitTransaction(
        ctx: Context,
        tx: Transaction,
        instant: Boolean,
        sourceId: String,
        sourceApp: String,
        rawSnippet: String
    ): CaptureOutcome {
        if (instant) {
            AutoCaptureStore.recordLoggedTransaction(ctx, tx)
            WidgetBridge.requestRefresh(ctx)
            PaymentNotificationListener.postInstantAlert(ctx, tx)
            return CaptureOutcome(
                logged = true,
                message = "Logged ${String.format(Locale.US, "RM %,.2f", tx.amount)} • ${tx.title}",
                tx = tx
            )
        } else {
            val pending = PendingCapturedTx(
                date = tx.date,
                time = tx.time,
                title = tx.title,
                amount = tx.amount,
                category = tx.category,
                method = tx.method,
                sourceId = sourceId,
                sourceApp = sourceApp,
                rawSnippet = rawSnippet
            )
            AutoCaptureStore.addPending(ctx, pending)
            PaymentNotificationListener.postReviewAlert(ctx, pending)
            return CaptureOutcome(
                logged = true,
                message = "Queued ${String.format(Locale.US, "RM %,.2f", tx.amount)} • ${tx.title}",
                tx = tx
            )
        }
    }

    private fun lastMethod(ctx: Context): String =
        ctx.getSharedPreferences(WidgetBridge.PREFS, Context.MODE_PRIVATE).getString("last_method", null) ?: "DuitNow QR"

    private fun resolveSource(query: String?): com.ringgitwise.app.data.PaymentSource? {
        val q = query?.trim()?.lowercase(Locale.ROOT) ?: return null
        if (q.isEmpty()) return null
        return PaymentSourceRegistry.sources.firstOrNull {
            it.id.equals(q, ignoreCase = true) ||
                it.displayName.lowercase(Locale.ROOT).contains(q) ||
                it.methodLabel.lowercase(Locale.ROOT).contains(q) ||
                it.packageNames.any { pkg -> pkg.equals(q, ignoreCase = true) }
        }
    }
}
