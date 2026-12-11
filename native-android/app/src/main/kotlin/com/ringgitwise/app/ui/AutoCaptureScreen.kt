package com.ringgitwise.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ringgitwise.app.data.NotificationTransactionParser
import com.ringgitwise.app.data.PaymentSource
import com.ringgitwise.app.data.PaymentSourceGroup
import com.ringgitwise.app.data.PaymentSourceRegistry
import com.ringgitwise.app.data.PendingCapturedTx
import com.ringgitwise.app.notification.AutoCaptureStore
import com.ringgitwise.app.notification.RoutineCaptureHelper
import com.ringgitwise.app.notification.RoutineCaptureReceiver

@Composable
fun AutoCaptureScreen(
    enabled: Boolean,
    instantMode: Boolean,
    disabledSources: Set<String>,
    pendingCaptures: List<PendingCapturedTx>,
    onSetEnabled: (Boolean) -> Unit,
    onSetInstantMode: (Boolean) -> Unit,
    onSetSourceEnabled: (String, Boolean) -> Unit,
    onSetAllSourcesEnabled: (Boolean) -> Unit,
    onApprovePending: (String, Boolean) -> Unit,
    onApproveAllPending: () -> Unit,
    onDismissPending: (String) -> Unit,
    onTestCapture: (PaymentSource, String, String, Boolean) -> PendingCapturedTx?
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAccess by remember { mutableStateOf(AutoCaptureStore.isNotificationAccessGranted(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccess = AutoCaptureStore.isNotificationAccessGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var searchQuery by remember { mutableStateOf("") }
    var testSourceId by remember { mutableStateOf("samsung_pay") }
    var testTitle by remember { mutableStateOf("ZUS COFFEE") }
    var testBody by remember { mutableStateOf("RM 13.90 • Visa •••• 4812") }
    var testLoggedNotice by remember { mutableStateOf<String?>(null) }

    val selectedTestSource = remember(testSourceId) {
        PaymentSourceRegistry.sources.firstOrNull { it.id == testSourceId } ?: PaymentSourceRegistry.sources.first()
    }
    val previewResult = remember(selectedTestSource, testTitle, testBody) {
        NotificationTransactionParser.parseWithSource(
            source = selectedTestSource,
            title = testTitle,
            text = testBody
        )
    }

    val statusText = when {
        enabled && hasAccess -> "Active"
        !hasAccess -> "Access Needed"
        else -> "Off"
    }
    val infoTint = adaptiveInfoColor()
    val warnTint = adaptiveWarningColor()
    val okTint = adaptiveSuccessColor()
    val statusColor = when {
        enabled && hasAccess -> okTint
        !hasAccess -> warnTint
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.lg, vertical = Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        // 1. Status & Setup Card
        AppCard(container = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md)
            ) {
                IconBadge(Icons.Default.NotificationsActive, infoTint)
                Column(Modifier.weight(1f)) {
                    Text("Auto-Capture", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Detects Malaysian banks, eWallets & Samsung Pay locally",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(statusText, statusColor)
            }

            Spacer(Modifier.height(Space.md))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(Space.sm))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Enable auto-capture", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "100% on-device regex parser • 3-min duplicate guard",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onSetEnabled
                )
            }

            Spacer(Modifier.height(Space.md))

            Button(
                onClick = {
                    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                },
                shape = RoundedCornerShape(Radius.button),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Icon(Icons.Outlined.Notifications, contentDescription = null, modifier = Modifier.size(IconSize.sm))
                Spacer(Modifier.width(Space.sm))
                Text(if (hasAccess) "Manage Notification Access" else "Open Notification Access")
            }

            if (!hasAccess) {
                Spacer(Modifier.height(Space.md))
                Surface(
                    shape = RoundedCornerShape(Radius.chip),
                    color = warnTint.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, warnTint.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(Space.md),
                        verticalArrangement = Arrangement.spacedBy(Space.sm)
                    ) {
                        Text(
                            "Android 13+ Sideloaded APK Tip",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "If Android blocks the Notification Access toggle as a Restricted Setting: tap Open App Info → ⋮ (top right) → Allow restricted settings → come back and enable Notification Access.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(appInfo)
                            },
                            shape = RoundedCornerShape(Radius.button),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(IconSize.sm))
                            Spacer(Modifier.width(Space.xs))
                            Text("Open App Info")
                        }
                    }
                }
            }
        }

        // 2. Capture Mode Card
        SectionHeader("Capture Mode")
        AppCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                CaptureModeTile(
                    title = "Instant Auto-Log",
                    subtitle = "Saves directly & updates widget, with Undo alert",
                    icon = Icons.Default.FlashOn,
                    selected = instantMode,
                    onClick = { onSetInstantMode(true) },
                    modifier = Modifier.weight(1f)
                )
                CaptureModeTile(
                    title = "Review First",
                    subtitle = "Queues detected expenses for 1-tap approval",
                    icon = Icons.Default.FactCheck,
                    selected = !instantMode,
                    onClick = { onSetInstantMode(false) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 2b. Background Capture & Automation Card
        SectionHeader("Background Capture & Automation")
        AppCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md)
            ) {
                IconBadge(Icons.Default.AutoMode, infoTint)
                Column(Modifier.weight(1f)) {
                    Text("Pure Background Auto-Capture", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Logs payments silently via Notification Access without closing or interrupting your current app",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(Space.md))
            Text(
                "• Recommended: Enable Notification Access + Auto-Capture above. RinggitWise listens in the background as payment notifications arrive — no Samsung Routine needed.\n" +
                    "• Avoid Samsung Routine \"Open app\" actions on payment alerts: launching an Activity on every payment interrupts or closes your foreground app. Reserve ringgitwise://capture or the app shortcut for manual triggers only.\n" +
                    "• Broadcast automation (Tasker / MacroDroid): Send an explicit background broadcast to action ${RoutineCaptureHelper.ACTION_ROUTINE_CAPTURE} (no Activity launched).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Space.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(
                            ClipData.newPlainText(
                                "RinggitWise Broadcast Action",
                                RoutineCaptureHelper.ACTION_ROUTINE_CAPTURE
                            )
                        )
                        Toast.makeText(context, "Copied broadcast action", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(Radius.button),
                    contentPadding = PaddingValues(horizontal = Space.sm),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(IconSize.sm))
                    Spacer(Modifier.width(Space.xs))
                    Text("Copy Broadcast", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("RinggitWise Manual Deep Link", "ringgitwise://capture"))
                        Toast.makeText(context, "Copied ringgitwise://capture", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(Radius.button),
                    contentPadding = PaddingValues(horizontal = Space.sm),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(IconSize.sm))
                    Spacer(Modifier.width(Space.xs))
                    Text("Copy Deep Link", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(Space.sm))
            FilledTonalButton(
                onClick = {
                    context.sendBroadcast(
                        Intent(context, RoutineCaptureReceiver::class.java)
                            .setAction(RoutineCaptureHelper.ACTION_ROUTINE_CAPTURE)
                    )
                },
                shape = RoundedCornerShape(Radius.button),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(IconSize.sm))
                Spacer(Modifier.width(Space.xs))
                Text("Test Background Capture Now")
            }
        }

        // 3. Pending Review Queue
        if (pendingCaptures.isNotEmpty()) {
            SectionHeader(
                title = "Pending Review (${pendingCaptures.size})",
                actionLabel = "Approve all",
                onAction = onApproveAllPending
            )
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                pendingCaptures.forEach { item ->
                    AppCard(contentPadding = PaddingValues(Space.md)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.sm)
                        ) {
                            IconBadge(getCategoryIcon(item.category), infoTint, size = 40.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${item.category} • ${item.method}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${item.date} ${item.time}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                formatRMExact(item.amount),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(Space.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Space.sm)
                        ) {
                            Button(
                                onClick = { onApprovePending(item.id, false) },
                                shape = RoundedCornerShape(Radius.button),
                                contentPadding = PaddingValues(horizontal = Space.sm),
                                modifier = Modifier.weight(1f).height(40.dp)
                            ) {
                                Text("Add", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = { onApprovePending(item.id, true) },
                                shape = RoundedCornerShape(Radius.button),
                                contentPadding = PaddingValues(horizontal = Space.sm),
                                modifier = Modifier.weight(1f).height(40.dp)
                            ) {
                                Text("Tolong Beli", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { onDismissPending(item.id) },
                                shape = RoundedCornerShape(Radius.button),
                                contentPadding = PaddingValues(horizontal = Space.sm),
                                modifier = Modifier.weight(1f).height(40.dp)
                            ) {
                                Text("Dismiss", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // 4. Test Parser Card
        SectionHeader("Test Parser")
        AppCard {
            val samples = listOf(
                Triple("Samsung Pay", "samsung_pay", "ZUS COFFEE" to "RM 13.90 • Visa •••• 4812"),
                Triple("MAE DuitNow", "mae", "Payment Successful" to "You have paid RM 18.50 to Nasi Kandar Pelita via DuitNow QR."),
                Triple("TnG eWallet", "tng", "Payment Successful" to "Paid RM 12.80 at 99 Speedmart using Touch 'n Go eWallet."),
                Triple("CIMB OCTO", "cimb", "Transaction Alert" to "RM 65.00 was charged at Petronas Mesra on 30 Nov."),
                Triple("GXBank", "gxbank", "Debit Alert" to "You spent RM 24.90 at Jaya Grocer with your GX Card."),
                Triple("Promo (ignored)", "tng", "Weekend Promo" to "Spend RM 50 and win RM 1,000 cashback voucher today!")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                samples.forEach { (chipLabel, srcId, content) ->
                    FilterChip(
                        selected = testSourceId == srcId && testBody == content.second,
                        onClick = {
                            testSourceId = srcId
                            testTitle = content.first
                            testBody = content.second
                            testLoggedNotice = null
                        },
                        label = { Text(chipLabel) },
                        shape = CircleShape
                    )
                }
            }

            Spacer(Modifier.height(Space.md))
            OutlinedTextField(
                value = testTitle,
                onValueChange = { testTitle = it; testLoggedNotice = null },
                label = { Text("Notification title") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(Space.sm))
            OutlinedTextField(
                value = testBody,
                onValueChange = { testBody = it; testLoggedNotice = null },
                label = { Text("Notification text") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(Space.md))

            Surface(
                shape = RoundedCornerShape(Radius.chip),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (previewResult != null) {
                        Text(
                            "Parsed: ${formatRMExact(previewResult.amount)} • ${previewResult.title}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Category: ${previewResult.category} • Method: ${previewResult.method}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            "Ignored (non-expense, incoming credit, OTP, or promo)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (previewResult != null) {
                Spacer(Modifier.height(Space.sm))
                FilledTonalButton(
                    onClick = {
                        val logged = onTestCapture(selectedTestSource, testTitle, testBody, true)
                        testLoggedNotice = if (logged != null) {
                            if (instantMode) "Logged sample to ledger" else "Added sample to Pending Review"
                        } else null
                    },
                    shape = RoundedCornerShape(Radius.button),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Icon(Icons.Default.AddTask, contentDescription = null, modifier = Modifier.size(IconSize.sm))
                    Spacer(Modifier.width(Space.xs))
                    Text(if (instantMode) "Log sample to ledger" else "Queue sample for review")
                }
            }
            if (testLoggedNotice != null) {
                Spacer(Modifier.height(Space.xs))
                Text(
                    testLoggedNotice!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // 5. Supported Banks, eWallets & Tap-to-Pay
        SectionHeader("Supported Apps (${PaymentSourceRegistry.sources.size})")
        AppCard {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search bank, eWallet, Samsung Pay") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(Radius.button),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(Space.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                OutlinedButton(
                    onClick = { onSetAllSourcesEnabled(true) },
                    shape = RoundedCornerShape(Radius.button),
                    contentPadding = PaddingValues(horizontal = Space.sm),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) { Text("Enable all", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                OutlinedButton(
                    onClick = { onSetAllSourcesEnabled(false) },
                    shape = RoundedCornerShape(Radius.button),
                    contentPadding = PaddingValues(horizontal = Space.sm),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) { Text("Disable all", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }

            Spacer(Modifier.height(Space.md))

            PaymentSourceGroup.entries.forEach { group ->
                val groupSources = PaymentSourceRegistry.sources.filter { src ->
                    src.group == group && (
                        searchQuery.isBlank() ||
                            src.displayName.contains(searchQuery, ignoreCase = true) ||
                            src.methodLabel.contains(searchQuery, ignoreCase = true)
                        )
                }
                if (groupSources.isNotEmpty()) {
                    Text(
                        group.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = Space.sm, bottom = Space.xs)
                    )
                    groupSources.forEachIndexed { idx, src ->
                        val isSourceEnabled = src.id !in disabledSources
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = Space.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    src.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Logs as ${src.methodLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isSourceEnabled,
                                onCheckedChange = { onSetSourceEnabled(src.id, it) }
                            )
                        }
                        if (idx < groupSources.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(Space.xxl))
    }
}

@Composable
private fun CaptureModeTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(Space.md),
            verticalArrangement = Arrangement.spacedBy(Space.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(IconSize.sm)
                )
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 2
            )
        }
    }
}
