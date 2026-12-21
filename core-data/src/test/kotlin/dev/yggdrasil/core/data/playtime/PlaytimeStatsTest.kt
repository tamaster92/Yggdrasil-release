package dev.yggdrasil.core.data.playtime

import dev.yggdrasil.core.model.SessionRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class PlaytimeStatsTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 17)
    private val now = today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun ago(days: Long) = today.minusDays(days).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private val sessions =
        listOf(
            SessionRow("a", ago(0), 3600),
            SessionRow("a", ago(3), 1800),
            SessionRow("b", ago(20), 600),
            SessionRow("b", ago(200), 900),
            SessionRow("a", ago(730), 300),
            SessionRow("gone", ago(1), 9999),
        )

    private fun info(id: String) =
        when (id) {
            "a" -> "Burnout 3" to "PlayStation 2"
            "b" -> "Crazy Taxi" to "Dreamcast"
            else -> null
        }

    private val ranges = PlaytimeStats.ranges(sessions, ::info, now, zone, Locale.ENGLISH)

    @Test
    fun weekHasSevenDaysAndTodayIsLast() {
        val week = ranges[0]
        assertEquals(7, week.barSeconds.size)
        assertEquals(3600, week.barSeconds.last())
        assertEquals(1800, week.barSeconds[3])
        assertEquals(5400, week.totalSeconds)
    }

    @Test
    fun monthGroupsFiveDayBlocks() {
        val month = ranges[1]
        assertEquals(6, month.barSeconds.size)
        assertEquals(600, month.barSeconds[1])
        assertEquals(6000, month.totalSeconds)
    }

    @Test
    fun yearIsTwelveMonthsAndLeavesOutOlderPlay() {
        val year = ranges[2]
        assertEquals(12, year.barSeconds.size)
        assertEquals(6900, year.totalSeconds)
    }

    @Test
    fun allTimeHasOneBarPerYear() {
        val all = ranges[3]
        assertEquals(listOf("2024", "2025", "2026"), all.barLabels)
        assertEquals(7200, all.totalSeconds)
    }

    @Test
    fun totalsPerSystemAndGameAreSortedAndSkipUnknownGames() {
        val month = ranges[1]
        assertEquals(listOf("PlayStation 2" to 5400, "Dreamcast" to 600), month.bySystem)
        assertEquals(listOf("Burnout 3" to 5400, "Crazy Taxi" to 600), month.byGame)
    }

    @Test
    fun noSessionsGivesEmptyRanges() {
        val empty = PlaytimeStats.ranges(emptyList(), ::info, now, zone, Locale.ENGLISH)
        assertTrue(empty.all { it.totalSeconds == 0 && it.byGame.isEmpty() })
        assertEquals(1, empty[3].barSeconds.size)
    }

    @Test
    fun lastDaysCountsOneGameOnly() {
        val days = PlaytimeStats.lastDays(sessions, "a", now, zone = zone)
        assertEquals(listOf(0, 0, 0, 1800, 0, 0, 3600), days)
    }

    @Test
    fun dayLabelsEndWithToday() {
        val labels = PlaytimeStats.dayLabels(now, zone = zone, locale = Locale.ENGLISH)
        assertEquals(7, labels.size)
        assertEquals("T", labels.last())
    }

    @Test
    fun foregroundTimeAddsEachStretchInFront() {
        val events =
            listOf(
                UsageEvent(1_000, true, "Main"),
                UsageEvent(11_000, false, "Main"),
                UsageEvent(20_000, true, "Main"),
                UsageEvent(25_000, true, "Menu"),
                UsageEvent(26_000, false, "Main"),
                UsageEvent(40_000, false, "Menu"),
            )
        val result = ForegroundTime.of(events, 60_000)
        assertEquals(30_000, result.millis)
        assertFalse(result.stillOpen)
    }

    @Test
    fun foregroundTimeRunsToTheEndWhileStillOpen() {
        val result = ForegroundTime.of(listOf(UsageEvent(5_000, true, "Main")), 15_000)
        assertEquals(10_000, result.millis)
        assertTrue(result.stillOpen)
    }
}
