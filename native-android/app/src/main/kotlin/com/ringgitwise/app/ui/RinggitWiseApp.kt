package com.ringgitwise.app.ui

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ringgitwise.app.ui.theme.LocalSeason
import com.ringgitwise.app.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class LaunchAction { NONE, ADD_EXPENSE, OPEN_BILLS, OPEN_AUTO_CAPTURE, OPEN_BUDGETS }

private enum class SubScreen(val title: String) {
    NONE(""),
    BILLS("Bills"),
    GOALS("Savings goals"),
    BUDGETS("Category limits"),
    CATEGORIES("Categories"),
    EXPORT("Export and backup"),
    SCAN("Scan or import"),
    AUTO_CAPTURE("Payment notifications"),
    SETTINGS("Settings")
}

private enum class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    HOME("Home", Icons.Outlined.Home, Icons.Default.Home),
    ACTIVITY("Activity", Icons.AutoMirrored.Outlined.ReceiptLong, Icons.AutoMirrored.Filled.ReceiptLong),
    INSIGHTS("Insights", Icons.Outlined.BarChart, Icons.Default.BarChart),
    MORE("More", Icons.Outlined.GridView, Icons.Default.GridView)
}

private const val NEW_ENTRY = ""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RinggitWiseApp(
    repository: FinanceRepository,
    launchAction: LaunchAction = LaunchAction.NONE,
    onLaunchActionConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val transactions by repository.transactions.collectAsState()
    val budget by repository.monthlyBudget.collectAsState()
    val month by repository.selectedMonth.collectAsState()
    val today by repository.today.collectAsState()
    val bills by repository.bills.collectAsState()
    val goals by repository.goals.collectAsState()
    val customCategories by repository.customCategories.collectAsState()
    val captures by repository.pendingCapturedTxs.collectAsState()
    val remindersOn by repository.billRemindersEnabled.collectAsState()
    val availableUpdate by repository.availableUpdate.collectAsState()
    val themeMode by repository.themeMode.collectAsState()
    val captureEnabled by repository.autoCaptureEnabled.collectAsState()
    val payTo by repository.userDuitNowInfo.collectAsState()
    val categoryBudgets by repository.categoryBudgets.collectAsState()
    val budgetAlertsOn by repository.budgetAlertsEnabled.collectAsState()

    val hasAvatar by repository.hasCustomProfileImage.collectAsState()
    val avatarVersion by repository.avatarUpdateTrigger.collectAsState()
    val hasWallpaper by repository.hasCustomBackground.collectAsState()
    val wallpaperVersion by repository.bgUpdateTrigger.collectAsState()
    val wallpaperDim by repository.customBgDim.collectAsState()
    val cardAlpha by repository.cardAlpha.collectAsState()

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var screen by rememberSaveable { mutableStateOf(SubScreen.NONE) }
    var filter by rememberSaveable(saver = ActivityFilter.Saver) { mutableStateOf(ActivityFilter()) }
    /** Id of the entry being edited, [NEW_ENTRY] for a new one, null when closed. */
    var entryId by rememberSaveable { mutableStateOf<String?>(null) }
    var receiptId by rememberSaveable { mutableStateOf<String?>(null) }
    var claimIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var openGoalId by rememberSaveable { mutableStateOf<String?>(null) }
    var showBudget by rememberSaveable { mutableStateOf(false) }
    var showMonths by rememberSaveable { mutableStateOf(false) }
    var showClear by rememberSaveable { mutableStateOf(false) }
    var update by remember { mutableStateOf<AppUpdateInfo?>(null) }

    var canNotify by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        canNotify = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose {}
    }

    /** Shows what just happened, with a way back. */
    fun undoable(message: String, action: String = "Undo", onAction: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar(message, action, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) onAction()
        }
    }

    fun openActivity(with: ActivityFilter = ActivityFilter()) {
        filter = with
        screen = SubScreen.NONE
        tab = Tab.ACTIVITY
    }

    fun delete(tx: Transaction) {
        receiptId = null
        repository.deleteTransaction(tx.id)
        undoable("Deleted ${tx.title.tidy()}") { repository.restoreTransactions(listOf(tx)) }
    }

    fun settle(items: List<Transaction>, settled: Boolean) {
        val ids = items.mapTo(HashSet()) { it.id }
        repository.setSettled(ids, settled)
        undoable(if (settled) "Marked as paid back" else "Marked as not paid back") { repository.setSettled(ids, !settled) }
    }

    fun payBill(bill: RecurringBill, logExpense: Boolean) {
        val paid = repository.markBillPaid(bill, logExpense)
        undoable("${bill.name} marked as paid" + if (logExpense) " and added to spending" else "") { repository.unmarkBillPaid(paid) }
    }

    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = granted
        if (!granted) undoable("Notifications are off for RinggitWise", "Settings") {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)))
        }
    }
    fun requestNotifications() {
        if (!canNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(Unit) {
        repository.budgetAlerts.collect { use ->
            // Lets a message with Undo for the same action go first, then waits for its turn
            launch {
                delay(400)
                if (snackbar.showSnackbar(use.message, "Show", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) screen = SubScreen.BUDGETS
            }
        }
    }

    LaunchedEffect(launchAction) {
        when (launchAction) {
            LaunchAction.ADD_EXPENSE -> entryId = NEW_ENTRY
            LaunchAction.OPEN_BILLS -> screen = SubScreen.BILLS
            LaunchAction.OPEN_AUTO_CAPTURE -> screen = SubScreen.AUTO_CAPTURE
            LaunchAction.OPEN_BUDGETS -> screen = SubScreen.BUDGETS
            LaunchAction.NONE -> return@LaunchedEffect
        }
        onLaunchActionConsumed()
    }

    BackHandler(enabled = tab != Tab.HOME && screen == SubScreen.NONE) { tab = Tab.HOME }
    BackHandler(enabled = screen != SubScreen.NONE) { screen = SubScreen.NONE }

    val avatar = remember(hasAvatar, avatarVersion) { if (hasAvatar) repository.loadSafeBitmap(repository.getProfileAvatarFile(), 512) else null }
    val wallpaper = remember(hasWallpaper, wallpaperVersion) { if (hasWallpaper) repository.loadSafeBitmap(repository.getBackgroundFile(), 1600) else null }

    val monthEntries = remember(transactions, month) { if (month == "all") transactions else transactions.filter { it.date.startsWith(month) } }
    val todaySpent = remember(transactions, today) { transactions.filter { it.date == today }.sumOf { it.spent } }
    val owed = remember(transactions) { transactions.owed() }
    val recipients = remember(transactions) { transactions.friends() }

    // Photo being framed as the avatar or wallpaper
    var cropSource by remember { mutableStateOf<Bitmap?>(null) }
    var cropAvatar by remember { mutableStateOf(true) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            cropSource = repository.loadSafeBitmapFromUri(uri, 2048)
            if (cropSource == null) Toast.makeText(context, "Couldn't open that picture", Toast.LENGTH_SHORT).show()
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (wallpaper != null) {
            Image(wallpaper.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            val scrim = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color.Black else Color.White
            Box(Modifier.fillMaxSize().background(scrim.copy(alpha = wallpaperDim)))
        }
        val season = LocalSeason.current
        if (season != null && tab == Tab.HOME && screen == SubScreen.NONE) FestiveSky(season, Modifier.fillMaxSize())
        CompositionLocalProvider(LocalIsWallpaperActive provides (wallpaper != null), LocalCardAlpha provides cardAlpha) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbar) },
                containerColor = if (wallpaper != null || season != null) Color.Transparent else MaterialTheme.colorScheme.background,
                topBar = {
                    if (screen != SubScreen.NONE) {
                        SubScreenTopBar(screen.title, onBack = { screen = SubScreen.NONE })
                    } else {
                        TopAppBar(
                            title = { Text(tab.label, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1) },
                            actions = {
                                val ignoresMonth = tab == Tab.MORE || (tab == Tab.ACTIVITY && filter.kind == ActivityFilter.OWED)
                                if (!ignoresMonth) MonthSwitcher(month, onShift = { repository.selectMonth(shiftMonth(month, it)) }, onPick = { showMonths = true })
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                        )
                    }
                },
                bottomBar = {
                    if (screen == SubScreen.NONE) BottomBar(tab, onSelect = { if (it == Tab.ACTIVITY && tab != Tab.ACTIVITY) filter = ActivityFilter(); tab = it }, onAdd = { entryId = NEW_ENTRY })
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    when (screen) {
                        SubScreen.BILLS -> BillsScreen(
                            bills = bills,
                            today = today,
                            customCategories = customCategories,
                            remindersEnabled = remindersOn && canNotify,
                            onToggleReminders = { on ->
                                repository.setBillRemindersEnabled(on)
                                if (on) requestNotifications()
                            },
                            onUpsert = repository::upsertBill,
                            onDelete = repository::deleteBill,
                            onMarkPaid = ::payBill,
                            onUnmarkPaid = repository::unmarkBillPaid,
                            onAddCustomCategory = { repository.upsertCustomCategory(it) }
                        )
                        SubScreen.GOALS -> GoalsScreen(
                            goals = goals,
                            initialOpenGoalId = openGoalId,
                            onInitialConsumed = { openGoalId = null },
                            onUpsert = repository::upsertGoal,
                            onDelete = repository::deleteGoal,
                            onContribute = repository::contributeToGoal
                        )
                        SubScreen.BUDGETS -> BudgetsScreen(
                            transactions = transactions,
                            budgets = categoryBudgets,
                            customCategories = customCategories,
                            monthlyBudget = budget,
                            today = today,
                            alertsEnabled = budgetAlertsOn,
                            onToggleAlerts = { on ->
                                repository.setBudgetAlertsEnabled(on)
                                if (on) requestNotifications()
                            },
                            onSet = { category, limit ->
                                repository.setCategoryBudget(category, limit)
                                if (limit != null && budgetAlertsOn) requestNotifications()
                            }
                        )
                        SubScreen.CATEGORIES -> CategoriesScreen(customCategories, transactions, onUpsert = repository::upsertCustomCategory, onDelete = repository::deleteCustomCategory)
                        SubScreen.EXPORT -> ExportScreen(repository, transactions, month, budget)
                        SubScreen.SCAN -> SmartScanScreen(
                            repository = repository,
                            onOpenSettings = { screen = SubScreen.SETTINGS },
                            onImport = { adds, changes ->
                                val before = changes.mapNotNull(repository::targetOf)
                                repository.addMultipleTransactions(adds)
                                repository.applyChanges(changes)
                                openActivity()
                                adds.maxOfOrNull { it.date.take(7) }?.let(repository::selectMonth)
                                val count = adds.size + changes.size
                                undoable(if (changes.isEmpty()) "$count ${if (count == 1) "entry" else "entries"} saved" else "$count ${if (count == 1) "change" else "changes"} made") {
                                    repository.deleteTransactions((adds + before).mapTo(HashSet()) { it.id })
                                    repository.restoreTransactions(before)
                                }
                            }
                        )
                        SubScreen.AUTO_CAPTURE -> AutoCaptureScreen(
                            repository = repository,
                            canNotify = canNotify,
                            onRequestNotifications = ::requestNotifications,
                            onMessage = { text, action, onAction -> undoable(text, action, onAction) }
                        )
                        SubScreen.SETTINGS -> SettingsScreen(
                            repository = repository,
                            avatar = avatar,
                            onPickPhoto = { forAvatar ->
                                cropAvatar = forAvatar
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onAdjustPhoto = { forAvatar ->
                                cropAvatar = forAvatar
                                cropSource = if (forAvatar) repository.getRawAvatarBitmap() else repository.getRawBackgroundBitmap()
                            },
                            onEditBudget = { showBudget = true },
                            onClearData = { showClear = true },
                            onOpenUpdate = { update = it }
                        )
                        SubScreen.NONE -> when (tab) {
                            Tab.HOME -> HomeScreen(
                                month = month,
                                today = today,
                                monthEntries = monthEntries,
                                monthlyBudget = budget,
                                todaySpent = todaySpent,
                                bills = bills,
                                goals = goals,
                                categoryBudgets = categoryBudgets,
                                owedTotal = owed.sumOf { it.amount },
                                owedCount = owed.size,
                                capturesToReview = captures.size,
                                hasRecoveredData = remember { RecoveryFiles.damaged(context).isNotEmpty() },
                                availableUpdate = availableUpdate,
                                onOpenUpdate = { update = availableUpdate },
                                onDismissUpdate = { repository.dismissUpdate(availableUpdate?.latestVersion) },
                                onEditBudget = { showBudget = true },
                                onAdd = { entryId = NEW_ENTRY },
                                onScan = { screen = SubScreen.SCAN },
                                onOpenBills = { screen = SubScreen.BILLS },
                                onPayBill = { payBill(it, logExpense = true) },
                                onOpenBudgets = { screen = SubScreen.BUDGETS },
                                onOpenGoals = { screen = SubScreen.GOALS },
                                onOpenGoal = { openGoalId = it.id; screen = SubScreen.GOALS },
                                onOpenActivity = { openActivity() },
                                onOpenService = { openActivity(ActivityFilter(kind = ActivityFilter.SPENT, service = it.id)) },
                                onOpenClaims = { openActivity(ActivityFilter(kind = ActivityFilter.OWED)) },
                                onOpenCaptures = { screen = SubScreen.AUTO_CAPTURE },
                                onOpenExport = { screen = SubScreen.EXPORT },
                                onOpenTransaction = { receiptId = it.id }
                            )
                            Tab.ACTIVITY -> ActivityScreen(
                                all = transactions,
                                month = month,
                                today = today,
                                filter = filter,
                                onFilter = { filter = it },
                                onOpen = { receiptId = Split.paymentId(it.id) },
                                onRequestPayment = { _, items -> claimIds = items.map { it.id } },
                                onAdd = { entryId = NEW_ENTRY }
                            )
                            Tab.INSIGHTS -> InsightsScreen(
                                all = transactions,
                                month = month,
                                today = today,
                                onOpenFiltered = { openActivity(it) },
                                onOpenBudgets = { screen = SubScreen.BUDGETS },
                                onOpen = { receiptId = it.id },
                                onAdd = { entryId = NEW_ENTRY }
                            )
                            Tab.MORE -> MoreScreen(
                                avatar = avatar,
                                bills = bills,
                                goals = goals,
                                customCategoryCount = customCategories.size,
                                limits = remember(categoryBudgets, transactions, today) { CategoryBudgets.use(categoryBudgets, transactions, today.take(7)) },
                                owed = owed,
                                captureOn = captureEnabled,
                                capturesToReview = captures.size,
                                themeMode = themeMode,
                                onSetThemeMode = repository::setThemeMode,
                                onOpenBills = { screen = SubScreen.BILLS },
                                onOpenGoals = { screen = SubScreen.GOALS },
                                onOpenCategories = { screen = SubScreen.CATEGORIES },
                                onOpenBudgets = { screen = SubScreen.BUDGETS },
                                onOpenClaims = { openActivity(ActivityFilter(kind = ActivityFilter.OWED)) },
                                onOpenExport = { screen = SubScreen.EXPORT },
                                onOpenScan = { screen = SubScreen.SCAN },
                                onOpenCapture = { screen = SubScreen.AUTO_CAPTURE },
                                onOpenSettings = { screen = SubScreen.SETTINGS }
                            )
                        }
                    }
                }
            }
        }
    }

    transactions.find { it.id == receiptId }?.let { tx ->
        ReceiptSheet(
            tx = tx,
            onDismiss = { receiptId = null },
            onEdit = { receiptId = null; entryId = tx.id },
            onDelete = { delete(tx) },
            onToggleSettled = { receiptId = null; settle(listOf(it), !it.isSettled) },
            onRequestPayment = { receiptId = null; claimIds = listOf(it.id) }
        )
    }

    entryId?.let { id ->
        val editing = transactions.find { it.id == id }
        EntrySheet(
            customCategories = customCategories,
            history = transactions,
            recentRecipients = recipients,
            defaultCategory = repository.lastCategory,
            defaultMethod = repository.lastMethod,
            editing = editing,
            onDismiss = { entryId = null },
            onScan = { entryId = null; screen = SubScreen.SCAN },
            onAddCustomCategory = { repository.upsertCustomCategory(it) },
            onSave = { tx ->
                entryId = null
                if (editing != null) {
                    repository.updateTransaction(tx)
                } else {
                    repository.addTransaction(tx)
                    repository.rememberEntryDefaults(tx)
                }
                // An entry dated in another month would otherwise seem to vanish
                val savedMonth = tx.date.take(7)
                if (month != "all" && savedMonth != month) undoable("Saved in ${formatDisplayMonth(savedMonth)}", "Show") { repository.selectMonth(savedMonth) }
            }
        )
    }

    val claims = remember(claimIds, transactions) { transactions.flatMap { it.claims }.filter { it.id in claimIds } }
    if (claims.isNotEmpty()) {
        ClaimSheet(
            name = claims.first().claimRecipient.trim(),
            items = claims,
            savedPayTo = payTo,
            onDismiss = { claimIds = emptyList() },
            onMarkPaid = { claimIds = emptyList(); settle(claims, true) },
            onSavePayTo = repository::setDuitNowInfo
        )
    }

    if (showBudget) EditBudgetDialog(budget, onDismiss = { showBudget = false }, onSave = { repository.updateBudget(it); showBudget = false })
    if (showMonths) MonthPickerDialog(month, transactions, onDismiss = { showMonths = false }, onSelect = { repository.selectMonth(it); showMonths = false })

    cropSource?.let { source ->
        InteractiveImageCropperDialog(
            sourceBitmap = source,
            isCircle = cropAvatar,
            title = if (cropAvatar) "Profile photo" else "Wallpaper",
            onConfirm = { cropped ->
                if (cropAvatar) repository.saveCroppedAvatar(cropped, source) else repository.saveCroppedBackground(cropped, source)
                cropSource = null
            },
            onDismiss = { cropSource = null }
        )
    }

    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text("Delete all entries?") },
            text = { Text("This deletes all ${transactions.size} entries. Your bills, goals, categories and settings stay.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val before = transactions
                        showClear = false
                        repository.clearAllData()
                        undoable("Deleted ${before.size} entries") { repository.restoreTransactions(before) }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete entries") }
            },
            dismissButton = { TextButton(onClick = { showClear = false }) { Text("Cancel") } }
        )
    }

    // Closing is "later", not "never": the banner on Home has its own dismiss button
    update?.let { AppUpdateDialog(updateInfo = it, onDismiss = { update = null }) }
}

