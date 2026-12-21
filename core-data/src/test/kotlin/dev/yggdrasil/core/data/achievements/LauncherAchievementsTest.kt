package dev.yggdrasil.core.data.achievements

import dev.yggdrasil.core.model.SessionRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

class LauncherAchievementsTest {
    private val utc = ZoneId.of("UTC")

    private fun at(
        day: Int,
        hour: Int = 12,
    ) = LocalDateTime.of(2026, 3, day, hour, 0).atZone(utc).toInstant().toEpochMilli()

    private fun stats(
        sessions: List<SessionRow> = emptyList(),
        library: Int = 0,
        scraped: Int = 0,
        setup: Boolean = false,
    ) = LauncherStats(sessions, library, scraped, setup, utc)

    private fun def(
        rule: String,
        target: Int,
    ) = LauncherAchievementDef("id", "Title", "d", rule, target)

    @Test
    fun theShippedFileParsesAndUsesKnownRules() {
        val json = File("../profiles/achievements.json").readText()
        val defs = LauncherAchievements.parse(json)
        assertEquals(9, defs.size)
        assertEquals(defs.size, defs.map { it.id }.distinct().size)
        val known =
            setOf(
                "launches",
                "games_played",
                "hours_played",
                "streak_days",
                "night_session",
                "library_size",
                "setup_done",
                "scraped_percent",
            )
        assertTrue(defs.all { it.rule in known })
    }

    @Test
    fun incompleteEntriesAreSkipped() {
        assertEquals(
            1,
            LauncherAchievements.parse(
                """[{"id":"a","title":"A","rule":"launches","target":1},{"id":"b"},{"id":"c","title":"C","rule":"x","target":0}]""",
            ).size,
        )
        assertTrue(LauncherAchievements.parse("not json").isEmpty())
    }

    @Test
    fun countsLaunchesAndDistinctGamesAndHours() {
        val s = stats(listOf(SessionRow("a", at(1), 1800), SessionRow("a", at(2), 1800), SessionRow("b", at(3), 5400)))
        assertEquals(3, LauncherAchievements.progress(def("launches", 10), s).current)
        assertEquals(2, LauncherAchievements.progress(def("games_played", 10), s).current)
        assertEquals(2, LauncherAchievements.progress(def("hours_played", 10), s).current)
    }

    @Test
    fun streakIsTheLongestRunOfConsecutiveDays() {
        val days = listOf(1, 2, 3, 5, 6, 7, 8, 9, 9, 20)
        val s = stats(days.map { SessionRow("g", at(it), 600) })
        assertEquals(5, LauncherAchievements.progress(def("streak_days", 7), s).current)
        val week = stats((1..7).map { SessionRow("g", at(it), 600) })
        assertTrue(LauncherAchievements.progress(def("streak_days", 7), week).unlocked)
    }

    @Test
    fun nightOwlNeedsAStartBeforeFourInTheMorning() {
        assertFalse(LauncherAchievements.progress(def("night_session", 1), stats(listOf(SessionRow("g", at(1, 4), 60)))).unlocked)
        assertTrue(LauncherAchievements.progress(def("night_session", 1), stats(listOf(SessionRow("g", at(1, 3), 60)))).unlocked)
    }

    @Test
    fun libraryScrapeAndSetupRules() {
        assertTrue(LauncherAchievements.progress(def("library_size", 100), stats(library = 150)).unlocked)
        assertEquals(50, LauncherAchievements.progress(def("scraped_percent", 100), stats(library = 10, scraped = 5)).current)
        assertFalse(LauncherAchievements.progress(def("scraped_percent", 100), stats(library = 0)).unlocked)
        assertTrue(LauncherAchievements.progress(def("setup_done", 1), stats(setup = true)).unlocked)
        assertFalse(LauncherAchievements.progress(def("nonsense", 1), stats(library = 5)).unlocked)
    }

    @Test
    fun onlyNewUnlocksAreReported() {
        val defs = listOf(def("launches", 1).copy(id = "a"), def("launches", 5).copy(id = "b"), def("setup_done", 1).copy(id = "c"))
        val s = stats(listOf(SessionRow("g", at(1), 60)), setup = true)
        assertEquals(listOf("a", "c"), LauncherAchievements.newlyUnlocked(defs, s, emptySet()).map { it.id })
        assertEquals(listOf("c"), LauncherAchievements.newlyUnlocked(defs, s, setOf("a")).map { it.id })
    }

    @Test
    fun progressIsCappedAtTheTarget() {
        assertEquals(LauncherProgress(10, 10), LauncherAchievements.progress(def("library_size", 10), stats(library = 99)))
    }
}
