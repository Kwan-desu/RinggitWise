package com.ringgitwise.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.*

/** What the Activity list is narrowed to. Kept as plain strings so it survives rotation. */
data class ActivityFilter(
    val kind: String = ALL,
    val query: String = "",
    val service: String = "",
    val category: String = ""
) {
    val isActive get() = this != ActivityFilter()

    companion object {
        const val ALL = "all"
        const val SPENT = "spent"
        const val MONEY_IN = "in"
        const val OWED = "owed"

        val Saver = androidx.compose.runtime.saveable.listSaver<MutableState<ActivityFilter>, String>(
            save = { listOf(it.value.kind, it.value.query, it.value.service, it.value.category) },
            restore = { mutableStateOf(ActivityFilter(it[0], it[1], it[2], it[3])) }
        )
    }
}

/** A payment in a list: who it was paid through, what it was, and how much. */
@Composable
fun TransactionRow(tx: Transaction, onClick: () -> Unit, modifier: Modifier = Modifier, dateLabel: String? = null) {
    val detail = listOfNotNull(
        when {
            tx.isTransfer -> "Wallet top up"
            tx.isClaim && tx.isSettled -> "${tx.claimRecipient.ifBlank { "Friend" }} paid back"
            tx.isSplit -> "Your share ${formatRMExact(tx.spent)}"
            Split.isShare(tx.id) -> "Split, their share"
            tx.isClaim -> "For ${tx.claimRecipient.ifBlank { "a friend" }}"
            else -> tx.category
        },
        dateLabel,
        prettyTime(tx.time).takeIf { it.isNotBlank() && dateLabel == null }
    ).joinToString(" · ")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Open receipt", onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        ServiceMark(ServiceBrands.of(tx))
        Column(Modifier.weight(1f)) {
            Text(tx.title.tidy().ifEmpty { tx.category }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            (if (tx.isIncome) "+" else "") + formatRMExact(tx.amount),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            softWrap = false,
            maxLines = 1,
            color = when {
                tx.isIncome -> adaptiveSuccessColor()
                tx.countsAsSpend -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
fun ActivityScreen(
    all: List<Transaction>,
    month: String,
    today: String,
    filter: ActivityFilter,
    onFilter: (ActivityFilter) -> Unit,
    onOpen: (Transaction) -> Unit,
    onRequestPayment: (String, List<Transaction>) -> Unit,
    onAdd: () -> Unit
) {
    val owedView = filter.kind == ActivityFilter.OWED
    // Debts do not expire at the end of the month, so they are listed from every month
    val inScope = remember(all, month, owedView) {
        when {
            owedView -> all.owed()
            month == "all" -> all
            else -> all.filter { it.date.startsWith(month) }
        }
    }
    val shown = remember(inScope, filter) {
        val q = filter.query.trim()
        inScope.filter { tx ->
            (filter.kind != ActivityFilter.SPENT || tx.countsAsSpend) &&
                (filter.kind != ActivityFilter.MONEY_IN || tx.isIncome) &&
                (filter.service.isEmpty() || ServiceBrands.of(tx).id == filter.service) &&
                (filter.category.isEmpty() || tx.category.equals(filter.category, true)) &&
                (q.isEmpty() || (listOf(tx.title, tx.note, tx.category, tx.method, tx.claimRecipient) + tx.shares.map { it.name }).any { it.contains(q, true) } ||
                    MoneyInput.format(tx.amount).startsWith(q))
        }.newestFirst()
    }
    val services = remember(inScope) {
        inScope.groupingBy { ServiceBrands.of(it) }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    val categories = remember(inScope) { inScope.map { it.category }.distinctBy { it.lowercase() }.sorted() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = Space.sm, bottom = Space.xxl)) {
        item(key = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                TextField(
                    value = filter.query,
                    onValueChange = { onFilter(filter.copy(query = it)) },
                    placeholder = { Text("Search shops, notes or amounts") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (filter.query.isNotEmpty()) {
                        { IconButton(onClick = { onFilter(filter.copy(query = "")) }) { Icon(Icons.Default.Close, contentDescription = "Clear search") } }
                    } else null,
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = glassSurfaceColor(MaterialTheme.colorScheme.surfaceContainer),
                        unfocusedContainerColor = glassSurfaceColor(MaterialTheme.colorScheme.surfaceContainer),
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.lg)
                )
                ChipRow(edge = Space.lg) {
                    listOf(ActivityFilter.ALL to "All", ActivityFilter.SPENT to "Spent", ActivityFilter.MONEY_IN to "Money in", ActivityFilter.OWED to "Owed to me").forEach { (k, label) ->
                        FilterChip(selected = filter.kind == k, onClick = { onFilter(filter.copy(kind = k)) }, label = { Text(label) }, shape = CircleShape)
                    }
                    CategoryMenu(filter.category, categories) { onFilter(filter.copy(category = it)) }
                }
                if (services.size > 1 || filter.service.isNotEmpty()) {
                    ChipRow(edge = Space.lg) {
                        services.forEach { brand ->
                            val on = filter.service == brand.id
                            FilterChip(
                                selected = on,
                                onClick = { onFilter(filter.copy(service = if (on) "" else brand.id)) },
                                leadingIcon = { ServiceMark(brand, size = 24.dp) },
                                label = { Text(brand.name) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }
        }

        if (shown.isEmpty()) {
            item(key = "empty") {
                when {
                    filter.copy(kind = ActivityFilter.ALL).isActive || filter.kind in setOf(ActivityFilter.SPENT, ActivityFilter.MONEY_IN) ->
                        Column(Modifier.fillMaxWidth().padding(Space.xxl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                            Text("Nothing matches", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(onClick = { onFilter(ActivityFilter()) }) { Text("Clear filters") }
                        }
                    owedView -> EmptyState(Icons.Outlined.VolunteerActivism, "Nobody owes you", "Choose \"Split it\" or \"A friend\" when you add an entry to track it here.")
                    else -> EmptyState(Icons.Outlined.ReceiptLong, "No entries in ${formatDisplayMonth(month)}", "Add what you spend, or scan a receipt.", actionLabel = "Add entry", onAction = onAdd)
                }
            }
        } else if (owedView) {
            shown.groupBy { it.claimRecipient.trim().lowercase() }.entries
                .sortedByDescending { (_, txs) -> txs.sumOf { it.amount } }
                .forEach { (who, txs) ->
                    val name = txs.first().claimRecipient.trim()
                    item(key = "person_$who") {
                        Row(Modifier.padding(start = Space.xl, end = Space.lg, top = Space.lg, bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(name.ifEmpty { "No name" }, style = MaterialTheme.typography.titleMedium)
                                Text("Owes ${formatRMExact(txs.sumOf { it.amount })}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FilledTonalButton(onClick = { onRequestPayment(name, txs) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Ask for payment") }
                        }
                    }
                    itemsIndexed(txs, key = { _, tx -> tx.id }) { i, tx -> GroupedRow(tx, i, txs.size, dayHeading(tx.date, today)) { onOpen(tx) } }
                }
        } else {
            shown.groupBy { it.date }.forEach { (date, txs) ->
                item(key = "day_$date") {
                    val spent = txs.sumOf { it.spent }
                    Row(Modifier.padding(start = Space.xl, end = Space.xl + Space.sm, top = Space.xl, bottom = Space.sm)) {
                        Text(dayHeading(date, today), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (spent > 0) Text(formatRMExact(spent), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                itemsIndexed(txs, key = { _, tx -> tx.id }) { i, tx -> GroupedRow(tx, i, txs.size, null) { onOpen(tx) } }
            }
        }
    }
}

/** A row in a card that spans several list items, so long days still scroll smoothly. */
@Composable
private fun GroupedRow(tx: Transaction, index: Int, count: Int, dateLabel: String?, onClick: () -> Unit) {
    val top = if (index == 0) Radius.card else 0.dp
    val bottom = if (index == count - 1) Radius.card else 0.dp
    TransactionRow(
        tx, onClick, dateLabel = dateLabel,
        modifier = Modifier
            .padding(horizontal = Space.lg)
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(glassSurfaceColor(MaterialTheme.colorScheme.surfaceContainer))
    )
}

@Composable
private fun CategoryMenu(selected: String, options: List<String>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected.isNotEmpty(),
            onClick = { open = true },
            label = { Text(selected.ifEmpty { "Category" }) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
            shape = CircleShape
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("All categories") }, onClick = { open = false; onSelect("") })
            options.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name) },
                    leadingIcon = { Icon(getCategoryIcon(name), contentDescription = null, tint = CategoryRegistry.resolveColor(name)) },
                    onClick = { open = false; onSelect(name) }
                )
            }
        }
    }
}
