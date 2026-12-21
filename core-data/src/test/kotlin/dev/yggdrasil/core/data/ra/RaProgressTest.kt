package dev.yggdrasil.core.data.ra

import dev.yggdrasil.core.data.db.RaProgressDao
import dev.yggdrasil.core.data.db.RaProgressEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RaProgressTest {
    private val body =
        """{"ID":7,"Title":"Chrono Trigger","Achievements":{
        "100":{"ID":100,"Title":"Second","Description":"d2","Points":10,"BadgeName":"b2","DisplayOrder":2,"DateEarned":"2023-05-17 21:04:33"},
        "101":{"ID":101,"Title":"First","Description":"d1","Points":5,"BadgeName":"b1","DisplayOrder":1,
               "DateEarned":"2023-05-16 10:00:00","DateEarnedHardcore":"2023-05-18 08:00:00"},
        "102":{"ID":102,"Title":"Locked","Description":"d3","Points":25,"BadgeName":"b3","DisplayOrder":3}}}"""

    private class FakeDao : RaProgressDao {
        val rows = HashMap<Int, RaProgressEntity>()

        override suspend fun byId(id: Int) = rows[id]

        override fun observeAll(): Flow<List<RaProgressEntity>> = MutableStateFlow(rows.values.toList())

        override suspend fun put(row: RaProgressEntity) {
            rows[row.raGameId] = row
        }

        override suspend fun clear() = rows.clear()

        override suspend fun clearSample() {
            rows.keys.removeAll { it < 0 }
        }
    }

    @Test
    fun parsesAchievementsInDisplayOrder() {
        val p = RaClient.parseProgress(body)!!
        assertEquals("Chrono Trigger", p.title)
        assertEquals(listOf("First", "Second", "Locked"), p.achievements.map { it.title })
        assertEquals(3, p.total)
        assertEquals(2, p.earned)
        assertEquals(40, p.totalPoints)
        assertEquals(15, p.earnedPoints)
        assertTrue(p.achievements[0].hardcore)
        assertFalse(p.achievements[1].hardcore)
        assertEquals("First", p.latest?.title)
        assertFalse(p.mastered)
        assertEquals(0L, p.achievements[2].earnedAt)
    }

    @Test
    fun rejectsReplyWithoutAchievements() {
        assertNull(RaClient.parseProgress("""{"ID":7,"Title":"x"}"""))
        assertNull(RaClient.parseProgress("nope"))
    }

    @Test
    fun cacheRoundTripKeepsEverything() {
        val p = RaClient.parseProgress(body)!!.copy(fetchedAt = 123)
        assertEquals(p, RaProgressStore.decode(RaProgressStore.encode(p)))
    }

    @Test
    fun freshCopyIsNotFetchedAgainButStaleOneIs() =
        runBlocking {
            var now = 1_000_000L
            var calls = 0
            val store =
                RaProgressStore(FakeDao(), {
                    calls++
                    RaClient.parseProgress(body)
                }, clock = { now }, pauseMs = 0)
            assertNotNull(store.refresh(7))
            assertNotNull(store.refresh(7))
            assertEquals(1, calls)
            now += RaProgressStore.DEFAULT_MAX_AGE_MS + 1
            store.refresh(7)
            assertEquals(2, calls)
            store.refresh(7, maxAgeMs = 0)
            assertEquals(3, calls)
        }

    @Test
    fun failedFetchKeepsTheCachedCopy() =
        runBlocking {
            var ok = true
            var now = 0L
            val store = RaProgressStore(FakeDao(), { if (ok) RaClient.parseProgress(body) else null }, clock = { now }, pauseMs = 0)
            assertEquals(3, store.refresh(7)?.total)
            ok = false
            now += RaProgressStore.DEFAULT_MAX_AGE_MS + 1
            assertEquals(3, store.refresh(7)?.total)
            assertNull(store.refresh(8))
        }

    @Test
    fun refreshAllCountsGamesAndReportsProgress() =
        runBlocking {
            val seen = mutableListOf<Pair<Int, Int>>()
            val store = RaProgressStore(FakeDao(), { RaClient.parseProgress(body)?.copy(raGameId = it) }, pauseMs = 0)
            assertEquals(3, store.refreshAll(listOf(1, 2, 3)) { i, n -> seen += i to n })
            assertEquals(listOf(1 to 3, 2 to 3, 3 to 3), seen)
        }
}

