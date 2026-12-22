package com.ringgitwise.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** The colours a festival lends to one brightness of the app. */
class SeasonAccent(
    val primary: Color,
    val onPrimary: Color,
    val container: Color,
    val onContainer: Color,
    /** Washed lightly over the neutral surfaces. */
    val tint: Color
)

/** A festive look chosen in Settings. It colours whichever of dark, light or grey is in use. */
enum class Season(
    val key: String,
    val label: String,
    val greeting: String,
    /** The Home card keeps these deep colours in every mode, so its artwork always glows. */
    val heroTop: Color,
    val heroBottom: Color,
    val heroAccent: Color,
    private val dark: SeasonAccent,
    private val light: SeasonAccent
) {
    CHINESE_NEW_YEAR(
        "chinese_new_year", "Chinese New Year", "Gong Xi Fa Cai",
        heroTop = Color(0xFF8F1218), heroBottom = Color(0xFF5E0A10), heroAccent = Color(0xFFFFD98A),
        dark = SeasonAccent(Color(0xFFF7CB6B), Color(0xFF2E1F00), Color(0xFF5A1114), Color(0xFFFFDDB8), Color(0xFFB3261E)),
        light = SeasonAccent(Color(0xFFA3161C), Color.White, Color(0xFFFFDFD6), Color(0xFF4A0608), Color(0xFFE8A05C))
    ),
    CHRISTMAS(
        "christmas", "Christmas", "Merry Christmas",
        heroTop = Color(0xFF12304A), heroBottom = Color(0xFF0E4232), heroAccent = Color(0xFFFFE08A),
        dark = SeasonAccent(Color(0xFF86DBA8), Color(0xFF00210F), Color(0xFF12402A), Color(0xFFC6F5D6), Color(0xFF2E7D6B)),
        light = SeasonAccent(Color(0xFF1B673C), Color.White, Color(0xFFCDEBD6), Color(0xFF00210F), Color(0xFF7FB8C9))
    ),
    HARI_RAYA(
        "hari_raya", "Hari Raya", "Selamat Hari Raya",
        heroTop = Color(0xFF0B5A37), heroBottom = Color(0xFF063B2B), heroAccent = Color(0xFFF6DC8C),
        dark = SeasonAccent(Color(0xFFC3DC7A), Color(0xFF1C2600), Color(0xFF2F3F10), Color(0xFFE4F3B8), Color(0xFF5E8C31)),
        light = SeasonAccent(Color(0xFF4A6300), Color.White, Color(0xFFE2EDB8), Color(0xFF182000), Color(0xFFBFC46A))
    ),
    DEEPAVALI(
        "deepavali", "Deepavali", "Happy Deepavali",
        heroTop = Color(0xFF551463), heroBottom = Color(0xFF2F0E4D), heroAccent = Color(0xFFFFCB7A),
        dark = SeasonAccent(Color(0xFFF3A9E4), Color(0xFF380036), Color(0xFF521552), Color(0xFFFFD7F5), Color(0xFF8E3FA8)),
        light = SeasonAccent(Color(0xFF8A2A85), Color.White, Color(0xFFFFD9F5), Color(0xFF380036), Color(0xFFE39AC8))
    );

    val heroInk: Color get() = Color(0xFFFFF8EC)

    fun applyTo(base: ColorScheme, isDark: Boolean): ColorScheme = base.withAccent(if (isDark) dark else light, isDark)

    companion object {
        const val OFF = "off"
        /** Follows the calendar. */
        const val AUTO = "auto"

        /** What to show on a date for a saved setting. */
        fun showing(setting: String, today: String): Season? = if (setting == AUTO) SeasonCalendar.on(today) else of(setting)

        /**
         * Version 1.4.0 only had themes picked by hand. Those now follow the calendar, but someone
         * who turned them off keeps them off.
         */
        fun startingSetting(saved: String?, before: String?): String = saved ?: if (before == OFF) OFF else AUTO

        /** The theme picked by hand, or null. */
        fun of(key: String?): Season? = entries.find { it.key == key }
    }
}

/** Lends an accent to a scheme, washing its neutral surfaces lightly with the accent's tint. */
internal fun ColorScheme.withAccent(accent: SeasonAccent, isDark: Boolean): ColorScheme {
    val base = this
    val wash = if (isDark) 0.09f else 0.11f
    fun Color.washed(amount: Float = wash) = lerp(this, accent.tint, amount)
    // Dark keeps its true black background, only the cards on it take on colour
    val page = if (isDark) 0f else wash
    return base.copy(
        primary = accent.primary,
        onPrimary = accent.onPrimary,
        primaryContainer = accent.container,
        onPrimaryContainer = accent.onContainer,
        secondaryContainer = base.secondaryContainer.washed(wash * 2),
        background = base.background.washed(page),
        surface = base.surface.washed(page),
        surfaceVariant = base.surfaceVariant.washed(),
        surfaceContainerLowest = base.surfaceContainerLowest.washed(wash / 3),
        surfaceContainerLow = base.surfaceContainerLow.washed(wash / 3),
        surfaceContainer = base.surfaceContainer.washed(if (isDark) wash else wash / 4),
        surfaceContainerHigh = base.surfaceContainerHigh.washed(if (isDark) wash else wash / 4),
        surfaceContainerHighest = base.surfaceContainerHighest.washed(),
        surfaceBright = base.surfaceBright.washed(),
        surfaceDim = base.surfaceDim.washed(),
        outlineVariant = base.outlineVariant.washed(wash * 2)
    )
}

/** The festive look in use, or null. */
val LocalSeason = staticCompositionLocalOf<Season?> { null }
