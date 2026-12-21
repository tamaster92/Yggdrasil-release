package dev.yggdrasil.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yggdrasil.app.BuiltInKeys
import dev.yggdrasil.app.ConfirmRequest
import dev.yggdrasil.app.LaunchBoxState
import dev.yggdrasil.app.ShellStore
import dev.yggdrasil.core.data.scrape.ArtChoices
import dev.yggdrasil.core.data.scrape.ArtOption
import dev.yggdrasil.core.data.scrape.MediaKind
import dev.yggdrasil.core.data.scrape.SOURCE_NAMES
import dev.yggdrasil.core.data.scrape.ScrapeCandidate
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.RemoteImage
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTextField
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.Route
import dev.yggdrasil.core.model.ShellEvent
import kotlinx.coroutines.delay

/** Scraper accounts and the scrape itself: logins, start and pause, and the downloaded-art cache. */
@Composable
fun ScraperAccountsScreen(c: HostContext, modifier: Modifier = Modifier) {
    val scraping = c.store.scraping
    val a by scraping.accounts.collectAsStateWithLifecycle()
    val q by scraping.queue.collectAsStateWithLifecycle()
    val ra = c.store.ra
    val raAccount by ra.account.collectAsStateWithLifecycle()
    val raCounts by ra.counts.collectAsStateWithLifecycle()
    val raStatus by ra.status.collectAsStateWithLifecycle()
    val raRunning by ra.running.collectAsStateWithLifecycle()
    val first = remember { FocusRequester() }
    val ok = YggTheme.colors.accent
    val missing = YggTheme.colors.danger
    YggPage(
        "Scraper accounts",
        listOf(Hint("B", "Back"), Hint("A", "Select")),
        modifier,
        note = "Keys stay on this device. Put them in ${scraping.importPath} and choose Import. You can then delete the file.",
        firstFocus = first,
    ) {
        YggList {
            item {
                YggRow(
                    "Import keys from file",
                    Modifier.focusRequester(first),
                    trailing = "Import",
                    onClick = {
                        val message = scraping.importFromFile() + ". " + ra.importFromFile()
                        if (scraping.importFileReadable()) {
                            c.store.confirm(
                                ConfirmRequest(
                                    "Delete the keys file?",
                                    "$message. The file holds your logins in plain text, and they are saved in Yggdrasil now.",
                                    "Delete file",
                                    danger = true,
                                ) {
                                    c.store.dismissConfirm()
                                    c.store.toast(
                                        if (scraping.deleteImportFile()) "Keys file deleted" else "Could not delete it. Use a file manager",
                                    )
                                },
                            )
                        } else {
                            c.store.toast(message)
                        }
                    },
                )
            }
            item {
                YggRow(
                    "ScreenScraper",
                    detail = if (BuiltInKeys.screenScraperDeveloper) "Your own login" else "Developer id and password, and your own login",
                    trailing = if (a.screenScraperReady) "Set" else "Missing",
                    trailingColor = if (a.screenScraperReady) ok else missing,
                )
            }
            item {
                YggRow(
                    "SteamGridDB",
                    detail = "API key for hero and logo art",
                    trailing = if (a.steamGridReady) "Set" else "Missing",
                    trailingColor = if (a.steamGridReady) ok else missing,
                )
            }
            item {
                YggRow(
                    "IGDB",
                    detail = "Twitch client id and secret: descriptions, genres and art",
                    trailing = if (a.igdbReady) "Set" else "Missing",
                    trailingColor = if (a.igdbReady) ok else missing,
                )
            }
            item {
                YggRow(
                    "HowLongToBeat times",
                    detail = "Time to beat from howlongtobeat.com through a community API; sends the game's title to it. No key needed",
                    trailing = if (a.hltbOn) "On" else "Off",
                    trailingColor = if (a.hltbOn) ok else YggTheme.colors.textMuted,
                    onClick = { scraping.toggleSource("hltb") },
                )
            }
            item {
                YggRow(
                    "iiDB",
                    detail = "API key from your iiSU account: covers, backdrops and logos",
                    trailing = if (a.iidbReady) "Set" else "Missing",
                    trailingColor = if (a.iidbReady) ok else missing,
                )
            }
            item {
                val lb by scraping.launchBox.state.collectAsStateWithLifecycle()
                val busy = lb.phase == LaunchBoxState.Phase.Downloading || lb.phase == LaunchBoxState.Phase.Importing
                YggRow(
                    "LaunchBox database",
                    detail =
                        when (lb.phase) {
                            LaunchBoxState.Phase.None -> "About 110 MB, kept on this device and searched offline"
                            LaunchBoxState.Phase.Downloading -> "Downloading… ${lb.percent}%"
                            LaunchBoxState.Phase.Importing -> "Reading the file… ${lb.percent}%"
                            LaunchBoxState.Phase.Ready -> "${lb.games} games for your platforms"
                            LaunchBoxState.Phase.Failed -> "Failed: ${lb.message}"
                        },
                    trailing =
                        when (lb.phase) {
                            LaunchBoxState.Phase.Ready -> "Ready"
                            LaunchBoxState.Phase.Failed -> "Retry"
                            LaunchBoxState.Phase.None -> "Download"
                            else -> "Working"
                        },
                    trailingColor = if (lb.phase == LaunchBoxState.Phase.Ready) ok else YggTheme.colors.textMuted,
                    onClick = {
                        when {
                            busy -> c.store.toast("Already working on it")
                            lb.phase == LaunchBoxState.Phase.Ready ->
                                c.store.confirm(
                                    ConfirmRequest(
                                        "LaunchBox database",
                                        "Download it again for the newest games, or remove it from this device.",
                                        "Update",
                                        secondaryLabel = "Remove",
                                        onSecondary = { scraping.launchBox.remove() },
                                        onConfirm = { scraping.launchBox.download() },
                                    ),
                                )
                            else ->
                                c.store.confirm(
                                    ConfirmRequest(
                                        "Download the LaunchBox database?",
                                        "It is about 110 MB and takes a few minutes to read in. Use Wi-Fi.",
                                        "Download",
                                    ) { scraping.launchBox.download() },
                                )
                        }
                    },
                )
            }
            item {
                YggRow(
                    "Source order",
                    detail = "Which databases are asked first, and which are switched off",
                    trailing = "Open",
                    onClick = { c.store.go(Route("options/flows/sources/order")) },
                )
            }
            item {
                YggRow(
                    "RetroAchievements",
                    detail = "Username and web API key, to show your achievement progress",
                    trailing = if (raAccount.ready) "Set" else "Missing",
                    trailingColor = if (raAccount.ready) ok else missing,
                )
            }
            item {
                YggRow("Test logins", trailing = "Test", onClick = {
                    c.store.toast("Testing…")
                    scraping.test { c.store.toast(it) }
                    ra.test { c.store.toast(it) }
                })
            }
            item {
                YggRow(
                    "Match games to RetroAchievements",
                    detail = raStatus.ifBlank { raCounts },
                    trailing = if (raRunning) "Working" else "Match",
                    onClick = {
                        if (!raAccount.ready) c.store.toast("Add your RetroAchievements keys first") else ra.matchLibrary()
                    },
                )
            }
            item {
                YggRow(
                    "Read RetroAchievements progress",
                    detail = "Your earned achievements for every matched game, one request a second",
                    trailing = if (raRunning) "Working" else "Read",
                    onClick = {
                        if (!raAccount.ready) c.store.toast("Add your RetroAchievements keys first") else ra.refreshAll()
                    },
                )
            }
            item {
                YggRow("Sign out of RetroAchievements", trailing = "Clear", onClick = {
                    ra.signOut()
                    c.store.toast("RetroAchievements keys and matches removed")
                })
            }
            item {
                YggRow(
                    "Scrape the library",
                    detail = "${q.done} of ${q.total} games" + if (q.running) " - working" else "",
                    trailing = if (q.running) "Pause" else "Start",
                    onClick = { if (q.running) scraping.pause() else scraping.start() },
                )
            }
            item {
                YggRow("Retry games with no match", trailing = "Retry", onClick = {
                    scraping.retryMisses()
                    c.store.toast("They will be tried again on the next run")
                })
            }
            item {
                YggRow("Clear downloaded art", detail = "Frees disk space; art is fetched again later", trailing = "Clear", onClick = {
                    scraping.clearCache { c.store.toast(it) }
                })
            }
            item {
                YggRow("Try on 4 games (one per platform)", trailing = "Scrape", onClick = {
                    c.store.toast("Scraping a sample…")
                    scraping.scrapeSample { c.store.toast(it) }
                })
            }
            item {
                YggRow("Remove stored keys", trailing = "Clear", onClick = {
                    scraping.clear()
                    c.store.toast("Stored keys removed")
                })
            }
        }
    }
}

