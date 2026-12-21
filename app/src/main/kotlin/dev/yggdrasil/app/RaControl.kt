package dev.yggdrasil.app

import android.content.Context
import android.os.Environment
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.db.LibraryDb
import dev.yggdrasil.core.data.db.RaMatchEntity
import dev.yggdrasil.core.data.ra.RaAccount
import dev.yggdrasil.core.data.ra.RaAchievement
import dev.yggdrasil.core.data.ra.RaClient
import dev.yggdrasil.core.data.ra.RaConsoles
import dev.yggdrasil.core.data.ra.RaGameEntry
import dev.yggdrasil.core.data.ra.RaGameRow
import dev.yggdrasil.core.data.ra.RaMatchService
import dev.yggdrasil.core.data.ra.RaMatchStore
import dev.yggdrasil.core.data.ra.RaMatcher
import dev.yggdrasil.core.data.ra.RaProgress
import dev.yggdrasil.core.data.ra.RaProgressStore
import dev.yggdrasil.core.data.ra.RaStoredMatch
import dev.yggdrasil.core.data.ra.RaUnlockEvent
import dev.yggdrasil.core.data.scrape.UrlConnectionFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** The RetroAchievements login and the matching of library games to RetroAchievements games. Keys stay on this device. */
@Singleton
@Suppress("TooManyFunctions")
class RaControl
    @Inject
    constructor(
        @ApplicationContext context: Context,
        db: LibraryDb,
        private val scope: CoroutineScope,
    ) {
        private val prefs = context.getSharedPreferences("retroachievements", Context.MODE_PRIVATE)
        private val secrets = SecretPrefs(prefs)
        private val _account = MutableStateFlow(RaAccount(prefs.getString("user", "").orEmpty(), secrets.get("key")))
        val account: StateFlow<RaAccount> = _account.asStateFlow()

        private val games = db.games()
        private val matches = db.raMatches()
        private val client = RaClient(UrlConnectionFetcher()) { _account.value }
        private val _unlocks = MutableSharedFlow<RaUnlockEvent>(extraBufferCapacity = 4)

        /** Fired when a read after a play session finds achievements that were not in the cached copy. */
        val unlocks: SharedFlow<RaUnlockEvent> = _unlocks.asSharedFlow()

        private val progressDao = db.raProgress()
        private val progressStore = RaProgressStore(progressDao, client)

        /** The cached progress of every matched game, keyed by the library game's id. */
        val progress: StateFlow<Map<String, RaProgress>> =
            combine(matches.observeAll(), progressDao.observeAll()) { m, p ->
                val byRa = p.mapNotNull { RaProgressStore.decode(it) }.associateBy { it.raGameId }
                m.mapNotNull { match -> byRa[match.raGameId]?.let { match.gameId to it } }.toMap()
            }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

        private val _status = MutableStateFlow("")

        /** What the matching run is doing, or how the last one ended. Empty until one has run. */
        val status: StateFlow<String> = _status.asStateFlow()

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        /** How many games have a match, and by what means. */
        val counts: StateFlow<String> =
            matches.observeAll().map { list ->
                val byFile = list.count { it.how == "hash" }
                if (list.isEmpty()) "No games matched yet" else "${list.size} matched ($byFile by file, ${list.size - byFile} by name)"
            }.stateIn(scope, SharingStarted.Eagerly, "")

        private val consoleLists = HashMap<Int, List<RaGameEntry>>()

        /** True when RetroAchievements is offered for this game's system, so a manual match makes sense. */
        fun supports(systemId: String) = RaConsoles.idFor(systemId) != null

        /** What a game is matched to now, as a short line, or "Not matched". */
        fun currentMatch(gameId: String, onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                val m = matches.all().firstOrNull { it.gameId == gameId }
                onResult(
                    when {
                        m == null -> "Not matched"
                        m.how == "hash" -> "${m.raTitle} (matched by file)"
                        m.how == "name" -> "${m.raTitle} (matched by name)"
                        else -> "${m.raTitle} (chosen by you)"
                    },
                )
            }
        }

        /** Searches RetroAchievements' list for the game's console. Null means the list could not be read. */
        fun search(gameId: String, query: String, onResult: (List<RaGameEntry>?) -> Unit) {
            scope.launch(Dispatchers.IO) {
                val console = games.byId(gameId)?.let { RaConsoles.idFor(it.systemId) }
                val list = console?.let { consoleLists[it] ?: client.gameList(it)?.also { l -> consoleLists[it] = l } }
                onResult(list?.let { RaMatcher.search(it, query) })
            }
        }

        /** Saves a match the person chose, which later matching runs will not overwrite, and reads its progress. */
        fun choose(gameId: String, entry: RaGameEntry, onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                matches.put(RaMatchEntity(gameId, entry.id, entry.title, RaMatchService.MANUAL))
                progressStore.refresh(entry.id, 0L)
                onResult("Matched to ${entry.title}")
            }
        }

        /** Removes a game's match. Matching runs will try it again unless it is chosen by hand. */
        fun unmatch(gameId: String, onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                matches.remove(gameId)
                onResult("Match removed")
            }
        }

        /** Reads raUser and raKey from the same keys file the scrapers use. The values are never shown. */
        fun importFromFile(): String {
            val file = File(Environment.getExternalStorageDirectory(), "Yggdrasil/scrapers.json")
            if (!file.isFile) return "RetroAchievements: no keys file"
            return try {
                val o = JSONObject(file.readText())
                val a = RaAccount(o.optString("raUser"), o.optString("raKey"))
                if (!a.ready) return "RetroAchievements: not in the file"
                prefs.edit().putString("user", a.user).apply()
                secrets.put("key", a.key)
                _account.value = a
                "RetroAchievements: ready"
            } catch (_: JSONException) {
                "RetroAchievements: the file is not valid JSON"
            }
        }

        /** Refreshes one game's progress in the background, unless it was fetched in the last ten minutes. Does nothing without a match. */
        fun refreshGame(gameId: String, force: Boolean = false, announce: Boolean = false) {
            if (!_account.value.ready) return
            scope.launch(Dispatchers.IO) {
                val raId = matches.all().firstOrNull { it.gameId == gameId }?.raGameId ?: return@launch
                // The first read of a game has nothing to compare with, so it never announces its old achievements.
                val before = if (announce) progressStore.cached(raId) else null
                val after = progressStore.refresh(raId, if (force) 0L else RaProgressStore.DEFAULT_MAX_AGE_MS)
                if (before != null && after != null && after.fetchedAt > before.fetchedAt) {
                    _unlocks.emit(RaUnlockEvent(games.byId(gameId)?.title ?: after.title, before, after))
                }
            }
        }

        /** Refreshes every matched game's progress, one call at a time with a gap, so a first run is not a burst of requests. */
        fun refreshAll() {
            if (_running.value || !_account.value.ready) return
            _running.value = true
            scope.launch(Dispatchers.IO) {
                val ids = matches.all().map { it.raGameId }.distinct()
                val done = progressStore.refreshAll(ids) { i, n -> _status.value = "Reading progress $i of $n" }
                _status.value = "Progress read for $done of ${ids.size} games"
                _running.value = false
            }
        }

        /**
         * Debug only: gives the first two games made-up achievements (the first half earned, the second all earned) so the
         * trophy screens can be checked without a RetroAchievements login. Real ids start at 1, so these use negative ones.
         */
        fun loadSample() {
            scope.launch(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                games.allRows().take(SAMPLE_GAMES).forEachIndexed { i, g ->
                    val raId = -(i + 1)
                    val earnedCount = if (i == 0) SAMPLE_PART else SAMPLE_ACHIEVEMENTS
                    val list =
                        (1..SAMPLE_ACHIEVEMENTS).map { n ->
                            RaAchievement(
                                raId * SAMPLE_ID_STEP - n,
                                "Sample achievement $n",
                                "Do sample thing $n in ${g.title}",
                                n * SAMPLE_POINTS,
                                "0",
                                if (n <= earnedCount) now - n * DAY_MS else 0L,
                                n % 2 == 0,
                            )
                        }
                    matches.put(RaMatchEntity(g.id, raId, g.title, "manual"))
                    progressDao.put(RaProgressStore.encode(RaProgress(raId, g.title, list, now)))
                }
            }
        }

        /** Debug only: removes the made-up data again. */
        fun clearSample() {
            scope.launch(Dispatchers.IO) {
                matches.all().filter { it.raGameId < 0 }.forEach { matches.remove(it.gameId) }
                progressDao.clearSample()
            }
        }

        fun signOut() {
            prefs.edit().clear().apply()
            _account.value = RaAccount()
            scope.launch(Dispatchers.IO) {
                matches.clear()
                progressDao.clear()
            }
            _status.value = ""
        }

        /** Tests the login in the background and reports in plain words. */
        fun test(onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                onResult(
                    if (!_account.value.ready) {
                        "RetroAchievements: not set up"
                    } else {
                        client.testLogin()?.let { "RetroAchievements: signed in as ${it.user}, ${it.points} points" }
                            ?: "RetroAchievements: login failed"
                    },
                )
            }
        }

        /** Saves the RetroAchievements user name and key typed in the setup wizard. */
        fun setAccount(user: String, key: String) {
            prefs.edit().putString("user", user.trim()).apply()
            secrets.put("key", key.trim())
            _account.value = RaAccount(user.trim(), key.trim())
        }

        /** Tests the saved login; [onResult] gets whether RetroAchievements accepted it. */
        fun testOk(onResult: (Boolean) -> Unit) {
            scope.launch(Dispatchers.IO) { onResult(_account.value.ready && client.testLogin() != null) }
        }

        /** Matches the whole library in the background. A game matched by hand is left alone. */
        fun matchLibrary() {
            if (_running.value || !_account.value.ready) return
            _running.value = true
            scope.launch(Dispatchers.IO) {
                _status.value = "Starting"
                val service =
                    RaMatchService(
                        games = { games.allRows().map { RaGameRow(it.id, it.title, it.systemId, it.path) } },
                        store = Store(),
                        lists = client,
                    )
                val r = service.matchAll { _status.value = it }
                _status.value =
                    "${r.matched} of ${r.total} matched (${r.byHash} by file, ${r.byName} by name), ${r.unmatched} not found, " +
                    "${r.skipped} on systems RetroAchievements is not set up for" +
                    if (r.failedSystems.isEmpty()) "" else ", list failed for ${r.failedSystems.joinToString()}"
                _running.value = false
            }
        }

        private inner class Store : RaMatchStore {
            override suspend fun saved() = matches.all().map { RaStoredMatch(it.gameId, it.raGameId, it.raTitle, it.how) }

            override suspend fun put(match: RaStoredMatch) =
                matches.put(
                    RaMatchEntity(match.gameId, match.raGameId, match.raTitle, match.how),
                )

            override suspend fun remove(gameId: String) = matches.remove(gameId)
        }

        private companion object {
            const val SAMPLE_GAMES = 2
            const val SAMPLE_PART = 3
            const val SAMPLE_ACHIEVEMENTS = 6
            const val SAMPLE_ID_STEP = 100
            const val SAMPLE_POINTS = 5
            const val DAY_MS = 86_400_000L
        }
    }
