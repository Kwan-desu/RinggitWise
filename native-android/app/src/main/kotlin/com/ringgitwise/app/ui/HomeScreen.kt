package com.ringgitwise.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.*
import com.ringgitwise.app.ui.theme.LocalPackLook
import com.ringgitwise.app.ui.theme.LocalSeason
import com.ringgitwise.app.ui.theme.PackCharacter
import com.ringgitwise.app.ui.theme.Warning
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Colour for budget usage: calm under 75%, amber up to 100%, red when over. */
@Composable
fun budgetColor(fraction: Float): Color = when {
    fraction > 1f -> adaptiveDangerColor()
    fraction >= 0.75f -> adaptiveWarningColor()
    // A festive or character accent can be red or gold, which would look like a warning
    LocalSeason.current != null || LocalPackLook.current != null -> adaptiveSuccessColor()
    else -> MaterialTheme.colorScheme.primary
}

@Composable
fun HomeScreen(
    month: String,
    today: String,
    monthEntries: List<Transaction>,
    monthlyBudget: Double,
    todaySpent: Double,
    bills: List<RecurringBill>,
    goals: List<SavingsGoal>,
    owedTotal: Double,
    owedCount: Int,
    capturesToReview: Int,
    hasRecoveredData: Boolean,
    availableUpdate: AppUpdateInfo?,
    onOpenUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onEditBudget: () -> Unit,
    onAdd: () -> Unit,
    onScan: () -> Unit,
    onOpenBills: () -> Unit,
    onPayBill: (RecurringBill) -> Unit,
    onOpenGoals: () -> Unit,
    onOpenGoal: (SavingsGoal) -> Unit,
    onOpenActivity: () -> Unit,
    onOpenService: (ServiceBrand) -> Unit,
    onOpenClaims: () -> Unit,
    onOpenCaptures: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenTransaction: (Transaction) -> Unit
) {
    val unpaidBills = remember(bills, today) {
        bills.filter { it.isActive && !it.isPaidThisPeriod() }.sortedBy { it.daysUntilDue() }.take(3)
    }

    val scroll = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(top = Space.sm, bottom = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        SpendingDeck(scroll, month, today, monthEntries, monthlyBudget, todaySpent, onEditBudget, onOpenService)

        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                QuickAction(Icons.Outlined.Edit, "Add", Modifier.weight(1f), onAdd)
                QuickAction(Icons.Outlined.DocumentScanner, "Scan", Modifier.weight(1f), onScan)
                QuickAction(Icons.Outlined.EventRepeat, "Bills", Modifier.weight(1f), onOpenBills)
                QuickAction(Icons.Outlined.Savings, "Goals", Modifier.weight(1f), onOpenGoals)
            }

            // Things waiting for the user
            if (hasRecoveredData) {
                NoticeCard(Icons.Outlined.WarningAmber, adaptiveWarningColor(), "Some saved data was damaged",
                    "Readable entries were kept. Open to share the original.", onOpenExport)
            }
            if (capturesToReview > 0) {
                NoticeCard(Icons.Outlined.NotificationsActive, MaterialTheme.colorScheme.primary,
                    "$capturesToReview ${if (capturesToReview == 1) "payment" else "payments"} to check", "Found in your notifications", onOpenCaptures)
            }
            if (owedCount > 0) {
                NoticeCard(Icons.Outlined.VolunteerActivism, MaterialTheme.colorScheme.primary,
                    "${formatRMExact(owedTotal)} owed to you", "$owedCount ${if (owedCount == 1) "item" else "items"} not paid back", onOpenClaims)
            }
            if (availableUpdate != null) {
                AppCard(contentPadding = PaddingValues(start = Space.lg, top = Space.sm, bottom = Space.sm, end = Space.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Version ${availableUpdate.latestVersion} is ready", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenUpdate) { Text("Update") }
                        IconButton(onClick = onDismissUpdate) { Icon(Icons.Default.Close, contentDescription = "Dismiss update") }
                    }
                }
            }

            SectionHeader("Bills", actionLabel = "All bills", onAction = onOpenBills)
            AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
                if (unpaidBills.isEmpty()) {
                    ListRow(
                        icon = Icons.Outlined.EventRepeat,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = if (bills.isEmpty()) "Add your bills" else "Everything is paid",
                        subtitle = if (bills.isEmpty()) "Get a reminder before rent, phone or Netflix is due" else null,
                        onClick = onOpenBills
                    )
                } else unpaidBills.forEach { bill ->
                    val days = bill.daysUntilDue()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = Space.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.md)
                    ) {
                        val late = days < 0
                        IconBadge(getCategoryIcon(bill.category), if (late) adaptiveDangerColor() else MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(Modifier.weight(1f)) {
                            Text(bill.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${formatRMExact(bill.amount)}, ${formatDueLabel(days).replaceFirstChar(Char::lowercase)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (late) adaptiveDangerColor() else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = { onPayBill(bill) }, shape = RoundedCornerShape(Radius.button), modifier = Modifier.heightIn(min = 48.dp)) { Text("Mark paid") }
                    }
                }
            }

            if (goals.isNotEmpty()) {
                SectionHeader("Goals", actionLabel = "All goals", onAction = onOpenGoals)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    goals.forEach { goal -> GoalMiniCard(goal) { onOpenGoal(goal) } }
                }
            }

            SectionHeader(if (month == today.take(7)) "Recent" else formatDisplayMonth(month), actionLabel = "See all", onAction = onOpenActivity)
            val recent = remember(monthEntries) { monthEntries.newestFirst().take(6) }
            if (recent.isEmpty()) {
                AppCard {
                    EmptyState(Icons.Outlined.ReceiptLong, "No entries in ${formatDisplayMonth(month)}", "Add what you spend, or scan a receipt.", actionLabel = "Add entry", onAction = onAdd)
                }
            } else {
                AppCard(contentPadding = PaddingValues(vertical = Space.sm)) {
                    recent.forEach { tx -> TransactionRow(tx, onClick = { onOpenTransaction(tx) }, dateLabel = dayHeading(tx.date, today).substringAfter(", ").removeSuffix(" " + today.take(4))) }
                }
            }
        }
    }
}