/** Correct a game's match by hand: search ScreenScraper by name, pick the right one, and its art is fetched again. */
@Composable
fun FixMatchScreen(c: HostContext, game: Game, modifier: Modifier = Modifier) {
    var query by remember(game.id) { mutableStateOf(game.title) }
    var results by remember(game.id) { mutableStateOf<List<ScrapeCandidate>?>(emptyList()) }
    var state by remember(game.id) { mutableStateOf("idle") }
    val search = {
        state = "searching"
        c.store.scraping.findMatches(game.id, query.trim()) {
            results = it
            state = if (it == null) "failed" else "done"
        }
    }
    YggPage(
        "Fix match",
        listOf(Hint("B", "Back"), Hint("A", "Pick")),
        modifier,
        note = "Find the right entry for ${game.title}",
    ) {
        YggTextField(query, { query = it }, "Type a title…", onDone = { search() })
        YggList(Modifier.weight(1f)) {
            item {
                YggRow("Search", trailing = "Search", onClick = { search() })
            }
            when (state) {
                "searching" -> item { YggRow("Searching…") }
                "failed" -> item { YggRow("Search failed", detail = "Check the connection and the ScreenScraper login") }
                "done" -> if (results.orEmpty().isEmpty()) item { YggRow("No matches") }
            }
            items(results.orEmpty()) { r ->
                val detail =
                    listOfNotNull(
                        r.platform.ifBlank { null },
                        r.year.takeIf { it > 0 }?.toString(),
                        SOURCE_NAMES[r.source].takeIf { r.source != "screenscraper" },
                    )
                YggRow(r.title, detail = detail.joinToString(" · ").ifBlank { null }, trailing = "Use", onClick = {
                    c.store.toast("Matching…")
                    c.store.dispatch(ShellEvent.Back)
                    c.store.scraping.applyMatch(game.id, r) { c.store.toast(it) }
                })
            }
        }
    }
}

