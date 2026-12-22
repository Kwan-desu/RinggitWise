package com.ringgitwise.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.*
import com.ringgitwise.app.ui.theme.LocalSeason

@Composable
private fun limitColor(use: BudgetUse): Color = when {
    use.left < 0 -> adaptiveDangerColor()
    use.level > 0 -> adaptiveWarningColor()
    LocalSeason.current != null -> adaptiveSuccessColor()
    else -> MaterialTheme.colorScheme.primary
}

/** One category with how much of its limit is gone. */
@Composable
fun BudgetRow(use: BudgetUse, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.lg, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        IconBadge(getCategoryIcon(use.category), CategoryRegistry.resolveColor(use.category))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text(use.category, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(Space.sm))
                Text(
                    if (use.left < 0) "${formatRMExact(-use.left)} over" else "${formatRMExact(use.left)} left",
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1,
                    color = if (use.level > 0) limitColor(use) else MaterialTheme.colorScheme.onSurface
                )
            }
            SlimProgress(use.fraction, limitColor(use), height = 6.dp)
            Text(
                "${formatRMExact(use.spent)} of ${formatRMExact(use.limit)}, ${use.percent}%",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Monthly limits for single categories. Always about the current month. */
@Composable
fun BudgetsScreen(
    transactions: List<Transaction>,
    budgets: List<CategoryBudget>,
    customCategories: List<CustomCategory>,
    monthlyBudget: Double,
    today: String,
    alertsEnabled: Boolean,
    onToggleAlerts: (Boolean) -> Unit,
    onSet: (String, Double?) -> Unit
) {
    val month = today.take(7)
    val uses = remember(budgets, transactions, month) { CategoryBudgets.use(budgets, transactions, month) }
    val spent = remember(transactions, month) { CategoryBudgets.spentByCategory(transactions, month) }
    val others = remember(budgets, customCategories, spent) {
        CategoryRegistry.allCategories(customCategories).map { it.name }
            .filter { name -> CategoryBudgets.canLimit(name) && budgets.none { it.category.equals(name, true) } }
            .sortedByDescending { spent[CategoryBudgets.key(it)] ?: 0.0 }
    }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.sm, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        if (uses.isEmpty()) {
            item {
                AppCard {
                    Text("Keep one habit in check", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Choose a category below and set the most you want to spend on it each month. You get an alert at 80%, and again at the limit.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            item { SectionHeader(formatDisplayMonth(month)) }
            item {
                AppCard(contentPadding = PaddingValues(vertical = Space.sm)) {
                    uses.forEach { use -> BudgetRow(use) { editing = use.category } }
                }
            }
            item {
                val sum = budgets.sumOf { it.limit }
                val over = sum > monthlyBudget
                Text(
                    "Your limits add up to ${formatRMExact(sum)}, ${if (over) "more than" else "within"} your ${formatRMExact(monthlyBudget)} monthly budget.",
                    style = MaterialTheme.typography.bodySmall, color = if (over) adaptiveWarningColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.sm)
                )
            }
            item {
                AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Alerts", style = MaterialTheme.typography.titleSmall)
                            Text("At 80% of a limit, and when you reach it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = alertsEnabled, onCheckedChange = onToggleAlerts)
                    }
                }
            }
        }
        if (others.isNotEmpty()) {
            item { SectionHeader("Add a limit") }
            item {
                AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
                    others.forEach { name ->
                        val amount = spent[CategoryBudgets.key(name)] ?: 0.0
                        ListRow(
                            getCategoryIcon(name), CategoryRegistry.resolveColor(name), name,
                            if (amount > 0) "${formatRMExact(amount)} this month" else null,
                            onClick = { editing = name },
                            trailing = { Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        )
                    }
                }
            }
        }
    }

    editing?.let { category ->
        val current = budgets.find { it.category.equals(category, true) }?.limit
        val lastMonth = remember(category, transactions, month) {
            CategoryBudgets.spentByCategory(transactions, shiftMonth(month, -1))[CategoryBudgets.key(category)] ?: 0.0
        }
        CategoryLimitDialog(
            category, current, spent[CategoryBudgets.key(category)] ?: 0.0, lastMonth,
            onDismiss = { editing = null },
            onSave = { onSet(category, it); editing = null }
        )
    }
}

@Composable
private fun CategoryLimitDialog(category: String, current: Double?, thisMonth: Double, lastMonth: Double, onDismiss: () -> Unit, onSave: (Double?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(current?.let(MoneyInput::format) ?: "") }
    val value = MoneyInput.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(category) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Text(
                    "You've spent ${formatRMExact(thisMonth)} this month" + if (lastMonth > 0) " and ${formatRMExact(lastMonth)} last month." else ".",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = MoneyInput.sanitize(it) },
                    label = { Text("Monthly limit") },
                    prefix = { Text("RM ") },
                    isError = text.isNotEmpty() && value == null,
                    supportingText = if (text.isNotEmpty() && value == null) { { Text("Enter an amount above RM 0") } } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(Radius.button)
                )
            }
        },
        confirmButton = { TextButton(onClick = { value?.let(onSave) }, enabled = value != null) { Text("Save") } },
        dismissButton = {
            Row {
                if (current != null) TextButton(onClick = { onSave(null) }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Remove limit") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