/** What was spent through one bank, eWallet, card or cash. */
data class ServiceSpend(val brand: ServiceBrand, val amount: Double, val payments: Int, val today: Double)

/** Spending split by payment method, highest first. The amounts always add up to the month's total. */
fun spendByService(entries: List<Transaction>, today: String): List<ServiceSpend> =
    entries.filter { it.countsAsSpend }.groupBy { ServiceBrands.of(it) }
        .map { (brand, txs) -> ServiceSpend(brand, txs.sumOf { it.amount }, txs.size, txs.filter { it.date == today }.sumOf { it.amount }) }
        .sortedByDescending { it.amount }

private fun payments(count: Int) = "$count ${if (count == 1) "payment" else "payments"}"

/** How far each card behind shows below the one in front of it. */
private val DeckPeek = 10.dp
private const val DECK_BEHIND = 2

/**
 * The month's total on top of a deck with one card per payment method. Swiping up tips the front
 * card back and away while the next one springs forward. Past the last card the page scrolls on.
 */
@Composable
private fun SpendingDeck(
    scroll: ScrollState,
    month: String,
    today: String,
    entries: List<Transaction>,
    budget: Double,
    todaySpent: Double,
    onEditBudget: () -> Unit,
    onOpenService: (ServiceBrand) -> Unit
) {
    val services = remember(entries, today) { spendByService(entries, today) }
    val total = services.sumOf { it.amount }
    val pager = rememberPagerState { services.size + 1 }
    val scope = rememberCoroutineScope()
    val peek = DeckPeek * minOf(services.size, DECK_BEHIND)

    // Swiping down brings the page back to the top before it turns back a card
    val pageFirst = remember(scroll, scope) {
        object : NestedScrollConnection {
            private var pulledPage = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y < 0) pulledPage = false
                if (available.y <= 0 || scroll.value == 0) return Offset.Zero
                pulledPage = true
                return Offset(0f, -scroll.dispatchRawDelta(-available.y))
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!pulledPage || available.y < 0) return Velocity.Zero
                pulledPage = false
                scope.launch { scroll.animateScrollTo(0) }
                return available
            }
        }
    }

    @Composable
    fun Card(page: Int, modifier: Modifier, barFill: () -> Float, front: Boolean) {
        if (page == 0) MonthHero(month, today, total, services.sumOf { it.payments }, budget, todaySpent, onEditBudget, modifier, barFill)
        else services.getOrNull(page - 1)?.let { service ->
            ServiceHero(service, page, month, today, total, modifier, barFill) {
                if (front) onOpenService(service.brand) else scope.launch { pager.animateScrollToPage(page) }
            }
        }
    }

    Box {
        Layout(
            contents = listOf(
                // Only measured, never shown: makes every card as tall as the tallest
                { repeat(services.size + 1) { Card(it, Modifier.fillMaxWidth(), { 1f }, front = false) } },
                {
                    VerticalPager(
                        state = pager,
                        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, bottom = peek),
                        beyondViewportPageCount = DECK_BEHIND + 1,
                        flingBehavior = PagerDefaults.flingBehavior(
                            pager, snapAnimationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                        ),
                        key = { if (it == 0) "total" else services[it - 1].brand.id },
                        modifier = Modifier.nestedScroll(pageFirst)
                    ) { page ->
                        // Below 0 the card waits in the deck, at 0 it is in front, at 1 it has left
                        fun position() = pager.currentPage - page + pager.currentPageOffsetFraction
                        val front = page == pager.currentPage
                        Box(
                            Modifier
                                .zIndex(-page.toFloat())
                                .graphicsLayer {
                                    val at = position()
                                    if (at <= 0f) {
                                        val behind = -at
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                        translationY = -behind * size.height + behind * DeckPeek.toPx()
                                        scaleX = 1f - 0.06f * behind
                                        scaleY = scaleX
                                        alpha = (DECK_BEHIND + 1 - behind).coerceIn(0f, 1f)
                                    } else if (at >= 1f) {
                                        // Gone: no tilt, as a tilted card could still catch taps meant for the front one
                                        alpha = 0f
                                    } else {
                                        val away = at
                                        transformOrigin = TransformOrigin(0.5f, 0f)
                                        translationY = at * size.height * 0.1f
                                        rotationX = 50f * away
                                        cameraDistance = 14f * density
                                        scaleX = 1f - 0.1f * away
                                        scaleY = scaleX
                                        // Solid until it has nearly left, so two cards' text never mixes
                                        alpha = ((1f - away) / 0.25f).coerceIn(0f, 1f)
                                    }
                                }
                                .then(if (front) Modifier else Modifier.clearAndSetSemantics {})
                        ) { Card(page, Modifier.fillMaxSize(), { 1f - position().absoluteValue.coerceAtMost(1f) }, front) }
                    }
                }
            )
        ) { (sizers, deck), constraints ->
            val width = constraints.maxWidth
            val cardWidth = Constraints.fixedWidth(width - (Space.lg * 2).roundToPx())
            val height = sizers.maxOf { it.measure(cardWidth).height } + peek.roundToPx()
            val placeable = deck.first().measure(Constraints.fixed(width, height))
            layout(width, height) { placeable.place(0, 0) }
        }
        if (services.isNotEmpty()) Column(
            Modifier.align(Alignment.CenterEnd).width(Space.lg).padding(bottom = peek),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            repeat(pager.pageCount) { i ->
                val here = i == pager.currentPage
                val length by animateDpAsState(if (here) 16.dp else 5.dp, label = "dot")
                Box(
                    Modifier.size(width = 5.dp, height = length).clip(CircleShape)
                        .background(if (here) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                )
            }
        }
    }
}

