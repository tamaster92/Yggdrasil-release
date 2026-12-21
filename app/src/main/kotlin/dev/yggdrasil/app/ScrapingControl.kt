package dev.yggdrasil.app

import android.content.Context
import android.os.Environment
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.db.LibraryDb
import dev.yggdrasil.core.data.scan.SystemDef
import dev.yggdrasil.core.data.scrape.ArtChoices
import dev.yggdrasil.core.data.scrape.ArtOption
import dev.yggdrasil.core.data.scrape.HLTB_DEFAULT_URL
import dev.yggdrasil.core.data.scrape.HltbClient
import dev.yggdrasil.core.data.scrape.IgdbClient
import dev.yggdrasil.core.data.scrape.IidbClient
import dev.yggdrasil.core.data.scrape.KeysFile
import dev.yggdrasil.core.data.scrape.LOCAL_PREFIX
import dev.yggdrasil.core.data.scrape.MediaCache
import dev.yggdrasil.core.data.scrape.MediaKind
import dev.yggdrasil.core.data.scrape.SOURCE_ORDER
import dev.yggdrasil.core.data.scrape.ScrapeCandidate
import dev.yggdrasil.core.data.scrape.ScrapeOutcome
import dev.yggdrasil.core.data.scrape.ScrapeService
import dev.yggdrasil.core.data.scrape.ScraperAccounts
import dev.yggdrasil.core.data.scrape.ScreenScraperClient
import dev.yggdrasil.core.data.scrape.SteamGridDbClient
import dev.yggdrasil.core.data.scrape.SystemArt
import dev.yggdrasil.core.data.scrape.SystemArtReport
import dev.yggdrasil.core.data.scrape.TimeToBeat
import dev.yggdrasil.core.data.scrape.UrlConnectionFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scraper logins and the scraper itself. The logins are typed or imported by the owner on the device and kept in this app's private
 * storage; nothing here is ever committed or bundled.
 */
