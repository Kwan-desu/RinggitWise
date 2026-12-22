package com.ringgitwise.app.data

import kotlinx.serialization.json.*
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

/**
 * What an assistant may do with the user's records. It can look things up, and it can suggest
 * changes, but nothing here saves anything: suggestions wait in [proposed] for the user to check.
 *
 * Nothing in here depends on Gemini, so the same actions can be offered to other assistants.
 */
class LedgerTools(
    private val transactions: List<Transaction>,
    private val bills: List<RecurringBill>,
    private val budget: Double,
    private val today: String,
    private val categories: List<String>,
    private val categoryBudgets: List<CategoryBudget> = emptyList()
) {
    class Tool(val name: String, val about: String, val parameters: JsonObject?, val doing: String, val run: (JsonObject) -> JsonObject)

    private class BadRequest(message: String) : Exception(message)

    private val suggestions = LinkedHashMap<String, GeminiProposedAction>()

    /** Changes suggested so far. The same change suggested twice is kept once. */
    val proposed: List<GeminiProposedAction> get() = suggestions.values.toList()

    private val looked = LinkedHashSet<String>()
    private val entriesShown = HashSet<String>()

    /** What was handed over, such as "your totals and 3 entries". Empty if nothing was. */
    val lookedAt: String
        get() {
            val all = looked + listOfNotNull(entriesShown.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "entry" else "entries"}" })
            return if (all.size < 2) all.joinToString("") else all.toList().dropLast(1).joinToString(", ") + " and " + all.last()
        }

    val all: List<Tool> = listOf(
        Tool(
            "get_spending", "Exact totals for a period, optionally split into groups. Use it for any question about how much was spent or received.",
            schema("from", "to") {
                field("from", "string", "First day, YYYY-MM-DD")
                field("to", "string", "Last day, YYYY-MM-DD")
                field("group_by", "string", "How to split the total", GROUPS)
                field("category", "string", "Only this category", categories)
                field("method", "string", "Only this bank, eWallet, card or cash")
            }, "Adding up your spending", ::spending
        ),
        Tool(
            "find_entries", "Finds saved entries and their ids. Use it for questions about particular payments, and before changing or deleting any.",
            schema {
                field("text", "string", "Words in the shop's or person's name. Leave out to match all")
                field("from", "string", "First day, YYYY-MM-DD")
                field("to", "string", "Last day, YYYY-MM-DD")
                field("category", "string", allowed = categories)
                field("method", "string", "Bank, eWallet, card or cash")
                field("min_amount", "number", "In RM")
                field("max_amount", "number", "In RM")
                field("sort", "string", "Newest first unless set", listOf("newest", "largest"))
                field("limit", "integer", "At most $MAX_ENTRIES. Ask only for as many as needed")
            }, "Looking for entries", ::findEntries
        ),
        Tool("check_budget", "This month's budget: spent, left, how much can be spent per day, and the limits set for single categories.", null, "Checking your budget") { checkBudget() },
        Tool("list_bills", "Recurring bills, when each is due and whether it is paid.", null, "Checking your bills") { listBills() },
        Tool("who_owes_me", "Money friends have not paid back yet, per person.", null, "Checking who owes you") { whoOwes() },
        Tool(
            "suggest_changes", "Suggests adding, changing or deleting entries. The user sees each one and decides whether to save it. Nothing is saved by this.",
            schema("actions") {
                putJsonObject("actions") { put("type", "array"); put("items", GeminiLedger.actionSchema(categories)) }
            }, "Preparing the changes", ::suggest
        )
    )

    /** Runs one action. Mistakes come back as an error the assistant can read and correct. */
    fun run(name: String, args: JsonObject): JsonObject {
        val tool = all.find { it.name == name } ?: return error("There is no action called $name")
        return try {
            tool.run(args)
        } catch (e: BadRequest) {
            error(e.message!!)
        }
    }

    private fun error(message: String) = buildJsonObject { put("error", message) }

    // ---------------------------------------------------------
    // Looking things up
    // ---------------------------------------------------------

    private fun spending(args: JsonObject): JsonObject {
        val from = args.date("from") ?: throw BadRequest("from is needed, as YYYY-MM-DD")
        val to = args.date("to") ?: throw BadRequest("to is needed, as YYYY-MM-DD")
        if (from > to) throw BadRequest("from is after to")
        val group = args.text("group_by")
        if (group.isNotEmpty() && group !in GROUPS) throw BadRequest("group_by must be one of ${GROUPS.joinToString()}")
        val list = matching(args, from, to)
        val spend = list.filter { it.countsAsSpend }
        looked += "your totals"
        return buildJsonObject {
            put("from", from); put("to", to)
            put("spent_rm", money(spend.sumOf { it.spent }))
            put("payments", spend.size)
            put("received_rm", money(list.filter { it.isIncome }.sumOf { it.amount }))
            if (group.isNotEmpty() && group != "none") {
                val groups = spend.groupBy {
                    when (group) {
                        "category" -> it.category
                        "method" -> ServiceBrands.of(it).name
                        "month" -> it.date.take(7)
                        "day" -> it.date
                        else -> it.title.trim().lowercase(Locale.ROOT)
                    }
                }.map { (key, txs) -> Triple(if (group == "name") txs.first().title.tidyLine() else key, txs.sumOf { it.spent }, txs.size) }
                val byTime = group == "month" || group == "day"
                val sorted = if (byTime) groups.sortedByDescending { it.first } else groups.sortedByDescending { it.second }
                putJsonArray("groups") {
                    sorted.take(MAX_GROUPS).forEach { (key, amount, count) -> addJsonObject { put(group, key); put("spent_rm", money(amount)); put("payments", count) } }
                }
                if (sorted.size > MAX_GROUPS) put("groups_left_out", sorted.size - MAX_GROUPS)
            }
        }
    }

    private fun findEntries(args: JsonObject): JsonObject {
        val words = args.text("text").lowercase(Locale.ROOT).split(' ').filter { it.isNotBlank() }
        val least = args.number("min_amount") ?: 0.0
        val most = args.number("max_amount") ?: Double.MAX_VALUE
        val found = matching(args, args.date("from") ?: "", args.date("to") ?: "9999").filter { tx ->
            val name = "${tx.title} ${tx.claimRecipient} ${tx.shares.joinToString(" ") { it.name }}".lowercase(Locale.ROOT)
            tx.amount in least..most && words.all { it in name }
        }
        val sorted = if (args.text("sort") == "largest") found.sortedByDescending { it.amount } else found.sortedByDescending { it.date + it.time }
        val shown = sorted.take((args.number("limit")?.toInt() ?: 20).coerceIn(1, MAX_ENTRIES))
        entriesShown += shown.map { it.id }
        return buildJsonObject {
            put("found", found.size)
            put("spent_rm", money(found.sumOf { it.spent }))
            putJsonArray("entries") {
                shown.forEach { tx ->
                    addJsonObject {
                        put("id", tx.id); put("date", tx.date)
                        if (tx.time.isNotBlank()) put("time", tx.time)
                        put("name", tx.title.tidyLine()); put("type", tx.type); put("amount_rm", money(tx.amount))
                        put("category", tx.category); put("method", tx.method)
                        if (tx.isSplit) {
                            put("your_share_rm", money(tx.spent))
                            putJsonArray("split_with") { tx.shares.forEach { addJsonObject { put("name", it.name); put("share_rm", money(it.amount)); put("paid_back", it.isSettled) } } }
                        }
                        if (tx.isClaim) { put("bought_for", tx.claimRecipient); put("paid_back", tx.isSettled) }
                    }
                }
            }
            if (found.size > shown.size) put("not_shown", found.size - shown.size)
        }
    }

    private fun checkBudget(): JsonObject {
        val spent = transactions.filter { it.countsAsSpend && it.date.startsWith(today.take(7)) }.sumOf { it.spent }
        val now = calendar(today)
        val daysLeft = now.getActualMaximum(Calendar.DAY_OF_MONTH) - now.get(Calendar.DAY_OF_MONTH) + 1
        looked += "your budget"
        return buildJsonObject {
            put("month", today.take(7)); put("budget_rm", money(budget)); put("spent_rm", money(spent)); put("left_rm", money(budget - spent))
            put("days_left_with_today", daysLeft); put("can_spend_per_day_rm", money(((budget - spent) / daysLeft).coerceAtLeast(0.0)))
            if (categoryBudgets.isNotEmpty()) putJsonArray("category_limits") {
                CategoryBudgets.use(categoryBudgets, transactions, today.take(7)).forEach {
                    addJsonObject { put("category", it.category); put("limit_rm", money(it.limit)); put("spent_rm", money(it.spent)); put("left_rm", money(it.left)) }
                }
            }
        }
    }

    private fun listBills(): JsonObject {
        val now = calendar(today)
        looked += "your bills"
        return buildJsonObject {
            putJsonArray("bills") {
                bills.filter { it.isActive }.sortedBy { it.daysUntilDue(now) }.forEach { bill ->
                    val due = bill.nextDueDate(now)
                    addJsonObject {
                        put("name", bill.name); put("amount_rm", money(bill.amount)); put("every", if (bill.frequency == "yearly") "year" else "month")
                        put("paid_for_now", bill.isPaidThisPeriod(now))
                        put("next_due", String.format(Locale.US, "%04d-%02d-%02d", due.get(Calendar.YEAR), due.get(Calendar.MONTH) + 1, due.get(Calendar.DAY_OF_MONTH)))
                        put("days_until_due", bill.daysUntilDue(now))
                    }
                }
            }
        }
    }

    private fun whoOwes(): JsonObject {
        val owed = transactions.owed()
        looked += "who owes you"
        return buildJsonObject {
            put("total_rm", money(owed.sumOf { it.amount }))
            putJsonArray("people") {
                owed.groupBy { it.claimRecipient.trim().ifEmpty { "No name" } }.forEach { (who, list) ->
                    addJsonObject {
                        put("name", who); put("owes_rm", money(list.sumOf { it.amount }))
                        putJsonArray("for") { list.take(10).forEach { add("${it.title.tidyLine()}, ${it.date}") } }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------
    // Suggesting changes
    // ---------------------------------------------------------

    private fun suggest(args: JsonObject): JsonObject {
        val wanted = GeminiLedger.readActions(args["actions"] as? JsonArray ?: throw BadRequest("actions is needed"))
        val problems = mutableListOf<String>()
        var accepted = 0
        for (a in wanted) {
            val problem = when {
                a.actionType == "ADD" && a.amount <= 0 -> "${a.title}: an amount above 0 is needed"
                a.actionType != "ADD" && transactions.none { it.id == a.targetId } -> "No entry has the id '${a.targetId}'. Use find_entries to get it"
                suggestions.size >= MAX_CHANGES -> "Only $MAX_CHANGES changes can be suggested at once"
                else -> null
            }
            if (problem != null) { problems += problem; continue }
            suggestions[if (a.actionType == "ADD") a.toString() else a.targetId] = a
            accepted++
        }
        return buildJsonObject {
            put("shown_to_user", accepted)
            put("saved", false)
            if (problems.isNotEmpty()) putJsonArray("problems") { problems.distinct().take(10).forEach { add(it) } }
        }
    }

    // ---------------------------------------------------------

    private fun matching(args: JsonObject, from: String, to: String): List<Transaction> {
        val category = args.text("category")
        val method = args.text("method")
        return transactions.filter { tx ->
            tx.date in from..to && (category.isEmpty() || tx.category.equals(category, true)) &&
                (method.isEmpty() || tx.method.contains(method, true) || ServiceBrands.of(tx).name.contains(method, true) || ServiceBrands.of(tx) == ServiceBrands.forMethod(method))
        }
    }

    private fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
    private fun JsonObject.number(name: String) = (this[name] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.date(name: String): String? = text(name).ifEmpty { null }?.also { if (!DATE.matches(it)) throw BadRequest("$name must be YYYY-MM-DD") }

    private fun String.tidyLine() = replace(Regex("\\s+"), " ").trim()
    private fun money(amount: Double) = (amount * 100).roundToLong() / 100.0
    private fun calendar(date: String): Calendar = Calendar.getInstance().apply {
        val (y, m, d) = date.split('-').map { it.toInt() }
        clear()
        set(y, m - 1, d)
    }

    companion object {
        const val MAX_ENTRIES = 50
        private const val MAX_GROUPS = 40
        private const val MAX_CHANGES = 100
        private val GROUPS = listOf("none", "category", "method", "month", "day", "name")
        private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")

        private fun schema(vararg required: String, fields: JsonObjectBuilder.() -> Unit) = buildJsonObject {
            put("type", "object")
            putJsonObject("properties", fields)
            if (required.isNotEmpty()) putJsonArray("required") { required.forEach { add(it) } }
        }
    }
}

/** Describes one field in a JSON schema. */
internal fun JsonObjectBuilder.field(name: String, type: String, about: String? = null, allowed: List<String>? = null) {
    putJsonObject(name) {
        put("type", type)
        about?.let { put("description", it) }
        allowed?.let { values -> putJsonArray("enum") { values.forEach { add(it) } } }
    }
}
