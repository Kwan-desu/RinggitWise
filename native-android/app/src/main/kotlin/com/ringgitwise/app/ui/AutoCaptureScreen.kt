package com.ringgitwise.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ringgitwise.app.data.*
import com.ringgitwise.app.notification.AutoCaptureStore
import com.ringgitwise.app.notification.RoutineCaptureHelper
import com.ringgitwise.app.notification.RoutineCaptureReceiver

@Composable
fun AutoCaptureScreen(
    repository: FinanceRepository,
    canNotify: Boolean,
    onRequestNotifications: () -> Unit,
    onMessage: (message: String, action: String, onAction: () -> Unit) -> Unit
) {
    val context = LocalContext.current
    val enabled by repository.autoCaptureEnabled.collectAsState()
    val instant by repository.autoCaptureInstant.collectAsState()
    val disabled by repository.disabledAutoCaptureSources.collectAsState()
    val pending by repository.pendingCapturedTxs.collectAsState()
    val customCategories by repository.customCategories.collectAsState()
    var hasAccess by remember { mutableStateOf(AutoCaptureStore.isNotificationAccessGranted(context)) }
    LifecycleResumeEffect(Unit) {
        hasAccess = AutoCaptureStore.isNotificationAccessGranted(context)
        onPauseOrDispose {}
    }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDismissAll by rememberSaveable { mutableStateOf(false) }

    fun add(item: PendingCapturedTx, tx: Transaction) {
        repository.dismissPendingCapture(item.id)
        repository.addTransaction(tx)
        onMessage("Added ${tx.title}", "Undo") { repository.deleteTransaction(tx.id) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(top = Space.sm, bottom = Space.xxl).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        AppCard {
            ToggleRow(
                "Read payment notifications", enabled, {
                    repository.setAutoCaptureEnabled(it)
                    if (it) onRequestNotifications()
                },
                subtitle = "Notifications are read on your phone and never sent anywhere"
            )
            if (enabled && !hasAccess) {
                Spacer(Modifier.height(Space.md))
                Text("One more step", style = MaterialTheme.typography.titleSmall, color = adaptiveWarningColor())
                Text("Android needs you to allow notification access for RinggitWise.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(Space.md))
                Button(
                    onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                    shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text("Allow access") }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Spacer(Modifier.height(Space.sm))
                    Text(
                        "If the switch is greyed out, open App info, tap the three dots, then Allow restricted settings.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }) { Text("Open App info") }
                }
            }
            if (enabled && hasAccess && !canNotify) {
                TextButton(onClick = onRequestNotifications) { Text("Allow alerts when a payment is found") }
            }
        }

        if (pending.isNotEmpty()) {
            SectionHeader("To check")
            pending.forEach { item ->
                key(item.id) {
                    AppCard(contentPadding = PaddingValues(top = Space.sm, bottom = Space.md)) {
                        val tx = remember(item) { item.toTransaction() }
                        TransactionRow(tx, onClick = { editingId = item.id }, dateLabel = longDate(item.date))
                        if (item.rawSnippet.isNotBlank()) Text(
                            item.rawSnippet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Space.lg)
                        )
                        Spacer(Modifier.height(Space.md))
                        Row(Modifier.padding(horizontal = Space.lg), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            val shape = RoundedCornerShape(Radius.button)
                            val size = Modifier.weight(1f).heightIn(min = 48.dp)
                            Button(onClick = { add(item, tx) }, shape = shape, modifier = size) { Text("Add") }
                            FilledTonalButton(onClick = { editingId = item.id }, shape = shape, modifier = size) { Text("Edit") }
                            OutlinedButton(onClick = { repository.dismissPendingCapture(item.id) }, shape = shape, modifier = size, contentPadding = PaddingValues(horizontal = Space.sm)) { Text("Dismiss") }
                        }
                    }
                }
            }
            if (pending.size > 1) Row {
                TextButton(onClick = { repository.approveAllPendingCaptures() }) { Text("Add all ${pending.size}") }
                TextButton(onClick = { confirmDismissAll = true }) { Text("Dismiss all") }
            }
        }

        if (enabled) {
            SectionHeader("When a payment is found")
            AppCard(contentPadding = PaddingValues(vertical = Space.sm)) {
                ModeRow("Add it straight away", "You get an alert with Undo", instant) { repository.setAutoCaptureInstant(true) }
                ModeRow("Let me check first", "It waits here until you add it", !instant) { repository.setAutoCaptureInstant(false) }
            }
        }

        SourceList(disabled, repository)
        Automation()
        ParserTest()
    }

    pending.find { it.id == editingId }?.let { item ->
        EntrySheet(
            customCategories = customCategories,
            history = emptyList(),
            recentRecipients = emptyList(),
            defaultCategory = item.category,
            defaultMethod = item.method,
            editing = remember(item) { item.toTransaction() },
            onDismiss = { editingId = null },
            onScan = {},
            onAddCustomCategory = { repository.upsertCustomCategory(it) },
            saveLabel = "Add entry",
            onSave = { editingId = null; add(item, it) }
        )
    }

    if (confirmDismissAll) {
        AlertDialog(
            onDismissRequest = { confirmDismissAll = false },
            title = { Text("Dismiss all ${pending.size}?") },
            text = { Text("These payments won't be added to your spending.") },
            confirmButton = { TextButton(onClick = { confirmDismissAll = false; repository.dismissAllPendingCaptures() }) { Text("Dismiss all") } },
            dismissButton = { TextButton(onClick = { confirmDismissAll = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ModeRow(title: String, subtitle: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).toggleable(selected, role = Role.RadioButton) { onSelect() }.padding(horizontal = Space.lg, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SourceList(disabled: Set<String>, repository: FinanceRepository) {
    val sources = PaymentSourceRegistry.sources
    var open by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    SectionHeader("Banks and eWallets", actionLabel = if (open) "Close" else "Choose", onAction = { open = !open })
    if (!open) {
        AppCard(onClick = { open = true }) {
            Text("${sources.count { it.id !in disabled }} of ${sources.size} on", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.md))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                sources.filter { it.id !in disabled }.take(7).forEach { ServiceMark(ServiceBrands.forSource(it.id, it.methodLabel), size = 36.dp) }
            }
        }
        return
    }
    AppCard {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, label = { Text("Find a bank or eWallet") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true, shape = CircleShape, modifier = Modifier.fillMaxWidth()
        )
        Row {
            TextButton(onClick = { repository.setAllAutoCaptureSourcesEnabled(true) }) { Text("Turn all on") }
            TextButton(onClick = { repository.setAllAutoCaptureSourcesEnabled(false) }) { Text("Turn all off") }
        }
        PaymentSourceGroup.entries.forEach { group ->
            val matches = sources.filter { it.group == group && it.displayName.contains(query.trim(), ignoreCase = true) }
            if (matches.isNotEmpty()) {
                Text(group.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Space.md))
                matches.forEach { source ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(source.id !in disabled, role = Role.Switch) { repository.setAutoCaptureSourceEnabled(source.id, it) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.md)
                    ) {
                        ServiceMark(ServiceBrands.forSource(source.id, source.methodLabel), size = 36.dp)
                        Text(source.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Switch(checked = source.id !in disabled, onCheckedChange = null)
                    }
                }
            }
        }
    }
}

/** Samsung Modes and Routines, Tasker and MacroDroid can all ask for a capture. */
@Composable
private fun Automation() {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    SectionHeader("Routines and automation", actionLabel = if (open) "Close" else "Set up", onAction = { open = !open })
    if (!open) return
    fun copy(label: String, value: String) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(ClipData.newPlainText(label, value))
    }
    AppCard {
        Text(
            "You don't need this if notification access is on: payments are found in the background. " +
                "Use it to save the latest payment from Samsung Routines, Tasker or MacroDroid.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(Space.md))
        FilledTonalButton(
            onClick = {
                context.sendBroadcast(Intent(context, RoutineCaptureReceiver::class.java).setAction(RoutineCaptureHelper.ACTION_ROUTINE_CAPTURE))
            },
            shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) { Text("Find the latest payment now") }
        TextButton(onClick = { copy("RinggitWise broadcast", RoutineCaptureHelper.ACTION_ROUTINE_CAPTURE) }) { Text("Copy broadcast action (Tasker, MacroDroid)") }
        TextButton(onClick = { copy("RinggitWise link", "ringgitwise://capture") }) { Text("Copy link (opens briefly over other apps)") }
    }
}

/** Shows how a notification would be read. Nothing here is saved. */
@Composable
private fun ParserTest() {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) { Text(if (open) "Hide notification test" else "Test a notification") }
    if (!open) return
    val sources = PaymentSourceRegistry.sources
    var sourceId by rememberSaveable { mutableStateOf("tng") }
    var text by rememberSaveable { mutableStateOf("You have paid RM12.80 to 99 Speedmart.") }
    val source = sources.firstOrNull { it.id == sourceId } ?: sources.first()
    val result = remember(source, text) { NotificationTransactionParser.parseWithSource(source = source, title = "", text = text) }
    AppCard {
        ChipRow(edge = 0.dp) {
            sources.forEach { s -> FilterChip(selected = s.id == source.id, onClick = { sourceId = s.id }, label = { Text(s.displayName) }, shape = CircleShape) }
        }
        OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Notification text") }, shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(Space.md))
        Text(
            if (result == null) "This would be ignored" else "${result.title}, ${formatRMExact(result.amount)}, ${result.category}",
            style = MaterialTheme.typography.titleSmall
        )
    }
}
