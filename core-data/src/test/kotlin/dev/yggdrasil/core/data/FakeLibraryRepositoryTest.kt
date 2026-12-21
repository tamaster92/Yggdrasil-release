package dev.yggdrasil.core.data

import dev.yggdrasil.core.model.GameFilter
import dev.yggdrasil.core.model.GameSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeLibraryRepositoryTest {
    @Test fun sizesAreHonoured() {
        listOf(40, 400, 2500).forEach { assertEquals(it, FakeLibraryRepository(it).games.value.size) }
    }

    @Test fun titlesAndIdsAreUnique() {
        val games = FakeLibraryRepository(2500).games.value
        assertEquals(games.size, games.map { it.id }.toSet().size)
        assertEquals(games.size, games.map { it.title }.toSet().size)
    }

    @Test fun homeGridMatchesTheMockup() {
        val systems = FakeLibraryRepository().systems
        assertEquals(15, systems.size)
        assertEquals(14, systems.count { !it.isAllGames })
        assertEquals(575, systems.filter { !it.isAllGames }.sumOf { it.gameCount })
        assertEquals("PlayStation 2", systems.first().name)
        assertEquals(128, systems.first().gameCount)
    }

    @Test fun continueWidgetShowsAshenMeridian() {
        assertEquals("Ashen Meridian", FakeLibraryRepository().continuePlaying()?.title)
    }

    @Test fun everySystemHasGamesInTheDefaultLibrary() {
        val repo = FakeLibraryRepository()
        repo.systems.filter { !it.isAllGames }.forEach { assertTrue(it.name, repo.gamesFor(it.id).isNotEmpty()) }
        assertEquals(400, repo.gamesFor(GameSystem.ALL_ID).size)
    }

    @Test fun favouriteToggles() {
        val repo = FakeLibraryRepository()
        val before = repo.game("g-hollow-crown")!!.favourite
        repo.toggleFavourite("g-hollow-crown")
        assertEquals(!before, repo.game("g-hollow-crown")!!.favourite)
    }

    @Test fun filtersWork() {
        val games = FakeLibraryRepository().gamesFor("ps2")
        assertTrue(GameFilter.Favourites.apply(games).all { it.favourite })
        assertTrue(GameFilter.Unplayed.apply(games).none { it.played })
        assertEquals(games.map { it.title }.sorted(), GameFilter.AToZ.apply(games).map { it.title })
        assertNotNull(GameFilter.Genre.apply(games))
        assertFalse(GameFilter.All.apply(games).isEmpty())
    }
}
