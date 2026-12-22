package com.ringgitwise.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.*
import kotlin.math.abs

/** One bar: a day, or a month when looking at all time. */
private data class Bar(val key: String, val axis: String, val label: String, val amount: Double)

@Composable
fun InsightsScreen(
    all: List<Transaction>,
    month: String,
    today: String,
    onOpenFiltered: (ActivityFilter) -> Unit,
    onOpen: (Transaction) -> Unit,
    onOpenBudgets: () -> Unit,
    onAdd: () -> Unit
) {
    val allSpend = remember(all) { all.filter { it.countsAsSpend } }
    val spend = remember(allSpend, month) { if (month == "all") allSpend else allSpend.filter { it.date.startsWith(month) } }
    val total = spend.sumOf { it.spent }

    if (spend.isEmpty()) {
        EmptyState(Icons.Outlined.BarChart, "Nothing to show for ${formatDisplayMonth(month)}", "Charts appear once you add some spending.", actionLabel = "Add entry", onAction = onAdd)
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(top = Space.sm, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        AppCard(contentPadding = PaddingValues(Space.xl)) {
            Text(if (month == "all") "Spent in total" else "Spent in ${formatDisplayMonth(month)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            MoneyText(total, MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold))
            if (month != "all") {
                // Compares like with like: the 1st to the 12th against the same days last month
                val dayLimit = if (month == today.take(7)) today.takeLast(2) else "31"
                val before = remember(allSpend, month, dayLimit) {
                    val prev = shiftMonth(month, -1)
                    allSpend.filter { it.date.startsWith(prev) && it.date.takeLast(2) <= dayLimit }.sumOf { it.spent }
                }
                if (before > 0) {
                    val diff = total - before
                    Text(
                        "${formatRMExact(abs(diff))} ${if (diff >= 0) "more" else "less"} than " +
                            if (month == today.take(7)) "this time last month" else "the month before",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (diff > 0) adaptiveWarningColor() else adaptiveSuccessColor()
                    )
                }
            }
            Spacer(Modifier.height(Space.xl))
            val bars = remember(spend, month, today) {
                if (month == "all") {
                    val byMonth = spend.groupBy { it.date.take(7) }.mapValues { (_, v) -> v.sumOf { it.spent } }
                    val last = byMonth.keys.max()
                    (11 downTo 0).map { shiftMonth(last, -it) }.dropWhile { it !in byMonth }.map {
                        val name = formatDisplayMonth(it)
                        Bar(it, name.take(1), name, byMonth[it] ?: 0.0)
                    }
                } else {
                    val byDay = spend.groupBy { it.date }.mapValues { (_, v) -> v.sumOf { it.spent } }
                    (1..daysInMonth(month)).map { d ->
                        val date = "$month-${d.toString().padStart(2, '0')}"
                        Bar(date, if (d == 1 || d % 5 == 0) "$d" else "", longDate(date), byDay[date] ?: 0.0)
                    }
                }
            }
            SpendBars(bars)
        }

        SectionHeader("Categories", actionLabel = "Set limits", onAction = onOpenBudgets)
        RankedCard(
            spend.groupBy { it.category }.map { (name, txs) -> Ranked(name, txs.size, txs.sumOf { it.spent }) },
            total,
            mark = { IconBadge(getCategoryIcon(it), CategoryRegistry.resolveColor(it)) },
            onClick = { onOpenFiltered(ActivityFilter(kind = ActivityFilter.SPENT, category = it)) }
        )

        SectionHeader("Paid with")
        val brands = remember(spend) { spend.groupBy { ServiceBrands.of(it) } }
        RankedCard(
            brands.map { (brand, txs) -> Ranked(brand.name, txs.size, txs.sumOf { it.spent }) },
            total,
            mark = { name -> brands.keys.firstOrNull { it.name == name }?.let { ServiceMark(it, size = 40.dp) } },
            onClick = { name -> brands.keys.firstOrNull { it.name == name }?.let { onOpenFiltered(ActivityFilter(kind = ActivityFilter.SPENT, service = it.id)) } }
        )

        SectionHeader("Biggest payments")
        AppCard(contentPadding = PaddingValues(vertical = Space.sm)) {
            spend.sortedByDescending { it.spent }.take(3).forEach { tx -> TransactionRow(tx, { onOpen(tx) }, dateLabel = longDate(tx.date)) }
        }
        val shops = remember(spend) {
            spend.groupBy { it.title.tidy().lowercase() }.values.filter { it.size > 1 }
                .sortedByDescending { it.sumOf { t -> t.spent } }.take(3)
        }
        if (shops.isNotEmpty()) {
            SectionHeader("Where you go back to")
            AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
                shops.forEach { txs ->
                    ListRow(
                        getCategoryIcon(txs.first().category), MaterialTheme.colorScheme.onSurfaceVariant,
                        txs.first().title.tidy(), "${txs.size} times, ${formatRMExact(txs.sumOf { it.spent })}",
                        onClick = { onOpenFiltered(ActivityFilter(query = txs.first().title.trim())) }
                    )
                }
            }
        }
    }
}

/** Spending over time. Tap a bar to read its amount, shown above the chart. */
@Composable
private fun SpendBars(bars: List<Bar>) {
    val peak = bars.maxOf { it.amount }
    var picked by remember(bars) { mutableStateOf(bars.indexOfFirst { it.amount == peak }) }
    val current = bars[picked.coerceIn(bars.indices)]
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(current.label + if (current.amount == peak) ", your highest" else "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(formatRMExact(current.amount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(Space.md))
    Row(Modifier.fillMaxWidth().height(132.dp), verticalAlignment = Alignment.Bottom) {
        bars.forEachIndexed { i, bar ->
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(interactionSource = null, indication = null, role = Role.RadioButton) { picked = i }
                    .semantics { contentDescription = "${bar.label}, ${formatRMExact(bar.amount)}"; selected = i == picked }
                    .padding(horizontal = 1.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                val share = if (peak > 0) (bar.amount / peak).toFloat() else 0f
                Box(
                    Modifier
                        .widthIn(max = 24.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(share.coerceAtLeast(0.015f))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(
                            when {
                                bar.amount <= 0 -> MaterialTheme.colorScheme.outlineVariant
                                i == picked -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            }
                        )
                )
            }
        }
    }
    Spacer(Modifier.height(Space.xs))
    Row(Modifier.fillMaxWidth()) {
        bars.forEach { bar ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (bar.axis.isNotEmpty()) Text(
                    bar.axis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.wrapContentWidth(unbounded = true)
                )
            }
        }
    }
}

private data class Ranked(val name: String, val count: Int, val amount: Double)

/** Shares of the total, largest first. Bars share one colour: the icon and name say which is which. */
@Composable
private fun RankedCard(rows: List<Ranked>, total: Double, mark: @Composable (String) -> Unit, onClick: (String) -> Unit) {
    val sorted = rows.sortedByDescending { it.amount }
    var expanded by remember { mutableStateOf(false) }
    AppCard(contentPadding = PaddingValues(vertical = Space.sm)) {
        sorted.take(if (expanded) sorted.size else 5).forEach { row ->
            val share = if (total > 0) (row.amount / total).toFloat() else 0f
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onClick(row.name) }.padding(horizontal = Space.lg, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md)
            ) {
                mark(row.name)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text(row.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(Space.sm))
                        Text(formatRMExact(row.amount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    SlimProgress(share, MaterialTheme.colorScheme.primary, height = 6.dp)
                    Text(
                        "${if (share < 0.01f) "Under 1" else "${Math.round(share * 100)}"}% from ${row.count} ${if (row.count == 1) "payment" else "payments"}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (sorted.size > 5) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.padding(horizontal = Space.sm)) {
                Text(if (expanded) "Show fewer" else "Show all ${sorted.size}")
            }
        }
    }
}