@Composable
private fun MonthHero(month: String, today: String, spent: Double, count: Int, budget: Double, todaySpent: Double, onEditBudget: () -> Unit, modifier: Modifier, barFill: () -> Float) {
    val season = LocalSeason.current
    val look = LocalPackLook.current
    val character = look?.characterFor(0)
    val ink = season?.heroInk ?: character?.ink ?: MaterialTheme.colorScheme.onPrimaryContainer
    // The festive and character cards are deep in colour even in light mode
    val deep = season != null || character != null
    val overColor = if (deep) Color(0xFFFFB4AB) else adaptiveDangerColor()
    val fraction = if (budget > 0) (spent / budget).toFloat() else 0f
    val left = budget - spent
    val barColor = when {
        fraction < 0.75f -> ink
        !deep -> budgetColor(fraction)
        fraction > 1f -> overColor
        else -> Warning
    }
    // Solid even over a wallpaper, or the cards behind would show through
    val backdrop = when {
        character != null -> Modifier.characterCard(character, look.imageOf(character), rememberFestiveTime(), HERO_ART_SCALE, showArt = look.showsArt(character))
        season != null -> Modifier.festiveCard(season, rememberFestiveTime())
        else -> Modifier.background(MaterialTheme.colorScheme.primaryContainer)
    }
    val artRoom = when {
        character != null -> if (look.showsArt(character)) Modifier.padding(end = CharacterArtWidth) else Modifier
        season != null -> Modifier.padding(end = FestiveArtWidth)
        else -> Modifier
    }
    HeroCard(backdrop, season?.heroAccent ?: character?.accent ?: ink, modifier) {
        if (character != null) CharacterName(character, artRoom)
        else if (season != null) Text(
            season.greeting, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = season.heroAccent,
            modifier = artRoom
        )
        HeroTitle(artRoom) { Text(if (month == "all") "Spent in total" else "Spent in ${formatDisplayMonth(month)}", style = MaterialTheme.typography.titleSmall, color = ink) }
        MoneyText(spent, MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold), color = ink)
        if (month == "all") {
            HeroLine { Text(payments(count), style = MaterialTheme.typography.titleSmall, color = ink) }
        } else {
            HeroBar(fraction, barColor, ink, barFill)
            HeroLine {
                Text(
                    if (left >= 0) "${formatRMExact(left)} left of ${formatRMWhole(budget)}" else "${formatRMExact(-left)} over ${formatRMWhole(budget)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (left < 0) overColor else ink,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onEditBudget) { Icon(Icons.Outlined.Tune, contentDescription = "Change monthly budget", tint = ink) }
            }
        }
        val thisMonth = today.take(7)
        HeroFacts(
            when {
                month == thisMonth -> {
                    val daysLeft = daysInMonth(month) - today.takeLast(2).toInt() + 1
                    listOf("Today" to formatRMExact(todaySpent), "You can spend per day" to formatRMExact((left / daysLeft).coerceAtLeast(0.0)))
                }
                month != "all" && month < thisMonth -> listOf("Average per day" to formatRMExact(spent / daysInMonth(month)))
                else -> emptyList()
            }, ink
        )
    }
}

