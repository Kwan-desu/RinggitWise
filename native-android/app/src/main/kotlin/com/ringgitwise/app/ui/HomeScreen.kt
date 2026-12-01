package com.ringgitwise.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.*
import java.util.Calendar

/** Colour for budget usage: calm under 75%, amber up to 100%, red when over. */
@Composable
fun budgetColor(fraction: Float): Color = when {
    fraction > 1f -> adaptiveDangerColor()
    fraction >= 0.75f -> adaptiveWarningColor()
    else -> adaptiveSuccessColor()
}

@Composable
fun HomeScreen(
    selectedMonth: String,
    totalSpent: Double,
    monthlyBudget: Double,
    todaySpent: Double,
    dailySafeSpend: Double,
    daysRemaining: Int,
    recentTransactions: List<Transaction>,
    bills: List<RecurringBill>,
    goals: List<SavingsGoal>,
    pendingClaimsTotal: Double,
    pendingClaimsCount: Int,
    availableUpdate: AppUpdateInfo?,
    onOpenUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onEditBudget: () -> Unit,
    onAddExpense: () -> Unit,
    onScan: () -> Unit,
    onOpenBills: () -> Unit,
    onOpenGoals: () -> Unit,
    onPayBill: (RecurringBill) -> Unit,
    onOpenGoal: (SavingsGoal) -> Unit,
    onOpenActivity: () -> Unit,
    onOpenClaims: () -> Unit,
    pendingCapturesCount: Int = 0,
    onOpenAutoCapture: () -> Unit = {},
    onEditTransaction: (Transaction) -> Unit = {}
) {
    val fraction = if (monthlyBudget > 0) (totalSpent / monthlyBudget).toFloat() else 0f
    val accent = budgetColor(fraction)
    val upcoming = remember(bills) {
        val cal = Calendar.getInstance()
        bills.filter { it.isActive && !it.isPaidThisPeriod(cal) }
            .sortedBy { it.daysUntilDue(cal) }
            .take(3)
    }
    val fixedMonthly = remember(bills) { bills.filter { it.isActive }.sumOf { it.monthlyEquivalent() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        Spacer(Modifier.height(Space.xs))

        if (availableUpdate != null) {
            UpdateBanner(availableUpdate.latestVersion, onOpenUpdate, onDismissUpdate)
        }

        // ---------------- Hero: month spend vs budget ----------------
        AppCard(container = MaterialTheme.colorScheme.surfaceContainerHigh, contentPadding = PaddingValues(Space.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Spent in ${formatDisplayMonth(selectedMonth)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = when {
                        fraction > 1f -> "Over budget"
                        fraction >= 0.75f -> "Slow down"
                        else -> "On track"
                    },
                    color = accent
                )
            }
            Spacer(Modifier.height(Space.sm))
            Text(formatRMExact(totalSpent), style = MaterialTheme.typography.displayMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (totalSpent <= monthlyBudget) "${formatRMExact(monthlyBudget - totalSpent)} left of ${formatRMWhole(monthlyBudget)}"
                    else "${formatRMExact(totalSpent - monthlyBudget)} over ${formatRMWhole(monthlyBudget)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onScan) {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = "Scan receipt or statement", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(IconSize.md))
                }
                IconButton(onClick = onEditBudget) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit monthly budget", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(IconSize.md))
                }
            }
            Spacer(Modifier.height(Space.xs))
            SlimProgress(fraction, accent)
            Spacer(Modifier.height(Space.lg))
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                MiniStat("Today", formatRMExact(todaySpent), Modifier.weight(1f).fillMaxHeight())
                if (daysRemaining > 0) {
                    MiniStat("Safe / day", formatRMExact(dailySafeSpend), Modifier.weight(1f).fillMaxHeight())
                    MiniStat("Days left", "$daysRemaining", Modifier.weight(1f).fillMaxHeight())
                } else {
                    MiniStat("Avg / day", formatRMExact(dailySafeSpend), Modifier.weight(1f).fillMaxHeight())
                    MiniStat("Status", if (selectedMonth == "all") "All" else "Past", Modifier.weight(1f).fillMaxHeight())
                }
            }
        }

        // ---------------- Pending Auto-Captured Expenses ----------------
        if (pendingCapturesCount > 0) {
            AppCard(onClick = onOpenAutoCapture) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    IconBadge(Icons.Outlined.NotificationsActive)
                    Column(Modifier.weight(1f)) {
                        Text(
                            "$pendingCapturesCount auto-detected ${if (pendingCapturesCount == 1) "expense" else "expenses"} ready",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Tap to confirm or dismiss",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------------- Pending Tolong Beli ----------------
        if (pendingClaimsCount > 0) {
            AppCard(onClick = onOpenClaims) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    IconBadge(Icons.Outlined.VolunteerActivism)
                    Column(Modifier.weight(1f)) {
                        Text("${formatRMExact(pendingClaimsTotal)} to collect", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "$pendingClaimsCount Tolong Beli ${if (pendingClaimsCount == 1) "claim" else "claims"} pending",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------------- Upcoming bills ----------------
        SectionHeader("Upcoming bills", actionLabel = "All bills", onAction = onOpenBills)
        AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
            if (upcoming.isEmpty()) {
                ListRow(
                    icon = Icons.Outlined.EventRepeat,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = if (bills.isEmpty()) "Track your bills & subscriptions" else "All bills paid this period",
                    subtitle = if (bills.isEmpty()) "Get reminded before Netflix, phone or rent is due" else "Fixed costs: ${formatRMExact(fixedMonthly)} / month",
                    onClick = onOpenBills
                )
            } else {
                upcoming.forEachIndexed { i, bill ->
                    val days = bill.daysUntilDue()
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = Space.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.md)
                    ) {
                        val dangerTint = adaptiveDangerColor()
                        IconBadge(
                            icon = getCategoryIcon(bill.category),
                            tint = if (days < 0) dangerTint else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(Modifier.weight(1f)) {
                            Text(bill.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${formatRMExact(bill.amount)} • ${formatDueLabel(days)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (days < 0) dangerTint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { onPayBill(bill) },
                            shape = RoundedCornerShape(Radius.button),
                            contentPadding = PaddingValues(horizontal = Space.md),
                            modifier = Modifier.height(40.dp)
                        ) { Text("Paid") }
                    }
                    if (i < upcoming.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }

        // ---------------- Goals ----------------
        SectionHeader("Savings goals", actionLabel = "All goals", onAction = onOpenGoals)
        if (goals.isEmpty()) {
            AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
                ListRow(
                    icon = Icons.Outlined.Savings,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "Start a savings goal",
                    subtitle = "New phone, raya trip, emergency fund",
                    onClick = onOpenGoals
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Space.md)
            ) {
                goals.forEach { goal -> GoalMiniCard(goal) { onOpenGoal(goal) } }
            }
        }

        // ---------------- Recent activity ----------------
        SectionHeader("Recent activity", actionLabel = "See all", onAction = onOpenActivity)
        AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
            if (recentTransactions.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.ReceiptLong,
                    title = "No expenses yet",
                    message = "Tap + to log your first expense or scan a receipt",
                    actionLabel = "Add expense",
                    onAction = onAddExpense
                )
            } else {
                recentTransactions.forEachIndexed { i, tx ->
                    CompactTransactionRow(tx = tx, onClick = { onEditTransaction(tx) })
                    if (i < recentTransactions.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }

        // Clearance for the bottom bar / centre button
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun UpdateBanner(version: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(Radius.card),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = Space.lg, end = Space.xs, top = Space.sm, bottom = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Column(Modifier.weight(1f)) {
                Text("Update available", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Version $version is ready", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Button(
                onClick = onOpen,
                shape = RoundedCornerShape(Radius.button),
                modifier = Modifier.height(40.dp),
                contentPadding = PaddingValues(horizontal = Space.md)
            ) { Text("Update") }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss update", tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.16f)) {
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
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(Radius.chip),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(Modifier.padding(horizontal = Space.md, vertical = Space.md)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Space.xs))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun GoalMiniCard(goal: SavingsGoal, onClick: () -> Unit) {
    val color = parseHex(goal.colorHex)
    val progress = if (goal.target > 0) (goal.saved / goal.target).toFloat() else 0f
    Card(
        onClick = onClick,
        modifier = Modifier.width(156.dp),
        shape = RoundedCornerShape(Radius.card),
        colors = glassCardColors(MaterialTheme.colorScheme.surfaceContainer),
        border = appCardBorder()
    ) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            ProgressRing(progress, color, size = 56.dp, stroke = 6.dp) {
                Icon(goalIcon(goal.iconKey), contentDescription = null, tint = color, modifier = Modifier.size(IconSize.md))
            }
            Text(goal.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${formatRMWhole(goal.saved)} / ${formatRMWhole(goal.target)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text("${(progress * 100).toInt().coerceAtMost(999)}%", style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}

@Composable
fun CompactTransactionRow(tx: Transaction, onClick: () -> Unit = {}) {
    val color = CategoryRegistry.resolveColor(tx.category)
    val isCredit = tx.type == "credit"
    val cleanTitle = tx.title.replace(Regex("\\s+"), " ").trim().ifEmpty { tx.category }
    val cleanMethod = tx.method.replace(Regex("\\s+"), " ").trim()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.chip))
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        IconBadge(getCategoryIcon(tx.category), color)
        Column(Modifier.weight(1f)) {
            Text(cleanTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                buildString {
                    append(tx.category)
                    if (cleanMethod.isNotEmpty()) append(" • ").append(cleanMethod)
                    append(" • ").append(tx.date.takeLast(5))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            (if (isCredit) "+" else "-") + formatRMExact(tx.amount),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            softWrap = false,
            maxLines = 1,
            color = if (isCredit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}
