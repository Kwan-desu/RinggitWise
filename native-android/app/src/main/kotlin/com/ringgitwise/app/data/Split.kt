package com.ringgitwise.app.data

import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

/** What one friend owes for a payment the user split with them. */
@Serializable
data class SplitShare(val name: String, val amount: Double, val isSettled: Boolean = false)

/** All sums are done in sen, so shares always add up to the payment exactly. */
object Split {
    private const val CLAIM_MARK = "#share"

    fun sen(amount: Double): Long = (amount * 100).roundToLong()

    /** Each friend's part of an even split. Sen that can't be divided stay with the user. */
    fun even(total: Double, friends: Int): Double = (sen(total) / (friends + 1)) / 100.0

    fun isEven(total: Double, shares: List<SplitShare>): Boolean {
        val each = sen(even(total, shares.size))
        return shares.all { sen(it.amount) == each }
    }

    /** What is left for the user. Below zero when the shares are more than the payment. */
    fun yours(total: Double, shares: List<SplitShare>): Double = (sen(total) - shares.sumOf { sen(it.amount) }) / 100.0

    /** The id one friend's share goes by in lists of what is owed. */
    fun claimId(paymentId: String, index: Int) = "$paymentId$CLAIM_MARK$index"

    /** The saved payment behind an entry in a list of what is owed. */
    fun paymentId(id: String) = id.substringBefore(CLAIM_MARK)

    fun isShare(id: String) = CLAIM_MARK in id
}

val Transaction.isSplit: Boolean get() = type == "debit" && !isClaim && shares.isNotEmpty()

/**
 * What friends owe or owed for this payment, as one entry per person: the payment itself when it was
 * bought for someone, or each friend's share when it was split. These are for showing, never for saving.
 */
val Transaction.claims: List<Transaction>
    get() = when {
        isClaim -> listOf(this)
        isSplit -> shares.mapIndexed { i, s ->
            copy(id = Split.claimId(id, i), amount = s.amount, isHelpBuy = true, claimRecipient = s.name, isSettled = s.isSettled, shares = emptyList())
        }
        else -> emptyList()
    }

fun List<Transaction>.owed(): List<Transaction> = flatMap { it.claims }.filter { !it.isSettled }

/** Everyone who has owed the user money, most recent first. */
fun List<Transaction>.friends(): List<String> =
    flatMap { listOf(it.claimRecipient) + it.shares.map(SplitShare::name) }
        .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/** Marks this payment or the shares named by [claimIds] as paid back or not. */
fun Transaction.settled(claimIds: Set<String>, settled: Boolean): Transaction = when {
    id in claimIds -> copy(isSettled = settled)
    shares.isEmpty() -> this
    else -> copy(shares = shares.mapIndexed { i, s -> if (Split.claimId(id, i) in claimIds) s.copy(isSettled = settled) else s })
}

/** Changes the total. An even split stays even, and shares never add up to more than the payment. */
fun Transaction.withAmount(new: Double): Transaction = when {
    shares.isEmpty() || Split.sen(new) == Split.sen(amount) -> copy(amount = new)
    !Split.isEven(amount, shares) && Split.yours(new, shares) >= 0 -> copy(amount = new)
    else -> copy(amount = new, shares = shares.map { it.copy(amount = Split.even(new, shares.size)) })
}