@Composable
private fun ServiceHero(service: ServiceSpend, card: Int, month: String, today: String, total: Double, modifier: Modifier, barFill: () -> Float, onOpen: () -> Unit) {
    val look = LocalPackLook.current
    val character = look?.characterFor(card)
    val ink = character?.ink ?: service.brand.onColor
    val share = if (total > 0) (service.amount / total).toFloat() else 0f
    val percent = (share * 100).roundToInt()
    val backdrop = if (character != null) Modifier.characterCard(character, look.imageOf(character), rememberFestiveTime(), HERO_ART_SCALE, showArt = look.showsArt(character))
        else Modifier.background(service.brand.color)
    val artRoom = if (character != null && look.showsArt(character)) Modifier.padding(end = CharacterArtWidth) else Modifier
    HeroCard(backdrop, character?.accent ?: ink, modifier, onOpen) {
        if (character != null) CharacterName(character, artRoom)
        HeroTitle(artRoom) {
            ServiceMark(service.brand, size = 28.dp)
            Text(service.brand.name, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        MoneyText(service.amount, MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold), color = ink)
        if (month != "all") HeroBar(share, ink, ink, barFill)
        HeroLine {
            Text(
                "${if (percent == 0) "Under 1" else "$percent"}% of spending, ${payments(service.payments)}",
                style = MaterialTheme.typography.titleSmall, color = ink, modifier = Modifier.weight(1f)
            )
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = ink)
        }
        val average = "Average payment" to formatRMExact(service.amount / service.payments)
        HeroFacts(if (month == today.take(7)) listOf("Today" to formatRMExact(service.today), average) else if (month == "all") emptyList() else listOf(average), ink)
    }
}