class RaSearchTest {
    private val list =
        listOf(
            RaGameEntry(1, "Final Fantasy VI", emptyList()),
            RaGameEntry(2, "Final Fantasy", emptyList()),
            RaGameEntry(3, "Super Final Fight", emptyList()),
            RaGameEntry(4, "Gran Turismo | GT", emptyList()),
            RaGameEntry(5, "Chrono Trigger", emptyList()),
        )

    @Test
    fun resultsStartWithTitlesThatBeginWithTheFirstWordThenShorterFirst() {
        assertEquals(listOf(2, 1, 3), RaMatcher.search(list, "final").map { it.id })
    }

    @Test
    fun everyWordMustAppearAnywhereInTheTitle() {
        assertEquals(listOf(1), RaMatcher.search(list, "fantasy vi").map { it.id })
        assertEquals(listOf(4), RaMatcher.search(list, "gt").map { it.id })
        assertTrue(RaMatcher.search(list, "zelda").isEmpty())
        assertTrue(RaMatcher.search(list, "   ").isEmpty())
    }

    @Test
    fun resultsAreLimited() {
        val many = (1..50).map { RaGameEntry(it, "Game $it", emptyList()) }
        assertEquals(30, RaMatcher.search(many, "game").size)
        assertEquals(5, RaMatcher.search(many, "game", limit = 5).size)
    }
}

class RaUnlocksTest {
    private fun a(
        id: Int,
        earned: Long,
        hard: Boolean = false,
        points: Int = 10,
    ) = RaAchievement(id, "Ach $id", "d", points, "b", earned, hard)

    private fun game(vararg list: RaAchievement) = RaProgress(1, "Game", list.toList())

    @Test
    fun nothingNewGivesNoMessage() {
        val p = game(a(1, 5), a(2, 0))
        assertNull(RaUnlocks.message(RaUnlockEvent("Game", p, p), false))
    }

    @Test
    fun oneNewUnlockNamesIt() {
        val msg = RaUnlocks.message(RaUnlockEvent("Game", game(a(1, 5), a(2, 0)), game(a(1, 5), a(2, 9, points = 25), a(3, 0))), false)
        assertEquals("RetroAchievements: Ach 2 (+25 pts)", msg)
    }

    @Test
    fun severalNewUnlocksAreCounted() {
        val msg = RaUnlocks.message(RaUnlockEvent("Chrono", game(a(1, 0), a(2, 0), a(3, 0)), game(a(1, 7), a(2, 8), a(3, 0))), false)
        assertEquals("RetroAchievements: 2 new in Chrono (+20 pts)", msg)
    }

    @Test
    fun finishingTheGameIsAMastery() {
        val msg = RaUnlocks.message(RaUnlockEvent("Chrono", game(a(1, 5), a(2, 0)), game(a(1, 5), a(2, 9))), false)
        assertEquals("RetroAchievements: mastered Chrono (+10 pts)", msg)
    }

    @Test
    fun hardcoreOnlyIgnoresSoftcoreUnlocks() {
        val before = game(a(1, 5, hard = true), a(2, 0))
        val soft = game(a(1, 5, hard = true), a(2, 9, hard = false))
        val hard = game(a(1, 5, hard = true), a(2, 9, hard = true))
        assertNull(RaUnlocks.message(RaUnlockEvent("G", before, soft), true))
        assertEquals("RetroAchievements: mastered G (+10 pts)", RaUnlocks.message(RaUnlockEvent("G", before, hard), true))
        assertEquals(1, RaUnlocks.view(soft, true).earned)
        assertEquals(2, RaUnlocks.view(soft, false).earned)
    }
}
