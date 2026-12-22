package com.ringgitwise.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.ringgitwise.app.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val MAX_PDF_BYTES = 12 * 1024 * 1024

/** A new entry to add, or a [change] to an entry that is already saved ([tx]). */
private data class Found(val tx: Transaction, val change: GeminiProposedAction? = null, val duplicate: Boolean = false)

private class ScanResult(val found: List<Found>, val message: String? = null, val recognisedText: String = "", val model: String = "", val lookedAt: String = "")

/** Text that asks for something, rather than listing payments. */
private val COMMAND = Regex("""^\s*(delete|remove|change|update|edit|fix|rename|move|show|how|what|which|when|why|who|did|do|does|am|is|are|can|compare|summari[sz]e|buang|padam|tukar|ubah|berapa|kenapa|siapa|mana)\b|\?\s*$""", RegexOption.IGNORE_CASE)

/** A sentence about spending, which Gemini reads better than the phone does. */
private val SENTENCE = Regex("""\b(add|bought|buy|paid|helped|yesterday|tolong|beli|bayar|belanja|semalam)\b""", RegexOption.IGNORE_CASE)

private val QUESTIONS = listOf("How much did I spend this month?", "Where can I cut down?", "Who still owes me?", "Compare this month with last month")

@Composable
fun SmartScanScreen(
    repository: FinanceRepository,
    onImport: (List<Transaction>, List<GeminiProposedAction>) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    DisposableEffect(recognizer) { onDispose { recognizer.close() } }

    val geminiKey by repository.geminiApiKey.collectAsState()
    val hasGemini = geminiKey.isNotBlank()

    var busy by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var needsKey by remember { mutableStateOf(false) }
    var answeredBy by remember { mutableStateOf("") }
    var lookedAt by remember { mutableStateOf("") }
    var recognised by remember { mutableStateOf("") }
    var showRecognised by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<Found>>(emptyList()) }
    var editing by remember { mutableStateOf<Transaction?>(null) }
    var text by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    val customCategories by repository.customCategories.collectAsState()

    fun review(txs: List<Transaction>) = txs.map { tx ->
        val known = if (tx.method == StatementParser.UNKNOWN_METHOD) tx.copy(method = repository.lastMethod) else tx
        Found(known, duplicate = repository.looksAlreadySaved(known))
    }

    fun fromGemini(res: GeminiExecutionResult): ScanResult {
        val adds = review(res.actions.filter { it.actionType == "ADD" && it.amount > 0 }.map(repository::toTransaction))
        val changes = res.actions.filter { it.actionType == "UPDATE" || it.actionType == "DELETE" }
        val matched = changes.mapNotNull { a -> repository.targetOf(a)?.let { Found(it, a) } }
        val missed = changes.size - matched.size
        val note = res.summary.trim() + if (missed > 0) "\n$missed ${if (missed == 1) "change" else "changes"} skipped because the entry wasn't found." else ""
        return ScanResult(adds + matched, note.trim().ifEmpty { null }, model = res.model, lookedAt = res.lookedAt)
    }

    fun run(label: String, work: suspend () -> ScanResult) {
        scope.launch {
            busy = label
            message = null
            needsKey = false
            recognised = ""
            answeredBy = ""
            lookedAt = ""
            found = emptyList()
            try {
                val result = work()
                found = result.found
                recognised = result.recognisedText
                answeredBy = result.model
                lookedAt = result.lookedAt
                message = result.message ?: if (result.found.isEmpty()) "No payments found" else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "That didn't work. ${e.localizedMessage.orEmpty()}"
            } finally {
                busy = null
            }
        }
    }

    suspend fun readOnPhone(uri: Uri): ScanResult {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
        val words = suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { if (cont.isActive) cont.resume(it.text) }
                .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
        }
        return ScanResult(review(StatementParser.parseFinancialText(words)), recognisedText = words)
    }

    fun readImage(uri: Uri) = run("Reading the picture") {
        if (!hasGemini) return@run readOnPhone(uri)
        val bytes = withContext(Dispatchers.IO) {
            repository.loadSafeBitmapFromUri(uri, 2048)?.let { bmp -> ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray() }
        } ?: return@run ScanResult(emptyList(), "Couldn't open that picture")
        val res = repository.callGemini("Extract every transaction from this receipt, statement or payment screenshot.", bytes, "image/jpeg")
        if (res.success && res.actions.isNotEmpty()) return@run fromGemini(res)
        val offline = readOnPhone(uri)
        // Say why Gemini was not used, instead of quietly giving a weaker result
        if (res.success) offline
        else ScanResult(offline.found, "This was read on your phone instead. ${res.errorMessage.orEmpty()}", offline.recognisedText)
    }

    fun readPdf(uri: Uri) {
        if (!hasGemini) {
            message = "PDF statements need a Gemini key"
            needsKey = true
            return
        }
        run("Reading the PDF") {
            // Stops at the limit instead of loading a huge file first
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    while (out.size() <= MAX_PDF_BYTES) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
            } ?: return@run ScanResult(emptyList(), "Couldn't open that file")
            if (bytes.size > MAX_PDF_BYTES) return@run ScanResult(emptyList(), "That PDF is over 12 MB. Try a shorter statement.")
            val res = repository.callGemini("Extract every transaction from this bank or eWallet statement.", bytes, "application/pdf")
            if (res.success) fromGemini(res) else ScanResult(emptyList(), res.errorMessage)
        }
    }

    fun readText() {
        // Closes the keyboard, which would cover the answer
        focus.clearFocus()
        val raw = text.trim()
        val command = COMMAND.containsMatchIn(raw)
        if (command && !hasGemini) {
            message = "Questions and changes need a Gemini key"
            needsKey = true
            return
        }
        run(if (command) "Working it out" else "Reading the text") {
            val offline = if (command) emptyList() else StatementParser.parseFinancialText(raw)
            val useGemini = hasGemini && (command || offline.size < 2 && SENTENCE.containsMatchIn(raw))
            if (offline.isNotEmpty() && !useGemini) return@run ScanResult(review(offline.map { if (it.note == "Scanned via OCR") it.copy(note = "") else it }))
            if (!hasGemini) return@run ScanResult(emptyList(), "No payments found. Try \"Mamak lunch RM 14.50\".")
            val res = if (command) repository.askGemini(raw) { step -> scope.launch { if (busy != null) busy = step } } else repository.callGemini(raw)
            if (res.success) fromGemini(res) else ScanResult(review(offline), res.errorMessage)
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) photo?.let(::readImage) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::readImage) }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::readPdf) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(top = Space.sm, bottom = Space.xxl).navigationBarsPadding().imePadding(),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            SourceButton(Icons.Outlined.PhotoCamera, "Camera", busy == null) {
                val file = File(context.cacheDir, "shared").apply { mkdirs() }.resolve("scan.jpg")
                photo = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                runCatching { camera.launch(photo!!) }.onFailure { message = "No camera app found" }
            }
            SourceButton(Icons.Outlined.Image, "Gallery", busy == null) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            SourceButton(Icons.Outlined.Description, "PDF", busy == null) { pdf.launch(arrayOf("application/pdf")) }
        }

        AppCard {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text(if (hasGemini) "Type, paste or ask" else "Type or paste") },
                placeholder = { Text("Mamak lunch RM 14.50, or lines from a statement") },
                minLines = 2, maxLines = 6, shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(Space.md))
            Button(
                onClick = ::readText, enabled = busy == null && text.isNotBlank(),
                shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(if (COMMAND.containsMatchIn(text)) "Ask Gemini" else "Find payments") }
        }

        if (hasGemini && busy == null && found.isEmpty()) ChipRow(edge = 0.dp) {
            QUESTIONS.forEach { q -> SuggestionChip(onClick = { text = q; readText() }, label = { Text(q) }, shape = CircleShape) }
        }

        Text(
            if (hasGemini) "Pictures, PDFs, questions and most sentences you type are sent to Google Gemini." else "Pictures are read on your phone and not sent anywhere.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Space.sm)
        )

        busy?.let {
            Row(Modifier.padding(Space.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                Text(it, style = MaterialTheme.typography.titleSmall)
            }
        }
        message?.let {
            AppCard {
                Text(it, style = MaterialTheme.typography.bodyLarge)
                if (answeredBy.isNotEmpty()) Text(
                    GeminiModels.nameOf(answeredBy) + (if (lookedAt.isEmpty()) "." else " looked at $lookedAt.") + " It can make mistakes, so check anything important.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Space.sm)
                )
                if (needsKey) TextButton(onClick = onOpenSettings) { Text("Add a key in Settings") }
            }
        }

        if (found.isNotEmpty()) {
            val adds = found.filter { it.change == null }
            val spent = adds.filter { it.tx.countsAsSpend }.sumOf { it.tx.amount }
            val received = adds.filter { it.tx.isIncome }.sumOf { it.tx.amount }
            val duplicates = found.filter { it.duplicate }
            SectionHeader("Check before saving")
            if (duplicates.isNotEmpty()) {
                AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${duplicates.size} look already saved", style = MaterialTheme.typography.titleSmall, color = adaptiveWarningColor(), modifier = Modifier.weight(1f))
                        TextButton(onClick = { found = found - duplicates.toSet() }) { Text("Leave out") }
                    }
                }
            }
            AppCard(contentPadding = PaddingValues(vertical = Space.sm)) {
                found.forEach { item ->
                    key(item.tx.id) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                TransactionRow(item.tx, onClick = { if (item.change == null) editing = item.tx }, dateLabel = longDate(item.tx.date))
                                val note = when {
                                    item.change?.actionType == "DELETE" -> "Will be deleted"
                                    item.change != null -> describeChange(item.tx, item.change)
                                    item.duplicate -> "Looks already saved"
                                    else -> null
                                }
                                if (note != null) Text(
                                    note, style = MaterialTheme.typography.bodySmall,
                                    color = if (item.change?.actionType == "DELETE") adaptiveDangerColor() else adaptiveWarningColor(),
                                    modifier = Modifier.padding(start = 72.dp, bottom = Space.sm)
                                )
                            }
                            IconButton(onClick = { found = found - item }) { Icon(Icons.Outlined.Close, contentDescription = "Leave out ${item.tx.title}") }
                        }
                    }
                }
            }
            val totals = listOfNotNull(
                "${formatRMExact(spent)} spent".takeIf { spent > 0 },
                "${formatRMExact(received)} in".takeIf { received > 0 }
            ).joinToString(", ")
            if (totals.isNotEmpty()) Text(totals, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Space.sm))
            Button(
                onClick = { onImport(adds.map { it.tx }, found.mapNotNull { it.change }) },
                shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(if (adds.size == found.size) "Save ${found.size} ${if (found.size == 1) "entry" else "entries"}" else "Apply ${found.size} ${if (found.size == 1) "change" else "changes"}")
            }
        }

        if (recognised.isNotBlank()) {
            TextButton(onClick = { showRecognised = !showRecognised }) { Text(if (showRecognised) "Hide the text it read" else "Show the text it read") }
            if (showRecognised) AppCard { Text(recognised, style = MaterialTheme.typography.bodySmall) }
        }
    }

    editing?.let { tx ->
        EntrySheet(
            customCategories = customCategories,
            history = emptyList(),
            recentRecipients = emptyList(),
            defaultCategory = tx.category,
            defaultMethod = tx.method,
            editing = tx,
            onDismiss = { editing = null },
            onScan = {},
            onAddCustomCategory = { repository.upsertCustomCategory(it) },
            onSave = { updated ->
                found = found.map { if (it.tx.id == updated.id) Found(updated, duplicate = repository.looksAlreadySaved(updated)) else it }
                editing = null
            }
        )
    }
}

private fun describeChange(tx: Transaction, a: GeminiProposedAction): String = "Will change: " + listOfNotNull(
    a.title.takeIf { it.isNotBlank() && it != tx.title }?.let { "name to $it" },
    a.amount.takeIf { it > 0 && it != tx.amount }?.let { "amount to ${formatRMExact(it)}" },
    a.category.takeIf { it.isNotBlank() && it != tx.category }?.let { "category to $it" },
    a.method.takeIf { it.isNotBlank() && !it.equals(tx.method, true) }?.let { "paid with $it" },
    a.date.takeIf { it.isNotBlank() && it != tx.date }?.let { "date to ${longDate(it)}" },
    a.claimRecipient.takeIf { it.isNotBlank() && it != tx.claimRecipient }?.let { "bought for $it" }
).joinToString(", ").ifEmpty { "no visible difference" }

@Composable
private fun RowScope.SourceButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(Radius.card), contentPadding = PaddingValues(vertical = Space.lg), modifier = Modifier.weight(1f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Text(label)
        }
    }
}