/** The drawn decorations are a little smaller on Home, so they stay clear of the amount. */
private const val HERO_ART_SCALE = 0.8f

@Composable
private fun CharacterName(character: PackCharacter, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(character.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = character.accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (character.subtitle.isNotEmpty()) Text(character.subtitle, style = MaterialTheme.typography.labelMedium, color = character.ink.copy(alpha = 0.75f), maxLines = 1)
    }
}

@Composable
private fun HeroCard(backdrop: Modifier, lines: Color, modifier: Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(Radius.hero))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Show payments", onClick = onClick) else Modifier)
            .then(backdrop)
            .banknoteLines(lines.copy(alpha = 0.07f))
            .then(modifier)
            .padding(Space.xl),
        content = content
    )
}

@Composable
private fun HeroTitle(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm), content = content)
    Spacer(Modifier.height(Space.xs))
}

@Composable
private fun HeroBar(fraction: Float, color: Color, ink: Color, fill: () -> Float) {
    Spacer(Modifier.height(Space.lg))
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) * fill() },
        color = color,
        trackColor = ink.copy(alpha = 0.18f),
        gapSize = 0.dp,
        drawStopIndicator = {},
        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)
    )
}

@Composable
private fun HeroLine(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
private fun HeroFacts(facts: List<Pair<String, String>>, ink: Color) {
    if (facts.isEmpty()) return
    Spacer(Modifier.height(Space.xs))
    Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
        facts.forEach { (label, value) ->
            Column {
                Text(label, style = MaterialTheme.typography.bodySmall, color = ink)
                Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink)
            }
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(Radius.card), color = glassSurfaceColor(MaterialTheme.colorScheme.surfaceContainer), border = glassCardBorder(), modifier = modifier) {
        Column(Modifier.padding(vertical = Space.md), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(IconSize.lg))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun NoticeCard(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit) {
    AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.xs)) { ListRow(icon, tint, title, subtitle, onClick = onClick) }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.14f)) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = Space.md, vertical = Space.xs)
        )
    }
}

@Composable
fun GoalMiniCard(goal: SavingsGoal, onClick: () -> Unit) {
    val color = parseHex(goal.colorHex)
    val progress = if (goal.target > 0) (goal.saved / goal.target).toFloat() else 0f
    AppCard(onClick = onClick, modifier = Modifier.width(164.dp)) {
        ProgressRing(progress, color, size = 56.dp, stroke = 6.dp) {
            Icon(goalIcon(goal.iconKey), contentDescription = null, tint = color, modifier = Modifier.size(IconSize.md))
        }
        Spacer(Modifier.height(Space.md))
        Text(goal.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "${formatRMWhole(goal.saved)} of ${formatRMWhole(goal.target)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