/** Pick the right RetroAchievements game for a library game, by searching the list for its console. */
@Composable
fun FixRaMatchScreen(c: HostContext, game: Game, modifier: Modifier = Modifier) {
    val ra = c.store.ra
    var query by remember(game.id) { mutableStateOf(game.title) }
    var results by remember(game.id) { mutableStateOf<List<dev.yggdrasil.core.data.ra.RaGameEntry>>(emptyList()) }
    var state by remember(game.id) { mutableStateOf("idle") }
    var current by remember(game.id) { mutableStateOf("") }
    LaunchedEffect(game.id) { ra.currentMatch(game.id) { current = it } }
    val search = {
        state = "searching"
        ra.search(game.id, query.trim()) {
            results = it.orEmpty()
            state = if (it == null) "failed" else "done"
        }
    }
    YggPage(
        "Fix RetroAchievements match",
        listOf(Hint("B", "Back"), Hint("A", "Pick")),
        modifier,
        note = "${game.title}: $current",
    ) {
        YggTextField(query, { query = it }, "Type a title…", onDone = { search() })
        YggList(Modifier.weight(1f)) {
            item {
                YggRow("Search", trailing = "Search", onClick = { search() })
            }
            when (state) {
                "searching" -> item { YggRow("Searching…") }
                "failed" -> item { YggRow("Search failed", detail = "Check the connection and your RetroAchievements keys") }
                "done" -> if (results.isEmpty()) item { YggRow("No matches", detail = "Only games with achievements are listed") }
            }
            items(results, key = { it.id }) { r ->
                YggRow(r.title.substringBefore(" |"), trailing = "Use", onClick = {
                    c.store.dispatch(ShellEvent.Back)
                    ra.choose(game.id, r) { c.store.toast(it) }
                })
            }
            item {
                YggRow("Remove the match", trailing = "Remove", trailingColor = YggTheme.colors.danger, onClick = {
                    c.store.dispatch(ShellEvent.Back)
                    ra.unmatch(game.id) { c.store.toast(it) }
                })
            }
        }
    }
}

