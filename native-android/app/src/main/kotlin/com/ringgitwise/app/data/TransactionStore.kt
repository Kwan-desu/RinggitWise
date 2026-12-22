package com.ringgitwise.app.data

import android.content.Context
import android.content.SharedPreferences
import com.ringgitwise.app.notification.BudgetAlerts
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import java.io.File

/**
 * Reads saved lists without ever destroying what it cannot read: each entry is decoded on its own,
 * and if anything is unreadable the original text is copied aside before the app writes again.
 */
object SafeJson {
    val json = Json { ignoreUnknownKeys = true }

    class Decoded<T>(val items: List<T>, val damaged: Boolean)

    fun <T> decodeList(raw: String?, serializer: KSerializer<T>): Decoded<T> {
        if (raw.isNullOrEmpty()) return Decoded(emptyList(), false)
        try {
            return Decoded(json.decodeFromString(ListSerializer(serializer), raw), false)
        } catch (_: Exception) {}
        val elements = try { json.parseToJsonElement(raw) as? JsonArray } catch (_: Exception) { null }
            ?: return Decoded(emptyList(), true)
        val items = elements.mapNotNull {
            try { json.decodeFromJsonElement(serializer, it) } catch (_: Exception) { null }
        }
        return Decoded(items, true)
    }
}

/** Copies of data kept for recovery, private to the app. */
object RecoveryFiles {
    private fun dir(context: Context) = File(context.filesDir, "recovery").apply { mkdirs() }

    fun keepDamaged(context: Context, key: String, raw: String) {
        // Same content keeps the same name, so repeated reads do not pile up copies
        val file = File(dir(context), "damaged-$key-${Integer.toHexString(raw.hashCode())}.json")
        if (!file.exists()) file.writeText(raw)
    }

    fun damaged(context: Context): List<File> =
        dir(context).listFiles { f -> f.name.startsWith("damaged-") }?.toList().orEmpty()

    fun beforeRestore(context: Context) = File(dir(context), "before-restore.json")
}

/** The only place that writes transactions, shared by the app, notification capture and widget. */
object TransactionStore {
    private const val KEY = "transactions_json"
    val lock = Any()

    private var cachedRaw: String? = null
    private var cachedList: List<Transaction> = emptyList()

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(WidgetBridge.PREFS, Context.MODE_PRIVATE)

    fun read(context: Context): List<Transaction> = synchronized(lock) {
        val raw = prefs(context).getString(KEY, null)
        if (raw != cachedRaw) {
            val decoded = SafeJson.decodeList(raw, Transaction.serializer())
            if (decoded.damaged && raw != null) RecoveryFiles.keepDamaged(context, "transactions", raw)
            // Older versions could create the same id twice, which breaks list screens
            val seen = HashSet<String>()
            cachedList = decoded.items.map { if (seen.add(it.id)) it else it.copy(id = newId("tx")) }
            cachedRaw = raw
        }
        cachedList
    }

    /**
     * Applies [change] to the latest saved list, then saves and returns the result. Budget alerts come
     * as notifications unless the caller shows them itself.
     */
    fun mutate(context: Context, notifyBudgets: Boolean = true, change: (List<Transaction>) -> List<Transaction>): List<Transaction> {
        val result = synchronized(lock) {
            val before = read(context)
            val after = change(before)
            if (after != before) {
                val raw = SafeJson.json.encodeToString(ListSerializer(Transaction.serializer()), after)
                cachedRaw = raw
                cachedList = after
                prefs(context).edit().putString(KEY, raw).apply()
            }
            after
        }
        WidgetBridge.requestRefresh(context)
        if (notifyBudgets) BudgetAlerts.notify(context, BudgetAlerts.check(context, result))
        return result
    }
}
