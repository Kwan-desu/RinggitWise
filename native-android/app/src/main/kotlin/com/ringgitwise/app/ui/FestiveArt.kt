package com.ringgitwise.app.ui

import android.os.PowerManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.ui.theme.Season
import com.ringgitwise.app.ui.theme.SeasonCalendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

// Hand-drawn decorations for the seasonal themes. Everything is decorative, so nothing here is
// announced by a screen reader.

/** Size of the box each festival's ornament is drawn in, at the top right of a card. */
private const val ART_WIDTH = 130f
private const val ART_HEIGHT = 84f

/** Room to leave beside text so it never runs under the ornament. */
val FestiveArtWidth = 118.dp

/**
 * Seconds for the decorations to move by. Stands still when the phone has animations turned off
 * or is saving battery, and whenever the app is not on screen.
 */
@Composable
fun rememberFestiveTime(moving: Boolean = true): FloatState {
    val power = LocalContext.current.getSystemService(PowerManager::class.java)
    val time = remember { mutableFloatStateOf(STILL) }
    LaunchedEffect(moving) {
        if (!moving || coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            if (power?.isPowerSaveMode == true) {
                delay(2_000)
                last = withFrameNanos { it }
                continue
            }
            // Slow drifting doesn't need every frame the screen can show
            delay(24)
            withFrameNanos { now ->
                time.floatValue = (time.floatValue + ((now - last) / 1e9f).coerceAtMost(0.1f)) % 3600f
                last = now
            }
        }
    }
    return time
}

private const val STILL = 3f

/** The deep festive background of a card, with its ornament at the top right. */
fun Modifier.festiveCard(season: Season, time: FloatState, artScale: Float = 1f): Modifier = drawBehind {
    val t = time.floatValue
    drawRect(Brush.linearGradient(listOf(season.heroTop, season.heroBottom), Offset(size.width, 0f), Offset(0f, size.height)))
    drifting(season, t, count = (size.width / density / 26f).toInt(), strength = 0.5f, colors = season.driftOnDark)
    if (season == Season.CHRISTMAS) fairyLights(t)
    val scale = density * artScale
    withTransform({
        translate(size.width - ART_WIDTH * scale, 0f)
        scale(scale, scale, Offset.Zero)
    }) {
        when (season) {
            Season.CHINESE_NEW_YEAR -> lanterns(t)
            Season.CHRISTMAS -> christmasTree(t)
            Season.HARI_RAYA -> moonAndKetupat(t)
            Season.DEEPAVALI -> kolamAndLamps(t)
        }
    }
}

/** Petals, snow or lights drifting behind a whole screen. */
@Composable
fun FestiveSky(season: Season, modifier: Modifier = Modifier) {
    val time = rememberFestiveTime()
    val colors = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) season.driftOnDark else season.driftOnLight
    Spacer(modifier.drawBehind { drifting(season, time.floatValue, count = 30, strength = 0.9f, colors = colors) })
}

// -------------------------------------------------------------
// Drifting petals, snow and lights
// -------------------------------------------------------------

private val Season.driftOnDark: List<Color>
    get() = when (this) {
        Season.CHINESE_NEW_YEAR -> listOf(Color(0xFFFFB3C1), Color(0xFFFF8FA3), Color(0xFFFFD98A))
        Season.CHRISTMAS -> listOf(Color.White, Color(0xFFDCEBFA))
        Season.HARI_RAYA -> listOf(Color(0xFFFFE08A), Color(0xFFD9F09A))
        Season.DEEPAVALI -> listOf(Color(0xFFFFB347), Color(0xFFFFD98A), Color(0xFFFF8AD8))
    }

private val Season.driftOnLight: List<Color>
    get() = when (this) {
        Season.CHINESE_NEW_YEAR -> listOf(Color(0xFFF08A9B), Color(0xFFE5677E), Color(0xFFD9A23B))
        Season.CHRISTMAS -> listOf(Color.White, Color(0xFF9FC3D6))
        Season.HARI_RAYA -> listOf(Color(0xFFD1A52C), Color(0xFF93AD3A))
        Season.DEEPAVALI -> listOf(Color(0xFFE88A1A), Color(0xFFC84FB0), Color(0xFFDDA02B))
    }

private fun fraction(value: Float): Float = value - kotlin.math.floor(value)

/** A repeatable "random" number from 0 to 1. */
private fun scatter(i: Int, salt: Int): Float = fraction(sin(i * 127.1f + salt * 311.7f) * 4375.85f)

