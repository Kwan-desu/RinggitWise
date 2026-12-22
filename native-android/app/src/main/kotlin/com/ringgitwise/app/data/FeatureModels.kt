package com.ringgitwise.app.data

import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.Locale

/**
 * A recurring bill or subscription (Netflix, phone plan, rent, insurance...).
 * frequency: "monthly" or "yearly". For yearly bills, [dueMonth] (1-12) is used.
 * [lastPaidPeriod] stores the period key that was last paid ("yyyy-MM" or "yyyy").
 */
@Serializable
data class RecurringBill(
    val id: String = newId("bill"),
    val name: String,
    val amount: Double,
    val category: String = "Utilities & Bills",
    val method: String = "Online Banking",
    val frequency: String = "monthly",
    val dueDay: Int = 1,
    val dueMonth: Int = 1,
    val remindDaysBefore: Int = 2,
    val lastPaidPeriod: String = "",
    val isActive: Boolean = true,
    /** First period this bill is tracked from, so missed periods stay overdue. */
    val startPeriod: String = "",
    /** Value of [lastPaidPeriod] before the latest payment, so it can be undone. */
    val previousPaidPeriod: String = "",
    /** Expense logged by the latest payment, removed again on undo. */
    val lastPaidTxId: String = ""
)

/** A savings goal shown with a progress ring. */
@Serializable
data class SavingsGoal(
    val id: String = newId("goal"),
    val name: String,
    val target: Double,
    val saved: Double = 0.0,
    val colorHex: String = "#10B981",
    val iconKey: String = "savings",
    val deadline: String = "" // yyyy-MM-dd, optional
)

/** Full portable backup of the user's data. */
@Serializable
data class BackupBundle(
    val version: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val monthlyBudget: Double = 3500.0,
    val transactions: List<Transaction> = emptyList(),
    val bills: List<RecurringBill> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val customCategories: List<CustomCategory> = emptyList(),
    val app: String = "RinggitWise",
    val duitNowInfo: String? = null,
    val themeMode: String? = null,
    val seasonalTheme: String? = null,
    val themePackOn: Boolean? = null,
    val themePackLead: String? = null
)

val GOAL_COLORS = listOf("#10B981", "#38BDF8", "#A78BFA", "#F59E0B", "#F43F5E", "#EC4899", "#14B8A6", "#84CC16")
val GOAL_ICON_KEYS = listOf("savings", "phone", "travel", "car", "home", "school", "gift", "health", "laptop", "emergency")

// ---------------------------------------------------------------
// Bill date helpers (Calendar based so they work on minSdk 24)
// ---------------------------------------------------------------

private fun Calendar.startOfDay(): Calendar = (clone() as Calendar).apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}

// Periods are counted as plain integers (months since year 0, or years) so that
// "the period after the last paid one" is simple arithmetic.

private fun RecurringBill.periodIndex(cal: Calendar): Int {
    val y = cal.get(Calendar.YEAR)
    return if (frequency == "yearly") y else y * 12 + cal.get(Calendar.MONTH)
}

private fun RecurringBill.parsePeriod(key: String): Int? {
    val parts = key.split("-")
    val y = parts[0].toIntOrNull() ?: return null
    return if (frequency == "yearly") y.takeIf { parts.size == 1 }
    else parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 }?.let { y * 12 + it - 1 }
}

private fun RecurringBill.keyOf(index: Int): String =
    if (frequency == "yearly") "$index"
    else String.format(Locale.US, "%04d-%02d", index / 12, index % 12 + 1)

fun RecurringBill.periodKey(cal: Calendar): String = keyOf(periodIndex(cal))

/** The oldest period that still needs paying. Earlier than the current one means it was missed. */
private fun RecurringBill.oldestUnpaid(today: Calendar): Int {
    val current = periodIndex(today)
    val afterPaid = parsePeriod(lastPaidPeriod)?.plus(1)
    val start = parsePeriod(startPeriod)
    return if (start == null) maxOf(current, afterPaid ?: current)
    else maxOf(start, afterPaid ?: start)
}

/** Period key that a payment made now would settle. */
fun RecurringBill.payablePeriod(today: Calendar = Calendar.getInstance()): String = keyOf(oldestUnpaid(today))

/** True when nothing is owed up to and including the current period. */
fun RecurringBill.isPaidThisPeriod(today: Calendar = Calendar.getInstance()): Boolean =
    oldestUnpaid(today) > periodIndex(today)

private fun RecurringBill.dueDateIn(index: Int): Calendar {
    val c = Calendar.getInstance().startOfDay()
    c.set(Calendar.DAY_OF_MONTH, 1)
    if (frequency == "yearly") {
        c.set(Calendar.YEAR, index)
        c.set(Calendar.MONTH, (dueMonth - 1).coerceIn(0, 11))
    } else {
        c.set(Calendar.YEAR, index / 12)
        c.set(Calendar.MONTH, index % 12)
    }
    c.set(Calendar.DAY_OF_MONTH, dueDay.coerceIn(1, c.getActualMaximum(Calendar.DAY_OF_MONTH)))
    return c
}

/** The next date to pay. A missed period keeps its own, now overdue, date until it is paid. */
fun RecurringBill.nextDueDate(today: Calendar = Calendar.getInstance()): Calendar =
    dueDateIn(oldestUnpaid(today))

/** Days until the next due date. Negative = overdue. */
fun RecurringBill.daysUntilDue(today: Calendar = Calendar.getInstance()): Int {
    val t = today.startOfDay().timeInMillis
    val d = nextDueDate(today).timeInMillis
    return Math.round((d - t) / 86_400_000.0).toInt()
}

/**
 * Starts tracking at the current period, or the next one if this period's due date has already
 * gone by, so a bill added on the 20th with due day 1 is not instantly overdue.
 */
fun RecurringBill.withFreshStart(today: Calendar = Calendar.getInstance()): RecurringBill {
    val current = periodIndex(today)
    val passed = dueDateIn(current).before(today.startOfDay())
    return copy(startPeriod = keyOf(if (passed) current + 1 else current), lastPaidPeriod = "", previousPaidPeriod = "", lastPaidTxId = "")
}

/** Bills saved by older versions have no start. Begin now rather than flagging years of "missed" bills. */
fun RecurringBill.migrated(today: Calendar = Calendar.getInstance()): RecurringBill =
    if (parsePeriod(startPeriod) != null) this else copy(startPeriod = periodKey(today))

fun RecurringBill.paid(txId: String, today: Calendar = Calendar.getInstance()): RecurringBill =
    copy(lastPaidPeriod = payablePeriod(today), previousPaidPeriod = lastPaidPeriod, lastPaidTxId = txId)

fun RecurringBill.unpaid(): RecurringBill =
    copy(lastPaidPeriod = previousPaidPeriod, previousPaidPeriod = "", lastPaidTxId = "")

/** Monthly-equivalent cost, used for "fixed costs per month" totals. */
fun RecurringBill.monthlyEquivalent(): Double = if (frequency == "yearly") amount / 12.0 else amount

fun formatDueLabel(days: Int): String = when {
    days < 0 -> "Overdue ${-days}d"
    days == 0 -> "Due today"
    days == 1 -> "Due tomorrow"
    else -> "In $days days"
}
