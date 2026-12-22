package com.ringgitwise.app.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ringgitwise.app.MainActivity
import com.ringgitwise.app.R
import com.ringgitwise.app.data.*
import com.ringgitwise.app.widget.BillReminderWorker
import kotlinx.serialization.builtins.ListSerializer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Notices when a category gets close to its limit or reaches it. Each level is announced once a month. */
object BudgetAlerts {
    const val KEY_BUDGETS = "category_budgets_json"
    const val KEY_ENABLED = "budget_alerts_enabled"
    private const val KEY_ANNOUNCED = "budget_alerts_announced"
    private const val CHANNEL_ID = "budget_alerts"

    private fun prefs(context: Context) = context.getSharedPreferences(WidgetBridge.PREFS, Context.MODE_PRIVATE)
    private fun thisMonth() = SimpleDateFormat("yyyy-MM", Locale.ENGLISH).format(Date())

    fun loadBudgets(context: Context): List<CategoryBudget> =
        CategoryBudgets.clean(SafeJson.decodeList(prefs(context).getString(KEY_BUDGETS, null), CategoryBudget.serializer()).items)

    fun saveBudgets(context: Context, budgets: List<CategoryBudget>) =
        prefs(context).edit().putString(KEY_BUDGETS, SafeJson.json.encodeToString(ListSerializer(CategoryBudget.serializer()), budgets)).apply()

    private fun announced(context: Context): AnnouncedBudgets = try {
        prefs(context).getString(KEY_ANNOUNCED, null)?.let { SafeJson.json.decodeFromString(AnnouncedBudgets.serializer(), it) }
    } catch (_: Exception) { null } ?: AnnouncedBudgets()

    private fun save(context: Context, announced: AnnouncedBudgets) =
        prefs(context).edit().putString(KEY_ANNOUNCED, SafeJson.json.encodeToString(AnnouncedBudgets.serializer(), announced)).apply()

    /** Categories that have just reached a new level. Empty when alerts are off, but still remembered. */
    fun check(context: Context, transactions: List<Transaction>): List<BudgetUse> = synchronized(TransactionStore.lock) {
        val budgets = loadBudgets(context)
        if (budgets.isEmpty()) return emptyList()
        val month = thisMonth()
        val (new, record) = announced(context).next(CategoryBudgets.use(budgets, transactions, month), month)
        if (new.isEmpty()) return emptyList()
        save(context, record)
        if (prefs(context).getBoolean(KEY_ENABLED, true)) new else emptyList()
    }

    /** The user can see where a limit stands while setting it, so only later changes are announced. */
    fun startFrom(context: Context, budget: CategoryBudget, transactions: List<Transaction>) = synchronized(TransactionStore.lock) {
        val month = thisMonth()
        save(context, announced(context).reset(CategoryBudgets.use(listOf(budget), transactions, month).single(), month))
    }

    /** For payments saved while the app is closed. */
    fun notify(context: Context, uses: List<BudgetUse>) {
        if (uses.isEmpty() || !BillReminderWorker.canNotify(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Budget alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Tells you when a category is close to its limit or over it"
                }
            )
        }
        val tap = PendingIntent.getActivity(
            context, 5,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_BUDGETS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        uses.forEach { use ->
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_bill)
                .setContentTitle(if (use.level == CategoryBudgets.FULL) "Category limit reached" else "Close to a category limit")
                .setContentText(use.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(use.message))
                .setContentIntent(tap)
                .setAutoCancel(true)
                // Or Android bundles it with the payment's own notification, where a tap only opens the app
                .setGroup("${CHANNEL_ID}_${use.category}")
                .build()
            try {
                // One per category, so a later level replaces the earlier one
                NotificationManagerCompat.from(context).notify("budget_${CategoryBudgets.key(use.category)}", 4301, notification)
            } catch (_: SecurityException) {}
        }
    }
}
