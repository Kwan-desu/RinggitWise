package com.ringgitwise.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Checks a backup file before anything on the phone is replaced. */
object Backups {
    private val json = Json { ignoreUnknownKeys = true }
    private val lists = listOf("transactions", "bills", "goals", "customCategories")

    fun parse(raw: String): Result<BackupBundle> {
        val notBackup = Result.failure<BackupBundle>(Exception("This file is not a RinggitWise backup. Nothing was changed."))
        val root = try { json.parseToJsonElement(raw) as? JsonObject } catch (_: Exception) { null } ?: return notBackup
        // Older backups leave out empty lists, so any one of them is enough
        if (lists.none { it in root }) return notBackup
        val bundle = try { json.decodeFromJsonElement(BackupBundle.serializer(), root) } catch (_: Exception) { return notBackup }
        if (bundle.transactions.isEmpty() && bundle.bills.isEmpty() && bundle.goals.isEmpty() && bundle.customCategories.isEmpty()) {
            return Result.failure(Exception("This backup is empty. Nothing was changed."))
        }
        val seen = HashSet<String>()
        return Result.success(
            bundle.copy(
                monthlyBudget = bundle.monthlyBudget.takeIf { it.isFinite() && it > 0 } ?: 3500.0,
                transactions = bundle.transactions.filter { it.amount.isFinite() && it.amount >= 0 }
                    .map { tx -> tx.copy(id = if (seen.add(tx.id)) tx.id else newId("tx"), shares = tx.shares.filter { it.amount.isFinite() && it.amount > 0 }) },
                categoryBudgets = bundle.categoryBudgets?.let(CategoryBudgets::clean)
            )
        )
    }
}
