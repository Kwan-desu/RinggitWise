package com.ringgitwise.app.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.ui.theme.Motif
import com.ringgitwise.app.ui.theme.PackCharacter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Cards and backgrounds for theme packs. Everything here is decorative, so nothing is announced
// by a screen reader.

/** Size of the box a character's decoration is drawn in, at the top right of a card. */
private const val ART_WIDTH = 140f
private const val ART_HEIGHT = 120f

/** Room to leave beside text so it never runs under the decoration. */
val CharacterArtWidth = 112.dp

/**
 * A character's card background: their colours, their picture on the right if one was added
 * (or their drawn decoration if not), and sparks drifting across. [tile] fills the whole card
 * with the picture, for small upright cards. A picture still loading shows neither.
 */
fun Modifier.characterCard(
    character: PackCharacter,
    image: ImageBitmap?,
    time: FloatState,
    artScale: Float = 1f,
    tile: Boolean = false,
    showArt: Boolean = image == null
): Modifier = drawBehind {
    val t = time.floatValue
    val scale = density * artScale
    drawRect(Brush.linearGradient(listOf(character.deep, character.deeper), Offset(size.width, 0f), Offset(0f, size.height)))
    val glowAt = Offset(size.width - ART_WIDTH * scale * 0.42f, ART_HEIGHT * scale * 0.45f)
    glow(character.accent.copy(alpha = 0.3f), glowAt, 170f * scale)
    if (image != null) portrait(image, character, tile)
    sparks(character, t, count = (size.width / density / 24f).toInt().coerceAtLeast(5), strength = if (image != null) 0.5f else 0.65f, colors = character.sparkColors)
    if (showArt) withTransform({
        translate(size.width - ART_WIDTH * scale, 0f)
        scale(scale, scale, Offset.Zero)
    }) { motif(character, t) }
}

/** Sparks of the lead character drifting behind a whole screen. */
@Composable
fun CharacterSky(character: PackCharacter, modifier: Modifier = Modifier) {
    val time = rememberFestiveTime()
    val onDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = if (onDark) character.sparkColors else listOf(character.deep, lerp(character.deep, character.accent, 0.4f))
    Spacer(modifier.drawBehind { sparks(character, time.floatValue, count = 28, strength = 0.85f, colors = colors) })
}

private val PackCharacter.sparkColors: List<Color>
    get() = when (motif) {
        Motif.EMBERS -> listOf(accent, Color(0xFFFF8A3D), Color(0xFFFFE3A3))
        Motif.CAMELLIA -> listOf(accent, Color(0xFFC8173F), Color(0xFFFFB3C0))
        else -> listOf(accent, lerp(accent, Color.White, 0.6f))
    }

/** The picture, kept to the right with its top showing, fading into the card where the text is. */
private fun DrawScope.portrait(image: ImageBitmap, character: PackCharacter, tile: Boolean) {
    val w = size.width
    val h = size.height
    val scale = maxOf(h / image.height, w * (if (tile) 1f else 0.62f) / image.width)
    val dstW = image.width * scale
    val dstH = image.height * scale
    val x = if (dstW >= w) (w - dstW) / 2f else w - dstW
    // Drawn on its own layer so its edges can fade away to show the card behind
    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint())
    drawImage(
        image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(x.roundToInt(), 0),
        dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
        filterQuality = FilterQuality.Medium
    )
    val left = x.coerceAtLeast(0f)
    if (!tile) drawRect(
        Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, startX = left, endX = left + (w - left) * 0.55f),
        blendMode = BlendMode.DstIn
    )
    drawRect(Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Black.copy(alpha = if (tile) 0.35f else 0.15f)), blendMode = BlendMode.DstIn)
    drawContext.canvas.restore()
    // Keeps the text readable wherever the picture reaches it
    val shade = character.deeper
    if (!tile) drawRect(Brush.horizontalGradient(0f to shade.copy(alpha = 0.55f), 0.6f to Color.Transparent))
    drawRect(Brush.verticalGradient(0.5f to Color.Transparent, 1f to shade.copy(alpha = if (tile) 0.75f else 0.4f)))
}

private fun frac(value: Float): Float = value - kotlin.math.floor(value)

