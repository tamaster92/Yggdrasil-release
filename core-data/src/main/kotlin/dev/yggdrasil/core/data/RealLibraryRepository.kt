package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.db.GameDao
import dev.yggdrasil.core.data.db.GameEditDao
import dev.yggdrasil.core.data.db.GameEditEntity
import dev.yggdrasil.core.data.db.GameEntity
import dev.yggdrasil.core.data.db.ScrapeDao
import dev.yggdrasil.core.data.db.ScrapeEntity
import dev.yggdrasil.core.data.db.SessionEntity
import dev.yggdrasil.core.data.scan.DisplayTitle
import dev.yggdrasil.core.data.scan.RomScanner
import dev.yggdrasil.core.data.scan.ScanReport
import dev.yggdrasil.core.data.scan.SystemDef
import dev.yggdrasil.core.data.scrape.MediaCache
import dev.yggdrasil.core.data.scrape.MediaKind
import dev.yggdrasil.core.model.AndroidGames
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.ReleaseDate
import dev.yggdrasil.core.model.SessionRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** The scanned library, kept in Room. Systems come from `profiles/systems`; only systems that have games are shown. */
@Suppress("TooManyFunctions")
class RealLibraryRepository(
    private val dao: GameDao,
    private val scrapes: ScrapeDao,
    private val edits: GameEditDao,
    private val media: MediaCache,
    private val defs: List<SystemDef>,
    scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) : LibraryRepository {
    private val scanner = RomScanner(defs)
    private val scope = scope

    override val games: StateFlow<List<Game>> =
        combine(dao.observeAll(), scrapes.observeAll(), edits.observeAll(), media.systemArtChanges) { list, found, typed, _ ->
            val byGame = found.associateBy { it.gameId }
            val editsByGame = typed.associateBy { it.gameId }
            list.map { toGame(it, byGame[it.id], editsByGame[it.id]) }.sortedBy { it.title.lowercase() }
        }.flowOn(Dispatchers.IO)
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val systems: List<GameSystem>
        get() {
            val all = games.value.filter { !it.hidden }
            val counts = all.groupingBy { it.systemId }.eachCount()
            val real =
                defs.filter { (counts[it.id] ?: 0) > 0 }.map { d ->
                    val key = media.systemKey(d.id)
                    d.toSystem(counts.getValue(d.id), all.filter { it.systemId == d.id }.sumOf { it.playtimeMinutes } / MINUTES_PER_HOUR)
                        .copy(
                            coverPath = media.existing(key, MediaKind.Cover),
                            heroPath = media.existing(key, MediaKind.Hero),
                            logoPath = media.existing(key, MediaKind.Logo),
                        )
                }
            if (real.isEmpty()) return emptyList()
            return real + ALL_TILE.copy(gameCount = all.size, hours = all.sumOf { it.playtimeMinutes } / MINUTES_PER_HOUR)
        }

    override fun gamesFor(systemId: String): List<Game> =
        if (systemId == GameSystem.ALL_ID) games.value else games.value.filter { it.systemId == systemId }

    override fun game(id: String): Game? = games.value.firstOrNull { it.id == id }

    override fun continuePlaying(): Game? =
        games.value.filter {
            it.lastPlayedAtMs != null && !it.hidden
        }.maxByOrNull { it.lastPlayedAtMs ?: 0L }

    override fun markAndroidGame(packageName: String, title: String) {
        scope.launch {
            dao.insertNew(
                listOf(GameEntity(AndroidGames.id(packageName), title, AndroidGames.SYSTEM_ID, AndroidGames.path(packageName), 0, 0)),
            )
        }
    }

    override fun unmarkAndroidGame(packageName: String) {
        scope.launch { dao.delete(listOf(AndroidGames.id(packageName))) }
    }

    override fun saveEdit(id: String, edit: GameEdit) {
        scope.launch {
            val old = edits.get(id)

            fun pick(new: String?, kept: String?) = if (new == null) kept else new.trim().ifEmpty { null }
            val merged =
                GameEditEntity(
                    id,
                    pick(edit.title, old?.title),
                    pick(edit.genre, old?.genre),
                    pick(edit.developer, old?.developer),
                    pick(edit.publisher, old?.publisher),
                    pick(edit.released, old?.released),
                    pick(edit.description, old?.description),
                )
            val empty =
                listOf(
                    merged.title,
                    merged.genre,
                    merged.developer,
                    merged.publisher,
                    merged.released,
                    merged.description,
                ).all { it == null }
            if (empty) edits.delete(id) else edits.upsert(merged)
        }
    }

    override fun clearEdit(id: String) {
        scope.launch { edits.delete(id) }
    }

    override fun setHidden(id: String, hidden: Boolean) {
        scope.launch { dao.setHidden(id, hidden) }
    }

    override fun toggleFavourite(id: String) {
        scope.launch { dao.toggleFavourite(id) }
    }

    override fun setSize(size: Int) = Unit

    /** Scans one root. See [scan] for several. */
    suspend fun scan(root: File, onFolder: (String) -> Unit = {}): ScanReport = scan(listOf(root), onFolder)

    /**
     * Scans every root that exists, adds new games, refreshes known ones and drops games whose files are gone. Games under a root
     * that is missing right now (an SD card taken out) are kept, so their favourites and playtime survive until it comes back.
     * With [onlySystem] set, only that system is rescanned and only its games can be dropped.
     */
    suspend fun scan(roots: List<File>, onFolder: (String) -> Unit = {}, onlySystem: String? = null): ScanReport {
        val present = roots.filter { it.isDirectory }
        val absent = roots - present.toSet()
        val reports = present.map { scanner.scan(it, onFolder, onlySystem) }
        val games = reports.flatMap { it.games }.distinctBy { it.id }
        val report = ScanReport(games, reports.flatMap { it.unmatchedFolders }.distinct(), reports.sumOf { it.skippedFiles })
        val known = if (onlySystem == null) dao.idsAndPaths() else dao.idsAndPathsFor(onlySystem)
        val knownIds = known.map { it.id }.toSet()
        val found = games.map { it.id }.toSet()
        dao.insertNew(
            games.filter { it.id !in knownIds }.map { GameEntity(it.id, it.title, it.systemId, it.path, it.sizeBytes, it.modified) },
        )
        games.filter { it.id in knownIds }.forEach { dao.refresh(it.id, it.title, it.path, it.sizeBytes, it.modified) }
        val protectedPrefixes = absent.map { it.path }
        val gone =
            known.filter { it.id !in found && !AndroidGames.isAppPath(it.path) && protectedPrefixes.none { p -> it.path.startsWith(p) } }
                .map { it.id }
        gone.chunked(SQL_CHUNK).forEach { dao.delete(it) }
        return report
    }

    /** Continue shows a game as soon as it is launched, not only once the emulator has closed. */
    suspend fun markPlayed(gameId: String) = dao.markPlayed(gameId, clock())

    suspend fun recordSession(gameId: String, startedAt: Long, seconds: Int) {
        dao.insertSession(SessionEntity(gameId = gameId, startedAt = startedAt, seconds = seconds))
        dao.refreshPlaytime(gameId)
        dao.markPlayed(gameId, clock())
    }

    override suspend fun sessions(): List<SessionRow> = dao.allSessions().map { SessionRow(it.gameId, it.startedAt, it.seconds) }

    private fun toGame(e: GameEntity, s: ScrapeEntity?, typed: GameEditEntity?): Game {
        val ready = s?.status == "ready"
        val daysAgo = e.lastPlayedAt?.let { ((clock() - it) / MILLIS_PER_DAY).toInt().coerceAtLeast(0) }
        return Game(
            id = e.id,
            title =
                DisplayTitle.of(
                    e.systemId,
                    e.title,
                    s?.title,
                    s?.status,
                ),
            systemId = e.systemId, genre = s?.genre.orEmpty(), year = s?.year ?: 0, tagline = "",
            description = s?.description.orEmpty(), rating = 0f,
            playtimeMinutes = e.playtimeMinutes, lastPlayedDaysAgo = daysAgo, favourite = e.favourite, hidden = e.hidden,
            trophiesUnlocked = 0, trophiesTotal = 0, palette = FakeGames.palette(null, null, null, e.title.hashCode()),
            path = e.path,
            lastPlayedAtMs = e.lastPlayedAt,
            coverPath = if (ready) media.existing(e.id, MediaKind.Cover) else null,
            heroPath = if (ready) media.existing(e.id, MediaKind.Hero) else null,
            logoPath = if (ready) media.existing(e.id, MediaKind.Logo) else null,
            screenshotPath = if (ready) media.existing(e.id, MediaKind.Screenshot) else null,
            videoPath = if (ready) media.existing(e.id, MediaKind.Video) else null,
            developer = s?.developer.orEmpty(), publisher = s?.publisher.orEmpty(), released = s?.released.orEmpty(),
        ).let { if (typed == null) it else withEdit(it, typed) }
    }

    /** What was typed on Edit details goes over what the scrapers found, field by field. */
    private fun withEdit(g: Game, t: GameEditEntity): Game =
        g.copy(
            title = t.title ?: g.title,
            genre = t.genre ?: g.genre,
            year = t.released?.let { ReleaseDate.year(it) }?.takeIf { it > 0 } ?: g.year,
            description = t.description ?: g.description,
            developer = t.developer ?: g.developer,
            publisher = t.publisher ?: g.publisher,
            released = t.released ?: g.released,
        )

    private companion object {
        const val MINUTES_PER_HOUR = 60
        const val MILLIS_PER_DAY = 86_400_000L
        const val SQL_CHUNK = 500
        val ALL_TILE = SystemSeeds.all.first { it.isAllGames }
    }
}
