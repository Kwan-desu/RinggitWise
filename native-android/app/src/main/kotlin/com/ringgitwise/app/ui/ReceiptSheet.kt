package com.ringgitwise.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.ringgitwise.app.data.ServiceBrands
import com.ringgitwise.app.data.Transaction
import com.ringgitwise.app.data.claims
import com.ringgitwise.app.data.isSplit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

fun longDate(iso: String): String = try {
    SimpleDateFormat("EEE, d MMM yyyy", Locale.ENGLISH).format(SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).parse(iso)!!)
} catch (_: Exception) { iso }

fun kindLabel(tx: Transaction): String = when {
    tx.isIncome -> "Money in"
    tx.isTransfer -> "Wallet top up"
    tx.isClaim -> "Paid for someone"
    tx.isSplit -> "Split payment"
    else -> "Payment"
}

/**
 * One entry shown as the receipt it came from: a header in the bank or eWallet's colour,
 * torn along a perforation from the details below.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptSheet(
    tx: Transaction,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    /** Both get what is owed: the payment itself, or one friend's share of it. */
    onToggleSettled: (Transaction) -> Unit,
    onRequestPayment: (Transaction) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val backdrop = MaterialTheme.colorScheme.surfaceContainerHighest

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = backdrop,
        shape = RoundedCornerShape(topStart = Radius.hero, topEnd = Radius.hero)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .widthIn(max = 460.dp)
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
                    .background(backdrop)
                    .padding(horizontal = Space.xl, vertical = Space.sm)
            ) { ReceiptPaper(tx) }

            Spacer(Modifier.height(Space.lg))
            Column(
                Modifier.widthIn(max = 460.dp).padding(horizontal = Space.xl),
                verticalArrangement = Arrangement.spacedBy(Space.md)
            ) {
                if (tx.isClaim) {
                    Button(
                        onClick = { if (tx.isSettled) onToggleSettled(tx) else onRequestPayment(tx) },
                        shape = RoundedCornerShape(Radius.button),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    ) { Text(if (tx.isSettled) "Mark as not paid back" else "Ask for payment") }
                    if (!tx.isSettled) {
                        OutlinedButton(
                            onClick = { onToggleSettled(tx) },
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                            shape = RoundedCornerShape(Radius.button),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        ) { Text("Mark as paid back") }
                    }
                }
                if (tx.isSplit) tx.claims.forEach { ShareCard(it, { onRequestPayment(it) }, { onToggleSettled(it) }) }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    ReceiptAction(Icons.Outlined.Edit, "Edit", Modifier.weight(1f), onClick = onEdit)
                    ReceiptAction(Icons.Outlined.Share, "Share", Modifier.weight(1f)) {
                        scope.launch { shareReceipt(context, layer.toImageBitmap()) }
                    }
                    ReceiptAction(
                        Icons.Outlined.Delete, "Delete", Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error, onClick = onDelete
                    )
                }
            }
        }
    }
}

/** One friend's part of a split payment, and what can be done about it. */
@Composable
private fun ShareCard(share: Transaction, onAsk: () -> Unit, onToggleSettled: () -> Unit) {
    Surface(shape = RoundedCornerShape(Radius.button), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = Space.lg, end = Space.sm, top = Space.sm, bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(share.claimRecipient, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (share.isSettled) "Paid you back" else "Owes ${formatRMExact(share.amount)}", style = MaterialTheme.typography.bodySmall,
                    color = if (share.isSettled) adaptiveSuccessColor() else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onToggleSettled, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (share.isSettled) "Undo" else "Mark paid") }
            if (!share.isSettled) FilledTonalButton(onClick = onAsk, shape = RoundedCornerShape(Radius.button), modifier = Modifier.heightIn(min = 48.dp)) { Text("Ask") }
        }
    }
}

