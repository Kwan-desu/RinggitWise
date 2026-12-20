package com.ringgitwise.app.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.ringgitwise.app.notification.AutoCaptureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FinanceRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("ringgitwise_native_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _transactions = MutableStateFlow<List<Transaction>>(emptyList())
    val transactions: StateFlow<List<Transaction>> = _transactions.asStateFlow()

    private val _monthlyBudget = MutableStateFlow(3500.0)
    val monthlyBudget: StateFlow<Double> = _monthlyBudget.asStateFlow()

    private val _selectedMonth = MutableStateFlow(currentMonthString())
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    // Profile Customizations (Avatar / Emoji / Logo)
    private val _avatarUpdateTrigger = MutableStateFlow(System.currentTimeMillis())
    val avatarUpdateTrigger: StateFlow<Long> = _avatarUpdateTrigger.asStateFlow()

    private val _hasCustomProfileImage = MutableStateFlow(File(context.filesDir, "user_avatar.jpg").exists())
    val hasCustomProfileImage: StateFlow<Boolean> = _hasCustomProfileImage.asStateFlow()

    private val _profileScale = MutableStateFlow(prefs.getFloat("profile_scale", 1.0f))
    val profileScale: StateFlow<Float> = _profileScale.asStateFlow()

    private val _profileOffsetX = MutableStateFlow(prefs.getFloat("profile_offset_x", 0f))
    val profileOffsetX: StateFlow<Float> = _profileOffsetX.asStateFlow()

    private val _profileOffsetY = MutableStateFlow(prefs.getFloat("profile_offset_y", 0f))
    val profileOffsetY: StateFlow<Float> = _profileOffsetY.asStateFlow()

    // Custom Background Image
    private val _hasCustomBackground = MutableStateFlow(File(context.filesDir, "user_bg.jpg").exists())
    val hasCustomBackground: StateFlow<Boolean> = _hasCustomBackground.asStateFlow()

    private val _bgUpdateTrigger = MutableStateFlow(System.currentTimeMillis())
    val bgUpdateTrigger: StateFlow<Long> = _bgUpdateTrigger.asStateFlow()

    private val _customBgDim = MutableStateFlow(prefs.getFloat("custom_bg_dim", 0.78f))
    val customBgDim: StateFlow<Float> = _customBgDim.asStateFlow()

    private val _customBgScale = MutableStateFlow(prefs.getFloat("custom_bg_scale", 1.0f))
    val customBgScale: StateFlow<Float> = _customBgScale.asStateFlow()

    private val _customBgOffsetX = MutableStateFlow(prefs.getFloat("custom_bg_offset_x", 0f))
    val customBgOffsetX: StateFlow<Float> = _customBgOffsetX.asStateFlow()

    private val _customBgOffsetY = MutableStateFlow(prefs.getFloat("custom_bg_offset_y", 0f))
    val customBgOffsetY: StateFlow<Float> = _customBgOffsetY.asStateFlow()

    // Glassmorphism Card Opacity when Wallpaper is active
    private val _cardAlpha = MutableStateFlow(prefs.getFloat("card_alpha", 0.55f))
    val cardAlpha: StateFlow<Float> = _cardAlpha.asStateFlow()

    // Google Gemini AI Configuration
    private val _geminiApiKey = MutableStateFlow(loadGeminiKey())
    val geminiApiKey: StateFlow<String> = _geminiApiKey.asStateFlow()

    /** Moves a key saved as plain text by older versions into encrypted storage. */
    private fun loadGeminiKey(): String {
        val legacy = prefs.getString("gemini_api_key", "").orEmpty()
        if (legacy.isNotBlank()) {
            if (SecretStore.put(context, "gemini_api_key", legacy)) prefs.edit().remove("gemini_api_key").apply()
            return legacy
        }
        return SecretStore.get(context, "gemini_api_key")
    }

    private val _geminiModel: MutableStateFlow<String> = run {
        MutableStateFlow(GeminiModels.current(prefs.getString("gemini_model", null).orEmpty()))
    }
    val geminiModel: StateFlow<String> = _geminiModel.asStateFlow()

    // Saved DuitNow / Payment details for Tolong Beli claims
    private val _userDuitNowInfo = MutableStateFlow(prefs.getString("user_duitnow_info", "") ?: "")
    val userDuitNowInfo: StateFlow<String> = _userDuitNowInfo.asStateFlow()

    // GitHub Releases Auto-Update
    private val _autoCheckUpdates = MutableStateFlow(prefs.getBoolean("auto_check_updates", true))
    val autoCheckUpdates: StateFlow<Boolean> = _autoCheckUpdates.asStateFlow()

    private val _githubRepoSlug = MutableStateFlow(prefs.getString("github_repo_slug", UpdateManager.DEFAULT_REPO) ?: UpdateManager.DEFAULT_REPO)
    val githubRepoSlug: StateFlow<String> = _githubRepoSlug.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    // Recurring bills & subscriptions
    private val _bills = MutableStateFlow<List<RecurringBill>>(emptyList())
    val bills: StateFlow<List<RecurringBill>> = _bills.asStateFlow()

    // Savings goals
    private val _goals = MutableStateFlow<List<SavingsGoal>>(emptyList())
    val goals: StateFlow<List<SavingsGoal>> = _goals.asStateFlow()

    // User-created custom categories
    private val _customCategories = MutableStateFlow<List<CustomCategory>>(emptyList())
    val customCategories: StateFlow<List<CustomCategory>> = _customCategories.asStateFlow()

    // Appearance: "dark" (default), "light", "light_grey" or "system"
    private val _themeMode = MutableStateFlow(prefs.getString("theme_mode", "dark") ?: "dark")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    // Festive look on top of the appearance, or "off"
    private val _seasonalTheme = MutableStateFlow(prefs.getString("seasonal_theme", "off") ?: "off")
    val seasonalTheme: StateFlow<String> = _seasonalTheme.asStateFlow()

    // Bill due-date reminder notifications
    private val _billRemindersEnabled = MutableStateFlow(prefs.getBoolean("bill_reminders_enabled", true))
    val billRemindersEnabled: StateFlow<Boolean> = _billRemindersEnabled.asStateFlow()

    // Notification auto-capture state (synced with PaymentNotificationListener via SharedPreferences)
    private val _autoCaptureEnabled = MutableStateFlow(AutoCaptureStore.isEnabled(context))
    val autoCaptureEnabled: StateFlow<Boolean> = _autoCaptureEnabled.asStateFlow()

    private val _autoCaptureInstant = MutableStateFlow(AutoCaptureStore.isInstantMode(context))
    val autoCaptureInstant: StateFlow<Boolean> = _autoCaptureInstant.asStateFlow()

    private val _disabledAutoCaptureSources = MutableStateFlow(AutoCaptureStore.getDisabledSources(context))
    val disabledAutoCaptureSources: StateFlow<Set<String>> = _disabledAutoCaptureSources.asStateFlow()

    private val _pendingCapturedTxs = MutableStateFlow(AutoCaptureStore.loadPending(context))
    val pendingCapturedTxs: StateFlow<List<PendingCapturedTx>> = _pendingCapturedTxs.asStateFlow()

    // Strong reference prevents GC of listener while repository lives
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "transactions_json" -> reloadTransactionsFromPrefs()
            AutoCaptureStore.KEY_PENDING_JSON -> _pendingCapturedTxs.value = AutoCaptureStore.loadPending(context)
            AutoCaptureStore.KEY_ENABLED -> _autoCaptureEnabled.value = AutoCaptureStore.isEnabled(context)
            AutoCaptureStore.KEY_INSTANT -> _autoCaptureInstant.value = AutoCaptureStore.isInstantMode(context)
            AutoCaptureStore.KEY_DISABLED_SOURCES -> _disabledAutoCaptureSources.value = AutoCaptureStore.getDisabledSources(context)
        }
    }

    init {
        loadData()
        loadBillsAndGoals()
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        if (_autoCheckUpdates.value) {
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                try {
                    val res = UpdateManager.checkForUpdates(context, _githubRepoSlug.value)
                    res.onSuccess {
                        val dismissedVersion = prefs.getString("dismissed_update_version", "") ?: ""
                        if (it.hasUpdate && it.latestVersion != dismissedVersion) {
                            _availableUpdate.value = it
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun currentMonthString(): String {
        return SimpleDateFormat("yyyy-MM", Locale.ENGLISH).format(Date())
    }

    private fun loadData() {
        val budgetVal = prefs.getFloat("monthly_budget", 3500f).toDouble()
        _monthlyBudget.value = budgetVal

        // Always open on the current month. Browsing an old month is not a lasting setting
        _selectedMonth.value = currentMonthString()

        _transactions.value = TransactionStore.read(context)
    }

    /** Every edit goes through here, so it applies to the latest saved list. */
    private fun mutate(change: (List<Transaction>) -> List<Transaction>) {
        _transactions.value = TransactionStore.mutate(context, change)
    }

    fun addTransaction(tx: Transaction) = mutate { listOf(tx) + it }

    fun addMultipleTransactions(txs: List<Transaction>) = mutate { txs + it }

    fun deleteTransaction(id: String) = deleteTransactions(setOf(id))

    fun deleteTransactions(ids: Set<String>) = mutate { list -> list.filter { it.id !in ids } }

    /** Puts back deleted entries exactly as they were. */
    fun restoreTransactions(txs: List<Transaction>) = mutate { list ->
        val present = list.mapTo(HashSet()) { it.id }
        txs.filter { it.id !in present } + list
    }

    fun updateTransaction(tx: Transaction) = mutate { list -> list.map { if (it.id == tx.id) tx else it } }

    fun setSettled(ids: Set<String>, settled: Boolean) =
        mutate { list -> list.map { if (it.id in ids) it.copy(isSettled = settled) else it } }

    /** Entries already saved that look the same as [tx], to flag repeat imports. */
    fun looksAlreadySaved(tx: Transaction): Boolean = _transactions.value.any {
        it.date == tx.date && it.type == tx.type && Math.round(it.amount * 100) == Math.round(tx.amount * 100) &&
            (it.title.equals(tx.title, true) || (it.time.isNotBlank() && it.time.take(5) == tx.time.take(5)))
    }

    fun setDuitNowInfo(info: String) {
        _userDuitNowInfo.value = info.trim()
        prefs.edit().putString("user_duitnow_info", info.trim()).apply()
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        _autoCheckUpdates.value = enabled
        prefs.edit().putBoolean("auto_check_updates", enabled).apply()
    }

    fun setGithubRepoSlug(slug: String) {
        val clean = slug.trim().ifBlank { UpdateManager.DEFAULT_REPO }
        _githubRepoSlug.value = clean
        prefs.edit().putString("github_repo_slug", clean).apply()
    }

    fun dismissUpdate(version: String? = null) {
        _availableUpdate.value = null
        if (!version.isNullOrBlank()) {
            prefs.edit().putString("dismissed_update_version", version).apply()
        }
    }

    suspend fun checkForUpdates(): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        val res = UpdateManager.checkForUpdates(context, _githubRepoSlug.value)
        res.onSuccess { info ->
            if (info.hasUpdate) {
                _availableUpdate.value = info
            }
        }
        res
    }

    fun updateBudget(newBudget: Double) {
        _monthlyBudget.value = newBudget
        prefs.edit().putFloat("monthly_budget", newBudget.toFloat()).commit()
        WidgetBridge.requestRefresh(context)
    }

    fun selectMonth(month: String) {
        _selectedMonth.value = month
        prefs.edit().putString("selected_month", month).apply()
    }

    fun setGeminiApiKey(key: String) {
        _geminiApiKey.value = key.trim()
        SecretStore.put(context, "gemini_api_key", key.trim())
    }

    fun setGeminiModel(model: String) {
        val cleaned = model.trim().ifBlank { GeminiModels.DEFAULT }
        _geminiModel.value = cleaned
        prefs.edit().putString("gemini_model", cleaned).apply()
    }

    suspend fun testGeminiApiKey(key: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = key.trim()
        if (apiKey.isEmpty()) return@withContext Result.failure(Exception("API Key cannot be blank"))
        val selectedModel = model.trim().ifBlank { GeminiModels.DEFAULT }
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$selectedModel:generateContent"

        try {
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", apiKey)
            }
            val testPayload = """{"contents":[{"parts":[{"text":"Hello, test connection."}]}]}"""
            conn.outputStream.use { it.write(testPayload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code in 200..299) {
                Result.success("Connected to $selectedModel successfully!")
            } else {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $code"
                Result.failure(Exception("HTTP $code: $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun callGemini(
        prompt: String,
        fileBytes: ByteArray? = null,
        mimeType: String? = null,
        includeLedgerContext: Boolean = false
    ): GeminiExecutionResult = withContext(Dispatchers.IO) {
        val apiKey = _geminiApiKey.value.trim()
        if (apiKey.isEmpty()) {
            return@withContext GeminiExecutionResult(
                success = false,
                summary = "Please enter your free Google Gemini API key in Settings to use the AI Assistant.",
                errorMessage = "API key not configured"
            )
        }

        val rawModel = _geminiModel.value.trim()
        val model = rawModel.ifBlank { GeminiModels.DEFAULT }
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"

        try {
            val recentTxs = _transactions.value.take(40)
            val ledgerContext = if (includeLedgerContext && recentTxs.isNotEmpty()) {
                val sample = recentTxs.joinToString("\n") {
                    "- [ID: ${it.id}] ${it.date} ${it.time}: ${it.title} (${it.type}) RM ${String.format(Locale.US, "%.2f", it.amount)} [Cat: ${it.category}]"
                }
                "\n\nCURRENT RECENT TRANSACTIONS IN USER'S LOCAL LEDGER (use targetId matching the ID when user requests deleting or editing an existing transaction):\n$sample"
            } else ""

            val supportedCategoriesList = CategoryRegistry.allCategories(_customCategories.value)
                .joinToString("\n") { "- ${it.name}" }

            val systemInstruction = """
You are RinggitWise AI, an expert Malaysian personal finance assistant.
Today's date is ${SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date())}.

Supported Malaysian expense categories (including user's custom categories):
$supportedCategoriesList

TASK & CAPABILITIES:
1. When given an image, receipt photo, bank statement screenshot, or PDF document (e.g. Touch 'n Go eWallet, Maybank MAE, CIMB, Bank Islam, RHB, Public Bank, APSpace / student card):
   - Extract ALL distinct financial transactions found.
   - For each transaction, create an action with actionType="ADD".
   - Extract title (clean store/merchant name), amount (positive float e.g. 15.50), type ("debit" for expenses, "credit" for income/refund/transfer in, "transfer" for reloading the user's own eWallet), category (best match from supported categories), date (YYYY-MM-DD), time (HH:mm:ss if present), and payment method (e.g. "DuitNow QR", "TNG eWallet", "Debit Card", etc.).
2. When given natural language user requests (e.g., "Add RM 12 for chicken rice", "I helped Ah Ming buy Starbucks RM 15.50", "Tolong beli lunch for Sarah RM 12", "Delete my Spotify payment", "Update yesterday's Grab to RM 18", "How much have I spent on food?"):
   - For additions: actionType="ADD"
   - When user mentions helping someone buy, buying on behalf of a friend/colleague/family (e.g. "helped Ah Ming buy", "tolong beli for Sarah", "claim from boss"):
     Set category="Tolong Beli (Help Buy)", isHelpBuy=true, and extract claimRecipient with the person's name (e.g. "Ah Ming", "Sarah").
   - For deletions: actionType="DELETE" and set targetId matching the transaction ID from the ledger context
   - For updates/corrections: actionType="UPDATE" and set targetId with updated fields
   - For questions / advice: actionType="MESSAGE" with no modifications
3. OUTPUT REQUIREMENT:
You MUST respond ONLY with a valid JSON object matching this exact structure:
{
  "summary": "Clear, friendly explanation in Malaysian English of what was detected or actioned",
  "actions": [
    {
      "actionType": "ADD" or "DELETE" or "UPDATE" or "MESSAGE",
      "title": "Merchant / Description",
      "amount": 0.0,
      "type": "debit", "credit" or "transfer",
      "category": "Mamak & Dining",
      "method": "DuitNow QR",
      "date": "YYYY-MM-DD",
      "time": "HH:mm:ss",
      "targetId": "",
      "note": "",
      "explanation": "Brief reason",
      "isHelpBuy": false,
      "claimRecipient": ""
    }
  ]
}
$ledgerContext
""".trimIndent()

            val requestJson = JSONObject()
            val contentsArray = JSONArray()
            val contentObj = JSONObject()
            val partsArray = JSONArray()

            // Text prompt
            val fullPrompt = "$systemInstruction\n\nUSER REQUEST / INPUT:\n$prompt"
            val textPart = JSONObject().apply {
                put("text", fullPrompt)
            }
            partsArray.put(textPart)

            // File attachment (PDF or Image)
            if (fileBytes != null && mimeType != null) {
                val base64Data = Base64.encodeToString(fileBytes, Base64.NO_WRAP)
                val inlineDataObj = JSONObject().apply {
                    put("mime_type", mimeType)
                    put("data", base64Data)
                }
                val filePart = JSONObject().apply {
                    put("inline_data", inlineDataObj)
                }
                partsArray.put(filePart)
            }

            contentObj.put("parts", partsArray)
            contentsArray.put(contentObj)
            requestJson.put("contents", contentsArray)

            val genConfig = JSONObject().apply {
                put("responseMimeType", "application/json")
            }
            requestJson.put("generationConfig", genConfig)

            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30000
                readTimeout = 60000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("x-goog-api-key", apiKey)
            }

            val postBytes = requestJson.toString().toByteArray(Charsets.UTF_8)
            conn.outputStream.use { it.write(postBytes) }

            val responseCode = conn.responseCode
            val responseBody = if (responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $responseCode"
                throw Exception("Gemini API Error ($responseCode): $err")
            }

            val rootObj = JSONObject(responseBody)
            val candidates = rootObj.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                return@withContext GeminiExecutionResult(
                    success = false,
                    summary = "Gemini returned no response.",
                    rawResponse = responseBody,
                    errorMessage = "Empty candidates"
                )
            }

            val firstCandidate = candidates.getJSONObject(0)
            val contentRes = firstCandidate.optJSONObject("content")
            val partsRes = contentRes?.optJSONArray("parts")
            val textRes = partsRes?.optJSONObject(0)?.optString("text") ?: ""

            val cleanJson = textRes.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val parsedJson = JSONObject(cleanJson)

            val summary = parsedJson.optString("summary", "Processed successfully.")
            val actionsArray = parsedJson.optJSONArray("actions")
            val actionsList = mutableListOf<GeminiProposedAction>()

            if (actionsArray != null) {
                for (i in 0 until actionsArray.length()) {
                    val act = actionsArray.getJSONObject(i)
                    val actionType = act.optString("actionType", "ADD").uppercase()
                    val title = act.optString("title", "")
                    val amount = act.optDouble("amount", 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0
                    val type = act.optString("type", "debit")
                    val cat = act.optString("category", "")
                    val method = act.optString("method", "DuitNow QR")
                    val date = act.optString("date", "")
                    val time = act.optString("time", "")
                    val targetId = act.optString("targetId", "")
                    val note = act.optString("note", "")
                    val explanation = act.optString("explanation", "")
                    val isHelpBuy = act.optBoolean("isHelpBuy", false) || cat.contains("Tolong Beli", ignoreCase = true)
                    val claimRecipient = act.optString("claimRecipient", "")

                    actionsList.add(
                        GeminiProposedAction(
                            actionType = actionType,
                            title = title,
                            amount = amount,
                            type = type,
                            category = cat,
                            method = method,
                            date = date,
                            time = time,
                            note = note,
                            targetId = targetId,
                            explanation = explanation,
                            isHelpBuy = isHelpBuy,
                            claimRecipient = claimRecipient
                        )
                    )
                }
            }

            GeminiExecutionResult(
                success = true,
                summary = summary,
                actions = actionsList,
                rawResponse = textRes
            )
        } catch (e: Exception) {
            GeminiExecutionResult(
                success = false,
                summary = "Error contacting Gemini: ${e.message}",
                errorMessage = e.message ?: "Unknown error",
                rawResponse = e.stackTraceToString()
            )
        }
    }

    fun toTransaction(action: GeminiProposedAction): Transaction = Transaction(
        date = action.date.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) }.let(StatementParser::normalizeDate),
        time = action.time,
        title = action.title.ifBlank { "Expense" },
        amount = action.amount,
        type = action.type.lowercase().takeIf { it in setOf("debit", "credit", "transfer") } ?: "debit",
        category = action.category.ifBlank { CATEGORY_OTHER },
        method = action.method.ifBlank { "DuitNow QR" },
        note = action.note,
        isHelpBuy = action.isHelpBuy || action.category.contains("Tolong Beli", ignoreCase = true),
        claimRecipient = action.claimRecipient
    )

    /** The saved entry an edit or delete refers to. Only an exact id counts, never a similar name. */
    fun targetOf(action: GeminiProposedAction): Transaction? =
        _transactions.value.find { it.id == action.targetId && action.targetId.isNotBlank() }

    /** Applies edits and deletes in one save. Returns the list as it was, for undo. */
    fun applyChanges(actions: List<GeminiProposedAction>) = mutate { list ->
        val deletes = actions.filter { it.actionType == "DELETE" }.map { it.targetId }.toSet()
        val updates = actions.filter { it.actionType == "UPDATE" }.associateBy { it.targetId }
        list.filter { it.id !in deletes }.map { tx ->
            val a = updates[tx.id] ?: return@map tx
            tx.copy(
                title = a.title.ifBlank { tx.title },
                amount = if (a.amount > 0) a.amount else tx.amount,
                category = a.category.ifBlank { tx.category },
                date = a.date.ifBlank { tx.date },
                time = a.time.ifBlank { tx.time },
                isHelpBuy = a.isHelpBuy || tx.isHelpBuy,
                claimRecipient = a.claimRecipient.ifBlank { tx.claimRecipient }
            )
        }
    }

    fun getProfileAvatarFile(): File = File(context.filesDir, "user_avatar.jpg")
    fun getRawAvatarFile(): File = File(context.filesDir, "raw_avatar.jpg")

    fun getBackgroundFile(): File = File(context.filesDir, "user_bg.jpg")
    fun getRawBackgroundFile(): File = File(context.filesDir, "raw_bg.jpg")

    fun loadSafeBitmapFromUri(uri: Uri, maxDim: Int = 2048): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }

            var sampleSize = 1
            var w = options.outWidth
            var h = options.outHeight
            while (w / 2 >= maxDim || h / 2 >= maxDim) {
                w /= 2
                h /= 2
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

            val upright = bitmap.rotated(context.contentResolver.openInputStream(uri)?.use(::exifRotation) ?: 0f)
            val curW = upright.width
            val curH = upright.height
            if (curW > maxDim || curH > maxDim) {
                val factor = maxDim.toFloat() / maxOf(curW, curH)
                val targetW = (curW * factor).toInt().coerceAtLeast(1)
                val targetH = (curH * factor).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(upright, targetW, targetH, true)
            } else {
                upright
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun saveCroppedAvatar(bitmap: Bitmap, rawSource: Bitmap? = null) {
        try {
            FileOutputStream(getProfileAvatarFile()).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            rawSource?.let { raw ->
                FileOutputStream(getRawAvatarFile()).use { out ->
                    raw.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
            }
            _hasCustomProfileImage.value = true
            _avatarUpdateTrigger.value = System.currentTimeMillis()
        } catch (_: Exception) {}
    }

    fun saveCroppedBackground(bitmap: Bitmap, rawSource: Bitmap? = null) {
        try {
            FileOutputStream(getBackgroundFile()).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            rawSource?.let { raw ->
                FileOutputStream(getRawBackgroundFile()).use { out ->
                    raw.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
            }
            _hasCustomBackground.value = true
            _bgUpdateTrigger.value = System.currentTimeMillis()
        } catch (_: Exception) {}
    }

    fun getRawAvatarBitmap(): Bitmap? {
        val raw = getRawAvatarFile()
        if (raw.exists()) return loadSafeBitmap(raw, maxDim = 2048)
        val cropped = getProfileAvatarFile()
        if (cropped.exists()) return loadSafeBitmap(cropped, maxDim = 2048)
        return null
    }

    fun getRawBackgroundBitmap(): Bitmap? {
        val raw = getRawBackgroundFile()
        if (raw.exists()) return loadSafeBitmap(raw, maxDim = 2048)
        val cropped = getBackgroundFile()
        if (cropped.exists()) return loadSafeBitmap(cropped, maxDim = 2048)
        return null
    }

    private fun saveScaledImage(uri: Uri, destFile: File, maxDim: Int, quality: Int) {
        try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }

            var sampleSize = 1
            var w = options.outWidth
            var h = options.outHeight
            while (w / 2 >= maxDim || h / 2 >= maxDim) {
                w /= 2
                h /= 2
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return

            val curW = bitmap.width
            val curH = bitmap.height
            val finalBitmap = if (curW > maxDim || curH > maxDim) {
                val factor = maxDim.toFloat() / maxOf(curW, curH)
                val targetW = (curW * factor).toInt().coerceAtLeast(1)
                val targetH = (curH * factor).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
            } else {
                bitmap
            }

            FileOutputStream(destFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
        } catch (_: Exception) {}
    }

    fun saveProfileImage(uri: Uri) {
        saveScaledImage(uri, getProfileAvatarFile(), maxDim = 512, quality = 90)
        _hasCustomProfileImage.value = true
        _avatarUpdateTrigger.value = System.currentTimeMillis()
    }

    fun removeProfileImage() {
        val file = getProfileAvatarFile()
        if (file.exists()) file.delete()
        val raw = getRawAvatarFile()
        if (raw.exists()) raw.delete()
        _hasCustomProfileImage.value = false
        _avatarUpdateTrigger.value = System.currentTimeMillis()
    }

    fun setProfilePosition(scale: Float, offsetX: Float, offsetY: Float) {
        _profileScale.value = scale
        _profileOffsetX.value = offsetX
        _profileOffsetY.value = offsetY
        prefs.edit()
            .putFloat("profile_scale", scale)
            .putFloat("profile_offset_x", offsetX)
            .putFloat("profile_offset_y", offsetY)
            .apply()
    }

    fun saveBackgroundImage(uri: Uri) {
        saveScaledImage(uri, getBackgroundFile(), maxDim = 1600, quality = 85)
        _hasCustomBackground.value = true
        _bgUpdateTrigger.value = System.currentTimeMillis()
    }

    fun removeBackgroundImage() {
        val file = getBackgroundFile()
        if (file.exists()) file.delete()
        val raw = getRawBackgroundFile()
        if (raw.exists()) raw.delete()
        _hasCustomBackground.value = false
        _bgUpdateTrigger.value = System.currentTimeMillis()
    }

    fun setBackgroundPosition(scale: Float, offsetX: Float, offsetY: Float) {
        _customBgScale.value = scale
        _customBgOffsetX.value = offsetX
        _customBgOffsetY.value = offsetY
        prefs.edit()
            .putFloat("custom_bg_scale", scale)
            .putFloat("custom_bg_offset_x", offsetX)
            .putFloat("custom_bg_offset_y", offsetY)
            .apply()
    }

    fun setCustomBgDim(dim: Float) {
        _customBgDim.value = dim
        prefs.edit().putFloat("custom_bg_dim", dim).apply()
    }

    fun setCardAlpha(alpha: Float) {
        _cardAlpha.value = alpha
        prefs.edit().putFloat("card_alpha", alpha).apply()
    }

    fun loadSafeBitmap(file: File, maxDim: Int): Bitmap? {
        if (!file.exists()) return null
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            var sampleSize = 1
            var w = options.outWidth
            var h = options.outHeight
            while (w / 2 >= maxDim || h / 2 >= maxDim) {
                w /= 2
                h /= 2
                sampleSize *= 2
            }
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
        } catch (_: Throwable) {
            null
        }
    }

    fun clearAllData() = mutate { emptyList() }

    // -------------------------------------------------------------
    // Bills, goals, appearance & backup
    // -------------------------------------------------------------

    private fun <T> loadList(key: String, serializer: kotlinx.serialization.KSerializer<T>): List<T> {
        val raw = prefs.getString(key, null)
        val decoded = SafeJson.decodeList(raw, serializer)
        if (decoded.damaged && raw != null) RecoveryFiles.keepDamaged(context, key, raw)
        return decoded.items
    }

    private fun loadBillsAndGoals() {
        val savedBills = loadList("bills_json", RecurringBill.serializer())
        val migrated = savedBills.map { it.migrated() }
        if (migrated != savedBills) saveBills(migrated) else _bills.value = savedBills
        _goals.value = loadList("goals_json", SavingsGoal.serializer())
        val loadedCustomCats = loadList("custom_categories_json", CustomCategory.serializer())
        _customCategories.value = loadedCustomCats
        CategoryRegistry.customCategories = loadedCustomCats
    }

    private fun saveCustomCategories(list: List<CustomCategory>) {
        _customCategories.value = list
        CategoryRegistry.customCategories = list
        try { prefs.edit().putString("custom_categories_json", json.encodeToString(list)).apply() } catch (_: Exception) {}
    }

    fun upsertCustomCategory(cat: CustomCategory, previousName: String? = null) {
        val cleanName = cat.name.trim()
        if (cleanName.isBlank()) return
        val normalized = cat.copy(name = cleanName)
        val list = _customCategories.value.toMutableList()
        // Two categories may not share a name: their entries would merge with no way back
        if (list.any { it.id != normalized.id && it.name.equals(cleanName, ignoreCase = true) }) return
        val existingIdx = list.indexOfFirst { it.id == normalized.id }
        if (existingIdx >= 0) {
            list[existingIdx] = normalized
        } else {
            list.add(0, normalized)
        }
        saveCustomCategories(list)

        if (!previousName.isNullOrBlank() && !previousName.equals(cleanName, ignoreCase = true)) {
            mutate { list -> list.map { if (it.category.equals(previousName, ignoreCase = true)) it.copy(category = cleanName) else it } }
            val updatedBills = _bills.value.map { bill ->
                if (bill.category.equals(previousName, ignoreCase = true)) bill.copy(category = cleanName) else bill
            }
            if (updatedBills != _bills.value) {
                saveBills(updatedBills)
            }
        }
    }

    fun deleteCustomCategory(id: String) {
        saveCustomCategories(_customCategories.value.filter { it.id != id })
    }

    private fun saveBills(list: List<RecurringBill>) {
        _bills.value = list
        try { prefs.edit().putString("bills_json", json.encodeToString(list)).apply() } catch (_: Exception) {}
        WidgetBridge.requestRefresh(context)
    }

    private fun saveGoals(list: List<SavingsGoal>) {
        _goals.value = list
        try { prefs.edit().putString("goals_json", json.encodeToString(list)).apply() } catch (_: Exception) {}
    }

    fun upsertBill(bill: RecurringBill) {
        val list = _bills.value.toMutableList()
        val idx = list.indexOfFirst { it.id == bill.id }
        when {
            idx < 0 -> list.add(bill.withFreshStart())
            // Monthly and yearly periods are not comparable, so tracking restarts
            list[idx].frequency != bill.frequency -> list[idx] = bill.withFreshStart()
            else -> list[idx] = bill
        }
        saveBills(list)
    }

    fun deleteBill(id: String) = saveBills(_bills.value.filter { it.id != id })

    /** Marks the oldest unpaid period as paid and (optionally) logs it as an expense. Returns the saved bill. */
    fun markBillPaid(bill: RecurringBill, logExpense: Boolean = true): RecurringBill {
        val now = Date()
        val tx = Transaction(
            date = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(now),
            time = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(now),
            title = bill.name,
            amount = bill.amount,
            category = bill.category,
            method = bill.method,
            note = "Recurring ${bill.frequency} bill"
        )
        val paid = bill.paid(if (logExpense) tx.id else "")
        upsertBill(paid)
        if (logExpense) addTransaction(tx)
        return paid
    }

    /** Undoes the latest payment, including the expense it logged. */
    fun unmarkBillPaid(bill: RecurringBill) {
        val saved = _bills.value.find { it.id == bill.id } ?: return
        if (saved.lastPaidTxId.isNotBlank()) deleteTransaction(saved.lastPaidTxId)
        upsertBill(saved.unpaid())
    }

    fun upsertGoal(goal: SavingsGoal) {
        val list = _goals.value.toMutableList()
        val idx = list.indexOfFirst { it.id == goal.id }
        if (idx >= 0) list[idx] = goal else list.add(goal)
        saveGoals(list)
    }

    fun deleteGoal(id: String) = saveGoals(_goals.value.filter { it.id != id })

    /** Positive amount = deposit, negative = withdrawal. Saved amount never goes below zero. */
    fun contributeToGoal(id: String, amount: Double) {
        val goal = _goals.value.find { it.id == id } ?: return
        upsertGoal(goal.copy(saved = (goal.saved + amount).coerceAtLeast(0.0)))
    }

    fun setThemeMode(mode: String) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode).apply()
        WidgetBridge.requestRefresh(context)
    }

    fun setSeasonalTheme(key: String) {
        _seasonalTheme.value = key
        prefs.edit().putString("seasonal_theme", key).apply()
    }

    fun setBillRemindersEnabled(enabled: Boolean) {
        _billRemindersEnabled.value = enabled
        prefs.edit().putBoolean("bill_reminders_enabled", enabled).apply()
    }

    private fun reloadTransactionsFromPrefs() {
        _transactions.value = TransactionStore.read(context)
    }

    private val _today = MutableStateFlow(todayString())
    /** Today's date. Refreshed on resume so the app does not stay on yesterday after midnight. */
    val today: StateFlow<String> = _today.asStateFlow()

    private fun todayString() = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date())

    fun reloadFromPrefs() {
        val now = todayString()
        if (now != _today.value) {
            if (_selectedMonth.value == _today.value.take(7)) _selectedMonth.value = now.take(7)
            _today.value = now
        }
        reloadTransactionsFromPrefs()
        _pendingCapturedTxs.value = AutoCaptureStore.loadPending(context)
        _autoCaptureEnabled.value = AutoCaptureStore.isEnabled(context)
        _autoCaptureInstant.value = AutoCaptureStore.isInstantMode(context)
        _disabledAutoCaptureSources.value = AutoCaptureStore.getDisabledSources(context)
    }

    /** Payment method used last, so the next entry starts with it. */
    val lastMethod: String get() = prefs.getString("last_method", null) ?: "DuitNow QR"
    val lastCategory: String get() = prefs.getString("last_category", null) ?: "Mamak & Dining"

    fun rememberEntryDefaults(tx: Transaction) {
        prefs.edit().putString("last_method", tx.method).apply()
        if (!tx.isClaim && tx.type == "debit") prefs.edit().putString("last_category", tx.category).apply()
    }

    fun setAutoCaptureEnabled(enabled: Boolean) {
        AutoCaptureStore.setEnabled(context, enabled)
        _autoCaptureEnabled.value = enabled
    }

    fun setAutoCaptureInstant(instant: Boolean) {
        AutoCaptureStore.setInstantMode(context, instant)
        _autoCaptureInstant.value = instant
    }

    fun setAutoCaptureSourceEnabled(sourceId: String, enabled: Boolean) {
        AutoCaptureStore.setSourceEnabled(context, sourceId, enabled)
        _disabledAutoCaptureSources.value = AutoCaptureStore.getDisabledSources(context)
    }

    fun setAllAutoCaptureSourcesEnabled(enabled: Boolean) {
        AutoCaptureStore.setAllSourcesEnabled(context, enabled)
        _disabledAutoCaptureSources.value = AutoCaptureStore.getDisabledSources(context)
    }

    fun approvePendingCapture(id: String, asTolongBeli: Boolean = false) {
        val removed = AutoCaptureStore.removePending(context, id) ?: return
        AutoCaptureStore.cancelAlert(context, id)
        _pendingCapturedTxs.value = AutoCaptureStore.loadPending(context)
        addTransaction(removed.toTransaction(asTolongBeli = asTolongBeli))
    }

    fun approveAllPendingCaptures() {
        val all = AutoCaptureStore.loadPending(context)
        if (all.isEmpty()) return
        all.forEach { AutoCaptureStore.cancelAlert(context, it.id) }
        AutoCaptureStore.clearPending(context)
        _pendingCapturedTxs.value = emptyList()
        addMultipleTransactions(all.map { it.toTransaction() })
    }

    fun dismissAllPendingCaptures() {
        AutoCaptureStore.loadPending(context).forEach { AutoCaptureStore.cancelAlert(context, it.id) }
        AutoCaptureStore.clearPending(context)
        _pendingCapturedTxs.value = emptyList()
    }

    fun dismissPendingCapture(id: String) {
        AutoCaptureStore.removePending(context, id)
        AutoCaptureStore.cancelAlert(context, id)
        _pendingCapturedTxs.value = AutoCaptureStore.loadPending(context)
    }

    private val backupJson = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    fun exportBackupJson(): String {
        val bundle = BackupBundle(
            monthlyBudget = _monthlyBudget.value,
            transactions = _transactions.value,
            bills = _bills.value,
            goals = _goals.value,
            customCategories = _customCategories.value,
            duitNowInfo = _userDuitNowInfo.value,
            themeMode = _themeMode.value,
            seasonalTheme = _seasonalTheme.value
        )
        return backupJson.encodeToString(bundle)
    }

    /**
     * Replaces all data with the contents of a backup. The current data is kept aside first, see
     * [undoRestore]. Returns the number of transactions restored.
     */
    suspend fun importBackupJson(raw: String): Result<Int> = withContext(Dispatchers.IO) {
        Backups.parse(raw).mapCatching { bundle ->
            RecoveryFiles.beforeRestore(context).writeText(exportBackupJson())
            applyBackup(bundle)
            bundle.transactions.size
        }
    }

    fun canUndoRestore(): Boolean = RecoveryFiles.beforeRestore(context).exists()

    suspend fun undoRestore(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val file = RecoveryFiles.beforeRestore(context)
            val bundle = json.decodeFromString<BackupBundle>(file.readText())
            applyBackup(bundle)
            file.delete()
            bundle.transactions.size
        }
    }

    private fun applyBackup(bundle: BackupBundle) {
        mutate { bundle.transactions }
        saveBills(bundle.bills.map { it.migrated() })
        saveGoals(bundle.goals)
        saveCustomCategories(bundle.customCategories)
        updateBudget(bundle.monthlyBudget)
        bundle.duitNowInfo?.let(::setDuitNowInfo)
        bundle.themeMode?.let(::setThemeMode)
        bundle.seasonalTheme?.let(::setSeasonalTheme)
    }
}

object GeminiModels {
    const val DEFAULT = "gemini-3.5-flash-lite"
    val SUGGESTED = listOf(DEFAULT, "gemini-3.6-flash", "gemini-3.8-flash")

    /** Google shut these down, so a saved choice moves to the current default. */
    private val RETIRED = Regex("""gemini-(1\..*|2\.0.*|2\.5-(flash|pro))""")

    fun current(saved: String): String = saved.trim().takeIf { it.isNotEmpty() && !RETIRED.matches(it) } ?: DEFAULT
}

/** Cameras save photos sideways with a note on how to turn them. */
private fun exifRotation(stream: java.io.InputStream): Float = try {
    when (android.media.ExifInterface(stream).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
} catch (_: Exception) { 0f }

private fun Bitmap.rotated(degrees: Float): Bitmap =
    if (degrees == 0f) this
    else Bitmap.createBitmap(this, 0, 0, width, height, android.graphics.Matrix().apply { postRotate(degrees) }, true)
