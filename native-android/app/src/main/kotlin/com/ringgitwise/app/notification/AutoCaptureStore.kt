package com.ringgitwise.app.notification

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.ringgitwise.app.data.PaymentSourceRegistry
import com.ringgitwise.app.data.PendingCapturedTx
import com.ringgitwise.app.data.RecentCaptureFingerprint
import com.ringgitwise.app.data.Transaction
import com.ringgitwise.app.data.WidgetBridge
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.roundToLong

object AutoCaptureStore {
    const val KEY_ENABLED = "auto_capture_enabled"
    const val KEY_INSTANT = "auto_capture_instant"
    const val KEY_DISABLED_SOURCES = "auto_capture_disabled_sources"
    const val KEY_PENDING_JSON = "pending_captured_txs_json"
    const val KEY_FINGERPRINTS_JSON = "recent_capture_fingerprints_json"

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    fun notifIdFor(id: String): Int = 5100 + (id.hashCode() and 0x0FFF)

    fun cancelAlert(context: Context, id: String) {
        try {
            NotificationManagerCompat.from(context).cancel(notifIdFor(id))
        } catch (_: Exception) {}
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(WidgetBridge.PREFS, Context.MODE_PRIVATE)

    fun isNotificationAccessGranted(context: Context): Boolean {
        return try {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun isEnabled(context: Context): Boolean = synchronized(lock) {
        prefs(context).getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) = synchronized(lock) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isInstantMode(context: Context): Boolean = synchronized(lock) {
        prefs(context).getBoolean(KEY_INSTANT, true)
    }

    fun setInstantMode(context: Context, instant: Boolean) = synchronized(lock) {
        prefs(context).edit().putBoolean(KEY_INSTANT, instant).apply()
    }

    fun getDisabledSources(context: Context): Set<String> = synchronized(lock) {
        prefs(context).getStringSet(KEY_DISABLED_SOURCES, emptySet())?.toSet() ?: emptySet()
    }

    fun setSourceEnabled(context: Context, sourceId: String, enabled: Boolean) = synchronized(lock) {
        val current = getDisabledSources(context).toMutableSet()
        if (enabled) current.remove(sourceId) else current.add(sourceId)
        prefs(context).edit().putStringSet(KEY_DISABLED_SOURCES, current).apply()
    }

    fun setAllSourcesEnabled(context: Context, enabled: Boolean) = synchronized(lock) {
        val next = if (enabled) emptySet() else PaymentSourceRegistry.sources.map { it.id }.toSet()
        prefs(context).edit().putStringSet(KEY_DISABLED_SOURCES, next).apply()
    }

    fun loadPending(context: Context): List<PendingCapturedTx> = synchronized(lock) {
        val raw = prefs(context).getString(KEY_PENDING_JSON, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<PendingCapturedTx>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addPending(context: Context, captured: PendingCapturedTx) = synchronized(lock) {
        val list = loadPending(context).toMutableList()
        val capturedCents = (captured.amount * 100.0).roundToLong()
        val duplicatePending = list.any { existing ->
            existing.id == captured.id || (
                (existing.amount * 100.0).roundToLong() == capturedCents &&
                    abs(captured.capturedAtMs - existing.capturedAtMs) <= AutoCaptureDeduplicator.CROSS_APP_AMOUNT_WINDOW_MS
                )
        }
        if (duplicatePending) return@synchronized
        list.add(0, captured)
        savePendingLocked(context, list.take(50))
    }

    fun removePending(context: Context, id: String): PendingCapturedTx? = synchronized(lock) {
        val list = loadPending(context).toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx == -1) return null
        val removed = list.removeAt(idx)
        savePendingLocked(context, list)
        return removed
    }

    fun clearPending(context: Context) = synchronized(lock) {
        savePendingLocked(context, emptyList())
    }

    private fun savePendingLocked(context: Context, list: List<PendingCapturedTx>) {
        try {
            prefs(context).edit().putString(KEY_PENDING_JSON, json.encodeToString(list)).commit()
        } catch (_: Exception) {}
    }

    fun recordLoggedTransaction(context: Context, tx: Transaction) = synchronized(lock) {
        val list = WidgetBridge.loadTransactions(context).toMutableList()
        if (list.any { it.id == tx.id }) return@synchronized
        list.add(0, tx)
        saveTransactionsLocked(context, list)
    }

    fun undoLoggedTransaction(context: Context, txId: String) = synchronized(lock) {
        val list = WidgetBridge.loadTransactions(context).filter { it.id != txId }
        saveTransactionsLocked(context, list)
    }

    fun markLoggedAsTolongBeli(context: Context, txId: String) = synchronized(lock) {
        val list = WidgetBridge.loadTransactions(context).toMutableList()
        val idx = list.indexOfFirst { it.id == txId }
        if (idx != -1) {
            list[idx] = list[idx].copy(isHelpBuy = true)
            saveTransactionsLocked(context, list)
        }
    }

    private fun saveTransactionsLocked(context: Context, list: List<Transaction>) {
        try {
            prefs(context).edit().putString("transactions_json", json.encodeToString(list)).commit()
        } catch (_: Exception) {}
        WidgetBridge.requestRefresh(context)
    }

    fun isDuplicateAndRecord(
        context: Context,
        amount: Double,
        timestampMs: Long,
        notifKey: String,
        sourceId: String,
        merchant: String = "",
        rawSnippet: String = ""
    ): Boolean = synchronized(lock) {
        val existing = loadFingerprintsLocked(context)
        val decision = AutoCaptureDeduplicator.evaluate(
            existing = existing,
            amount = amount,
            timestampMs = timestampMs,
            notifKey = notifKey,
            sourceId = sourceId,
            merchant = merchant,
            rawSnippet = rawSnippet,
            nowMs = System.currentTimeMillis()
        )
        saveFingerprintsLocked(context, decision.updatedFingerprints)
        return decision.isDuplicate
    }

    private fun loadFingerprintsLocked(context: Context): List<RecentCaptureFingerprint> {
        val raw = prefs(context).getString(KEY_FINGERPRINTS_JSON, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<RecentCaptureFingerprint>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveFingerprintsLocked(context: Context, list: List<RecentCaptureFingerprint>) {
        try {
            prefs(context).edit().putString(KEY_FINGERPRINTS_JSON, json.encodeToString(list)).commit()
        } catch (_: Exception) {}
    }
}
