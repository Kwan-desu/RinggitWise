package com.ringgitwise.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Banknotes, in the colours people already know them by. */
private val NOTES = listOf(
    5 to Color(0xFF2E7D4F), 10 to Color(0xFFB7352D), 20 to Color(0xFFB85C00), 50 to Color(0xFF0A6E66), 100 to Color(0xFF5E4694)
)

private val METHODS = listOf("DuitNow QR", "Touch 'n Go eWallet", "MAE by Maybank", "CIMB OCTO", "GrabPay", "ShopeePay", "Samsung Pay", "Card", "Cash")

private const val FOR_ME = "me"
private const val FOR_SPLIT = "split"
private const val FOR_FRIEND = "friend"

private const val TOP_UP = "Top Up (Credit)"
private fun isClaimCategory(name: String) = name.contains("Tolong Beli", ignoreCase = true)

/** Adds or edits an entry. Everything typed survives rotation and the app being closed in the background. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(
    customCategories: List<CustomCategory>,
    history: List<Transaction>,
    recentRecipients: List<String>,
    defaultCategory: String,
    defaultMethod: String,
    editing: Transaction?,
    onDismiss: () -> Unit,
    onScan: () -> Unit,
    onAddCustomCategory: (CustomCategory) -> Unit,
    saveLabel: String? = null,
    onSave: (Transaction) -> Unit
) {
    val key = editing?.id ?: "new"
    var type by rememberSaveable(key) { mutableStateOf(editing?.type ?: "debit") }
    var amount by rememberSaveable(key) { mutableStateOf(editing?.amount?.let(MoneyInput::format) ?: "") }
    var amountError by rememberSaveable(key) { mutableStateOf(false) }
    var title by rememberSaveable(key) { mutableStateOf(editing?.title ?: "") }
    var note by rememberSaveable(key) { mutableStateOf(editing?.note ?: "") }
    var category by rememberSaveable(key) { mutableStateOf(editing?.category ?: defaultCategory) }
    var method by rememberSaveable(key) { mutableStateOf(editing?.method?.ifBlank { null } ?: defaultMethod) }
    var date by rememberSaveable(key) { mutableStateOf(editing?.date ?: isoDate(0)) }
    var paidFor by rememberSaveable(key) {
        mutableStateOf(when { editing?.isClaim ?: isClaimCategory(defaultCategory) -> FOR_FRIEND; editing?.isSplit == true -> FOR_SPLIT; else -> FOR_ME })
    }
    val isClaim = paidFor == FOR_FRIEND
    val isSplit = paidFor == FOR_SPLIT
    var split by rememberSaveable(key, stateSaver = SplitDraft.Saver) {
        mutableStateOf(if (editing?.isSplit == true) SplitDraft.of(editing.amount, editing.shares) else SplitDraft())
    }
    var splitError by rememberSaveable(key) { mutableStateOf(false) }
    var recipient by rememberSaveable(key) { mutableStateOf(editing?.claimRecipient ?: "") }
    var settled by rememberSaveable(key) { mutableStateOf(editing?.isSettled ?: false) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var newCategory by rememberSaveable { mutableStateOf(false) }

    val amountFocus = remember { FocusRequester() }
    LaunchedEffect(key) {
        if (editing == null && amount.isEmpty()) {
            delay(250) // the sheet has to be in place before it can take focus
            runCatching { amountFocus.requestFocus() }
        }
    }

    fun save() {
        val value = MoneyInput.parse(amount)
        if (value == null) { amountError = true; return }
        val claim = type == "debit" && isClaim
        val shares = if (type == "debit" && isSplit) {
            split = split.finished()
            if (split.problem(value) != null) { splitError = true; return }
            split.shares(value)
        } else emptyList()
        val finalCategory = when {
            type == "transfer" -> TOP_UP
            type == "credit" -> editing?.category?.takeIf { editing.isIncome } ?: CATEGORY_OTHER
            !claim && isClaimCategory(category) -> CATEGORY_OTHER
            else -> category
        }
        val finalTitle = title.trim().ifEmpty {
            when {
                claim && recipient.isNotBlank() -> "Bought for ${recipient.trim()}"
                type == "credit" -> "Money in"
                type == "transfer" -> "$method top up"
                else -> finalCategory
            }
        }
        val base = editing ?: Transaction(
            date = date, title = finalTitle, amount = value,
            time = if (date == isoDate(0)) SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date()) else ""
        )
        onSave(
            base.copy(
                date = date, title = finalTitle, amount = value, type = type, category = finalCategory,
                method = method, note = note.trim(), isHelpBuy = claim,
                claimRecipient = if (claim) recipient.trim() else "", isSettled = claim && settled, shares = shares,
                // Changing how it was paid also changes whose receipt it is
                sourceId = if (editing != null && method == editing.method) editing.sourceId else ""
            )
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = Radius.hero, topEnd = Radius.hero),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.lg)
        ) {
            Row(Modifier.padding(horizontal = Space.xl), verticalAlignment = Alignment.CenterVertically) {
                Text(if (editing == null) "New entry" else "Edit entry", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                if (editing == null) {
                    TextButton(onClick = onScan) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(IconSize.md))
                        Spacer(Modifier.width(Space.sm))
                        Text("Scan instead")
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Space.xl)) {
                listOf("debit" to "Spent", "credit" to "Money in", "transfer" to "Top up").forEachIndexed { i, (k, label) ->
                    SegmentedButton(selected = type == k, onClick = { type = k }, shape = SegmentedButtonDefaults.itemShape(i, 3), icon = {}) { Text(label) }
                }
            }

            // Amount
            Column(Modifier.padding(horizontal = Space.xl)) {
                val amountStyle = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("RM", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(Space.md))
                    Box(Modifier.weight(1f)) {
                        if (amount.isEmpty()) Text("0.00", style = amountStyle, color = MaterialTheme.colorScheme.outline)
                        BasicTextField(
                            value = amount,
                            onValueChange = { amount = MoneyInput.sanitize(it); amountError = false },
                            textStyle = amountStyle.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth().focusRequester(amountFocus).semantics { contentDescription = "Amount in ringgit" }
                        )
                    }
                }
                if (amountError) Text("Enter an amount above RM 0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(Space.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    NOTES.forEach { (value, color) ->
                        Surface(
                            onClick = {
                                amount = MoneyInput.sanitize(MoneyInput.format((MoneyInput.parse(amount) ?: 0.0) + value))
                                amountError = false
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = color,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "Add RM $value" }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+$value", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }

            // Merchant, with the user's own recent ones a tap away
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                EntryField(title, { title = it }, when (type) { "credit" -> "From"; "transfer" -> "Description"; else -> "Shop or description" })
                val suggestions = remember(title, type, history) {
                    if (editing != null) emptyList() else history.asSequence()
                        .filter { it.type == type && !it.title.equals(title, true) && (title.isBlank() || it.title.contains(title.trim(), true)) }
                        .distinctBy { it.title.lowercase() }.take(6).toList()
                }
                if (suggestions.isNotEmpty()) {
                    ChipRow {
                        suggestions.forEach { s ->
                            SuggestionChip(
                                onClick = {
                                    title = s.title
                                    if (!isClaimCategory(s.category)) category = s.category
                                    method = s.method.ifBlank { method }
                                },
                                label = { Text(s.title.tidy(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp)) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            if (type == "debit") {
                EntryGroup("Category") {
                    val categories = remember(customCategories) { CategoryRegistry.allCategories(customCategories) }
                    ChipRow {
                        // The current choice comes first, so it is always in view
                        categories.filter { it.name != TOP_UP && !isClaimCategory(it.name) || it.name.equals(category, true) }
                            .sortedByDescending { it.name.equals(category, ignoreCase = true) && it.name == (editing?.category ?: defaultCategory) }
                            .forEach { cat ->
                                FilterChip(
                                    selected = category.equals(cat.name, true),
                                    onClick = { category = cat.name },
                                    leadingIcon = { Icon(getCategoryIcon(cat.name), contentDescription = null, tint = cat.color, modifier = Modifier.size(18.dp)) },
                                    label = { Text(cat.name) },
                                    shape = CircleShape
                                )
                            }
                        AssistChip(
                            onClick = { newCategory = true },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text("New") },
                            shape = CircleShape
                        )
                    }
                }
            }

            EntryGroup(if (type == "debit") "Paid with" else "Into") {
                ChipRow {
                    (listOf(method) + METHODS).distinct().forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            leadingIcon = { ServiceMark(ServiceBrands.forMethod(m), size = 24.dp) },
                            label = { Text(m) },
                            shape = CircleShape
                        )
                    }
                }
            }

            EntryGroup("Date") {
                ChipRow {
                    FilterChip(selected = date == isoDate(0), onClick = { date = isoDate(0) }, label = { Text("Today") }, shape = CircleShape)
                    FilterChip(selected = date == isoDate(-1), onClick = { date = isoDate(-1) }, label = { Text("Yesterday") }, shape = CircleShape)
                    val other = date != isoDate(0) && date != isoDate(-1)
                    FilterChip(
                        selected = other,
                        onClick = { pickDate = true },
                        leadingIcon = { Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text(if (other) longDate(date) else "Pick a date") },
                        shape = CircleShape
                    )
                }
            }

            if (type == "debit") {
                // Choosing "Split it" or "A friend" adds fields that would otherwise open below the edge
                val view = remember { BringIntoViewRequester() }
                var shownFor by rememberSaveable(key) { mutableStateOf(paidFor) }
                LaunchedEffect(paidFor) {
                    if (paidFor != shownFor && paidFor != FOR_ME) { delay(100); view.bringIntoView() }
                    shownFor = paidFor
                }
                Surface(
                    shape = RoundedCornerShape(Radius.button),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xl).bringIntoViewRequester(view)
                ) {
                    Column(Modifier.padding(horizontal = Space.lg, vertical = Space.md), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        Text("Who is it for?", style = MaterialTheme.typography.titleSmall)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf(FOR_ME to "Me", FOR_SPLIT to "Split it", FOR_FRIEND to "A friend").forEachIndexed { i, (k, label) ->
                                SegmentedButton(selected = paidFor == k, onClick = { paidFor = k; splitError = false }, shape = SegmentedButtonDefaults.itemShape(i, 3), icon = {}) { Text(label, maxLines = 1) }
                            }
                        }
                        if (paidFor != FOR_ME) Text(
                            if (isSplit) "Only your share counts as spending" else "Track it until they pay you back",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isSplit) SplitEditor(split, MoneyInput.parse(amount) ?: 0.0, recentRecipients) { split = it; splitError = false }
                        if (isClaim) {
                            OutlinedTextField(
                                value = recipient, onValueChange = { recipient = it }, label = { Text("Their name") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth()
                            )
                            if (recentRecipients.isNotEmpty()) {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                    recentRecipients.take(8).forEach { name ->
                                        FilterChip(selected = recipient == name, onClick = { recipient = name }, label = { Text(name) }, shape = CircleShape)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Already paid me back", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(checked = settled, onCheckedChange = { settled = it })
                            }
                        }
                    }
                }
            }

            EntryField(note, { note = it }, "Note (optional)")
        }
        // Next to the button, as the split itself can be scrolled out of sight
        if (splitError) split.problem(MoneyInput.parse(amount) ?: 0.0)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = Space.xl).padding(top = Space.sm))
        }
        // Always in reach, also above the keyboard
        Button(
            onClick = ::save,
            shape = RoundedCornerShape(Radius.button),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = Space.md).heightIn(min = 56.dp)
        ) { Text(saveLabel ?: if (editing == null) "Save" else "Save changes", style = MaterialTheme.typography.titleMedium) }
    }

    if (pickDate) {
        val utc = remember { SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply { timeZone = TimeZone.getTimeZone("UTC") } }
        val state = rememberDatePickerState(initialSelectedDateMillis = runCatching { utc.parse(date)?.time }.getOrNull())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = { state.selectedDateMillis?.let { date = utc.format(Date(it)) }; pickDate = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }

    if (newCategory) {
        CustomCategorySheet(
            existing = customCategories,
            onDismiss = { newCategory = false },
            onSave = { onAddCustomCategory(it); category = it.name.trim(); newCategory = false }
        )
    }
}

/** Today plus [offset] days as yyyy-MM-dd. */
fun isoDate(offset: Int): String {
    val cal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, offset) }
    return SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(cal.time)
}

@Composable
private fun EntryField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xl)
    )
}

@Composable
private fun EntryGroup(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Space.xl))
        content()
    }
}

/** A row of chips that scrolls off the edge of the sheet instead of being cut short of it. */
@Composable
fun ChipRow(edge: androidx.compose.ui.unit.Dp = Space.xl, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = edge),
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}
