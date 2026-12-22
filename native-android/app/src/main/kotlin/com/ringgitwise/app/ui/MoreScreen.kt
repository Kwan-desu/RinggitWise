package com.ringgitwise.app.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.*
import com.ringgitwise.app.widget.SpendWidgetProvider

@Composable
fun MoreScreen(
    avatar: Bitmap?,
    bills: List<RecurringBill>,
    goals: List<SavingsGoal>,
    customCategoryCount: Int,
    limits: List<BudgetUse>,
    owed: List<Transaction>,
    captureOn: Boolean,
    capturesToReview: Int,
    themeMode: String,
    onSetThemeMode: (String) -> Unit,
    onOpenBills: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenClaims: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenScan: () -> Unit,
    onOpenCapture: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val active = bills.filter { it.isActive }
    val tint = MaterialTheme.colorScheme.primary

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(top = Space.sm, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        AppCard(onClick = onOpenSettings) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                Avatar(avatar, 56.dp)
                Column(Modifier.weight(1f)) {
                    Text("Settings", style = MaterialTheme.typography.titleLarge)
                    Text("Photo, budget, wallpaper, Gemini, updates", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionHeader("Plan")
        AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
            ListRow(Icons.Outlined.EventRepeat, tint, "Bills",
                if (active.isEmpty()) "Rent, phone, subscriptions" else "${active.size} bills, ${formatRMExact(active.sumOf { it.monthlyEquivalent() })} a month", onClick = onOpenBills)
            ListRow(Icons.Outlined.Speed, tint, "Category limits", limits.count { it.level > 0 }.let { close ->
                when {
                    limits.isEmpty() -> "Set a monthly limit, such as for food"
                    close > 0 -> "$close of ${limits.size} close to or over the limit"
                    else -> "${limits.size} set, all on track"
                }
            }, onClick = onOpenBudgets)
            ListRow(Icons.Outlined.Savings, tint, "Savings goals",
                if (goals.isEmpty()) "Save towards something" else "${formatRMExact(goals.sumOf { it.saved })} saved", onClick = onOpenGoals)
            ListRow(Icons.Outlined.VolunteerActivism, tint, "Owed to me",
                if (owed.isEmpty()) "Nobody owes you" else "${formatRMExact(owed.sumOf { it.amount })} from ${owed.size} ${if (owed.size == 1) "item" else "items"}", onClick = onOpenClaims)
            ListRow(Icons.Outlined.Category, tint, "Categories",
                if (customCategoryCount == 0) "Make your own" else "$customCategoryCount of your own", onClick = onOpenCategories)
        }

        SectionHeader("Add entries faster")
        AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
            ListRow(Icons.Outlined.NotificationsActive, tint, "Payment notifications", when {
                capturesToReview > 0 -> "$capturesToReview to check"
                captureOn -> "On"
                else -> "Read payments from your bank and eWallet alerts"
            }, onClick = onOpenCapture)
            ListRow(Icons.Outlined.DocumentScanner, tint, "Scan or import", "Receipts, statements and pasted text", onClick = onOpenScan)
            ListRow(Icons.Outlined.Widgets, tint, "Home screen widget", "Today's spending at a glance", onClick = {
                val manager = AppWidgetManager.getInstance(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
                    manager.requestPinAppWidget(ComponentName(context, SpendWidgetProvider::class.java), null, null)
                } else {
                    Toast.makeText(context, "Press and hold your home screen, then choose Widgets", Toast.LENGTH_LONG).show()
                }
            })
        }

        SectionHeader("Your data")
        AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
            ListRow(Icons.Outlined.IosShare, tint, "Export and backup", "PDF, CSV, or a full backup", onClick = onOpenExport)
        }

        SectionHeader("Appearance")
        ThemeModeSelector(themeMode, onSetThemeMode)
    }
}

@Composable
fun Avatar(photo: Bitmap?, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo.asImageBitmap(), contentDescription = "Profile photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text("RM", fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

private data class ThemeChoice(
    val key: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val swatch: Color,
    val swatchBorder: Color
)

/** Shared 2x2 selector for Dark, Light, Light Grey, and System themes. */
@Composable
fun ThemeModeSelector(
    themeMode: String,
    onSelect: (String) -> Unit
) {
    val choices = listOf(
        ThemeChoice("dark", "Dark", "True black", Icons.Outlined.DarkMode, Color(0xFF09090B), Color(0xFF3F3F46)),
        ThemeChoice("light", "Light", "White cards", Icons.Outlined.LightMode, Color(0xFFFFFFFF), Color(0xFFD4D4D8)),
        ThemeChoice("light_grey", "Grey", "Softer", Icons.Outlined.Contrast, Color(0xFFDADCE2), Color(0xFF9CA3AF)),
        ThemeChoice("system", "System", "Follow phone", Icons.Outlined.SettingsBrightness, Color(0xFF71717A), Color(0xFF52525B))
    )

    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        choices.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.sm)
            ) {
                rowItems.forEach { item ->
                    val selected = themeMode == item.key
                    Surface(
                        onClick = { onSelect(item.key) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Space.md, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.sm)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(item.swatch)
                            ) {
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(1.dp, item.swatchBorder)
                                ) {}
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    item.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selected) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
