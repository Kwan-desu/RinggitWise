package com.ringgitwise.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.*
import kotlin.math.roundToInt

/** Colour for budget usage: calm under 75%, amber up to 100%, red when over. */
@Composable
fun budgetColor(fraction: Float): Color = when {
    fraction > 1f -> adaptiveDangerColor()
    fraction >= 0.75f -> adaptiveWarningColor()
    else -> MaterialTheme.colorScheme.primary
}

@Composable
fun HomeScreen(
    month: String,
    today: String,
    monthEntries: List<Transaction>,
    monthlyBudget: Double,
    todaySpent: Double,
    bills: List<RecurringBill>,
    goals: List<SavingsGoal>,
    owedTotal: Double,
    owedCount: Int,
    capturesToReview: Int,
    hasRecoveredData: Boolean,
    availableUpdate: AppUpdateInfo?,
    onOpenUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onEditBudget: () -> Unit,
    onAdd: () -> Unit,
    onScan: () -> Unit,
    onOpenBills: () -> Unit,
    onPayBill: (RecurringBill) -> Unit,
    onOpenGoals: () -> Unit,
    onOpenGoal: (SavingsGoal) -> Unit,
    onOpenActivity: () -> Unit,
    onOpenService: (ServiceBrand) -> Unit,
    onOpenClaims: () -> Unit,
    onOpenCaptures: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenTransaction: (Transaction) -> Unit
) {
    val unpaidBills = remember(bills, today) {
        bills.filter { it.isActive && !it.isPaidThisPeriod() }.sortedBy { it.daysUntilDue() }.take(3)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = Space.sm, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        // Runs to the screen edges so the next card can be seen and swiped in
        SpendingCards(month, today, monthEntries, monthlyBudget, todaySpent, onEditBudget, onOpenService)

        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                QuickAction(Icons.Outlined.Edit, "Add", Modifier.weight(1f), onAdd)
                QuickAction(Icons.Outlined.DocumentScanner, "Scan", Modifier.weight(1f), onScan)
                QuickAction(Icons.Outlined.EventRepeat, "Bills", Modifier.weight(1f), onOpenBills)
                QuickAction(Icons.Outlined.Savings, "Goals", Modifier.weight(1f), onOpenGoals)
            }

            // Things waiting for the user
            if (hasRecoveredData) {
                NoticeCard(Icons.Outlined.WarningAmber, adaptiveWarningColor(), "Some saved data was damaged",
                    "Readable entries were kept. Open to share the original.", onOpenExport)
            }
            if (capturesToReview > 0) {
                NoticeCard(Icons.Outlined.NotificationsActive, MaterialTheme.colorScheme.primary,
                    "$capturesToReview ${if (capturesToReview == 1) "payment" else "payments"} to check", "Found in your notifications", onOpenCaptures)
            }
            if (owedCount > 0) {
                NoticeCard(Icons.Outlined.VolunteerActivism, MaterialTheme.colorScheme.primary,
                    "${formatRMExact(owedTotal)} owed to you", "$owedCount ${if (owedCount == 1) "item" else "items"} not paid back", onOpenClaims)
            }
            if (availableUpdate != null) {
                AppCard(contentPadding = PaddingValues(start = Space.lg, top = Space.sm, bottom = Space.sm, end = Space.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Version ${availableUpdate.latestVersion} is ready", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenUpdate) { Text("Update") }
                        IconButton(onClick = onDismissUpdate) { Icon(Icons.Default.Close, contentDescription = "Dismiss update") }
                    }
                }
            }

            SectionHeader("Bills", actionLabel = "All bills", onAction = onOpenBills)
            AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
                if (unpaidBills.isEmpty()) {
                    ListRow(
                        icon = Icons.Outlined.EventRepeat,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = if (bills.isEmpty()) "Add your bills" else "Everything is paid",
                        subtitle = if (bills.isEmpty()) "Get a reminder before rent, phone or Netflix is due" else null,
                        onClick = onOpenBills
                    )
                } else unpaidBills.forEach { bill ->
                    val days = bill.daysUntilDue()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = Space.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.md)
                    ) {
                        val late = days < 0
                        IconBadge(getCategoryIcon(bill.category), if (late) adaptiveDangerColor() else MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(Modifier.weight(1f)) {
                            Text(bill.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${formatRMExact(bill.amount)}, ${formatDueLabel(days).replaceFirstChar(Char::lowercase)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (late) adaptiveDangerColor() else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = { onPayBill(bill) }, shape = RoundedCornerShape(Radius.button), modifier = Modifier.heightIn(min = 48.dp)) { Text("Mark paid") }
                    }
                }
            }

            if (goals.isNotEmpty()) {
                SectionHeader("Goals", actionLabel = "All goals", onAction = onOpenGoals)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    goals.forEach { goal -> GoalMiniCard(goal) { onOpenGoal(goal) } }
                }
            }

            SectionHeader(if (month == today.take(7)) "Recent" else formatDisplayMonth(month), actionLabel = "See all", onAction = onOpenActivity)
            val recent = remember(monthEntries) { monthEntries.newestFirst().take(6) }
            if (recent.isEmpty()) {
                AppCard {
                    EmptyState(Icons.Outlined.ReceiptLong, "No entries in ${formatDisplayMonth(month)}", "Add what you spend, or scan a receipt.", actionLabel = "Add entry", onAction = onAdd)
                }
            } else {
                AppCard(contentPadding = PaddingValues(vertical = Space.sm)) {
                    recent.forEach { tx -> TransactionRow(tx, onClick = { onOpenTransaction(tx) }, dateLabel = dayHeading(tx.date, today).substringAfter(", ").removeSuffix(" " + today.take(4))) }
                }
            }
        }
    }
}