@Suppress("TooManyFunctions")
@Singleton
class ScrapingControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        db: LibraryDb,
        private val media: MediaCache,
        systems: List<SystemDef>,
        private val scope: CoroutineScope,
        val launchBox: LaunchBoxControl,
    ) {
        private val prefs = context.getSharedPreferences("scraper", Context.MODE_PRIVATE)
        private val secrets = SecretPrefs(prefs)
        private val _accounts = MutableStateFlow(load().copy(launchBoxLoaded = launchBox.db.exists))
        val accounts: StateFlow<ScraperAccounts> = _accounts.asStateFlow()

        private val times = context.getSharedPreferences("timetobeat", Context.MODE_PRIVATE)
        private val _timeLines =
            MutableStateFlow<Map<String, String>>(
                times.all.mapNotNull {
                        (k, v) ->
                    timeLine(v as? String)?.let { k to it }
                }.toMap(),
            )

        /** The "Rushed · Normal · Complete" line for each game IGDB has times for, by game id. */
        val timeLines: StateFlow<Map<String, String>> = _timeLines.asStateFlow()

        private fun timeLine(stored: String?): String? =
            stored?.split(',')?.takeIf { it.size == TIME_FIELDS || it.size == TIME_FIELDS + 1 }?.let { p ->
                TimeToBeat(
                    p[TT_RUSHED].toInt(),
                    p[TT_NORMAL].toInt(),
                    p[TT_COMPLETE].toInt(),
                    p[TT_VOTES].toInt(),
                    hltb = p.getOrNull(TT_VOTES + 1) == "h",
                ).label()
            }

        private fun storeTime(t: TimeToBeat) = "${t.rushed},${t.normal},${t.complete},${t.votes}" + if (t.hltb) ",h" else ""

        /**
         * Asks for a game's time to beat once, and again after a week if there was nothing: HowLongToBeat first, unless switched off, then
         * IGDB when it has keys. Does nothing when neither can be asked.
         */
        fun loadTimeToBeat(gameId: String, title: String) {
            val a = _accounts.value
            if (!a.hltbOn && !a.igdbReady) return
            val stored = times.getString(gameId, null)
            val asked = times.getLong("$gameId.at", 0L)
            val triedHltb = times.getBoolean("$gameId.hltb2", false) || !a.hltbOn
            if (stored != null && !timesStale(stored, asked, triedHltb)) return
            scope.launch(Dispatchers.IO) {
                val t = askTimes(title) ?: return@launch
                times.edit().putString(gameId, storeTime(t)).putLong("$gameId.at", System.currentTimeMillis())
                    .putBoolean("$gameId.hltb2", _accounts.value.hltbOn).apply()
                t.label()?.let { line -> _timeLines.value = _timeLines.value + (gameId to line) }
            }
        }

        private val games = db.games()
        private val http = UrlConnectionFetcher()
        private val screenScraper = ScreenScraperClient(http) { _accounts.value }
        private val steamGrid = SteamGridDbClient(http) { _accounts.value }
        private val iidb = IidbClient(http) { _accounts.value }
        private val igdb = IgdbClient(http, { _accounts.value })
        private val hltb = HltbClient(http) { _accounts.value.hltbUrl }
        private val scrapes = db.scrapes()
        val service =
            ScrapeService(
                db.games(),
                scrapes,
                systems,
                screenScraper,
                steamGrid,
                { _accounts.value },
                media,
                listOf(iidb, launchBox.source, igdb),
            )

        init {
            // The LaunchBox source is usable once its database is built, and not while it is being replaced.
            scope.launch {
                launchBox.state.collect {
                        s ->
                    _accounts.value = _accounts.value.copy(launchBoxLoaded = s.phase == LaunchBoxState.Phase.Ready)
                }
            }
            // Platform art is one request and only when something is missing, so ask for it whenever the app starts with a login.
            if (_accounts.value.screenScraperReady) scope.launch(Dispatchers.IO) { fetchSystemArt() }
        }

        private val workManager get() = WorkManager.getInstance(context)
        private val working =
            workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME).map { infos ->
                infos.any { !it.state.isFinished }
            }

        /** How far the background scrape has got. */
        val queue: StateFlow<QueueState> =
            combine(games.observeCount(), scrapes.observeDone(), working) { total, done, running -> QueueState(total, done, running) }
                .stateIn(scope, SharingStarted.Eagerly, QueueState(0, 0, false))

        /** Where the owner can drop a keys file, for example with adb push. */
        val importPath: String get() = File(Environment.getExternalStorageDirectory(), "Yggdrasil/scrapers.json").path

        /** True when the keys file is there and holds JSON, so the owner can be offered to delete it. */
        fun importFileReadable(): Boolean = KeysFile.isReadable(File(importPath))

        /** Deletes the keys file. True when it is gone. */
        fun deleteImportFile(): Boolean = KeysFile.delete(File(importPath))

        /** Reads the keys file and replaces the stored logins. Returns a short message for a toast. */
        fun importFromFile(): String {
            val file = File(importPath)
            if (!file.isFile) return "No file at $importPath"
            return try {
                val o = JSONObject(file.readText())
                val a =
                    ScraperAccounts(
                        ssDevId = o.optString("ssDevId"),
                        ssDevPassword = o.optString("ssDevPassword"),
                        ssUser = o.optString("ssUser"),
                        ssPassword = o.optString("ssPassword"),
                        sgdbKey = o.optString("sgdbKey"),
                        igdbId = o.optString("igdbClientId"),
                        igdbSecret = o.optString("igdbClientSecret"),
                        iidbKey = o.optString("iidbKey"),
                        order = _accounts.value.order,
                        off = _accounts.value.off,
                        launchBoxLoaded = _accounts.value.launchBoxLoaded,
                        hltbUrl = o.optString("hltbApiUrl").ifBlank { _accounts.value.hltbUrl },
                    )
                persist(a)

                fun word(ready: Boolean) = if (ready) "ready" else "missing"
                "Imported: ScreenScraper ${if (a.screenScraperReady) "ready" else "incomplete"}, SteamGridDB ${word(a.steamGridReady)}, " +
                    "IGDB ${if (a.igdbReady) "ready" else "incomplete"}, iiDB ${word(a.iidbReady)}"
            } catch (_: JSONException) {
                "That file is not valid JSON"
            }
        }

        private fun persist(a: ScraperAccounts) {
            prefs.edit().putString("hltbUrl", a.hltbUrl)
                .putString("ssDevId", a.ssDevId.takeUnless { it == BuiltInKeys.ssDevId }.orEmpty())
                .putString("ssUser", a.ssUser).putString("igdbId", a.igdbId).apply()
            secrets.put("ssDevPassword", a.ssDevPassword.takeUnless { it == BuiltInKeys.ssDevPassword }.orEmpty())
            secrets.put("ssPassword", a.ssPassword)
            secrets.put("sgdbKey", a.sgdbKey)
            secrets.put("igdbSecret", a.igdbSecret)
            secrets.put("iidbKey", a.iidbKey)
            _accounts.value = a.withDeveloper(BuiltInKeys.ssDevId, BuiltInKeys.ssDevPassword)
        }

        /** Saves the logins changed by [change], for the setup wizard's account forms. The values are never shown again in full. */
        fun update(change: (ScraperAccounts) -> ScraperAccounts) = persist(change(_accounts.value))

        /** Tests one service's saved keys ("screenscraper", "steamgriddb", "igdb" or "iidb"); [onResult] gets whether they work. */
        fun testService(id: String, onResult: (Boolean) -> Unit) {
            scope.launch(Dispatchers.IO) {
                val a = _accounts.value
                onResult(
                    when (id) {
                        "screenscraper" -> a.screenScraperReady && screenScraper.testLogin() != null
                        "steamgriddb" -> a.steamGridReady && steamGrid.testKey()
                        "igdb" -> a.igdbReady && igdb.testKey()
                        "iidb" -> a.iidbReady && iidb.testKey()
                        else -> false
                    },
                )
            }
        }

        fun clear() {
            prefs.edit().clear().apply()
            _accounts.value = ScraperAccounts()
        }

        /** Moves a source one place up (-1) or down (+1) in the order the sources are asked. */
        fun moveSource(source: String, by: Int) {
            val list = _accounts.value.ordered().toMutableList()
            val from = list.indexOf(source)
            val to = (from + by).coerceIn(0, list.lastIndex)
            if (from < 0 || from == to) return
            list.add(to, list.removeAt(from))
            saveOrder(list, _accounts.value.off)
        }

        /** Switches a source off or back on without losing its key. */
        fun toggleSource(source: String) {
            val off = _accounts.value.off
            saveOrder(_accounts.value.ordered(), if (source in off) off - source else off + source)
        }

        private fun saveOrder(order: List<String>, off: Set<String>) {
            prefs.edit().putString("order", order.joinToString(",")).putString("off", off.joinToString(",")).apply()
            _accounts.value = _accounts.value.copy(order = order, off = off)
        }

        /**
         * True when a stored answer should be asked for again: HowLongToBeat has not been tried for it yet, or it had no figures and is a
         * week old.
         */
        private fun timesStale(stored: String, askedAt: Long, triedHltb: Boolean): Boolean =
            !triedHltb || (timeLine(stored) == null && System.currentTimeMillis() - askedAt >= WEEK_MS)

        private val detailing = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

        /** Looks up the developer, publisher and release date of a game scraped before they were kept, once, in the background. */
        fun loadDetails(gameId: String) {
            if (!_accounts.value.anyReady || !detailing.add(gameId)) return
            scope.launch(Dispatchers.IO) {
                try {
                    service.fillDetails(gameId)
                } finally {
                    detailing.remove(gameId)
                }
            }
        }

        /** HowLongToBeat's answer, or IGDB's when it has none; null if neither could be asked. */
        private fun askTimes(title: String): TimeToBeat? {
            val a = _accounts.value
            val fromHltb = if (a.hltbOn) hltb.timeToBeat(title) else null
            if (fromHltb?.label() != null) return fromHltb
            val fromIgdb = if (a.igdbReady) igdb.timeToBeat(title) else null
            return fromIgdb?.takeIf { it.label() != null } ?: fromHltb ?: fromIgdb
        }

        /** Tests a login in the background and reports in plain words. */
        fun test(onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                val a = _accounts.value
                val ssTest = screenScraper.testLogin() ?: "ScreenScraper: login failed"
                val ss = if (a.screenScraperReady) ssTest else "ScreenScraper: not set up"
                val sgOk = if (steamGrid.testKey()) "SteamGridDB: key works" else "SteamGridDB: key failed"
                val sg = if (a.steamGridReady) sgOk else "SteamGridDB: not set up"
                val ig =
                    if (!a.igdbReady) {
                        "IGDB: not set up"
                    } else if (igdb.testKey()) {
                        "IGDB: keys work"
                    } else {
                        "IGDB: keys failed"
                    }
                val ii =
                    if (!a.iidbReady) {
                        "iiDB: not set up"
                    } else if (iidb.testKey()) {
                        "iiDB: key works"
                    } else {
                        "iiDB: key failed"
                    }
                onResult("$ss. $sg. $ig. $ii.")
            }
        }

        /** Scrapes one game now, for testing before the background queue exists. */
        fun scrapeOne(gameId: String, onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                onResult(
                    when (val r = service.scrape(gameId)) {
                        is ScrapeOutcome.Found -> "Found: ${r.match.title} (${r.match.provider})"
                        ScrapeOutcome.NotFound -> "No match found"
                        ScrapeOutcome.BadLogin -> "Scraper login missing or wrong"
                        ScrapeOutcome.Quota -> "Scraper limit reached, try later"
                        is ScrapeOutcome.Failed -> "Scrape failed: ${r.reason}"
                    },
                )
            }
        }

        /** Starts the background scrape. It carries on across restarts and waits for a network connection. */
        fun start(append: Boolean = false) {
            val request =
                OneTimeWorkRequestBuilder<ScrapeWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_MINUTES, TimeUnit.MINUTES)
                    .build()
            val policy = if (append) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
            workManager.enqueueUniqueWork(WORK_NAME, policy, request)
        }

        /** Starts the scrape after a library scan, but only if there are logins to scrape with. */
        fun startIfReady() {
            if (_accounts.value.anyReady) start()
        }

        fun pause() {
            workManager.cancelUniqueWork(WORK_NAME)
        }

        private val videoRequests = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

        /** Fetches a game's preview video once, the first time its top-screen page is shown. */
        fun fetchVideo(gameId: String) {
            if (!videoRequests.add(gameId)) return
            scope.launch(Dispatchers.IO) { service.fetchVideo(gameId) }
        }

        /** The game's manual as a file path, downloaded on first use. Null when there is none. Blocks, so call it off the main thread. */
        suspend fun manualFor(gameId: String): String? = service.fetchManual(gameId)

        fun hasNoManual(gameId: String) = service.noManual(gameId)

        /** Searches ScreenScraper for a hand correction. Null means the search failed. */
        fun findMatches(gameId: String, query: String, onResult: (List<dev.yggdrasil.core.data.scrape.ScrapeCandidate>?) -> Unit) {
            scope.launch(Dispatchers.IO) { onResult(service.candidates(gameId, query)) }
        }

        /** Applies the match the owner picked and downloads its art. */
        fun applyMatch(gameId: String, candidate: dev.yggdrasil.core.data.scrape.ScrapeCandidate, onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                onResult(
                    when (val r = service.applyMatch(gameId, candidate)) {
                        is ScrapeOutcome.Found -> "Matched to ${r.match.title}"
                        ScrapeOutcome.NotFound -> "No data for that one"
                        ScrapeOutcome.BadLogin -> "Scraper login missing or wrong"
                        ScrapeOutcome.Quota -> "Scraper limit reached, try later"
                        is ScrapeOutcome.Failed -> "Could not apply: ${r.reason}"
                    },
                )
            }
        }

        /** Loads the alternatives for the Choose art screen. Null means the game has no match to choose from. */
        fun loadArt(gameId: String, onResult: (dev.yggdrasil.core.data.scrape.ArtChoices?) -> Unit) {
            scope.launch(Dispatchers.IO) { onResult(service.artChoices(gameId)) }
        }

        /** Loads the pictures on offer for a platform. Null means the platform is unknown to ScreenScraper or the request failed. */
        fun loadSystemArt(systemId: String, onResult: (dev.yggdrasil.core.data.scrape.ArtChoices?) -> Unit) {
            scope.launch(Dispatchers.IO) { onResult(service.systemArtChoices(systemId)) }
        }

        fun pickSystemArt(systemId: String, option: dev.yggdrasil.core.data.scrape.ArtOption, onResult: (Boolean) -> Unit) {
            scope.launch(Dispatchers.IO) { onResult(service.chooseSystemArt(systemId, option)) }
        }

        /** Changes every time platform or folder art finishes downloading, so screens showing it can redraw. */
        val artChanges get() = media.systemArtChanges

        /** A Home folder's downloaded cover or hero, or null if none was chosen. */
        fun folderArt(folderId: String, kind: MediaKind): String? = media.existing(media.folderKey(folderId), kind)

        private fun keyOf(target: String): String =
            target.substringAfter(':').let { id -> if (target.startsWith("folder:")) media.folderKey(id) else media.systemKey(id) }

        /** The links the art in use for a platform ("sys:id") or folder ("folder:id") came from. */
        fun currentArt(target: String): Map<MediaKind, String> =
            SystemArt.KINDS.mapNotNull { k -> media.source(keyOf(target), k)?.let { k to it } }.toMap()

        /** Saves the picture the owner chose for a platform ("sys:id") or folder ("folder:id"). */
        fun pickTargetArt(target: String, option: ArtOption, onResult: (Boolean) -> Unit) {
            val id = target.substringAfter(':')
            scope.launch(Dispatchers.IO) {
                onResult(if (target.startsWith("folder:")) service.chooseFolderArt(id, option) else service.chooseSystemArt(id, option))
            }
        }

        // The last Find art search, so backing out of a result returns to the same list.
        private var artSearchTarget: String? = null
        private var artSearchQuery = ""
        private var artSearchResults: List<ScrapeCandidate>? = null

        /** The result the owner opened from the Find art list. */
        var artCandidate: ScrapeCandidate? = null

        fun artQueryFor(target: String): String? = artSearchQuery.takeIf { artSearchTarget == target }

        fun artResultsFor(target: String): List<ScrapeCandidate>? = artSearchResults.takeIf { artSearchTarget == target }

        fun rememberArtSearch(target: String, query: String, results: List<ScrapeCandidate>?) {
            artSearchTarget = target
            artSearchQuery = query
            artSearchResults = results
        }

        /** Searches ScreenScraper and SteamGridDB by name. Null means neither could be asked. */
        fun searchArt(query: String, onResult: (List<ScrapeCandidate>?) -> Unit) {
            scope.launch(Dispatchers.IO) { onResult(service.searchArt(query)) }
        }

        /** The covers and backdrops one search result has, with the ones already in use for [target] marked. */
        fun loadCandidateArt(candidate: ScrapeCandidate, target: String, onResult: (ArtChoices?) -> Unit) {
            scope.launch(Dispatchers.IO) { onResult(service.candidateArt(candidate)?.let { ArtChoices(it, currentArt(target)) }) }
        }

        /** Downloads the art the owner picked and keeps it. */
        fun pickArt(gameId: String, option: dev.yggdrasil.core.data.scrape.ArtOption, onResult: (Boolean) -> Unit) {
            scope.launch(Dispatchers.IO) { onResult(service.chooseArt(gameId, option)) }
        }

        /**
         * Copies a picture or video picked with Android's file picker into the app's own storage, so it survives the original being moved,
         * and hands back the option to use it. Null if the file cannot be read.
         */
        fun importPicked(uri: android.net.Uri, kind: MediaKind, onResult: (ArtOption?) -> Unit) {
            scope.launch(Dispatchers.IO) {
                val ext =
                    (context.contentResolver.getType(uri) ?: "").substringAfter('/').substringBefore('+').ifBlank { "img" }
                val dir = File(context.filesDir, "picked").also { it.mkdirs() }
                val dest = File(dir, "${System.currentTimeMillis()}.$ext")
                val ok =
                    try {
                        context.contentResolver.openInputStream(uri)?.use {
                                input ->
                            dest.outputStream().use { input.copyTo(it) }
                        } != null &&
                            dest.length() > 0
                    } catch (_: java.io.IOException) {
                        false
                    }
                onResult(if (ok) ArtOption(kind, LOCAL_PREFIX + dest.path, "From storage") else null)
            }
        }

        /** Lets the next run look again at games that found nothing. */
        fun retryMisses() {
            scope.launch(Dispatchers.IO) { scrapes.forgetMisses() }
        }

        fun cacheBytes(): Long = media.sizeBytes()

        /** Deletes the downloaded art. The next scrape run fetches it again without asking the scrapers anything. */
        fun clearCache(onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                val freed = media.clear()
                scrapes.markAllNeedDownload()
                onResult("Freed ${freed / BYTES_PER_MB} MB")
            }
        }

        /** Works through up to [limit] games: look each one up, then download its art. Called by the background worker. */
        suspend fun runBatch(limit: Int): BatchEnd {
            fetchSystemArt()
            var processed = 0
            for (id in scrapes.pending()) {
                if (processed >= limit) return BatchEnd.More
                lookUp(id)?.let { return it }
                service.download(id)
                processed++
            }
            return BatchEnd.Done
        }

        /** Downloads platform art that is still missing. Quick when everything is there, and never stops a game scrape. */
        suspend fun fetchSystemArt(): SystemArtReport {
            val report = service.scrapeSystemArt()
            if (report.wanted > 0) {
                val seen = report.typesSeen.entries.joinToString("; ") { (id, types) -> "$id=" + types.joinToString(",") }
                Log.i("ygg-scrape", "platform art: wanted=${report.wanted} fetched=${report.fetched} failed=${report.failed} types: $seen")
            }
            return report
        }

        /** Looks one game up unless that was already done. Returns how the run must end if it cannot carry on, otherwise null. */
        private suspend fun lookUp(id: String): BatchEnd? {
            if (scrapes.get(id) != null) return null
            val outcome = service.scrape(id)
            val end =
                when (val r = outcome) {
                    ScrapeOutcome.Quota -> BatchEnd.Retry
                    ScrapeOutcome.BadLogin -> BatchEnd.Stop
                    is ScrapeOutcome.Failed -> if (r.reason == "offline") BatchEnd.Retry else null
                    else -> null
                }
            Log.i("ygg-scrape", "queue lookup ${games.byId(id)?.title}: ${describe("", outcome)}")
            if (end == null) delay(PACE_MS)
            return end
        }

        /** Scrapes one game from each platform and logs what each lookup returned (never the links, which carry the login). */
        fun scrapeSample(onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                val lines =
                    games.oneEachSystem().map { id ->
                        val outcome = service.scrape(id)
                        val title = games.byId(id)?.title.orEmpty()
                        val line = describe(title, outcome)
                        Log.i("ygg-scrape", line)
                        line
                    }
                onResult("Sample done: ${lines.count { it.contains("FOUND") }} of ${lines.size} matched")
            }
        }

        private fun describe(title: String, outcome: ScrapeOutcome): String =
            when (outcome) {
                is ScrapeOutcome.Found -> {
                    val m = outcome.match.media
                    "FOUND $title -> ${outcome.match.title} (${outcome.match.provider}) cover=${m.cover != null} hero=${m.hero != null} " +
                        "logo=${m.logo != null} shot=${m.screenshot != null} video=${m.video != null}"
                }
                else -> "$title: $outcome"
            }

        private companion object {
            const val WORK_NAME = "scrape"
            const val BACKOFF_MINUTES = 5L
            const val PACE_MS = 1_000L
            const val BYTES_PER_MB = 1_048_576L
            const val TIME_FIELDS = 4
            const val TT_RUSHED = 0
            const val TT_NORMAL = 1
            const val TT_COMPLETE = 2
            const val TT_VOTES = 3
            const val WEEK_MS = 7 * 24 * 3_600_000L
        }

        private fun load() =
            ScraperAccounts(
                prefs.getString("ssDevId", "").orEmpty(),
                secrets.get("ssDevPassword"),
                prefs.getString("ssUser", "").orEmpty(),
                secrets.get("ssPassword"),
                secrets.get("sgdbKey"),
                prefs.getString("igdbId", "").orEmpty(),
                secrets.get("igdbSecret"),
                secrets.get("iidbKey"),
                prefs.getString("order", "").orEmpty().split(',').filter { it.isNotBlank() }.ifEmpty { SOURCE_ORDER },
                prefs.getString("off", "").orEmpty().split(',').filter { it.isNotBlank() }.toSet(),
                hltbUrl = prefs.getString("hltbUrl", null) ?: HLTB_DEFAULT_URL,
            ).withDeveloper(BuiltInKeys.ssDevId, BuiltInKeys.ssDevPassword)
    }

/** Scrape progress: games in the library, games finished (matched or looked up with no match), and whether a run is queued or working. */
data class QueueState(val total: Int, val done: Int, val running: Boolean) {
    val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
}

enum class BatchEnd { Done, More, Retry, Stop }
