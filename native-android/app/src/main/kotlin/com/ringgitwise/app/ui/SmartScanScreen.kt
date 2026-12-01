package com.ringgitwise.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.ringgitwise.app.data.FinanceRepository
import com.ringgitwise.app.data.GeminiProposedAction
import com.ringgitwise.app.data.StatementParser
import com.ringgitwise.app.data.Transaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

private sealed interface ScanReviewItem {
    val uid: String
    data class OfflineTx(override val uid: String, val tx: Transaction) : ScanReviewItem
    data class AiAction(override val uid: String, val action: GeminiProposedAction) : ScanReviewItem
}

/**
 * Unified Scan & Import screen:
 * Automatically routes images, PDFs, statement text, and natural-language prompts
 * between offline Google ML Kit OCR / StatementParser and Gemini Cloud AI.
 */
@Composable
fun SmartScanScreen(
    repository: FinanceRepository,
    onImportTransactions: (List<Transaction>) -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    val geminiApiKey by repository.geminiApiKey.collectAsState()
    val geminiModel by repository.geminiModel.collectAsState()
    val hasGeminiKey = geminiApiKey.isNotBlank()

    var isBusy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var answerSummary by remember { mutableStateOf<String?>(null) }
    var needsKeyForPdf by remember { mutableStateOf(false) }
    var rawOcrText by remember { mutableStateOf("") }
    var showRawText by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    var reviewItems by remember { mutableStateOf<List<ScanReviewItem>>(emptyList()) }

    suspend fun runOfflineOcr(image: InputImage): Pair<String, List<Transaction>> =
        suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val txt = visionText.text
                    val parsed = StatementParser.parseFinancialText(txt)
                    if (cont.isActive) cont.resume(txt to parsed)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume("" to emptyList())
                }
        }

    fun processBitmap(bitmap: Bitmap) {
        scope.launch {
            isBusy = true
            needsKeyForPdf = false
            answerSummary = null
            rawOcrText = ""
            reviewItems = emptyList()
            try {
                if (hasGeminiKey) {
                    statusText = "Reading image"
                    val bytes = withContext(Dispatchers.Default) {
                        ByteArrayOutputStream().use { bos ->
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, bos)
                            bos.toByteArray()
                        }
                    }
                    val res = repository.callGemini(
                        prompt = "Extract all transactions from this receipt or statement image.",
                        fileBytes = bytes,
                        mimeType = "image/jpeg"
                    )
                    if (res.success && res.actions.isNotEmpty()) {
                        reviewItems = res.actions.mapIndexed { i, act ->
                            ScanReviewItem.AiAction("ai_${System.currentTimeMillis()}_$i", act)
                        }
                        answerSummary = res.summary.takeIf { it.isNotBlank() }
                        statusText = "Detected ${reviewItems.size} item(s)"
                        return@launch
                    }
                }

                statusText = if (hasGeminiKey) "Falling back to offline OCR" else "Scanning on-device"
                val (ocrText, txs) = runOfflineOcr(InputImage.fromBitmap(bitmap, 0))
                rawOcrText = ocrText
                reviewItems = txs.mapIndexed { i, tx ->
                    ScanReviewItem.OfflineTx("ocr_${System.currentTimeMillis()}_$i", tx)
                }
                statusText = if (txs.isEmpty()) {
                    "No transactions detected"
                } else {
                    "Detected ${txs.size} transaction(s)"
                }
            } catch (e: Exception) {
                statusText = e.localizedMessage ?: "Scan failed"
            } finally {
                isBusy = false
            }
        }
    }

    fun processGalleryUri(uri: Uri) {
        scope.launch {
            isBusy = true
            needsKeyForPdf = false
            answerSummary = null
            rawOcrText = ""
            reviewItems = emptyList()
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    repository.loadSafeBitmapFromUri(uri, maxDim = 1600)
                }
                if (bitmap != null) {
                    if (hasGeminiKey) {
                        statusText = "Reading image"
                        val bytes = withContext(Dispatchers.Default) {
                            ByteArrayOutputStream().use { bos ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, bos)
                                bos.toByteArray()
                            }
                        }
                        val res = repository.callGemini(
                            prompt = "Extract all transactions from this receipt or financial screenshot.",
                            fileBytes = bytes,
                            mimeType = "image/jpeg"
                        )
                        if (res.success && res.actions.isNotEmpty()) {
                            reviewItems = res.actions.mapIndexed { i, act ->
                                ScanReviewItem.AiAction("ai_${System.currentTimeMillis()}_$i", act)
                            }
                            answerSummary = res.summary.takeIf { it.isNotBlank() }
                            statusText = "Detected ${reviewItems.size} item(s)"
                            return@launch
                        }
                    }
                }

                statusText = if (hasGeminiKey) "Falling back to offline OCR" else "Scanning on-device"
                val (ocrText, txs) = runOfflineOcr(InputImage.fromFilePath(context, uri))
                rawOcrText = ocrText
                reviewItems = txs.mapIndexed { i, tx ->
                    ScanReviewItem.OfflineTx("ocr_${System.currentTimeMillis()}_$i", tx)
                }
                statusText = if (txs.isEmpty()) {
                    "No transactions detected"
                } else {
                    "Detected ${txs.size} transaction(s)"
                }
            } catch (e: Exception) {
                statusText = e.localizedMessage ?: "Could not open image"
            } finally {
                isBusy = false
            }
        }
    }

    fun processPdfUri(uri: Uri) {
        if (!hasGeminiKey) {
            needsKeyForPdf = true
            statusText = "PDF statements require a Gemini API key in Settings"
            return
        }
        scope.launch {
            isBusy = true
            needsKeyForPdf = false
            answerSummary = null
            rawOcrText = ""
            reviewItems = emptyList()
            try {
                statusText = "Reading PDF"
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val maxBytes = 12 * 1024 * 1024
                        val data = stream.readBytes()
                        if (data.size > maxBytes) null else data
                    }
                }
                if (bytes == null) {
                    statusText = "PDF exceeds 12 MB limit or could not be read"
                    return@launch
                }
                val res = repository.callGemini(
                    prompt = "Parse this bank or eWallet PDF statement and extract every transaction.",
                    fileBytes = bytes,
                    mimeType = "application/pdf"
                )
                if (res.success) {
                    reviewItems = res.actions.mapIndexed { i, act ->
                        ScanReviewItem.AiAction("pdf_${System.currentTimeMillis()}_$i", act)
                    }
                    answerSummary = res.summary.takeIf { it.isNotBlank() }
                    statusText = if (reviewItems.isEmpty()) "No transactions found in PDF" else "Extracted ${reviewItems.size} item(s)"
                } else {
                    statusText = res.errorMessage ?: "PDF extraction failed"
                }
            } catch (e: Exception) {
                statusText = e.localizedMessage ?: "PDF error"
            } finally {
                isBusy = false
            }
        }
    }

    fun extractFromText() {
        val raw = inputText.trim()
        if (raw.isBlank()) return
        scope.launch {
            isBusy = true
            needsKeyForPdf = false
            answerSummary = null
            rawOcrText = ""
            reviewItems = emptyList()
            try {
                val offline = StatementParser.parseFinancialText(raw)
                if (offline.isNotEmpty()) {
                    reviewItems = offline.mapIndexed { i, tx ->
                        ScanReviewItem.OfflineTx("txt_${System.currentTimeMillis()}_$i", tx)
                    }
                    statusText = "Parsed ${offline.size} transaction(s)"
                    return@launch
                }

                if (hasGeminiKey) {
                    statusText = "Understanding text"
                    val res = repository.callGemini(prompt = raw)
                    if (res.success) {
                        reviewItems = res.actions.mapIndexed { i, act ->
                            ScanReviewItem.AiAction("cmd_${System.currentTimeMillis()}_$i", act)
                        }
                        answerSummary = res.summary.takeIf { it.isNotBlank() }
                        statusText = if (reviewItems.isEmpty()) null else "Ready (${reviewItems.size})"
                    } else {
                        statusText = res.errorMessage ?: "Could not parse text"
                    }
                } else {
                    statusText = "No matching transaction lines found"
                }
            } catch (e: Exception) {
                statusText = e.localizedMessage ?: "Parse error"
            } finally {
                isBusy = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) processBitmap(bmp)
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) processGalleryUri(uri)
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) processPdfUri(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        // 1. Capture Card (Camera / Gallery / PDF auto-routed)
        AppCard(container = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text("Scan or import", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(Space.xs))
            Text(
                if (hasGeminiKey) "Auto-routing: Gemini ($geminiModel) with offline OCR fallback"
                else "Auto-routing: On-device OCR (add Gemini key in Settings for PDFs)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Space.lg))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                Button(
                    onClick = { cameraLauncher.launch(null) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(Radius.button),
                    contentPadding = PaddingValues(horizontal = Space.sm),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(IconSize.sm))
                    Spacer(Modifier.width(Space.xs))
                    Text("Camera", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(Radius.button),
                    contentPadding = PaddingValues(horizontal = Space.sm),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(IconSize.sm))
                    Spacer(Modifier.width(Space.xs))
                    Text("Gallery", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(Radius.button),
                    contentPadding = PaddingValues(horizontal = Space.sm),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(IconSize.sm))
                    Spacer(Modifier.width(Space.xs))
                    Text("PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (needsKeyForPdf) {
                Spacer(Modifier.height(Space.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Add a free Gemini key for PDF statements",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onNavigateToSettings) {
                        Text("Open Settings")
                    }
                }
            }
        }

        // 2. Paste Statement or Type Note Card
        AppCard {
            Text("Paste statement or type expense", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(Space.sm))
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Paste TNG / bank lines or type e.g. Mamak lunch RM 14.50") },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(Radius.button),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(Space.md))
            Button(
                onClick = { extractFromText() },
                enabled = !isBusy && inputText.isNotBlank(),
                shape = RoundedCornerShape(Radius.button),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Extract")
            }
        }

        // 3. Status / Summary
        if (isBusy || !statusText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(Radius.chip),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(IconSize.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        statusText ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!answerSummary.isNullOrBlank() && !isBusy) {
            AppCard {
                Text(answerSummary!!, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // 4. Unified Review & Import List
        if (reviewItems.isNotEmpty() && !isBusy) {
            val totalAdd = reviewItems.sumOf { item ->
                when (item) {
                    is ScanReviewItem.OfflineTx -> item.tx.amount
                    is ScanReviewItem.AiAction -> if (item.action.actionType == "ADD") item.action.amount else 0.0
                }
            }

            SectionHeader(
                title = "Ready to apply (${reviewItems.size})",
                actionLabel = null
            )

            AppCard(container = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${reviewItems.size} item(s)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (totalAdd > 0) {
                            Text(
                                "Total ${formatRMExact(totalAdd)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val offlineTxs = reviewItems.filterIsInstance<ScanReviewItem.OfflineTx>().map { it.tx }
                            val aiActions = reviewItems.filterIsInstance<ScanReviewItem.AiAction>().map { it.action }
                            if (aiActions.isNotEmpty()) {
                                repository.executeMultipleActions(aiActions)
                            }
                            if (offlineTxs.isNotEmpty()) {
                                onImportTransactions(offlineTxs)
                            } else {
                                onImportTransactions(emptyList())
                            }
                            reviewItems = emptyList()
                            inputText = ""
                            statusText = "Applied to ledger"
                        },
                        shape = RoundedCornerShape(Radius.button),
                        modifier = Modifier.height(40.dp),
                        contentPadding = PaddingValues(horizontal = Space.md)
                    ) {
                        Text("Import all")
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                reviewItems.forEach { item ->
                    val title = when (item) {
                        is ScanReviewItem.OfflineTx -> item.tx.title
                        is ScanReviewItem.AiAction -> item.action.title
                    }
                    val meta = when (item) {
                        is ScanReviewItem.OfflineTx -> "${item.tx.date} • ${item.tx.category} • ${item.tx.method}"
                        is ScanReviewItem.AiAction -> "${item.action.actionType} • ${item.action.date} • ${item.action.category}"
                    }
                    val amt = when (item) {
                        is ScanReviewItem.OfflineTx -> item.tx.amount
                        is ScanReviewItem.AiAction -> item.action.amount
                    }
                    AppCard(contentPadding = PaddingValues(horizontal = Space.md, vertical = Space.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.sm)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (amt > 0) {
                                Text(formatRMExact(amt), style = MaterialTheme.typography.titleSmall)
                            }
                            IconButton(
                                onClick = { reviewItems = reviewItems.filter { it.uid != item.uid } },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Remove", modifier = Modifier.size(IconSize.sm), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // 5. Optional Raw OCR Text
        if (rawOcrText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(Radius.card),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showRawText = !showRawText }
            ) {
                Column(modifier = Modifier.padding(Space.md)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Raw OCR text", style = MaterialTheme.typography.labelLarge)
                        Icon(
                            if (showRawText) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showRawText) {
                        Spacer(Modifier.height(Space.sm))
                        Text(rawOcrText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Spacer(Modifier.height(Space.xxl))
    }
}