private val ART_KINDS =
    listOf(
        MediaKind.Cover to "Cover",
        MediaKind.Hero to "Hero",
        MediaKind.Logo to "Logo",
        MediaKind.Screenshot to "Screenshot",
        MediaKind.Video to "Video",
    )

private val FOLDER_ART_KINDS = listOf(MediaKind.Cover to "Tile", MediaKind.Hero to "Backdrop")
private val SYSTEM_ART_KINDS = FOLDER_ART_KINDS + (MediaKind.Logo to "Logo")

/** Choose art: every cover, hero, logo, screenshot and video found for a game; pick one to use. LB and RB change type. */
@Composable
fun ChooseArtScreen(c: HostContext, route: Route, game: Game, modifier: Modifier = Modifier) {
    ArtChooser(
        c,
        route,
        ArtSource(
            game.id,
            game.title,
            ART_KINDS,
            "This game has no scraper match yet. Try Fix match first.",
            { done -> c.store.scraping.loadArt(game.id, done) },
            { option, done -> c.store.scraping.pickArt(game.id, option, done) },
        ),
        modifier,
    )
}

/** Choose art for a platform: the console photos and backdrops ScreenScraper has, for its Home tile and top-screen page. */
@Composable
fun ChooseSystemArtScreen(c: HostContext, route: Route, system: GameSystem, modifier: Modifier = Modifier) {
    ArtChooser(
        c,
        route,
        ArtSource(
            "system-${system.id}",
            system.name,
            SYSTEM_ART_KINDS,
            "No source has pictures for this platform, or none could be reached.",
            { done -> c.store.scraping.loadSystemArt(system.id, done) },
            { option, done -> c.store.scraping.pickSystemArt(system.id, option, done) },
            squareTiles = true,
            onSearch = { c.store.go(Route("options/flows/artsearch/sys:${system.id}")) },
        ),
        modifier,
    )
}

/** Choose art for a Home folder. It starts with nothing; Search by name finds games or titles to take art from. */
@Composable
fun ChooseFolderArtScreen(c: HostContext, route: Route, folderId: String, name: String, modifier: Modifier = Modifier) {
    val target = "folder:$folderId"
    ArtChooser(
        c,
        route,
        ArtSource(
            "folder-$folderId",
            name,
            FOLDER_ART_KINDS,
            "",
            { done -> done(ArtChoices(emptyList(), c.store.scraping.currentArt(target))) },
            { option, done -> c.store.scraping.pickTargetArt(target, option, done) },
            squareTiles = true,
            onSearch = { c.store.go(Route("options/flows/artsearch/$target")) },
        ),
        modifier,
    )
}

/** Search ScreenScraper and SteamGridDB by name for art for a platform ("sys:id") or a Home folder ("folder:id"). */
@Composable
fun ArtSearchScreen(c: HostContext, target: String, name: String, modifier: Modifier = Modifier) {
    val scraping = c.store.scraping
    var query by remember(target) { mutableStateOf(scraping.artQueryFor(target) ?: name) }
    var results by remember(target) { mutableStateOf(scraping.artResultsFor(target)) }
    var state by remember(target) { mutableStateOf(if (scraping.artResultsFor(target) != null) "done" else "idle") }
    val search = {
        state = "searching"
        scraping.searchArt(query.trim()) {
            results = it
            scraping.rememberArtSearch(target, query, it)
            state = if (it == null) "failed" else "done"
        }
    }
    YggPage(
        "Find art",
        listOf(Hint("B", "Back"), Hint("A", "Pick")),
        modifier,
        note = "Search every source that is set up for $name",
    ) {
        YggTextField(query, { query = it }, "Type a title…", onDone = { search() })
        YggList(Modifier.weight(1f)) {
            item {
                YggRow("Search", trailing = "Search", onClick = { search() })
            }
            when (state) {
                "searching" -> item { YggRow("Searching…") }
                "failed" -> item { YggRow("Search failed", detail = "Check the connection and the scraper logins") }
                "done" -> if (results.orEmpty().isEmpty()) item { YggRow("No matches") }
            }
            items(results.orEmpty()) { r ->
                val detail =
                    listOfNotNull(
                        r.platform.ifBlank { null },
                        r.year.takeIf { it > 0 }?.toString(),
                        SOURCE_NAMES[r.source] ?: r.source,
                    )
                YggRow(r.title, detail = detail.joinToString(" · "), trailing = "Art", onClick = {
                    scraping.artCandidate = r
                    c.store.go(Route("options/flows/artpick/$target"))
                })
            }
        }
    }
}

