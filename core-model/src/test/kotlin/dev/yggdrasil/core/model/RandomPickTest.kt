package dev.yggdrasil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RandomPickTest {
    private fun game(id: String, system: String, played: Int = 0, hidden: Boolean = false) =
        Game(
            id, id, system, "", 2000, "", "", 0f, played, null, false, hidden, 0, 0,
            CoverPalette(0L, 0L, 0L, 0L, 0L, 0L, 0),
        )

    private val systems = listOf(GameSystem("snes", "SNES", "", 0, 0, 0, 0L, 0L, ""), GameSystem("psp", "PSP", "", 0, 0, 0, 0L, 0L, ""))
    private val games =
        (1..40).map { game("g$it", if (it % 2 == 0) "snes" else "psp", played = if (it % 4 == 0) 30 else 0) } +
            game("hid", "snes", hidden = true)

    @Test
    fun sameSeedWidgetAndRollGiveTheSameGame() {
        val a = RandomPick.pick(games, systems, emptyMap(), "w:1", 7L, 0)
        assertEquals(a, RandomPick.pick(games, systems, emptyMap(), "w:1", 7L, 0))
        assertNotNull(a)
    }

    @Test
    fun rollingChangesThePickSometimes() {
        val picks = (0..30).map { RandomPick.pick(games, systems, emptyMap(), "w:1", 7L, it)?.id }.toSet()
        assertTrue(picks.size > 5)
    }

    @Test
    fun hiddenGamesNeverShow() {
        (0..200).forEach { assertTrue(RandomPick.pick(games, systems, emptyMap(), "w:1", 1L, it)?.hidden == false) }
    }

    @Test
    fun systemFilterKeepsToThatSystem() {
        (0..60).forEach {
            assertEquals("snes", RandomPick.pick(games, systems, mapOf("system" to "SNES"), "w:1", 3L, it)?.systemId)
        }
    }

    @Test
    fun unplayedOnlySkipsPlayedGames() {
        (0..60).forEach {
            assertEquals(0, RandomPick.pick(games, systems, mapOf("played" to RandomPick.UNPLAYED), "w:1", 3L, it)?.playtimeMinutes)
        }
    }

    @Test
    fun nothingMatchingGivesNull() {
        assertNull(RandomPick.pick(emptyList(), systems, emptyMap(), "w:1", 1L, 0))
        assertNull(RandomPick.pick(games.filter { it.systemId == "snes" }, systems, mapOf("system" to "PSP"), "w:1", 1L, 0))
    }
}