/** What was spent through one bank, eWallet, card or cash. */
data class ServiceSpend(val brand: ServiceBrand, val amount: Double, val payments: Int, val today: Double)

/** Spending split by payment method, highest first. The amounts always add up to the month's total. */
fun spendByService(entries: List<Transaction>, today: String): List<ServiceSpend> =
    entries.filter { it.countsAsSpend }.groupBy { ServiceBrands.of(it) }
        .map { (brand, txs) -> ServiceSpend(brand, txs.sumOf { it.amount }, txs.size, txs.filter { it.date == today }.sumOf { it.amount }) }
        .sortedByDescending { it.amount }

private fun payments(count: Int) = "$count ${if (count == 1) "payment" else "payments"}"

/** The month's total, then one card to swipe to for each payment method used. */
@Composable
private fun SpendingCards(
    month: String,
    today: String,
    entries: List<Transaction>,
    budget: Double,
    todaySpent: Double,
    onEditBudget: () -> Unit,
    onOpenService: (ServiceBrand) -> Unit
) {
    val services = remember(entries, today) { spendByService(entries, today) }
    val total = services.sumOf { it.amount }
    val pager = rememberPagerState { services.size + 1 }
    val density = LocalDensity.current
    // Every card is as tall as the tallest, so nothing below moves while swiping
    var tallest by remember(month, density) { mutableIntStateOf(0) }
    val card = Modifier.fillMaxWidth().onSizeChanged { tallest = maxOf(tallest, it.height) }.heightIn(min = with(density) { tallest.toDp() })

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = Space.lg),
            pageSpacing = Space.sm,
            verticalAlignment = Alignment.Top,
            key = { if (it == 0) "total" else services[it - 1].brand.id }
        ) { page ->
            if (page == 0) MonthHero(month, today, total, services.sumOf { it.payments }, budget, todaySpent, onEditBudget, card)
            else services[page - 1].let { ServiceHero(it, month, today, total, card) { onOpenService(it.brand) } }
        }
        if (services.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pager.pageCount) { i ->
                val here = i == pager.currentPage
                Box(
                    Modifier.size(width = if (here) 18.dp else 6.dp, height = 6.dp).clip(CircleShape)
                        .background(if (here) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                )
            }
        }
    }
}

