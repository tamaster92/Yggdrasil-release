package dev.yggdrasil.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GameSortTest {
    private fun game(title: String, played: Int = 0, lastMs: Long? = null, released: String = "", year: Int = 0) =
        Game(
            title, title, "snes", "", year, "", "", 0f, played, null, false, false, 0, 0,
            CoverPalette(0L, 0L, 0L, 0L, 0L, 0L, 0),
            released = released, lastPlayedAtMs = lastMs,
        )

    private fun ids(games: List<Game>) = games.map { it.id }

    @Test
    fun aToZIgnoresCaseAndIsTheFallback() {
        val games = listOf(game("beta"), game("Alpha"), game("gamma"))
        assertEquals(listOf("Alpha", "beta", "gamma"), ids(GameSort.apply(games, "A to Z")))
        assertEquals(listOf("Alpha", "beta", "gamma"), ids(GameSort.apply(games, "something else")))
    }

    @Test
    fun lastPlayedPutsTheNewestFirstAndUnplayedLast() {
        val games = listOf(game("old", lastMs = 100), game("never"), game("new", lastMs = 900))
        assertEquals(listOf("new", "old", "never"), ids(GameSort.apply(games, "Last played")))
    }

    @Test
    fun mostPlayedBreaksTiesByTitle() {
        val games = listOf(game("b", played = 30), game("a", played = 30), game("c", played = 90))
        assertEquals(listOf("c", "a", "b"), ids(GameSort.apply(games, "Most played")))
    }

    @Test
    fun releaseDateIsNewestFirstWithUndatedGamesLast() {
        val games = listOf(game("undated"), game("y1995", year = 1995), game("full", released = "2001-05-02"), game("y2010", year = 2010))
        assertEquals(listOf("y2010", "full", "y1995", "undated"), ids(GameSort.apply(games, "Release date")))
    }
}
