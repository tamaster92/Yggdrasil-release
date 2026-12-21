package dev.yggdrasil.core.data.playtime

import dev.yggdrasil.core.model.PlaytimeRange
import dev.yggdrasil.core.model.SessionRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Turns play sessions into the bars and totals of the Playtime screen. Pure, so it can be tested without a device. */
object PlaytimeStats {
    /** Week (7 days), Month (30 days in 6 blocks of 5), Year (12 months) and All time (one bar per year). */
    fun ranges(
        sessions: List<SessionRow>,
        info: (String) -> Pair<String, String>?,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): List<PlaytimeRange> {
        val today = day(now, zone)
        val firstYear = sessions.minOfOrNull { day(it.startedAt, zone).year }?.coerceAtMost(today.year) ?: today.year
        val specs =
            listOf(
                Spec(
                    "Week",
                    WEEK_DAYS,
                    { d -> slot(daysAgo(d, today), WEEK_DAYS, 1) },
                ) { i -> narrowDay(today.minusDays((WEEK_DAYS - 1 - i).toLong()), locale) },
                Spec("Month", MONTH_BLOCKS, { d -> slot(daysAgo(d, today), MONTH_DAYS, BLOCK_DAYS, MONTH_BLOCKS) }) { i ->
                    val start = today.minusDays((MONTH_DAYS - 1 - BLOCK_DAYS * i).toLong())
                    "${start.dayOfMonth}/${start.monthValue}"
                },
                Spec("Year", YEAR_MONTHS, { d -> monthSlot(d, today) }) { i ->
                    today.minusMonths((YEAR_MONTHS - 1 - i).toLong()).month.getDisplayName(TextStyle.NARROW, locale)
                },
                Spec(
                    "All time",
                    today.year - firstYear + 1,
                    { d -> if (d.year in firstYear..today.year) d.year - firstYear else null },
                ) { i ->
                    (firstYear + i).toString()
                },
            )
        return specs.map { build(it, sessions, info, zone) }
    }

    /** Seconds played per day over the last [days] days for one game, oldest first. */
    fun lastDays(
        sessions: List<SessionRow>,
        gameId: String,
        now: Long,
        days: Int = WEEK_DAYS,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Int> {
        val today = day(now, zone)
        val out = IntArray(days)
        for (s in sessions.filter { it.gameId == gameId }) {
            slot(daysAgo(day(s.startedAt, zone), today), days, 1)?.let { out[it] += s.seconds }
        }
        return out.toList()
    }

    /** One-letter weekday names for the last [days] days, oldest first. */
    fun dayLabels(
        now: Long,
        days: Int = WEEK_DAYS,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): List<String> {
        val today = day(now, zone)
        return List(days) { narrowDay(today.minusDays((days - 1 - it).toLong()), locale) }
    }

    private class Spec(val label: String, val bars: Int, val slotOf: (LocalDate) -> Int?, val labelOf: (Int) -> String)

    private fun build(
        spec: Spec,
        sessions: List<SessionRow>,
        info: (String) -> Pair<String, String>?,
        zone: ZoneId,
    ): PlaytimeRange {
        val bars = IntArray(spec.bars)
        val byGame = mutableMapOf<String, Int>()
        val bySystem = mutableMapOf<String, Int>()
        for (s in sessions) {
            val (title, system) = info(s.gameId) ?: Pair(null, null)
            val slot = spec.slotOf(day(s.startedAt, zone))
            if (title == null || system == null || slot == null) continue
            bars[slot] += s.seconds
            byGame.merge(title, s.seconds, Int::plus)
            bySystem.merge(system, s.seconds, Int::plus)
        }
        return PlaytimeRange(
            spec.label,
            List(spec.bars, spec.labelOf),
            bars.toList(),
            top(bySystem),
            top(byGame),
        )
    }

    private fun top(totals: Map<String, Int>) = totals.filterValues { it > 0 }.toList().sortedByDescending { it.second }.take(TOP_ROWS)

    private fun day(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    private fun daysAgo(date: LocalDate, today: LocalDate) = ChronoUnit.DAYS.between(date, today).toInt()

    /** The bar for a day [ago] days back among [total] days grouped in blocks of [size]; the newest block is last. */
    private fun slot(
        ago: Int,
        total: Int,
        size: Int,
        blocks: Int = total,
    ): Int? = if (ago !in 0 until total) null else blocks - 1 - ago / size

    private fun monthSlot(date: LocalDate, today: LocalDate): Int? {
        val ago = (today.year - date.year) * YEAR_MONTHS + today.monthValue - date.monthValue
        return if (ago in 0 until YEAR_MONTHS) YEAR_MONTHS - 1 - ago else null
    }

    private fun narrowDay(date: LocalDate, locale: Locale) = date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)

    private const val WEEK_DAYS = 7
    private const val MONTH_DAYS = 30
    private const val BLOCK_DAYS = 5
    private const val MONTH_BLOCKS = 6
    private const val YEAR_MONTHS = 12
    private const val TOP_ROWS = 30
}
