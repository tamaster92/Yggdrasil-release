package dev.yggdrasil.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GameLabelsTest {
    private fun game(minutes: Int = 0, unlocked: Int = 0, total: Int = 0) =
        Game(
            "g", "G", "snes", "", 2000, "", "", 0f, minutes, null, false, false, unlocked, total,
            CoverPalette(0L, 0L, 0L, 0L, 0L, 0L, 0),
        )

    @Test
    fun aGameWithNoAchievementsSaysSo() {
        assertEquals("No achievements", game().achievementsLine)
    }

    @Test
    fun achievementsShowEarnedOverTotal() {
        assertEquals("3 / 6 achievements", game(unlocked = 3, total = 6).achievementsLine)
    }

    @Test
    fun aFirstSessionUnderAMinuteIsNeverBlank() {
        assertEquals("Just started", game(minutes = 0).playedLine)
    }

    @Test
    fun playedTimeIsShownOnceThereIsSome() {
        assertEquals("1h 05m played", game(minutes = 65).playedLine)
    }

    @Test
    fun theTopLineShowsAchievementsAndTheNormalTimeToBeat() {
        val line = "Rushed 8h · Normal 12h · Complete 20h"
        assertEquals("3 / 6 achievements · 12h to beat", game(unlocked = 3, total = 6).progressLine(line))
        assertEquals("12h to beat", game().progressLine(line))
        assertEquals("3 / 6 achievements", game(unlocked = 3, total = 6).progressLine(null))
        assertEquals("20h complete", game().progressLine("Complete 20h"))
        assertEquals(null, game().progressLine(null))
    }

    @Test
    fun aHowLongToBeatLineUsesItsNormalTimeAndNamesTheOthers() {
        assertEquals("48h to beat", game().progressLine("Main 31h · Normal 48h · Complete 109h"))
        assertEquals("31h main", game().progressLine("Main 31h"))
    }

    @Test
    fun theReleaseDateIsWrittenAsFullAsItIsKnown() {
        assertEquals("3 Jun 2016", game().copy(released = "2016-06-03").releasedLabel)
        assertEquals("Jun 2016", game().copy(released = "2016-06").releasedLabel)
        assertEquals("2016", game().copy(released = "2016").releasedLabel)
        assertEquals("2014", game().copy(released = "", year = 2014).releasedLabel)
        assertEquals("", game().copy(released = "", year = 0).releasedLabel)
    }
}
