package com.ringgitwise.app.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.ringgitwise.app.ui.theme.Season
import com.ringgitwise.app.notification.AutoCaptureStore
import com.ringgitwise.app.notification.BudgetAlerts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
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
        val saved = prefs.getString("gemini_model", null).orEmpty()
        val model = if (prefs.getBoolean("gemini_helium_offered", false)) GeminiModels.current(saved) else GeminiModels.upgraded(saved)
        prefs.edit().putBoolean("gemini_helium_offered", true).putString("gemini_model", model).apply()
        MutableStateFlow(model)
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

    // Monthly limits for single categories
    private val _categoryBudgets = MutableStateFlow(BudgetAlerts.loadBudgets(context))
    val categoryBudgets: StateFlow<List<CategoryBudget>> = _categoryBudgets.asStateFlow()

    private val _budgetAlertsEnabled = MutableStateFlow(prefs.getBoolean(BudgetAlerts.KEY_ENABLED, true))
    val budgetAlertsEnabled: StateFlow<Boolean> = _budgetAlertsEnabled.asStateFlow()

    private val _budgetAlerts = MutableSharedFlow<BudgetUse>(extraBufferCapacity = 16)
    /** Categories that reached a new level through something done in the app. */
    val budgetAlerts: SharedFlow<BudgetUse> = _budgetAlerts.asSharedFlow()

    // User-created custom categories
    private val _customCategories = MutableStateFlow<List<CustomCategory>>(emptyList())
    val customCategories: StateFlow<List<CustomCategory>> = _customCategories.asStateFlow()

    // Appearance: "dark" (default), "light", "light_grey" or "system"
    private val _themeMode = MutableStateFlow(prefs.getString("theme_mode", "dark") ?: "dark")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    // Festive look on top of the appearance: "auto" (default), "off" or one festival
    private val _seasonalTheme = MutableStateFlow(Season.startingSetting(prefs.getString("season_setting", null), prefs.getString("seasonal_theme", null)))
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
        _transactions.value = TransactionStore.mutate(context, notifyBudgets = false, change)
        BudgetAlerts.check(context, _transactions.value).forEach { _budgetAlerts.tryEmit(it) }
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

    /** [ids] are of whole payments or of single shares, see [claims]. */
    fun setSettled(ids: Set<String>, settled: Boolean) = mutate { list -> list.map { it.settled(ids, settled) } }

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

    private val gemini = GeminiClient()

    private fun categoryNames() = CategoryRegistry.allCategories(_customCategories.value).map { it.name }.distinct()

    private fun todayIso() = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date())

    /** Reads a made-up payment, so a pass means scanning really works with this key and model. */
    suspend fun testGeminiApiKey(key: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val answer = gemini.ask(key.trim(), model.trim().ifBlank { GeminiModels.DEFAULT }, fallback = false) { m ->
                GeminiClient.request(m, GeminiLedger.readingInstructions(todayIso()), "Nasi lemak RM 5.50", GeminiLedger.schema(categoryNames()), "LOW")
            }
            GeminiLedger.parse(answer, addOnly = true)
            Result.success("${GeminiModels.nameOf(answer.model)} works")
        } catch (e: GeminiException) {
            Result.failure(e)
        }
    }

    /**
     * Answers a question or suggests changes. Gemini looks up what it needs through [LedgerTools]
     * instead of being sent the records.
     */
    suspend fun askGemini(question: String, onStep: (String) -> Unit = {}): GeminiExecutionResult = withContext(Dispatchers.IO) {
        val key = _geminiApiKey.value.trim()
        if (key.isEmpty()) return@withContext GeminiExecutionResult(success = false, summary = "", errorMessage = "Add a Gemini key in Settings first.")
        try {
            val (answer, used) = gemini.chat(key, _geminiModel.value.ifBlank { GeminiModels.DEFAULT }, GeminiLedger.askingInstructions(todayIso()), question, onStep = onStep) {
                LedgerTools(_transactions.value, _bills.value, _monthlyBudget.value, todayIso(), categoryNames(), _categoryBudgets.value)
            }
            GeminiExecutionResult(success = true, summary = answer.text.trim(), actions = used.proposed, rawResponse = answer.text, model = answer.model, lookedAt = used.lookedAt)
        } catch (e: GeminiException) {
            GeminiExecutionResult(success = false, summary = "", errorMessage = e.message)
        }
    }

    /** Reads payments from a file or text. */
    suspend fun callGemini(
        prompt: String,
        fileBytes: ByteArray? = null,
        mimeType: String? = null
    ): GeminiExecutionResult = withContext(Dispatchers.IO) {
        val key = _geminiApiKey.value.trim()
        if (key.isEmpty()) return@withContext GeminiExecutionResult(success = false, summary = "", errorMessage = "Add a Gemini key in Settings first.")
        try {
            val instructions = GeminiLedger.readingInstructions(todayIso())
            val file = if (fileBytes != null && mimeType != null) mimeType to Base64.encodeToString(fileBytes, Base64.NO_WRAP) else null
            val schema = GeminiLedger.schema(categoryNames())
            val answer = gemini.ask(key, _geminiModel.value.ifBlank { GeminiModels.DEFAULT }) { m ->
                GeminiClient.request(m, instructions, prompt, schema, thinking = "LOW", file = file)
            }
            GeminiLedger.parse(answer, addOnly = true)
        } catch (e: GeminiException) {
            GeminiExecutionResult(success = false, summary = "", errorMessage = e.message)
        }
    }

    fun toTransaction(action: GeminiProposedAction): Transaction = Transaction(
        date = action.date.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) }.let(StatementParser::normalizeDate),
        time = action.time,
        title = action.title.ifBlank { "Expense" },
        amount = action.amount,
        type = action.type.lowercase().takeIf { it in setOf("debit", "credit", "transfer") } ?: "debit",
        category = action.category.ifBlank { CATEGORY_OTHER },
        method = action.method.ifBlank { lastMethod },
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
            tx.withAmount(if (a.amount > 0) a.amount else tx.amount).copy(
                title = a.title.ifBlank { tx.title },
                category = a.category.ifBlank { tx.category },
                method = a.method.ifBlank { tx.method },
                // The logo follows the captured app, so a corrected method has to let go of it
                sourceId = if (a.method.isBlank() || a.method.equals(tx.method, true)) tx.sourceId else "",
                date = a.date.takeIf { Regex("""\d{4}-\d{2}-\d{2}""").matches(it) }?.let(StatementParser::normalizeDate) ?: tx.date,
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
            saveCategoryBudgets(_categoryBudgets.value.map { if (it.category.equals(previousName, true)) it.copy(category = cleanName) else it })
        }
    }

    private fun saveCategoryBudgets(list: List<CategoryBudget>) {
        if (list == _categoryBudgets.value) return
        _categoryBudgets.value = list
        BudgetAlerts.saveBudgets(context, list)
    }

    /** Sets how much may be spent on a category each month. Null takes the limit away. */
    fun setCategoryBudget(category: String, limit: Double?) {
        val others = _categoryBudgets.value.filter { !it.category.equals(category, true) }
        if (limit == null) return saveCategoryBudgets(others)
        val budget = CategoryBudget(category, limit)
        BudgetAlerts.startFrom(context, budget, _transactions.value)
        saveCategoryBudgets(others + budget)
    }

    fun setBudgetAlertsEnabled(enabled: Boolean) {
        _budgetAlertsEnabled.value = enabled
        prefs.edit().putBoolean(BudgetAlerts.KEY_ENABLED, enabled).apply()
    }

    fun deleteCustomCategory(id: String) {
        // Its entries keep the name, but a limit nobody can see or change would keep sending alerts
        _customCategories.value.find { it.id == id }?.let { setCategoryBudget(it.name, null) }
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
        prefs.edit().putString("season_setting", key).apply()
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
            seasonalTheme = _seasonalTheme.value,
            categoryBudgets = _categoryBudgets.value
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
        // Alerts are for new spending, not for putting old records back
        _transactions.value = TransactionStore.mutate(context, notifyBudgets = false) { bundle.transactions }
        bundle.categoryBudgets?.let(::saveCategoryBudgets)
        _categoryBudgets.value.forEach { BudgetAlerts.startFrom(context, it, _transactions.value) }
        saveBills(bundle.bills.map { it.migrated() })
        saveGoals(bundle.goals)
        saveCustomCategories(bundle.customCategories)
        updateBudget(bundle.monthlyBudget)
        bundle.duitNowInfo?.let(::setDuitNowInfo)
        bundle.themeMode?.let(::setThemeMode)
        bundle.seasonalTheme?.let(::setSeasonalTheme)
    }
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