/** A repeatable "random" number from 0 to 1. */
private fun noise(i: Int, salt: Int): Float = frac(sin(i * 127.1f + salt * 311.7f) * 4375.85f)

private fun DrawScope.sparks(character: PackCharacter, t: Float, count: Int, strength: Float, colors: List<Color>) {
    // Petals and ice fall. Embers, motes and starlight rise.
    val falls = character.motif == Motif.CAMELLIA || character.motif == Motif.CRYSTALS
    for (i in 0 until count) {
        val depth = 0.5f + 0.5f * noise(i, 3)
        val travelled = frac(noise(i, 2) + t * (0.014f + 0.026f * depth) * minOf(1f, 500f * density / size.height))
        val margin = 12.dp.toPx()
        val y = (if (falls) travelled else 1f - travelled) * (size.height + margin * 2) - margin
        val sway = sin(t * (0.4f + 0.5f * noise(i, 4)) + i) * 12.dp.toPx() * depth
        val at = Offset(noise(i, 1) * size.width + sway, y)
        val color = colors[i % colors.size]
        val edges = (minOf(travelled, 1f - travelled) * 8f).coerceIn(0f, 1f)
        val twinkle = 0.45f + 0.55f * sin(t * (1.1f + noise(i, 5)) + i * 2f).let { it * it }
        when (character.motif) {
            Motif.CAMELLIA -> {
                val w = (5f + 6f * depth) * density
                val h = w * (0.4f + 0.35f * cos(t * 1.2f + i).let { it * it })
                rotate(i * 47f + t * 30f * (if (i % 2 == 0) 1 else -1), at) {
                    drawOval(color.copy(alpha = strength * depth * edges), at - Offset(w / 2, h / 2), Size(w, h))
                }
            }
            Motif.CRYSTALS, Motif.BUTTERFLIES -> {
                val r = (2.4f + 3f * depth) * density
                drawPath(star4(at, r, r * 0.28f), color.copy(alpha = strength * twinkle * edges))
            }
            else -> {
                val r = (1.1f + 1.5f * depth) * density
                val shine = strength * twinkle * edges
                glow(color.copy(alpha = 0.35f * shine), at, r * 4f)
                drawCircle(color.copy(alpha = shine), r, at)
            }
        }
    }
}

// -------------------------------------------------------------
// Decorations, drawn in ART_WIDTH x ART_HEIGHT units
// -------------------------------------------------------------

private fun DrawScope.glow(color: Color, center: Offset, radius: Float) =
    drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius), radius, center)

private fun polar(angle: Float, r: Float) = Offset(cos(angle) * r, sin(angle) * r)