private fun DrawScope.drifting(season: Season, t: Float, count: Int, strength: Float, colors: List<Color>) {
    // Petals and snow fall. The lights of Hari Raya and Deepavali rise.
    val falls = season == Season.CHINESE_NEW_YEAR || season == Season.CHRISTMAS
    for (i in 0 until count) {
        val depth = 0.5f + 0.5f * scatter(i, 3)
        val travelled = fraction(scatter(i, 2) + t * (0.018f + 0.03f * depth) * minOf(1f, 500f * density / size.height))
        val margin = 12.dp.toPx()
        val y = (if (falls) travelled else 1f - travelled) * (size.height + margin * 2) - margin
        val sway = sin(t * (0.4f + 0.5f * scatter(i, 4)) + i) * 14.dp.toPx() * depth
        val at = Offset(scatter(i, 1) * size.width + sway, y)
        val color = colors[i % colors.size]
        val edges = (minOf(travelled, 1f - travelled) * 8f).coerceIn(0f, 1f)
        when {
            season == Season.CHINESE_NEW_YEAR -> {
                val w = (5f + 6f * depth) * density
                // Narrowing as it turns over in the air
                val h = w * (0.35f + 0.35f * cos(t * 1.3f + i).let { it * it })
                rotate(i * 47f + t * 35f * (if (i % 2 == 0) 1 else -1), at) {
                    drawOval(color.copy(alpha = strength * depth * edges), at - Offset(w / 2, h / 2), Size(w, h))
                }
            }
            season == Season.CHRISTMAS -> drawCircle(color.copy(alpha = strength * depth * edges), (1.2f + 2.2f * depth) * density, at)
            else -> {
                val twinkle = 0.45f + 0.55f * sin(t * (1.2f + scatter(i, 5)) + i * 2f).let { it * it }
                val r = (1.1f + 1.5f * depth) * density
                drawCircle(color.copy(alpha = 0.16f * strength * twinkle * edges), r * 3.4f, at)
                drawCircle(color.copy(alpha = strength * twinkle * edges), r, at)
            }
        }
    }
}

// -------------------------------------------------------------
// Ornaments, drawn in ART_WIDTH x ART_HEIGHT units
// -------------------------------------------------------------

private val Gold = Color(0xFFFFD06B)
private val DeepGold = Color(0xFFD9962B)

private fun DrawScope.glow(color: Color, center: Offset, radius: Float) =
    drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius), radius, center)

private fun DrawScope.lanterns(t: Float) {
    drawPath(BRANCH, Color(0xFF3A1210), style = Stroke(2.6f, cap = StrokeCap.Round))
    lantern(x = 46f, cord = 13f, scale = 0.82f, swing = sin(t * 1.1f) * 4f, pulse = sin(t * 1.7f))
    lantern(x = 88f, cord = 20f, scale = 1.08f, swing = sin(t * 0.9f + 1.4f) * 3.5f, pulse = sin(t * 1.5f + 2f))
    blossom(Offset(116f, 16f), 7f, 10f)
    blossom(Offset(68f, 12f), 5.5f, 40f)
    blossom(Offset(104f, 8f), 4.5f, 70f)
    blossom(Offset(24f, 14f), 5f, 0f)
    blossom(Offset(122f, 34f), 5f, 25f)
}

private val BRANCH = Path().apply {
    moveTo(134f, 26f)
    cubicTo(112f, 12f, 92f, 8f, 66f, 11f)
    cubicTo(48f, 13f, 36f, 8f, 20f, 15f)
    moveTo(118f, 17f)
    quadraticTo(124f, 26f, 122f, 36f)
}

private fun DrawScope.blossom(center: Offset, r: Float, turn: Float) {
    repeat(5) { i ->
        val a = Math.toRadians(turn + i * 72.0)
        val petal = center + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * 0.58f)
        drawCircle(Color(0xFFFFC2CF), r * 0.52f, petal)
        drawCircle(Color(0xFFFF9DB2), r * 0.24f, center + (petal - center) * 0.7f)
    }
    drawCircle(Gold, r * 0.24f, center)
}

