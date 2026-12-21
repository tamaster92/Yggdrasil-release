package dev.yggdrasil.core.data

import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Screens read one repository; a debug switch decides whether that is the invented library or the scanned one. */
@Suppress("TooManyFunctions")
class SwitchingLibraryRepository(
    private val fake: LibraryRepository,
    private val real: LibraryRepository,
    private val useFake: StateFlow<Boolean>,
    scope: CoroutineScope,
) : LibraryRepository {
    private val current get() = if (useFake.value) fake else real

    override val games: StateFlow<List<Game>> =
        combine(useFake, fake.games, real.games) { fakeOn, a, b -> if (fakeOn) a else b }
            .stateIn(scope, SharingStarted.Eagerly, current.games.value)

    override val systems: List<GameSystem> get() = current.systems

    override fun gamesFor(systemId: String) = current.gamesFor(systemId)

    override fun game(id: String) = current.game(id)

    override fun continuePlaying() = current.continuePlaying()

    override fun toggleFavourite(id: String) = current.toggleFavourite(id)

    override fun setHidden(id: String, hidden: Boolean) = current.setHidden(id, hidden)

    override fun markAndroidGame(packageName: String, title: String) = current.markAndroidGame(packageName, title)

    override fun unmarkAndroidGame(packageName: String) = current.unmarkAndroidGame(packageName)

    override fun saveEdit(id: String, edit: GameEdit) = current.saveEdit(id, edit)

    override fun clearEdit(id: String) = current.clearEdit(id)

    override suspend fun sessions() = current.sessions()

    override fun setSize(size: Int) = fake.setSize(size)
}