@Composable
private fun ReceiptAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Surface(onClick = onClick, shape = RoundedCornerShape(Radius.button), color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        Column(
            Modifier.padding(vertical = Space.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.xs)
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(IconSize.md))
            Text(label, style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

@Composable
private fun ReceiptPaper(tx: Transaction) {
    val brand = ServiceBrands.of(tx)
    val paper = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) MaterialTheme.colorScheme.surfaceContainerHigh else Color.White
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxWidth()) {
        // Stub, in the service's colour
        Column(
            Modifier
                .fillMaxWidth()
                .clip(PaperShape(corner = 24.dp, notchBottom = true))
                .background(brand.color)
                .banknoteLines(brand.onColor.copy(alpha = 0.10f))
                .padding(horizontal = Space.xl, vertical = Space.xl)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                // The ring keeps a logo clear of a header in its own colour
                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(brand.onColor).padding(2.5.dp)) {
                    ServiceMark(brand, size = 50.dp, container = brand.onColor, content = brand.color)
                }
                Column(Modifier.weight(1f)) {
                    Text(brand.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = brand.onColor, maxLines = 2)
                    Text(kindLabel(tx), style = MaterialTheme.typography.bodyMedium, color = brand.onColor)
                }
            }
            Spacer(Modifier.height(Space.xl))
            MoneyText(
                tx.amount,
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                color = brand.onColor,
                sign = if (tx.isIncome) "+" else ""
            )
        }

        // Details, torn off the roll
        Column(
            Modifier
                .fillMaxWidth()
                .clip(PaperShape(notchTop = true, torn = true))
                .background(paper)
        ) {
            TearLine(MaterialTheme.colorScheme.outline, Modifier.padding(horizontal = Space.lg))
            Column(Modifier.padding(start = Space.xl, end = Space.xl, top = Space.xl, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    tx.title.tidy().ifEmpty { tx.category },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (tx.isClaim) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        val tint = if (tx.isSettled) adaptiveSuccessColor() else adaptiveWarningColor()
                        Icon(if (tx.isSettled) Icons.Default.CheckCircle else Icons.Outlined.Schedule, contentDescription = null, tint = tint, modifier = Modifier.size(IconSize.sm))
                        val who = tx.claimRecipient.ifBlank { "Your friend" }
                        Text(if (tx.isSettled) "$who paid you back" else "$who has not paid you back yet", style = MaterialTheme.typography.titleSmall, color = tint)
                    }
                }
                if (tx.isSplit) {
                    ReceiptRow("Your share", formatRMExact(tx.spent))
                    tx.shares.forEach { ReceiptRow(it.name, formatRMExact(it.amount) + if (it.isSettled) ", paid back" else "") }
                    TearLine(MaterialTheme.colorScheme.outlineVariant)
                }
                ReceiptRow("Date", longDate(tx.date))
                if (tx.time.isNotBlank()) ReceiptRow("Time", prettyTime(tx.time))
                if (!tx.isTransfer) ReceiptRow("Category", tx.category)
                ReceiptRow(if (tx.isIncome) "Received in" else "Paid with", tx.method.tidy().ifEmpty { "Not set" })
                ReceiptRow("Added", if (tx.sourceId.isNotBlank()) "From a notification" else "By you")
                // The note only repeats the time on older scanned entries
                if (tx.note.isNotBlank() && !tx.note.startsWith("Time:") && !tx.note.startsWith("Auto-captured")) ReceiptRow("Note", tx.note.tidy())
                if (tx.sourceText.isNotBlank()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.chip))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(Space.md),
                        verticalArrangement = Arrangement.spacedBy(Space.xs)
                    ) {
                        Text("Original notification", style = MaterialTheme.typography.labelMedium, color = muted)
                        Text(tx.sourceText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                TearLine(MaterialTheme.colorScheme.outlineVariant)
                // Shared receipts must never pass for a bank's own confirmation
                Text(
                    "Personal record made in RinggitWise. Not issued by ${brand.name} and not proof of payment.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

private suspend fun shareReceipt(context: Context, image: ImageBitmap) {
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = image.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            File(context.cacheDir, "shared").apply { mkdirs() }.resolve("ringgitwise-receipt.png")
                .also { f -> f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }.getOrNull()
    }
    if (file == null) {
        Toast.makeText(context, "Couldn't create the receipt image", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = android.content.ClipData.newRawUri("", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share receipt"))
}
