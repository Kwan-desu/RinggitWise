package com.ringgitwise.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.*
import java.util.Calendar
import java.util.Locale

// Composition locals for dynamic frosted-glass Material You styling
val LocalIsWallpaperActive = staticCompositionLocalOf { false }
val LocalCardAlpha = staticCompositionLocalOf { 0.55f }

@Composable
fun glassCardColors(
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
): CardColors {
    val isWp = LocalIsWallpaperActive.current
    val alpha = LocalCardAlpha.current
    val effectiveColor = if (isWp) containerColor.copy(alpha = alpha) else containerColor
    return CardDefaults.cardColors(containerColor = effectiveColor)
}

@Composable
fun adaptiveInfoColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF38BDF8) else Color(0xFF0369A1)

@Composable
fun adaptiveWarningColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFFFBBF24) else Color(0xFFB45309)

@Composable
fun adaptiveSuccessColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF34D399) else Color(0xFF047857)

@Composable
fun adaptiveDangerColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFFFF8A80) else Color(0xFFB3261E)

/** Cards need an edge only when a wallpaper shows through them. */
@Composable
fun glassCardBorder(): BorderStroke? =
    if (LocalIsWallpaperActive.current) BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)) else null

@Composable
fun glassSurfaceColor(
    baseColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
): Color {
    val isWp = LocalIsWallpaperActive.current
    val alpha = LocalCardAlpha.current
    return if (isWp) baseColor.copy(alpha = alpha) else baseColor
}

fun getCategoryIcon(category: String): ImageVector {
    CategoryRegistry.findCategory(category)?.let { cat ->
        if (cat.iconKey.isNotBlank()) {
            return categoryIconByKey(cat.iconKey)
        }
    }
    return when {
        category.contains("Parking", true) || category.contains("Toll", true) -> Icons.Default.DirectionsCar
        category.contains("Mamak", true) || category.contains("Dining", true) || category.contains("Food", true) -> Icons.Default.Restaurant
        category.contains("Drink", true) || category.contains("Cafe", true) || category.contains("Coffee", true) -> Icons.Default.LocalCafe
        category.contains("Grocer", true) || category.contains("Supermarket", true) -> Icons.Default.ShoppingCart
        category.contains("Fuel", true) || category.contains("Petrol", true) || category.contains("Transport", true) -> Icons.Default.LocalGasStation
        category.contains("Shop", true) || category.contains("Online", true) -> Icons.Default.ShoppingBag
        category.contains("Util", true) || category.contains("Bill", true) || category.contains("Subscript", true) -> Icons.Default.ReceiptLong
        category.contains("Health", true) || category.contains("Pharm", true) || category.contains("Clinic", true) -> Icons.Default.MedicalServices
        category.contains("Snack", true) || category.contains("Dessert", true) -> Icons.Default.Fastfood
        category.contains("Top Up", true) || category.contains("Credit", true) -> Icons.Default.AccountBalanceWallet
        category.contains("Tolong Beli", true) || category.contains("Help Buy", true) -> Icons.Default.VolunteerActivism
        category.contains("Pet", true) || category.contains("Cat", true) || category.contains("Dog", true) -> Icons.Default.Pets
        category.contains("Gym", true) || category.contains("Sport", true) || category.contains("Fitness", true) -> Icons.Default.FitnessCenter
        category.contains("Game", true) || category.contains("Gaming", true) -> Icons.Default.SportsEsports
        category.contains("Movie", true) || category.contains("Cinema", true) || category.contains("Fun", true) -> Icons.Default.Movie
        category.contains("Travel", true) || category.contains("Flight", true) || category.contains("Holiday", true) -> Icons.Default.Flight
        category.contains("School", true) || category.contains("Edu", true) || category.contains("Book", true) -> Icons.Default.School
        category.contains("Gift", true) || category.contains("Charity", true) -> Icons.Default.CardGiftcard
        category.contains("Beauty", true) || category.contains("Barber", true) || category.contains("Salon", true) -> Icons.Default.Spa
        category.contains("Tech", true) || category.contains("Gadget", true) -> Icons.Default.Devices
        category.contains("Home", true) || category.contains("Rent", true) || category.contains("Laundry", true) -> Icons.Default.Home
        category.contains("Work", true) || category.contains("Office", true) -> Icons.Default.Work
        else -> Icons.Default.Label
    }
}


// -------------------------------------------------------------
// Dates and ordering
// -------------------------------------------------------------

private val CLOCK = Regex("""^(\d{1,2}):(\d{2})(?::\d{2})?\s*(AM|PM)?$""", RegexOption.IGNORE_CASE)