private fun DrawScope.lantern(x: Float, cord: Float, scale: Float, swing: Float, pulse: Float) = withTransform({
    rotate(swing, Offset(x, 6f))
    translate(x, 10f + cord * 0.3f)
    scale(scale, scale, Offset.Zero)
}) {
    drawLine(Gold, Offset(0f, -8f), Offset(0f, 8f), 1f)
    glow(Gold.copy(alpha = 0.34f + 0.08f * pulse), Offset(0f, 25f), 34f)
    val body = Rect(-19f, 11f, 19f, 39f)
    drawOval(Brush.radialGradient(listOf(Color(0xFFFF8A4C), Color(0xFFE5322D), Color(0xFFC4161C)), Offset(0f, 24f), 22f), body.topLeft, body.size)
    for (w in listOf(27f, 13f)) drawOval(Gold.copy(alpha = 0.75f), Offset(-w / 2, 11f), Size(w, 28f), style = Stroke(0.9f))
    for (y in listOf(8f, 37.5f)) drawRoundRect(Brush.verticalGradient(listOf(Gold, DeepGold), y, y + 5f), Offset(-8f, y), Size(16f, 4.6f), CornerRadius(1.6f))
    for (i in -2..2) drawLine(if (i % 2 == 0) Gold else DeepGold, Offset(i * 1.6f, 42f), Offset(i * 2.1f, 54f), 1.1f, StrokeCap.Round)
}

/** A string of bulbs along the top edge of the card, blinking in turn. */
private fun DrawScope.fairyLights(t: Float) {
    val span = 58.dp.toPx()
    val loops = (size.width / span).toInt().coerceAtLeast(1)
    val step = size.width / loops
    val wire = Path().apply {
        moveTo(0f, 0f)
        repeat(loops) { quadraticTo(step * (it + 0.5f), 18.dp.toPx(), step * (it + 1), 0f) }
    }
    drawPath(wire, Color(0xFF071A17), style = Stroke(1.4.dp.toPx()))
    val colors = listOf(Color(0xFFFF5A52), Color(0xFFFFD45E), Color(0xFF5FD98B), Color(0xFF6CC5FF))
    for (i in 0 until loops * 3) {
        val along = (i % 3 + 1) / 4f
        val at = Offset(step * (i / 3 + along), 2 * along * (1 - along) * 18.dp.toPx() + 4.dp.toPx())
        val lit = 0.55f + 0.45f * sin(t * 2.2f + i * 1.9f)
        val color = colors[i % colors.size]
        glow(color.copy(alpha = 0.5f * lit), at, 11.dp.toPx())
        drawOval(color.copy(alpha = 0.55f + 0.45f * lit), at - Offset(2.6f, 3.6f) * density, Size(5.2f, 7.6f) * density)
    }
}

private fun DrawScope.christmasTree(t: Float) {
    val x = 84f
    glow(Color(0xFFFFE08A).copy(alpha = 0.22f), Offset(x, 46f), 48f)
    drawOval(Color(0xFFEAF4FB), Offset(x - 34f, 77f), Size(68f, 11f))
    drawRect(Color(0xFF6B4226), Offset(x - 3.5f, 70f), Size(7f, 10f))
    for ((top, half, bottom) in TIERS) {
        val tier = Path().apply {
            moveTo(x, top)
            quadraticTo(x + half * 0.4f, bottom - 8f, x + half, bottom)
            quadraticTo(x, bottom + 6f, x - half, bottom)
            quadraticTo(x - half * 0.4f, bottom - 8f, x, top)
        }
        drawPath(tier, Brush.horizontalGradient(listOf(Color(0xFF3FA66B), Color(0xFF1D7045)), x - half, x + half))
        drawPath(
            Path().apply { moveTo(x - half, bottom); quadraticTo(x, bottom + 6f, x + half, bottom) },
            Color.White.copy(alpha = 0.9f), style = Stroke(2f, cap = StrokeCap.Round)
        )
    }
    BAUBLES.forEachIndexed { i, (dx, y, color) ->
        val lit = 0.5f + 0.5f * sin(t * 1.9f + i * 1.7f)
        glow(color.copy(alpha = 0.55f * lit), Offset(x + dx, y), 7f)
        drawCircle(color, 2.5f, Offset(x + dx, y))
        drawCircle(Color.White.copy(alpha = 0.7f), 0.7f, Offset(x + dx - 0.8f, y - 0.9f))
    }
    glow(Gold.copy(alpha = 0.55f + 0.25f * sin(t * 1.6f)), Offset(x, 23f), 15f)
    drawPath(star(Offset(x, 23f), 6.5f), Gold)
}