@Composable
private fun MonthSwitcher(month: String, onShift: (Int) -> Unit, onPick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onShift(-1) }) { Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month") }
        TextButton(onClick = onPick, contentPadding = PaddingValues(horizontal = Space.xs)) {
            Text(formatDisplayMonth(month), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        IconButton(onClick = { onShift(1) }) { Icon(Icons.Default.ChevronRight, contentDescription = "Next month") }
    }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit, onAdd: () -> Unit) {
    Surface(color = glassSurfaceColor(MaterialTheme.colorScheme.surfaceContainer)) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.sm, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BarItem(Tab.HOME, selected, onSelect)
            BarItem(Tab.ACTIVITY, selected, onSelect)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                FloatingActionButton(
                    onClick = onAdd,
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
                ) { Icon(Icons.Default.Add, contentDescription = "Add entry", modifier = Modifier.size(28.dp)) }
            }
            BarItem(Tab.INSIGHTS, selected, onSelect)
            BarItem(Tab.MORE, selected, onSelect)
        }
    }
}

@Composable
private fun RowScope.BarItem(tab: Tab, current: Tab, onSelect: (Tab) -> Unit) {
    val on = tab == current
    val tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(Radius.button))
            .selectable(selected = on, role = Role.Tab) { onSelect(tab) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent).padding(horizontal = 18.dp, vertical = Space.xs)
        ) { Icon(if (on) tab.selectedIcon else tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.height(2.dp))
        Text(tab.label, style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
