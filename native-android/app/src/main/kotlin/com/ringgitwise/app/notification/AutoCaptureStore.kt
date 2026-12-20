package com.ringgitwise.app.notification

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.ringgitwise.app.data.PaymentSourceRegistry
import com.ringgitwise.app.data.PendingCapturedTx
import com.ringgitwise.app.data.RecentCaptureFingerprint
import com.ringgitwise.app.data.Transaction
import com.ringgitwise.app.data.TransactionStore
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

    private const val FINGERPRINT_TTL_MS = 900_000L // 15 minutes

    private val json = Json { ignoreUnknownKeys = true }
    /** Shared with the app so a capture and an edit can never overwrite each other. */
    private val lock = TransactionStore.lock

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

    fun recordLoggedTransaction(context: Context, tx: Transaction) {
        TransactionStore.mutate(context) { listOf(tx) + it }
    }

    fun undoLoggedTransaction(context: Context, txId: String) {
        TransactionStore.mutate(context) { list -> list.filter { it.id != txId } }
    }

    fun markLoggedAsTolongBeli(context: Context, txId: String) {
        TransactionStore.mutate(context) { list ->
            list.map {
                if (it.id == txId) it.copy(isHelpBuy = true, type = "debit", category = "Tolong Beli (Help Buy)") else it
            }
        }
    }

    fun isDuplicateAndRecord(
        context: Context,
        amount: Double,
        timestampMs: Long,
        notifKey: String,
        sourceId: String
    ): Boolean = synchronized(lock) {
        val amountCents = (amount * 100.0).roundToLong()
        val existing = loadFingerprintsLocked(context)
            .filter { timestampMs - it.timestampMs <= FINGERPRINT_TTL_MS }
            .toMutableList()

        val isDup = isDuplicate(existing, amountCents, timestampMs, notifKey, sourceId)
        if (isDup) {
            saveFingerprintsLocked(context, existing)
            return true
        }

        existing.add(
            0,
            RecentCaptureFingerprint(
                amountCents = amountCents,
                timestampMs = timestampMs,
                notifKey = notifKey,
                sourceId = sourceId
            )
        )
        saveFingerprintsLocked(context, existing.take(30))
        return false
    }

    /**
     * One payment often raises two notifications: the wallet's and the bank's. Those come from
     * different apps. Two equal payments in the same app are real, unless they are seconds apart
     * or re-post the same notification.
     */
    fun isDuplicate(
        existing: List<RecentCaptureFingerprint>,
        amountCents: Long,
        timestampMs: Long,
        notifKey: String,
        sourceId: String
    ): Boolean = existing.any { fp ->
        val gap = abs(timestampMs - fp.timestampMs)
        fp.amountCents == amountCents && when {
            fp.sourceId != sourceId -> gap <= 180_000L
            notifKey.isNotBlank() && fp.notifKey == notifKey -> gap <= 60_000L
            else -> gap <= 5_000L
        }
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
            prefs(context).edit().putString(KEY_FINGERPRINTS_JSON, json.encodeToString(list)).apply()
        } catch (_: Exception) {}
    }
}