@Composable
private fun MonthHero(month: String, today: String, spent: Double, count: Int, budget: Double, todaySpent: Double, onEditBudget: () -> Unit, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    val fraction = if (budget > 0) (spent / budget).toFloat() else 0f
    val left = budget - spent
    HeroCard(glassSurfaceColor(MaterialTheme.colorScheme.primaryContainer), ink, modifier) {
        HeroTitle { Text(if (month == "all") "Spent in total" else "Spent in ${formatDisplayMonth(month)}", style = MaterialTheme.typography.titleSmall, color = ink) }
        MoneyText(spent, MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold), color = ink)
        if (month == "all") {
            HeroLine { Text(payments(count), style = MaterialTheme.typography.titleSmall, color = ink) }
        } else {
            HeroBar(fraction, if (fraction >= 0.75f) budgetColor(fraction) else ink, ink)
            HeroLine {
                Text(
                    if (left >= 0) "${formatRMExact(left)} left of ${formatRMWhole(budget)}" else "${formatRMExact(-left)} over ${formatRMWhole(budget)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (left < 0) adaptiveDangerColor() else ink,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onEditBudget) { Icon(Icons.Outlined.Tune, contentDescription = "Change monthly budget", tint = ink) }
            }
        }
        val thisMonth = today.take(7)
        HeroFacts(
            when {
                month == thisMonth -> {
                    val daysLeft = daysInMonth(month) - today.takeLast(2).toInt() + 1
                    listOf("Today" to formatRMExact(todaySpent), "You can spend per day" to formatRMExact((left / daysLeft).coerceAtLeast(0.0)))
                }
                month != "all" && month < thisMonth -> listOf("Average per day" to formatRMExact(spent / daysInMonth(month)))
                else -> emptyList()
            }, ink
        )
    }
}

@Composable
private fun ServiceHero(service: ServiceSpend, month: String, today: String, total: Double, modifier: Modifier, onOpen: () -> Unit) {
    val ink = service.brand.onColor
    val share = if (total > 0) (service.amount / total).toFloat() else 0f
    val percent = (share * 100).roundToInt()
    HeroCard(service.brand.color, ink, modifier, onOpen) {
        HeroTitle {
            ServiceMark(service.brand, size = 28.dp)
            Text(service.brand.name, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        MoneyText(service.amount, MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold), color = ink)
        if (month != "all") HeroBar(share, ink, ink)
        HeroLine {
            Text(
                "${if (percent == 0) "Under 1" else "$percent"}% of spending, ${payments(service.payments)}",
                style = MaterialTheme.typography.titleSmall, color = ink, modifier = Modifier.weight(1f)
            )
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = ink)
        }
        val average = "Average payment" to formatRMExact(service.amount / service.payments)
        HeroFacts(if (month == today.take(7)) listOf("Today" to formatRMExact(service.today), average) else if (month == "all") emptyList() else listOf(average), ink)
    }
}

@Composable
private fun HeroCard(color: Color, ink: Color, modifier: Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(Radius.hero))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Show payments", onClick = onClick) else Modifier)
            .background(color)
            .banknoteLines(ink.copy(alpha = 0.07f))
            .then(modifier)
            .padding(Space.xl),
        content = content
    )
}

@Composable
private fun HeroTitle(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm), content = content)
    Spacer(Modifier.height(Space.xs))
}

@Composable
private fun HeroBar(fraction: Float, color: Color, ink: Color) {
    Spacer(Modifier.height(Space.lg))
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        color = color,
        trackColor = ink.copy(alpha = 0.18f),
        gapSize = 0.dp,
        drawStopIndicator = {},
        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)
    )
}

@Composable
private fun HeroLine(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
private fun HeroFacts(facts: List<Pair<String, String>>, ink: Color) {
    if (facts.isEmpty()) return
    Spacer(Modifier.height(Space.xs))
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
        facts.forEach { (label, value) ->
            Column {
                Text(label, style = MaterialTheme.typography.bodySmall, color = ink)
                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink)
            }
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(Radius.card), color = glassSurfaceColor(MaterialTheme.colorScheme.surfaceContainer), border = glassCardBorder(), modifier = modifier) {
        Column(Modifier.padding(vertical = Space.md), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(IconSize.lg))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun NoticeCard(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit) {
    AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.xs)) { ListRow(icon, tint, title, subtitle, onClick = onClick) }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.14f)) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = Space.md, vertical = Space.xs)
        )
    }
}

@Composable
fun GoalMiniCard(goal: SavingsGoal, onClick: () -> Unit) {
    val color = parseHex(goal.colorHex)
    val progress = if (goal.target > 0) (goal.saved / goal.target).toFloat() else 0f
    AppCard(onClick = onClick, modifier = Modifier.width(164.dp)) {
        ProgressRing(progress, color, size = 56.dp, stroke = 6.dp) {
            Icon(goalIcon(goal.iconKey), contentDescription = null, tint = color, modifier = Modifier.size(IconSize.md))
        }
        Spacer(Modifier.height(Space.md))
        Text(goal.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "${formatRMWhole(goal.saved)} of ${formatRMWhole(goal.target)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
