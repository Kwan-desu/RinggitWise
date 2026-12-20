package com.ringgitwise.app.ui.theme

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Knows which festival is near, as celebrated in Malaysia. Dates are yyyy-MM-dd. */
object SeasonCalendar {
    /**
     * First day of each moving festival. Hari Raya follows the moon sighting, so later years may
     * be a day off, which hardly shows as the theme starts two weeks ahead.
     */
    private val DATES = mapOf(
        Season.CHINESE_NEW_YEAR to listOf(
            "2026-02-17", "2027-02-06", "2028-01-26", "2029-02-13", "2030-02-03",
            "2031-01-23", "2032-02-11", "2033-01-31", "2034-02-19", "2035-02-08"
        ),
        Season.HARI_RAYA to listOf(
            "2026-03-21", "2027-03-10", "2028-02-27", "2029-02-15", "2030-02-05", "2031-01-25",
            "2032-01-15", "2033-01-04", "2033-12-24", "2034-12-13", "2035-12-02"
        ),
        Season.DEEPAVALI to listOf(
            "2026-11-08", "2027-10-28", "2028-10-17", "2029-11-05", "2030-10-26",
            "2031-11-14", "2032-11-02", "2033-10-22", "2034-11-10", "2035-10-30"
        )
    )

    /** The theme is on from [from] to [until], around the festival on [day]. */
    private class Festival(val season: Season, val day: Long, before: Int, after: Int) {
        val from = day - before
        val until = day + after
    }

    private val moving = DATES.flatMap { (season, dates) ->
        // Chinese New Year lasts fifteen days and Hari Raya is kept for weeks
        dates.map { Festival(season, toDay(it), before = 14, after = if (season == Season.DEEPAVALI) 2 else 14) }
    }

    private fun festivals(day: Long): List<Festival> {
        val year = fromDay(day).take(4).toInt()
        return moving + (year - 1..year).map { Festival(Season.CHRISTMAS, toDay("$it-12-25"), before = 24, after = 1) }
    }

    /** The festival to show on a date, or null for the usual look. */
    fun on(date: String): Season? = runCatching { on(toDay(date)) }.getOrNull()

    private fun on(day: Long): Season? {
        val all = festivals(day)
        // When two overlap, the one still to come goes first, through its second day
        all.filter { day in it.from..it.until && day <= it.day + 1 }.minByOrNull { it.day }?.let { return it.season }
        return all.filter { it.day <= day }.maxByOrNull { it.day }?.takeIf { day <= it.until }?.season
    }

    /** Last day of the theme shown on [date]. */
    fun lastDay(date: String): String {
        val start = toDay(date)
        val season = on(start)
        return fromDay((start..start + 400).first { on(it + 1) != season })
    }

    /** The next festival after the one on [date], and the day its theme starts. */
    fun next(date: String): Pair<Season, String>? {
        val start = toDay(date)
        val now = on(start)
        var changed = false
        for (day in start + 1..start + 400) {
            val season = on(day)
            if (season != now) changed = true
            if (changed && season != null) return season to fromDay(day)
        }
        return null
    }

    /** In a few words, what is showing on [date] or what comes next. */
    fun plan(date: String): String {
        val now = on(date)
        if (now != null) return "${now.label} until ${short(lastDay(date))}"
        return next(date)?.let { (season, from) -> "Next is ${season.label}, from ${short(from)}" } ?: "Changes by itself near each festival"
    }

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private fun short(date: String) = "${date.takeLast(2).toInt()} ${MONTHS[date.substring(5, 7).toInt() - 1]}"

    private const val DAY = 86_400_000L
    private fun format() = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply { timeZone = TimeZone.getTimeZone("UTC"); isLenient = false }
    private fun toDay(date: String): Long = Math.floorDiv(format().parse(date)!!.time, DAY)
    private fun fromDay(day: Long): String = format().format(Date(day * DAY))
}