private val TIERS = listOf(Triple(47f, 30f, 72f), Triple(35f, 23f, 57f), Triple(24f, 16f, 42f))
private val BAUBLES = listOf(
    Triple(-7f, 39f, Color(0xFFFF5A52)), Triple(6f, 41f, Color(0xFFFFD45E)),
    Triple(-12f, 54f, Color(0xFF6CC5FF)), Triple(2f, 53f, Color(0xFFFF5A52)), Triple(13f, 55f, Color(0xFFFFD45E)),
    Triple(-19f, 69f, Color(0xFFFFD45E)), Triple(-5f, 67f, Color(0xFFFF5A52)), Triple(9f, 68f, Color(0xFF6CC5FF)), Triple(20f, 70f, Color(0xFFFF5A52))
)

private fun star(center: Offset, r: Float, points: Int = 5) = Path().apply {
    repeat(points * 2) { i ->
        val a = -PI / 2 + i * PI / points
        val reach = if (i % 2 == 0) r else r * 0.42f
        val p = center + Offset((cos(a) * reach).toFloat(), (sin(a) * reach).toFloat())
        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

private fun DrawScope.moonAndKetupat(t: Float) {
    val shine = 0.5f + 0.5f * sin(t * 0.8f)
    glow(Gold.copy(alpha = 0.24f + 0.10f * shine), Offset(94f, 40f), 46f)
    drawPath(CRESCENT, Brush.linearGradient(listOf(Color(0xFFFFEBB0), Gold, DeepGold), Offset(76f, 18f), Offset(104f, 64f)))
    rotate(sin(t * 0.7f) * 8f, Offset(105f, 37f)) { drawPath(star(Offset(105f, 37f), 7.5f), Color(0xFFFFEBB0)) }
    ketupat(x = 56f, y = 42f, scale = 1f, swing = sin(t * 1.05f) * 4.5f)
    ketupat(x = 24f, y = 26f, scale = 0.74f, swing = sin(t * 1.2f + 1.8f) * 5f)
}

private val CRESCENT = Path().apply {
    op(
        Path().apply { addOval(Rect(Offset(94f, 40f), 23f)) },
        Path().apply { addOval(Rect(Offset(103f, 36f), 19.5f)) },
        PathOperation.Difference
    )
}

/** Rice cake in a woven coconut leaf case, hanging by its leaf. */
private fun DrawScope.ketupat(x: Float, y: Float, scale: Float, swing: Float) = withTransform({
    rotate(swing, Offset(x, 0f))
    translate(x, y)
    scale(scale, scale, Offset.Zero)
}) {
    val leaf = Color(0xFFB9D65A)
    val pale = Color(0xFFE6EE9C)
    val shade = Color(0xFF7FA33A)
    drawLine(leaf, Offset(0f, -y / scale), Offset(0f, -15f), 1.5f)
    for ((dx, len) in listOf(-7f to 17f, 0f to 21f, 6f to 16f)) {
        drawPath(
            Path().apply {
                moveTo(-1.6f, 13f)
                quadraticTo(dx * 0.3f - 2f, 13f + len * 0.6f, dx, 13f + len)
                quadraticTo(dx * 0.5f + 2.4f, 13f + len * 0.5f, 1.6f, 13f)
            },
            if (dx == 0f) leaf else shade
        )
    }
    rotate(45f, Offset.Zero) {
        val cell = 5.6f
        for (row in 0 until 4) for (col in 0 until 4) {
            val at = Offset((col - 2) * cell, (row - 2) * cell)
            drawRoundRect(if ((row + col) % 2 == 0) pale else leaf, at, Size(cell, cell), CornerRadius(0.9f))
            // One line along each strip shows which way it runs
            if ((row + col) % 2 == 0) drawLine(shade.copy(alpha = 0.6f), at + Offset(0.8f, cell / 2), at + Offset(cell - 0.8f, cell / 2), 0.6f)
            else drawLine(shade, at + Offset(cell / 2, 0.8f), at + Offset(cell / 2, cell - 0.8f), 0.6f)
        }
        drawRoundRect(shade, Offset(-2 * cell, -2 * cell), Size(4 * cell, 4 * cell), CornerRadius(1.6f), style = Stroke(0.9f))
    }
}

private fun DrawScope.kolamAndLamps(t: Float) {
    val center = Offset(84f, 38f)
    glow(Color(0xFFFF9BDD).copy(alpha = 0.24f), center, 50f)
    rotate(t * 5f, center) {
        petals(center, 12, 23f, 34f, 4.6f, Color(0xFFFF9F45))
        petals(center, 12, 15f, 25f, 3.6f, Color(0xFFFF6FC4))
    }
    rotate(-t * 7f, center) {
        petals(center, 8, 5f, 17f, 3.4f, Color(0xFFFFD98A))
        repeat(24) { i ->
            val a = i * PI / 12
            drawCircle(Color(0xFFFFF3DC), 0.95f, center + Offset(cos(a).toFloat(), sin(a).toFloat()) * 36.5f)
        }
    }
    drawCircle(Color(0xFF45D0C0), 4.4f, center)
    drawCircle(Color(0xFFFFF3DC), 1.8f, center)
    lamp(Offset(50f, 72f), 0.85f, t)
    lamp(Offset(84f, 76f), 1.05f, t + 2.1f)
    lamp(Offset(116f, 71f), 0.8f, t + 4.4f)
}

private fun DrawScope.petals(center: Offset, count: Int, from: Float, to: Float, half: Float, color: Color) {
    val mid = (from + to) / 2
    val petal = Path().apply {
        moveTo(center.x, center.y - from)
        quadraticTo(center.x + half * 1.6f, center.y - mid, center.x, center.y - to)
        quadraticTo(center.x - half * 1.6f, center.y - mid, center.x, center.y - from)
    }
    repeat(count) { i -> rotate(i * 360f / count, center) { drawPath(petal, color.copy(alpha = 0.92f)) } }
}

/** A clay oil lamp with a flame that flickers. */
private fun DrawScope.lamp(at: Offset, scale: Float, t: Float) = withTransform({
    translate(at.x, at.y)
    scale(scale, scale, Offset.Zero)
}) {
    val flicker = 0.5f * sin(t * 7.3f) + 0.5f * sin(t * 4.1f)
    val lean = sin(t * 2.3f) * 1.2f
    val tall = 14f + 1.6f * flicker
    glow(Color(0xFFFFB347).copy(alpha = 0.55f + 0.1f * flicker), Offset(0f, -7f), 20f)
    fun flame(h: Float, w: Float) = Path().apply {
        moveTo(0f, 0f)
        cubicTo(w, -h * 0.25f, w * 0.7f, -h * 0.6f, lean, -h)
        cubicTo(-w * 0.7f, -h * 0.6f, -w, -h * 0.25f, 0f, 0f)
    }
    drawPath(flame(tall, 5.4f), Color(0xFFFF9A2E))
    drawPath(flame(tall * 0.6f, 3f), Color(0xFFFFF1B8))
    drawPath(BOWL, Brush.verticalGradient(listOf(Color(0xFFE07B3F), Color(0xFF9C3F1C)), -2f, 9f))
    drawOval(Color(0xFFFFC56B), Offset(-13f, -2.6f), Size(26f, 4.6f), style = Stroke(1.1f))
}

private val BOWL = Path().apply {
    moveTo(-13.5f, -0.4f)
    quadraticTo(-9f, 9f, 0f, 9f)
    quadraticTo(9f, 9f, 13.5f, -0.4f)
    quadraticTo(0f, 3.6f, -13.5f, -0.4f)
}

// -------------------------------------------------------------
// Settings
// -------------------------------------------------------------

/** Follows the calendar, shows nothing, or keeps one festival on. Each festival shows its own card. */
@Composable
fun SeasonSelector(setting: String, today: String, onSelect: (String) -> Unit) {
    val picked = Season.of(setting)
    val auto = setting == Season.AUTO
    val plan = remember(today) { SeasonCalendar.plan(today) }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        SeasonOption("Automatic", plan, auto) { onSelect(Season.AUTO) }
        SeasonOption("No seasonal theme", null, !auto && picked == null) { onSelect(Season.OFF) }
        Text("Or keep one on", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Space.xs))
        Season.entries.chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                pair.forEach { season -> SeasonTile(season, season == picked, Modifier.weight(1f).fillMaxHeight()) { onSelect(season.key) } }
            }
        }
    }
}

@Composable
private fun SeasonOption(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clip(shape).selectable(selected, role = Role.RadioButton, onClick = onClick)
    ) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = Space.md, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(IconSize.sm))
        }
    }
}

@Composable
private fun SeasonTile(season: Season, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val time = rememberFestiveTime(moving = selected)
    Surface(
        shape = shape,
        color = season.heroTop,
        contentColor = season.heroInk,
        border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.clip(shape).selectable(selected, role = Role.RadioButton, onClick = onClick)
    ) {
        Row(
            Modifier.festiveCard(season, time, artScale = 0.92f).heightIn(min = 124.dp).padding(Space.md),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(Space.xs)
        ) {
            // Starts below the ornament, however large the text is
            Text(season.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(top = 72.dp))
            if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = season.heroAccent, modifier = Modifier.size(IconSize.md))
        }
    }
}
