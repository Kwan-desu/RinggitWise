package com.ringgitwise.app.data

import kotlinx.serialization.Serializable
import java.util.Locale

/** The most the user wants to spend on one category each month. */
@Serializable
data class CategoryBudget(val category: String, val limit: Double)

/** A category's limit next to what was spent on it in one month. */
data class BudgetUse(val category: String, val limit: Double, val spent: Double) {
    val fraction: Float get() = if (limit > 0) (spent / limit).toFloat() else 0f
    val left: Double get() = (Split.sen(limit) - Split.sen(spent)) / 100.0
    val percent: Int get() = if (limit > 0) (Split.sen(spent) * 100 / Split.sen(limit)).toInt() else 0

    /** 0 while there is room, then [CategoryBudgets.NEAR] and [CategoryBudgets.FULL]. */
    val level: Int get() = when {
        percent >= CategoryBudgets.FULL -> CategoryBudgets.FULL
        percent >= CategoryBudgets.NEAR -> CategoryBudgets.NEAR
        else -> 0
    }

    val message: String get() = when {
        left < 0 -> "$category is ${formatRM(-left)} over its limit"
        level == CategoryBudgets.FULL -> "$category has reached its ${formatRM(limit)} limit"
        else -> "$category is at $percent%, with ${formatRM(left)} left"
    }
}

object CategoryBudgets {
    const val NEAR = 80
    const val FULL = 100

    fun key(category: String) = category.trim().lowercase(Locale.ROOT)

    /** Top ups are not spending, and what is bought for friends is theirs to budget. */
    fun canLimit(category: String) = !category.contains("Tolong Beli", true) && !category.equals("Top Up (Credit)", true)

    /** Closest to its limit first. */
    fun use(budgets: List<CategoryBudget>, transactions: List<Transaction>, month: String): List<BudgetUse> {
        if (budgets.isEmpty()) return emptyList()
        val spent = spentByCategory(transactions, month)
        return budgets.map { BudgetUse(it.category, it.limit, spent[key(it.category)] ?: 0.0) }.sortedByDescending { it.fraction }
    }

    fun spentByCategory(transactions: List<Transaction>, month: String): Map<String, Double> =
        transactions.filter { it.countsAsSpend && it.date.startsWith(month) }
            .groupBy { key(it.category) }.mapValues { (_, list) -> list.sumOf { it.spent } }

    /** Drops anything a damaged or edited file could hold: no name, no real amount, or listed twice. */
    fun clean(budgets: List<CategoryBudget>): List<CategoryBudget> =
        budgets.filter { it.category.isNotBlank() && it.limit.isFinite() && it.limit >= 0.01 && it.limit <= MoneyInput.MAX }.distinctBy { key(it.category) }
}

/** The highest level already announced for each category this month, so nothing is said twice. */
@Serializable
data class AnnouncedBudgets(val month: String = "", val levels: Map<String, Int> = emptyMap()) {
    /** Uses that reached a level not announced yet, and the record once they are. */
    fun next(uses: List<BudgetUse>, month: String): Pair<List<BudgetUse>, AnnouncedBudgets> {
        val before = if (this.month == month) levels else emptyMap()
        val new = uses.filter { it.level > (before[CategoryBudgets.key(it.category)] ?: 0) }
        return new to AnnouncedBudgets(month, before + new.associate { CategoryBudgets.key(it.category) to it.level })
    }

    /** Starts again from where [use] is now, for a limit the user has just set and can see. */
    fun reset(use: BudgetUse, month: String): AnnouncedBudgets =
        AnnouncedBudgets(month, (if (this.month == month) levels else emptyMap()) + (CategoryBudgets.key(use.category) to use.level))
}
