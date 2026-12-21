package dev.yggdrasil.core.data

import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.SessionRow
import kotlinx.coroutines.flow.StateFlow

/** What screens read. M1 provides [FakeLibraryRepository]; M2 swaps in the real one without touching screens. */
@Suppress("TooManyFunctions")
interface LibraryRepository {
    val systems: List<GameSystem>
    val games: StateFlow<List<Game>>

    fun gamesFor(systemId: String): List<Game>

    fun game(id: String): Game?

    /** The game shown in the Continue widget. */
    fun continuePlaying(): Game?

    fun toggleFavourite(id: String)

    /** Hides a game from the lists, or brings it back. Settings > Library > Show hidden games shows hidden ones again. */
    fun setHidden(id: String, hidden: Boolean)

    /** Adds an installed Android app to the library as a game. The fake library has no Android games. */
    fun markAndroidGame(packageName: String, title: String) = Unit

    fun unmarkAndroidGame(packageName: String) = Unit

    /** Saves what was typed on Edit details. See [GameEdit] for what null and blank mean. The fake library keeps nothing. */
    fun saveEdit(id: String, edit: GameEdit) = Unit

    /** Drops everything typed for a game, so it shows what the scrapers found again. */
    fun clearEdit(id: String) = Unit

    /** Every recorded play session, for the Playtime screen and the game page chart. */
    suspend fun sessions(): List<SessionRow>

    /** Debug: swap in a library of 40, 400 or 2,500 games. */
    fun setSize(size: Int)
}

/**
 * The fields of Edit details that changed. A null field was left alone; a blank one goes back to what the scrapers found; anything
 * else is kept as typed, over every later rescrape.
 */
data class GameEdit(
    val title: String? = null,
    val genre: String? = null,
    val developer: String? = null,
    val publisher: String? = null,
    val released: String? = null,
    val description: String? = null,
)
