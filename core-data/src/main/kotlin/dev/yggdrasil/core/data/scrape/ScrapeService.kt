package dev.yggdrasil.core.data.scrape

import dev.yggdrasil.core.data.db.GameDao
import dev.yggdrasil.core.data.db.GameEntity
import dev.yggdrasil.core.data.db.ScrapeDao
import dev.yggdrasil.core.data.db.ScrapeEntity
import dev.yggdrasil.core.data.scan.SystemDef
import java.io.File

/**
 * Scrapes one game: the sources are asked in the owner's order (ScreenScraper by file hash, the others by title), the first to find it
 * gives the details and the rest fill in whatever is still missing, then the result is saved.
 */
@Suppress("TooManyFunctions")
class ScrapeService(
    private val games: GameDao,
    private val scrapes: ScrapeDao,
    private val systems: List<SystemDef>,
    private val screenScraper: ScreenScraperClient,
    private val steamGrid: SteamGridDbClient,
    private val accounts: () -> ScraperAccounts,
    private val media: MediaCache,
    private val others: List<MetaSource> = emptyList(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val web: List<MetaSource> = others + steamGrid
    private val platformSources: List<PlatformArtSource> = others.filterIsInstance<PlatformArtSource>()

    private fun web(id: String): MetaSource? = web.firstOrNull { it.id == id }

    suspend fun scrape(gameId: String): ScrapeOutcome {
        val game = games.byId(gameId) ?: return ScrapeOutcome.Failed("unknown game")
        val system = systems.firstOrNull { it.id == game.systemId }
        val result = askSources(game, system)
        save(gameId, result)
        return result
    }

    /** Asks each source in order until the details and art are complete. A ScreenScraper quota or login error is kept if all else fails. */
    private suspend fun askSources(game: GameEntity, system: SystemDef?): ScrapeOutcome {
        val a = accounts()
        var base: ScrapeMatch? = null
        var blocked: ScrapeOutcome? = null
        for (id in a.ordered().filter { a.usable(it) }) {
            if (base != null && complete(base)) break
            val outcome = lookUp(id, game, system, base)
            if (outcome is ScrapeOutcome.Found) base = base?.let { merge(it, outcome.match) } ?: outcome.match
            if (id == "screenscraper" && isBlock(outcome)) blocked = outcome
        }
        return base?.let { ScrapeOutcome.Found(it) } ?: blocked ?: ScrapeOutcome.NotFound
    }

    private fun isBlock(outcome: ScrapeOutcome?) = outcome != null && outcome !is ScrapeOutcome.Found && outcome != ScrapeOutcome.NotFound

    /** One source's answer for a game, or null when it cannot be asked (ScreenScraper needs a platform number). */
    private suspend fun lookUp(id: String, game: GameEntity, system: SystemDef?, base: ScrapeMatch?): ScrapeOutcome? =
        if (id == "screenscraper") {
            if (system != null && system.screenscraperId > 0) {
                val file = File(game.path)
                screenScraper.lookup(system.screenscraperId, file.name, RomHasher.hash(file), game.sizeBytes)
            } else {
                null
            }
        } else {
            web(id)?.findGame(base?.title?.ifBlank { null } ?: game.title, system)
        }

    private fun complete(m: ScrapeMatch) =
        m.media.cover != null && m.media.hero != null && m.media.logo != null && m.description.isNotBlank() &&
            m.genre.isNotBlank() && m.developer.isNotBlank()

    /** [base] with whatever it lacks taken from [extra]; what [base] already has is kept. */
    private fun merge(base: ScrapeMatch, extra: ScrapeMatch): ScrapeMatch {
        val m = base.media
        val x = extra.media
        return base.copy(
            year = if (base.year > 0) base.year else extra.year,
            genre = base.genre.ifBlank { extra.genre },
            description = base.description.ifBlank { extra.description },
            developer = base.developer.ifBlank { extra.developer },
            publisher = base.publisher.ifBlank { extra.publisher },
            released = if (base.released.length >= extra.released.length) base.released else extra.released,
            media =
                m.copy(
                    cover = m.cover ?: x.cover,
                    hero = m.hero ?: x.hero,
                    logo = m.logo ?: x.logo,
                    screenshot = m.screenshot ?: x.screenshot,
                    video = m.video ?: x.video,
                ),
        )
    }

    /** Downloads the art a found game links to, then marks it ready. A link that fails is simply left out. */
    suspend fun download(gameId: String) {
        val row = scrapes.get(gameId) ?: return
        if (row.status != "found") return
        row.coverUrl?.let { media.fetch(gameId, MediaKind.Cover, it) }
        row.heroUrl?.let { media.fetch(gameId, MediaKind.Hero, it) }
        row.logoUrl?.let { media.fetch(gameId, MediaKind.Logo, it) }
        row.screenshotUrl?.let { media.fetch(gameId, MediaKind.Screenshot, it) }
        scrapes.setStatus(gameId, "ready")
    }

    /**
     * Downloads a cover, hero and logo for each platform that has none yet, from the sources in the owner's order. A platform no source
     * has a picture of is remembered and not asked again until the cache is cleared.
     */
    suspend fun scrapeSystemArt(): SystemArtReport {
        val a = accounts()
        val wanted =
            systems.filter { d ->
                (d.screenscraperId > 0 || platformSources.isNotEmpty()) &&
                    SystemArt.KINDS.any {
                            k ->
                        media.existing(media.systemKey(d.id), k) == null && !media.isMissing(media.systemKey(d.id), k)
                    }
            }
        if (wanted.isEmpty()) return SystemArtReport(0, 0, false)
        val all = if (a.usable("screenscraper")) screenScraper.systemMedia() else emptyMap()
        if (all == null && platformSources.none { a.usable(it.id) }) return SystemArtReport(wanted.size, 0, true)
        var fetched = 0
        val seen = mutableMapOf<String, List<String>>()
        for (d in wanted) {
            seen[d.id] = all?.get(d.screenscraperId).orEmpty().map { it.type }.distinct()
            fetched += fillSystemArt(d, all, a)
        }
        if (fetched > 0) media.systemArtChanged()
        return SystemArtReport(wanted.size, fetched, false, seen)
    }

    /** Fetches each missing picture of one platform; returns how many were downloaded. */
    private fun fillSystemArt(d: SystemDef, all: Map<Int, List<SystemMedia>>?, a: ScraperAccounts): Int {
        val key = media.systemKey(d.id)
        var fetched = 0
        for (kind in SystemArt.KINDS) {
            if (media.existing(key, kind) != null || media.isMissing(key, kind)) continue
            val pick = pickSystemArt(d, kind, all, a)
            val url = pick.url
            if (url == null) {
                if (pick.complete) media.markMissing(key, kind)
            } else if (media.fetch(key, kind, url)) {
                media.setSource(key, kind, url)
                fetched++
            }
        }
        return fetched
    }

    private class SystemPick(val url: String?, val complete: Boolean)

    /** The first picture of a kind from the sources in the owner's order; [SystemPick.complete] is false if one could not be asked. */
    private fun pickSystemArt(d: SystemDef, kind: MediaKind, all: Map<Int, List<SystemMedia>>?, a: ScraperAccounts): SystemPick {
        var complete = true
        for (id in a.ordered().filter { a.usable(it) }) {
            val url =
                if (id == "screenscraper") {
                    if (all == null) complete = false
                    all?.get(d.screenscraperId)?.let { SystemArt.pick(it, kind) }
                } else {
                    val options = platformSources.firstOrNull { it.id == id }?.platformArt(d)
                    if (options == null && platformSources.any { it.id == id }) complete = false
                    options?.firstOrNull { it.kind == kind }?.url
                }
            if (url != null) return SystemPick(url, true)
        }
        return SystemPick(null, complete)
    }

    private var platformList: Pair<Long, Map<Int, List<SystemMedia>>>? = null

    /** ScreenScraper's platform list, kept for ten minutes so the Choose art screen does not ask for it twice. */
    private fun platformMedia(): Map<Int, List<SystemMedia>>? {
        platformList?.let { (at, list) -> if (clock() - at < PLATFORM_LIST_MS) return list }
        val fresh = screenScraper.systemMedia() ?: return null
        platformList = clock() to fresh
        return fresh
    }

    /** Everything the sources offer for a platform's tile, backdrop and logo. Null if there is nothing or the requests failed. */
    suspend fun systemArtChoices(systemId: String): ArtChoices? {
        val def = systems.firstOrNull { it.id == systemId } ?: return null
        val a = accounts()
        val options =
            a.ordered().filter { a.usable(it) }.flatMap { id ->
                if (id == "screenscraper") {
                    platformMedia()?.get(def.screenscraperId)?.takeIf { def.screenscraperId > 0 }?.let { SystemArt.options(it) }.orEmpty()
                } else {
                    platformSources.firstOrNull { it.id == id }?.platformArt(def).orEmpty()
                }
            }
        if (options.isEmpty()) return null
        val key = media.systemKey(systemId)
        val current = SystemArt.KINDS.mapNotNull { k -> media.source(key, k)?.let { k to it } }.toMap()
        return ArtChoices(options, current)
    }

    /** Downloads the picture the owner chose for a platform and uses it from now on. False if the download failed. */
    suspend fun chooseSystemArt(systemId: String, option: ArtOption): Boolean {
        val key = media.systemKey(systemId)
        if (!media.fetch(key, option.kind, option.url)) return false
        media.setSource(key, option.kind, option.url)
        media.systemArtChanged()
        return true
    }

    /** Downloads the picture the owner chose for a Home folder and uses it from now on. False if the download failed. */
    suspend fun chooseFolderArt(folderId: String, option: ArtOption): Boolean {
        val key = media.folderKey(folderId)
        if (!media.fetch(key, option.kind, option.url)) return false
        media.setSource(key, option.kind, option.url)
        media.systemArtChanged()
        return true
    }

    /** Games and titles that fit a name, from every source that is set up, for finding art by hand. Null if none could be asked. */
    suspend fun searchArt(query: String): List<ScrapeCandidate>? = searchAll(query, null)

    private fun searchAll(query: String, def: SystemDef?, androidFirst: Boolean = false): List<ScrapeCandidate>? {
        val a = accounts()
        val lists =
            a.ordered().filter { a.usable(it) }.mapNotNull { id ->
                if (id == "screenscraper") {
                    when {
                        def != null && def.screenscraperId > 0 -> screenScraper.search(def.screenscraperId, query)
                        androidFirst ->
                            screenScraper.search(
                                ANDROID_SS_ID,
                                query,
                            ).orEmpty().ifEmpty { screenScraper.search(0, query).orEmpty() }
                        else -> screenScraper.search(0, query)
                    }
                } else {
                    web(id)?.searchGames(query, def)
                }
            }
        return if (lists.isEmpty()) null else lists.flatten()
    }

    /** The covers and backdrops one search result has. Null if the request failed. */
    suspend fun candidateArt(candidate: ScrapeCandidate): List<ArtOption>? {
        val all =
            if (candidate.source == "screenscraper") {
                screenScraper.artOptions(candidate.providerGameId)
            } else {
                web(candidate.source)?.artFor(candidate.providerGameId, anyShape = true)
            }
        return all?.filter { it.kind in SystemArt.KINDS }
    }

    /** Possible matches for a hand correction. Null when the search could not be made. */
    suspend fun candidates(gameId: String, query: String): List<ScrapeCandidate>? {
        val game = games.byId(gameId)
        val def = systems.firstOrNull { it.id == game?.systemId } ?: return null
        // A platform ScreenScraper has no number for (Android games): its Android platform first, then every platform.
        return searchAll(query, def, androidFirst = def.id == ANDROID_SYSTEM && def.screenscraperId <= 0)
    }

    /**
     * Looks up the developer, publisher and release date for a game scraped before they were kept, once. It asks the title-searched
     * sources in the owner's order and stops as soon as all three are known. If every source that was asked failed, nothing is saved, so
     * it is tried again next time.
     */
    suspend fun fillDetails(gameId: String) {
        val row = scrapes.get(gameId)?.takeIf { it.status != "notfound" && it.detailsAt == 0L } ?: return
        val game = games.byId(gameId) ?: return
        val start =
            ScrapeMatch(
                row.provider,
                row.providerGameId,
                row.title,
                developer = row.developer,
                publisher = row.publisher,
                released = row.released,
            )
        val result = askForDetails(start, row.title.ifBlank { game.title }, systems.firstOrNull { it.id == game.systemId })
        if (result != null) scrapes.setDetails(gameId, result.developer, result.publisher, result.released, clock())
    }

    /** [start] with what the title-searched sources add, or null if every source that was asked failed. */
    private fun askForDetails(start: ScrapeMatch, title: String, system: SystemDef?): ScrapeMatch? {
        val a = accounts()
        var m = start
        var asked = 0
        var answered = 0
        for (id in a.ordered().filter { it != "screenscraper" && a.usable(it) }) {
            if (m.developer.isNotBlank() && m.publisher.isNotBlank() && m.released.length > YEAR_ONLY) break
            asked++
            when (val found = web(id)?.findGame(title, system)) {
                is ScrapeOutcome.Found -> m = merge(m, found.match).also { answered++ }
                ScrapeOutcome.NotFound -> answered++
                else -> Unit
            }
        }
        return m.takeIf { asked == 0 || answered > 0 }
    }

    /** Replaces a game's match with the one the owner picked, and downloads its art again. */
    suspend fun applyMatch(gameId: String, candidate: ScrapeCandidate): ScrapeOutcome {
        val game = games.byId(gameId) ?: return ScrapeOutcome.Failed("unknown game")
        var outcome =
            if (candidate.source == "screenscraper") {
                screenScraper.lookupById(candidate.providerGameId)
            } else {
                web(candidate.source)?.matchGame(candidate.providerGameId, candidate.title) ?: ScrapeOutcome.NotFound
            }
        if (outcome is ScrapeOutcome.Found) outcome = ScrapeOutcome.Found(fillFrom(outcome.match, game.title))
        if (outcome is ScrapeOutcome.Found) {
            media.clearGame(gameId)
            save(gameId, outcome)
            download(gameId)
        }
        return outcome
    }

    /** Everything the scrapers offer for a game, to choose from. Null if the game was never matched. */
    suspend fun artChoices(gameId: String): ArtChoices? {
        val row = scrapes.get(gameId) ?: return null
        if (row.status == "notfound") return null
        val game = games.byId(gameId)
        val title = row.title.ifBlank { game?.title.orEmpty() }
        val def = systems.firstOrNull { it.id == game?.systemId }
        val a = accounts()
        val fromSources =
            a.ordered().filter { a.usable(it) }.flatMap { id ->
                when {
                    id == "screenscraper" -> if (row.provider == id) screenScraper.artOptions(row.providerGameId).orEmpty() else emptyList()
                    row.provider == id -> web(id)?.artFor(row.providerGameId).orEmpty()
                    else -> {
                        val hit = web(id)?.findGame(title, def) as? ScrapeOutcome.Found
                        hit?.let { web(id)?.artFor(it.match.providerGameId).orEmpty() }.orEmpty()
                    }
                }
            }
        val current =
            mapOf(
                MediaKind.Cover to row.coverUrl,
                MediaKind.Hero to row.heroUrl,
                MediaKind.Logo to row.logoUrl,
                MediaKind.Screenshot to row.screenshotUrl,
                MediaKind.Video to row.videoUrl,
            ).mapNotNull { (k, v) -> v?.let { k to it } }.toMap()
        return ArtChoices(fromSources, current)
    }

    /** Downloads the chosen alternative and makes it the one used from now on. False if the download failed. */
    suspend fun chooseArt(gameId: String, option: ArtOption): Boolean {
        val title = games.byId(gameId)?.title.orEmpty()
        // A game with no match yet, or one that found nothing, gets a row of its own so a picture from storage can be used and kept.
        val row = scrapes.get(gameId)?.takeIf { it.status != "notfound" } ?: localRow(gameId, title)
        if (!media.fetch(gameId, option.kind, option.url)) return false
        scrapes.upsert(
            when (option.kind) {
                MediaKind.Cover -> row.copy(coverUrl = option.url)
                MediaKind.Hero -> row.copy(heroUrl = option.url)
                MediaKind.Logo -> row.copy(logoUrl = option.url)
                MediaKind.Screenshot -> row.copy(screenshotUrl = option.url)
                MediaKind.Video -> row.copy(videoUrl = option.url)
                MediaKind.Manual -> row
            },
        )
        return true
    }

    private fun localRow(gameId: String, title: String) =
        ScrapeEntity(gameId, "local", "", title, 0, "", "", null, null, null, null, null, "ready", clock())

    /** Downloads the preview video for a game the first time it is wanted. Returns true when the file is there. */
    suspend fun fetchVideo(gameId: String): Boolean {
        val row = scrapes.get(gameId)
        val url = row?.videoUrl ?: return false
        val ok = media.existing(gameId, MediaKind.Video) != null || media.fetch(gameId, MediaKind.Video, url)
        if (ok) scrapes.setStatus(gameId, row.status)
        return ok
    }

    /**
     * The path of a game's manual, downloading it from ScreenScraper the first time it is wanted. Null when there is none, or when the
     * lookup failed (a failure is not remembered, so the next try asks again).
     */
    suspend fun fetchManual(gameId: String): String? {
        media.existing(gameId, MediaKind.Manual)?.let { return it }
        val row = scrapes.get(gameId)
        if (row == null || row.provider != "screenscraper" || media.isMissing(gameId, MediaKind.Manual)) return null
        return when (val found = screenScraper.manual(row.providerGameId)) {
            ManualLookup.None -> null.also { media.markMissing(gameId, MediaKind.Manual) }
            ManualLookup.Retry -> null
            is ManualLookup.Url -> if (media.fetch(gameId, MediaKind.Manual, found.url)) media.existing(gameId, MediaKind.Manual) else null
        }
    }

    /** True when ScreenScraper was already asked and has no manual for the game. */
    fun noManual(gameId: String) = media.isMissing(gameId, MediaKind.Manual)

    /** [match] with what it lacks (details, hero, logo, cover) filled in from the other sources, in the owner's order. */
    private fun fillFrom(match: ScrapeMatch, title: String): ScrapeMatch {
        val a = accounts()
        var result = match
        for (id in a.ordered().filter { it != "screenscraper" && it != match.provider && a.usable(it) }) {
            if (complete(result)) break
            val found = web(id)?.findGame(result.title.ifBlank { title }, null) as? ScrapeOutcome.Found
            if (found != null) result = merge(result, found.match)
        }
        return result
    }

    private suspend fun save(gameId: String, outcome: ScrapeOutcome) {
        when (outcome) {
            is ScrapeOutcome.Found -> {
                val m = outcome.match
                scrapes.upsert(
                    ScrapeEntity(
                        gameId, m.provider, m.providerGameId, m.title, m.year, m.genre, m.description,
                        m.media.cover, m.media.hero, m.media.logo, m.media.screenshot, m.media.video, "found", clock(),
                        m.developer, m.publisher, m.released, clock(),
                    ),
                )
            }
            ScrapeOutcome.NotFound ->
                scrapes.upsert(
                    ScrapeEntity(gameId, "", "", "", 0, "", "", null, null, null, null, null, "notfound", clock()),
                )
            else -> Unit
        }
    }
}

private const val PLATFORM_LIST_MS = 600_000L
private const val YEAR_ONLY = 4
private const val ANDROID_SYSTEM = "android"
private const val ANDROID_SS_ID = 63
