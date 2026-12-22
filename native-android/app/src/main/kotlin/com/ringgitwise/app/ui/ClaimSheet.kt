package com.ringgitwise.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.Split
import com.ringgitwise.app.data.Transaction

internal fun claimMessage(name: String, items: List<Transaction>, note: String, payTo: String): String = buildString {
    append("Hi").append(if (name.isBlank()) "" else " $name").append(
        when {
            items.all { Split.isShare(it.id) } -> ", here's your share of what we split:\n\n"
            items.any { Split.isShare(it.id) } -> ", here's what I paid for you:\n\n"
            else -> ", here's what I bought for you:\n\n"
        }
    )
    items.sortedBy { it.date }.forEach { append("• ${it.title.tidy()}${if (Split.isShare(it.id)) " (your share)" else ""}, ${formatRMExact(it.amount)} (${longDate(it.date)})\n") }
    if (items.size > 1) append("\nTotal: ${formatRMExact(items.sumOf { it.amount })}\n")
    if (note.isNotBlank()) append("\n${note.trim()}\n")
    if (payTo.isNotBlank()) append("\nPay me at: ${payTo.trim()}\n")
}.trim()

/** Writes the message asking a friend to pay back one or more items. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClaimSheet(
    name: String,
    items: List<Transaction>,
    savedPayTo: String,
    onDismiss: () -> Unit,
    onMarkPaid: () -> Unit,
    onSavePayTo: (String) -> Unit
) {
    val context = LocalContext.current
    var payTo by rememberSaveable { mutableStateOf(savedPayTo) }
    var note by rememberSaveable { mutableStateOf("") }
    val message = claimMessage(name, items, note, payTo)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = Radius.hero, topEnd = Radius.hero),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.xl).padding(bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Text(if (name.isBlank()) "Ask for payment" else "Ask $name to pay back", style = MaterialTheme.typography.headlineSmall)
            MoneyText(items.sumOf { it.amount }, MaterialTheme.typography.displaySmall)
            Surface(shape = RoundedCornerShape(Radius.button), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(Space.lg))
            }
            OutlinedTextField(
                value = payTo, onValueChange = { payTo = it; onSavePayTo(it) },
                label = { Text("Your DuitNow or bank account") }, placeholder = { Text("012-345 6789, Maybank") },
                singleLine = true, shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = note, onValueChange = { note = it }, label = { Text("Add a line (optional)") },
                singleLine = true, shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
                    context.startActivity(Intent.createChooser(send, "Send message"))
                },
                shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text("Send message") }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedButton(
                    onClick = {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Claim", message))
                        // Android 13 and later show their own confirmation
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(Radius.button), modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                ) { Text("Copy") }
                OutlinedButton(onClick = onMarkPaid, shape = RoundedCornerShape(Radius.button), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Mark paid back") }
            }
        }
    }
}
