package dev.yggdrasil.core.data.ra

import kotlinx.coroutines.delay
import java.io.File

/** A library game, as far as matching needs it. */
data class RaGameRow(val id: String, val title: String, val systemId: String, val path: String)

/** A saved match. [how] is "hash", "name" or "manual". */
data class RaStoredMatch(val gameId: String, val raGameId: Int, val raTitle: String, val how: String)

interface RaMatchStore {
    suspend fun saved(): List<RaStoredMatch>

    suspend fun put(match: RaStoredMatch)

    suspend fun remove(gameId: String)
}

/** Where the per-console game lists come from. */
fun interface RaGameLists {
    fun gameList(consoleId: Int): List<RaGameEntry>?
}

/** Where a game's achievement progress comes from. */
fun interface RaProgressSource {
    fun progress(raGameId: Int): RaProgress?
}

/** How a matching run ended. [skipped] games are on systems RetroAchievements is not offered for yet. */
data class RaMatchSummary(
    val total: Int,
    val byHash: Int,
    val byName: Int,
    val unmatched: Int,
    val skipped: Int,
    val failedSystems: List<String>,
) {
    val matched get() = byHash + byName
}

/**
 * Gives each library game its RetroAchievements id. One game list is read per console, and each game is matched on its ROM
 * hash where one can be worked out, then on its title. A match the person made by hand is never replaced.
 */
class RaMatchService(
    private val games: suspend () -> List<RaGameRow>,
    private val store: RaMatchStore,
    private val lists: RaGameLists,
    private val hasher: (String, File) -> String? = RaHasher::hash,
    private val pauseMs: Long = CALL_GAP_MS,
) {
    private class Tally {
        var byHash = 0
        var byName = 0
        var unmatched = 0
        var skipped = 0
        val failed = mutableListOf<String>()
    }

    suspend fun matchAll(progress: (String) -> Unit = {}): RaMatchSummary {
        val all = games()
        val saved = store.saved().associateBy { it.gameId }
        val tally = Tally()
        var calls = 0
        for ((systemId, rows) in all.groupBy { it.systemId }) {
            val console = RaConsoles.idFor(systemId)
            if (console == null) {
                tally.skipped += rows.size
            } else {
                progress("Reading the RetroAchievements list for $systemId")
                if (calls++ > 0) delay(pauseMs)
                val list = lists.gameList(console)
                if (list == null) tally.failed += systemId else matchSystem(systemId, rows, list, saved, tally, progress)
            }
        }
        return RaMatchSummary(all.size, tally.byHash, tally.byName, tally.unmatched, tally.skipped, tally.failed)
    }

    private suspend fun matchSystem(
        systemId: String,
        rows: List<RaGameRow>,
        list: List<RaGameEntry>,
        saved: Map<String, RaStoredMatch>,
        tally: Tally,
        progress: (String) -> Unit,
    ) {
        val hashes = HashMap<String, RaGameEntry>()
        list.forEach { entry -> entry.hashes.forEach { hashes[it.lowercase()] = entry } }
        val names = RaMatcher.nameIndex(list)
        for ((i, row) in rows.withIndex()) {
            if (saved[row.id]?.how == MANUAL) continue
            progress("Matching $systemId ${i + 1} of ${rows.size}")
            val byRom = hasher(systemId, File(row.path))?.let { hashes[it] }
            val entry = byRom ?: RaMatcher.byName(row.title, names)
            when {
                entry == null -> {
                    tally.unmatched++
                    store.remove(row.id)
                }
                else -> {
                    if (byRom != null) tally.byHash++ else tally.byName++
                    store.put(RaStoredMatch(row.id, entry.id, entry.title, if (byRom != null) HASH else NAME))
                }
            }
        }
    }

    companion object {
        const val HASH = "hash"
        const val NAME = "name"
        const val MANUAL = "manual"
        private const val CALL_GAP_MS = 1_100L
    }
}