/** A four-pointed sparkle. */
private fun star4(center: Offset, outer: Float, inner: Float) = Path().apply {
    for (i in 0 until 8) {
        val r = if (i % 2 == 0) outer else inner
        val p = center + polar((i * PI / 4 - PI / 2).toFloat(), r)
        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

private fun DrawScope.motif(character: PackCharacter, t: Float) {
    val accent = character.accent
    when (character.motif) {
        Motif.HALO -> halo(t, accent)
        Motif.EMBERS -> flames(t, accent)
        Motif.CAMELLIA -> camellia(t, accent)
        Motif.BUTTERFLIES -> butterflies(t, accent)
        Motif.CRYSTALS -> snowflake(t, accent)
        Motif.LIGHTNING -> lightning(t, accent)
    }
}

/** A slowly turning ring of light with three orbs going round it. */
private fun DrawScope.halo(t: Float, accent: Color) {
    val c = Offset(78f, 58f)
    glow(accent.copy(alpha = 0.45f), c, 52f)
    drawCircle(accent.copy(alpha = 0.92f), 36f, c, style = Stroke(2.2f))
    drawCircle(accent.copy(alpha = 0.4f), 27f, c, style = Stroke(1f))
    rotate(t * 8f, c) {
        for (i in 0 until 16) {
            val a = (i * PI * 2 / 16).toFloat()
            val long = i % 2 == 0
            drawLine(
                accent.copy(alpha = if (long) 0.85f else 0.45f), c + polar(a, 41f), c + polar(a, if (long) 54f else 47f),
                strokeWidth = if (long) 2f else 1.2f, cap = StrokeCap.Round
            )
        }
    }
    for (i in 0 until 3) {
        val p = c + polar(t * 0.5f + i * 2.094f, 36f)
        glow(accent, p, 7f)
        drawCircle(Color.White, 1.8f, p)
    }
    glow(Color.White.copy(alpha = 0.5f), c, 16f)
    drawPath(star4(c, 13f, 3.2f), accent)
}

/** Three flickering flames. */
private fun DrawScope.flames(t: Float, accent: Color) {
    glow(Color(0xFFFF8A3D).copy(alpha = 0.5f), Offset(84f, 96f), 46f)
    for (i in listOf(0, 2, 1)) {
        val middle = i == 1
        val x = 60f + i * 24f
        val base = 106f
        val h = (if (middle) 70f else 50f) + 6f * sin(t * 3.1f + i * 1.7f)
        val w = if (middle) 17f else 13f
        val sway = 5f * sin(t * 2.2f + i)
        fun flame(width: Float, height: Float) = Path().apply {
            moveTo(x, base)
            cubicTo(x - width, base - height * 0.3f, x - width * 0.35f + sway, base - height * 0.72f, x + sway, base - height)
            cubicTo(x + width * 0.35f + sway, base - height * 0.72f, x + width, base - height * 0.3f, x, base)
            close()
        }
        drawPath(flame(w, h), Brush.verticalGradient(listOf(Color(0xFFFFE6A8), accent, Color(0xFFE2452B)), startY = base - h, endY = base))
        drawPath(flame(w * 0.45f, h * 0.55f), Color(0xFFFFF4D6).copy(alpha = 0.85f))
    }
}

/** A camellia flower with two dark leaves, turning very slowly. */
private fun DrawScope.camellia(t: Float, accent: Color) {
    val c = Offset(80f, 56f)
    glow(accent.copy(alpha = 0.35f), c, 56f)
    for (turn in listOf(-28f, 152f)) rotate(turn, c) {
        drawOval(Color(0xFF1F3A2A), c + Offset(18f, -8f), Size(40f, 16f))
        drawLine(Color(0xFF3D6B4E), c + Offset(20f, 0f), c + Offset(56f, 0f), 1f)
    }
    rotate(t * 4f, c) {
        for (i in 0 until 5) rotate(i * 72f, c) {
            drawOval(Brush.verticalGradient(listOf(accent, Color(0xFFA0122F)), startY = c.y - 34f, endY = c.y), c + Offset(-13f, -34f), Size(26f, 34f))
        }
        for (i in 0 until 5) rotate(i * 72f + 36f, c) {
            drawOval(Brush.verticalGradient(listOf(Color(0xFFE23A5A), Color(0xFF7A0C24)), startY = c.y - 22f, endY = c.y), c + Offset(-9f, -22f), Size(18f, 22f))
        }
    }
    drawCircle(Color(0xFFFFD27A), 5f, c)
    for (i in 0 until 8) drawCircle(Color(0xFFFFE3A3), 1.4f, c + polar(i * 0.785f + 0.3f, 8.5f))
}

/** Two butterflies flapping beside a small constellation. */
private fun DrawScope.butterflies(t: Float, accent: Color) {
    val stars = listOf(Offset(26f, 24f), Offset(54f, 12f), Offset(86f, 22f), Offset(122f, 10f), Offset(112f, 48f))
    stars.zipWithNext().forEach { (a, b) -> drawLine(accent.copy(alpha = 0.35f), a, b, 1f) }
    stars.forEachIndexed { i, p ->
        val twinkle = 0.55f + 0.45f * sin(t * 1.7f + i * 1.3f)
        glow(accent.copy(alpha = 0.5f * twinkle), p, 7f)
        drawCircle(Color.White.copy(alpha = twinkle), 1.6f, p)
    }
    butterfly(Offset(72f, 70f), 1f, t, accent)
    butterfly(Offset(116f, 96f), 0.62f, t + 1.3f, accent)
}

private fun DrawScope.butterfly(at: Offset, size: Float, t: Float, accent: Color) {
    val flap = 0.3f + 0.7f * abs(cos(t * 2.4f))
    val bob = 3f * sin(t * 1.2f)
    glow(accent.copy(alpha = 0.4f), at, 30f * size)
    withTransform({
        translate(at.x, at.y + bob)
        scale(size * flap, size, Offset.Zero)
    }) {
        val wing = Brush.radialGradient(listOf(Color.White, accent, accent.copy(alpha = 0.5f)), Offset.Zero, 26f)
        drawOval(wing, Offset(-25f, -22f), Size(24f, 22f))
        drawOval(wing, Offset(1f, -22f), Size(24f, 22f))
        drawOval(wing, Offset(-17f, -2f), Size(16f, 15f))
        drawOval(wing, Offset(1f, -2f), Size(16f, 15f))
    }
    drawLine(Color.White, at + Offset(0f, bob - 12f * size), at + Offset(0f, bob + 10f * size), 2f * size, StrokeCap.Round)
}

/** A turning ice crystal and a cut gem. */
private fun DrawScope.snowflake(t: Float, accent: Color) {
    val c = Offset(84f, 52f)
    glow(accent.copy(alpha = 0.4f), c, 50f)
    rotate(t * 5f, c) {
        for (i in 0 until 6) rotate(i * 60f, c) {
            drawLine(accent, c, c + Offset(0f, -38f), 2.2f, StrokeCap.Round)
            for ((along, reach) in listOf(16f to 9f, 27f to 6f)) {
                drawLine(accent.copy(alpha = 0.85f), c + Offset(0f, -along), c + Offset(-reach, -along - reach), 1.5f, StrokeCap.Round)
                drawLine(accent.copy(alpha = 0.85f), c + Offset(0f, -along), c + Offset(reach, -along - reach), 1.5f, StrokeCap.Round)
            }
        }
    }
    drawCircle(Color.White, 3f, c)
    val gem = Offset(34f, 86f)
    val outline = Path().apply {
        moveTo(gem.x, gem.y - 16f); lineTo(gem.x + 11f, gem.y - 5f); lineTo(gem.x, gem.y + 16f); lineTo(gem.x - 11f, gem.y - 5f); close()
    }
    drawPath(outline, Brush.linearGradient(listOf(Color.White, accent, accent.copy(alpha = 0.4f)), gem - Offset(10f, 16f), gem + Offset(10f, 16f)))
    drawLine(Color.White.copy(alpha = 0.7f), gem + Offset(-11f, -5f), gem + Offset(11f, -5f), 1f)
    drawLine(Color.White.copy(alpha = 0.5f), gem + Offset(0f, -16f), gem + Offset(0f, 16f), 1f)
    val glint = 0.5f + 0.5f * sin(t * 2f)
    drawPath(star4(gem + Offset(7f, -12f), 6f * glint + 2f, 1.2f), Color.White)
}

/** A flickering bolt hanging between puppet strings. */
private fun DrawScope.lightning(t: Float, accent: Color) {
    for (i in 0 until 3) {
        val x = 44f + i * 30f
        val end = Offset(x + 3f * sin(t * 1.4f + i), 30f + (i % 2) * 22f)
        drawLine(accent.copy(alpha = 0.35f), Offset(x, 0f), end, 1f)
        drawPath(star4(end, 4f, 1.6f), accent.copy(alpha = 0.8f))
    }
    val flicker = 0.6f + 0.4f * sin(t * 9f).let { it * it } * (0.6f + 0.4f * sin(t * 2.3f))
    val bolt = Path().apply {
        moveTo(112f, 6f); lineTo(86f, 54f); lineTo(101f, 54f); lineTo(78f, 112f)
        lineTo(120f, 44f); lineTo(105f, 44f); lineTo(126f, 6f); close()
    }
    glow(accent.copy(alpha = 0.55f * flicker), Offset(102f, 58f), 52f)
    drawPath(bolt, Brush.verticalGradient(listOf(Color.White, accent), startY = 6f, endY = 112f), alpha = flicker)
    drawPath(bolt, Color.White.copy(alpha = 0.8f * flicker), style = Stroke(1f))
}