/** The covers and backdrops of the search result the owner opened, to pick from for a platform or folder. */
@Composable
fun ArtPickScreen(c: HostContext, route: Route, target: String, modifier: Modifier = Modifier) {
    val scraping = c.store.scraping
    val candidate = scraping.artCandidate
    ArtChooser(
        c,
        route,
        ArtSource(
            "pick-$target-${candidate?.source}-${candidate?.providerGameId}",
            candidate?.title.orEmpty(),
            if (target.startsWith("sys:")) SYSTEM_ART_KINDS else FOLDER_ART_KINDS,
            "That result has no cover or backdrop art.",
            { done -> if (candidate == null) done(null) else scraping.loadCandidateArt(candidate, target, done) },
            { option, done -> scraping.pickTargetArt(target, option, done) },
            squareTiles = true,
        ),
        modifier,
    )
}

/** What a Choose art screen needs: how to load the options and save a pick, and the types it offers. */
private class ArtSource(
    val key: String,
    val title: String,
    val kinds: List<Pair<MediaKind, String>>,
    val noMatchText: String,
    val load: ((ArtChoices?) -> Unit) -> Unit,
    val pick: (ArtOption, (Boolean) -> Unit) -> Unit,
    val squareTiles: Boolean = false,
    /** When set, a Search by name chip appears that opens the Find art search. */
    val onSearch: (() -> Unit)? = null,
)

@Composable
private fun ArtChooser(c: HostContext, route: Route, src: ArtSource, modifier: Modifier) {
    val tab = (c.shell.memory[ShellStore.tabKey(route)] ?: 0).coerceIn(0, src.kinds.lastIndex)
    val (kind, kindName) = src.kinds[tab]
    var choices by remember(src.key) { mutableStateOf<ArtChoices?>(null) }
    var state by remember(src.key) { mutableStateOf("loading") }
    var current by remember(src.key) { mutableStateOf<Map<MediaKind, String>>(emptyMap()) }
    LaunchedEffect(src.key) {
        src.load { r ->
            choices = r
            current = r?.current.orEmpty()
            state = if (r == null) "none" else "ready"
        }
    }
    val startedWith = choices?.current?.get(kind)
    val shown = choices?.options.orEmpty().filter { it.kind == kind }.sortedByDescending { it.url == startedWith }
    val first = remember(kind, shown.size) { FocusRequester() }
    LaunchedEffect(kind, state, shown.size) {
        if (shown.isNotEmpty()) {
            delay(FOCUS_DELAY_MS)
            runCatching { first.requestFocus() }
        }
    }
    val pick: (ArtOption) -> Unit = { o ->
        c.store.toast("Downloading…")
        src.pick(o) { ok ->
            if (ok) current = current + (o.kind to o.url)
            c.store.toast(if (ok) "$kindName updated" else "Download failed")
        }
    }
    // Android's own file picker; the picture is copied into the app and then used like any other choice.
    val picker =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                c.store.scraping.importPicked(uri, kind) { option ->
                    if (option != null) pick(option) else c.store.toast("Could not read that file")
                }
            }
        }
    // Y opens the picker for the type on show.
    DisposableEffect(kind) {
        c.store.optionsInterceptor = { true.also { picker.launch(arrayOf(if (kind == MediaKind.Video) "video/*" else "image/*")) } }
        onDispose { c.store.optionsInterceptor = null }
    }
    YggPage(
        "Choose art",
        listOf(Hint("B", "Back"), Hint("LB RB", "Type"), Hint("A", "Use this"), Hint("Y", "From storage")),
        modifier,
        note = src.title,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            src.kinds.forEachIndexed { i, (_, name) ->
                YggChip(name, i == tab, { c.store.remember(ShellStore.tabKey(route), i) }, focusable = false)
            }
            src.onSearch?.let { search -> YggChip("Search by name", false, search) }
        }
        when {
            state == "loading" -> YggRow("Loading options…")
            state == "none" -> YggRow("Nothing to choose from", detail = src.noMatchText)
            shown.isEmpty() ->
                YggRow(
                    "No ${kindName.lowercase()} options found",
                    detail = if (src.onSearch != null) "Use Search by name to find some" else null,
                )
            kind == MediaKind.Video ->
                YggList {
                    itemsIndexed(shown) { i, o ->
                        YggRow(
                            o.label,
                            if (i == 0) Modifier.focusRequester(first) else Modifier,
                            trailing = if (o.url == current[kind]) "Current" else "Use",
                            onClick = { pick(o) },
                        )
                    }
                }
            kind == MediaKind.Cover ->
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        shown,
                    ) { i, o -> ArtTile(o, o.url == current[kind], if (i == 0) first else null, src.squareTiles) { pick(o) } }
                }
            else ->
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        shown,
                    ) { i, o -> ArtTile(o, o.url == current[kind], if (i == 0) first else null, src.squareTiles) { pick(o) } }
                }
        }
    }
}