/** Minutes since midnight for "14:05", "14:05:33" or "2:05 PM", or null. */
fun minuteOfDay(raw: String): Int? {
    val m = CLOCK.find(raw.trim()) ?: return null
    val h = m.groupValues[1].toInt()
    val hour = when (m.groupValues[3].uppercase()) {
        "AM" -> h % 12
        "PM" -> h % 12 + 12
        else -> h
    }
    return hour * 60 + m.groupValues[2].toInt()
}

/** "14:05:33" as "2:05 PM". Unknown formats are shown as they are. */
fun prettyTime(raw: String): String {
    val minute = minuteOfDay(raw) ?: return raw.trim()
    val h = minute / 60
    return String.format(Locale.US, "%d:%02d %s", if (h % 12 == 0) 12 else h % 12, minute % 60, if (h >= 12) "PM" else "AM")
}

/** Newest day first, then latest time. Entries without a time keep their saved order at the end of the day. */
fun List<Transaction>.newestFirst(): List<Transaction> =
    sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { minuteOfDay(it.time) ?: -1 })

private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

private fun monthIndex(month: String): Int? {
    val y = month.substringBefore('-').toIntOrNull() ?: return null
    val m = month.substringAfter('-', "").toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    return y * 12 + m - 1
}

/** [month] ("yyyy-MM") moved by [by] months. "all" steps from the current month. */
fun shiftMonth(month: String, by: Int): String {
    val now = Calendar.getInstance()
    val index = monthIndex(month)?.plus(by) ?: (now.get(Calendar.YEAR) * 12 + now.get(Calendar.MONTH))
    return String.format(Locale.US, "%04d-%02d", index / 12, index % 12 + 1)
}

fun daysInMonth(month: String): Int {
    val index = monthIndex(month) ?: return 30
    return Calendar.getInstance().apply { clear(); set(index / 12, index % 12, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)
}

fun formatDisplayMonth(month: String): String {
    if (month == "all") return "All time"
    val index = monthIndex(month) ?: return month
    return "${MONTH_NAMES[index % 12]} ${index / 12}"
}

fun dayHeading(iso: String, today: String): String = when (iso) {
    today -> "Today"
    isoDate(-1) -> "Yesterday"
    else -> longDate(iso)
}

// -------------------------------------------------------------
// Dialogs
// -------------------------------------------------------------

@Composable
fun MonthPickerDialog(
    currentMonth: String,
    transactions: List<Transaction>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val thisYear = Calendar.getInstance().get(Calendar.YEAR)
    var year by rememberSaveable { mutableIntStateOf(currentMonth.take(4).toIntOrNull() ?: thisYear) }
    val used = remember(transactions) { transactions.mapTo(HashSet()) { it.date.take(7) } }
    val firstYear = remember(transactions) { transactions.minOfOrNull { it.date.take(4).toIntOrNull() ?: thisYear } ?: thisYear }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { year-- }, enabled = year > minOf(firstYear, thisYear - 2)) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous year")
                }
                Text("$year", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { year++ }, enabled = year <= thisYear) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next year")
                }
            }
        },
        text = {
            LazyVerticalGrid(
                GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                items(12) { i ->
                    val key = String.format(Locale.US, "%04d-%02d", year, i + 1)
                    val isSelected = key == currentMonth
                    val hasEntries = key in used
                    Surface(
                        onClick = { onSelect(key) },
                        shape = RoundedCornerShape(Radius.chip),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (hasEntries) 1f else 0.4f),
                        contentColor = when {
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            hasEntries -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.heightIn(min = 52.dp).semantics {
                            selected = isSelected
                            contentDescription = "${MONTH_NAMES[i]} $year" + if (hasEntries) "" else ", no entries"
                        }
                    ) { Box(contentAlignment = Alignment.Center) { Text(MONTH_NAMES[i], style = MaterialTheme.typography.titleSmall) } }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = { TextButton(onClick = { onSelect("all") }) { Text("Show all time") } }
    )
}

@Composable
fun EditBudgetDialog(currentBudget: Double, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf(MoneyInput.format(currentBudget)) }
    val value = MoneyInput.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Monthly budget") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = MoneyInput.sanitize(it) },
                label = { Text("Spend at most") },
                prefix = { Text("RM ") },
                isError = value == null,
                supportingText = { Text(if (value == null) "Enter an amount above RM 0" else "About ${formatRMExact(value / 30)} a day") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(Radius.button)
            )
        },
        confirmButton = { TextButton(onClick = { value?.let(onSave) }, enabled = value != null) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
