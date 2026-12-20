package com.ringgitwise.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ringgitwise.app.data.Backups
import com.ringgitwise.app.ui.theme.AppThemeMode
import com.ringgitwise.app.ui.theme.Season
import com.ringgitwise.app.ui.theme.SeasonCalendar
import com.ringgitwise.app.ui.theme.Warning
import com.ringgitwise.app.ui.theme.colorSchemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private val problems = mutableListOf<String>()
    private fun check(what: String, text: Color, on: Color, least: Float = 4.5f) {
        val found = contrast(text, on)
        if (found < least) problems += "$what is $found, needs $least"
    }

    @Test
    fun `text stays readable in every seasonal theme`() {
        for (season in Season.entries) for (mode in AppThemeMode.entries) {
            val c = colorSchemeFor(mode, season)
            val name = "$season $mode"
            check("$name button", c.onPrimary, c.primary)
            check("$name container", c.onPrimaryContainer, c.primaryContainer)
            check("$name selected icon", c.primary, c.primaryContainer, 3f)
            check("$name chip", c.onSecondaryContainer, c.secondaryContainer)
            for ((place, surface) in listOf("page" to c.background, "card" to c.surfaceContainer, "high card" to c.surfaceContainerHigh)) {
                check("$name text on $place", c.onSurface, surface, 7f)
                check("$name quiet text on $place", c.onSurfaceVariant, surface)
                check("$name accent on $place", c.primary, surface)
            }
        }
        for (season in Season.entries) for (stop in listOf(season.heroTop, season.heroBottom)) {
            check("$season card text", season.heroInk, stop, 7f)
            check("$season greeting", season.heroAccent, stop)
            check("$season over budget", Color(0xFFFFB4AB), stop)
            check("$season budget warning", Warning, stop, 3f)
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `no season keeps the usual colours`() {
        assertEquals(Color(0xFF62D3C4), colorSchemeFor(AppThemeMode.DARK, null).primary)
        Season.entries.forEach { assertEquals(Color.Black, colorSchemeFor(AppThemeMode.DARK, it).background) }
    }

    @Test
    fun `saved choice is found again and unknown ones are ignored`() {
        Season.entries.forEach { assertEquals(it, Season.of(it.key)) }
        listOf(null, "", Season.OFF, "easter").forEach { assertNull(Season.of(it)) }
    }

    @Test
    fun `backup carries the seasonal theme and older ones still open`() {
        val entry = """"transactions":[{"id":"a","title":"Teh","amount":2.0,"category":"Food","date":"2026-12-20","method":"Cash"}]"""
        assertEquals("christmas", Backups.parse("""{$entry,"seasonalTheme":"christmas"}""").getOrThrow().seasonalTheme)
        assertNull(Backups.parse("{$entry}").getOrThrow().seasonalTheme)
    }

    @Test
    fun `automatic follows the calendar`() {
        val expected = mapOf(
            "2026-11-30" to null, "2026-12-01" to Season.CHRISTMAS, "2026-12-20" to Season.CHRISTMAS, "2026-12-26" to Season.CHRISTMAS,
            "2026-12-27" to null, "2027-01-22" to null, "2027-01-23" to Season.CHINESE_NEW_YEAR, "2027-02-20" to Season.CHINESE_NEW_YEAR,
            "2027-02-21" to null, "2027-02-24" to Season.HARI_RAYA, "2027-03-24" to Season.HARI_RAYA, "2027-07-01" to null,
            "2027-10-28" to Season.DEEPAVALI, "2027-10-31" to null,
            // Two festivals close together take turns
            "2029-02-14" to Season.CHINESE_NEW_YEAR, "2029-02-15" to Season.HARI_RAYA, "2029-02-20" to Season.HARI_RAYA,
            "2033-12-24" to Season.HARI_RAYA, "2033-12-26" to Season.CHRISTMAS, "2033-12-27" to null,
            // Dates that can't be read change nothing
            "" to null, "all" to null
        )
        expected.forEach { (date, season) -> assertEquals(date, season, SeasonCalendar.on(date)) }
    }

    @Test
    fun `every festival gets its own day each year`() {
        for (year in 2027..2035) {
            val shown = (1..12).flatMap { m -> (1..28).map { SeasonCalendar.on("%d-%02d-%02d".format(year, m, it)) } }
            Season.entries.forEach { assertTrue("$it in $year", it in shown) }
        }
    }

    @Test
    fun `settings say what is on and what comes next`() {
        assertEquals("Christmas until 26 Dec", SeasonCalendar.plan("2026-12-20"))
        assertEquals("Next is Chinese New Year, from 23 Jan", SeasonCalendar.plan("2026-12-27"))
        assertEquals("Chinese New Year until 14 Feb", SeasonCalendar.plan("2029-02-10"))
        assertEquals("Next is Christmas, from 1 Dec", SeasonCalendar.plan("2040-06-01"))
    }

    @Test
    fun `setting decides what shows`() {
        assertEquals(Season.CHRISTMAS, Season.showing(Season.AUTO, "2026-12-20"))
        assertNull(Season.showing(Season.OFF, "2026-12-20"))
        assertEquals(Season.DEEPAVALI, Season.showing("deepavali", "2026-12-20"))
        // Moving on from 1.4.0
        assertEquals(Season.AUTO, Season.startingSetting(null, null))
        assertEquals(Season.AUTO, Season.startingSetting(null, "christmas"))
        assertEquals(Season.OFF, Season.startingSetting(null, Season.OFF))
        assertEquals("deepavali", Season.startingSetting("deepavali", Season.OFF))
    }
}