@Composable
private fun ArtTile(option: ArtOption, isCurrent: Boolean, focus: FocusRequester?, square: Boolean, onPick: () -> Unit) {
    val frame =
        when (option.kind) {
            MediaKind.Cover -> Modifier.size(COVER_TILE_W.dp, (if (square) COVER_TILE_W else COVER_TILE_H).dp)
            MediaKind.Logo -> Modifier.fillMaxWidth().aspectRatio(LOGO_RATIO)
            else -> Modifier.fillMaxWidth().aspectRatio(WIDE_RATIO)
        }
    Column(
        if (option.kind == MediaKind.Cover) Modifier.width(COVER_TILE_W.dp) else Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            frame.then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                .yggFocusable(onClick = onPick, cornerRadius = 10.dp),
        ) {
            RemoteImage(
                option.url,
                Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(8.dp)),
                if (option.kind == MediaKind.Logo) ContentScale.Fit else ContentScale.Crop,
            )
        }
        Text(
            option.label + if (isCurrent) " · Current" else "",
            modifier = Modifier.padding(top = 6.dp),
            style = YggTheme.type.label.copy(fontSize = 11.sp),
            color = if (isCurrent) YggTheme.colors.accent else YggTheme.colors.textMuted,
            maxLines = 1,
        )
    }
}

private const val FOCUS_DELAY_MS = 150L
private const val COVER_TILE_W = 150
private const val COVER_TILE_H = 215
private const val WIDE_RATIO = 16f / 9f
private const val LOGO_RATIO = 2f

/** The order the databases are asked in, and which are switched off. Left and Right move the highlighted one up and down. */
@Composable
fun SourceOrderScreen(c: HostContext, modifier: Modifier = Modifier) {
    val scraping = c.store.scraping
    val a by scraping.accounts.collectAsStateWithLifecycle()
    val first = remember { FocusRequester() }
    YggPage(
        "Source order",
        listOf(Hint("B", "Back"), Hint("A", "On / off"), Hint("Left Right", "Move up / down")),
        modifier,
        note = "The first database to know a game gives its details; the next ones fill in what is missing.",
        firstFocus = first,
    ) {
        val order = a.ordered()
        YggList {
            items(order, key = { it }) { id ->
                val has = id == "launchbox" && !a.launchBoxLoaded
                val state =
                    when {
                        id in a.off -> "Off"
                        a.usable(id) -> "On"
                        has -> "Not downloaded"
                        else -> "No key"
                    }
                YggRow(
                    "${order.indexOf(id) + 1}. ${SOURCE_NAMES[id] ?: id}",
                    Modifier.then(if (id == order.first()) Modifier.focusRequester(first) else Modifier).onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.DirectionLeft -> true.also { scraping.moveSource(id, -1) }
                            Key.DirectionRight -> true.also { scraping.moveSource(id, 1) }
                            else -> false
                        }
                    },
                    trailing = state,
                    trailingColor =
                        when (state) {
                            "On" -> YggTheme.colors.success
                            "No key", "Not downloaded" -> YggTheme.colors.warning
                            else -> YggTheme.colors.textMuted
                        },
                    onClick = { scraping.toggleSource(id) },
                )
            }
        }
    }
}
