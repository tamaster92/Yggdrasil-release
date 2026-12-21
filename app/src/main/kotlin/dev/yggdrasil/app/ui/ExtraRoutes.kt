package dev.yggdrasil.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yggdrasil.app.EmulatorLauncher
import dev.yggdrasil.app.LicenseCatalog
import dev.yggdrasil.app.LicenseEntry
import dev.yggdrasil.core.data.GameEdit
import dev.yggdrasil.core.data.playtime.PlaytimeStats
import dev.yggdrasil.core.input.Hotkey
import dev.yggdrasil.core.input.LauncherHotkey
import dev.yggdrasil.core.model.FocusedItem
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.Hotbar
import dev.yggdrasil.core.model.PlaytimeRange
import dev.yggdrasil.core.model.RandomPick
import dev.yggdrasil.core.model.ReleaseDate
import dev.yggdrasil.core.model.Route
import dev.yggdrasil.core.model.ShellEvent
import dev.yggdrasil.core.model.WidgetCatalogue
import dev.yggdrasil.featurecompanion.BrowserHandle
import dev.yggdrasil.featurecompanion.CompanionScreen
import dev.yggdrasil.featurecompanion.GuideEntry
import dev.yggdrasil.featurecompanion.GuideType
import dev.yggdrasil.featurecompanion.ShortcutsEditor
import dev.yggdrasil.featureedithome.EditHomeScreen
import dev.yggdrasil.featureedithome.WidgetSettingsScreen
import dev.yggdrasil.featureemulators.EmulatorProfileScreen
import dev.yggdrasil.featureemulators.TextEntryScreen
import dev.yggdrasil.featurelaunch.LaunchError
import dev.yggdrasil.featurelaunch.LaunchScreen
import dev.yggdrasil.featurelibrary.CollectionScreen
import dev.yggdrasil.featurelibrary.CollectionsScreen
import dev.yggdrasil.featurelibrary.LibraryToolsScreen
import dev.yggdrasil.featurelibrary.ScrapeUi
import dev.yggdrasil.featurelibrary.ToolsFolders
import dev.yggdrasil.featureoptions.ChoiceFlowScreen
import dev.yggdrasil.featureoptions.DetailField
import dev.yggdrasil.featureoptions.EditDetailsScreen
import dev.yggdrasil.featureoptions.ReorderScreen
import dev.yggdrasil.featureoverlay.DeviceActions
import dev.yggdrasil.featureoverlay.DeviceState
import dev.yggdrasil.featureoverlay.OverlayScreen
import dev.yggdrasil.featureplaytime.PlaytimeScreen
import dev.yggdrasil.featuresearch.SearchScreen
import dev.yggdrasil.featuresettings.HotkeyScreen
import dev.yggdrasil.featuretheme.ThemeActions
import dev.yggdrasil.featuretheme.ThemeScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Sorts = listOf("Manual", "Last played", "A to Z", "Release date", "Most played")
private const val MAX_RESULTS = 40
private const val EVERYWHERE = "Works wherever Yggdrasil is in front, even over the overlay."
private const val OWN_SCREENS = "Works on Yggdrasil's own screens, not over a game."
private const val LISTEN_TIMEOUT_MS = 8_000L
private const val DEVICE_REFRESH_MS = 2_000L

/** Search, Edit home, collections, library tools, save conflict and the Options flows. */
@Composable
@Suppress("CyclomaticComplexMethod", "ReturnCount")
fun ExtraRoute(c: HostContext, route: Route, modifier: Modifier): Boolean {
    val content = c.contentState
    val gameTitle = { id: String -> c.games.firstOrNull { it.id == id }?.title ?: id }
    when {
        route.path == "search" -> {
            val results = searchResults(c)
            LaunchedEffect(results.firstOrNull()?.id) {
                c.store.dispatch(ShellEvent.Focus(results.firstOrNull()?.let { FocusedItem.Game(it.id) }))
            }
            SearchScreen(
                c.searchQuery,
                results,
                c.store::setQuery,
                { c.store.go(Route.game(it.id)) },
                { c.store.dispatch(ShellEvent.Focus(FocusedItem.Game(it.id))) },
                modifier,
            )
        }
        route.path == "edithome" -> {
            val items = c.editItems()
            EditHomeScreen(
                items,
                c.library.systems,
                c.widgets,
                Hotbar.resolve(content.hotbar),
                onMove = { id, dir ->
                    val (dc, dr) = delta(dir)
                    HomeGrid.move(items, id, dc, dr, c.zoomCols(), c.zoomRows())?.let(c::saveEdit)
                },
                onFocus = { c.store.dispatch(ShellEvent.Focus(it)) },
                onAdd = { c.store.go(Route("edithome/add/auto")) },
                onAddAt = { col, row -> c.store.go(Route("edithome/add/c${col}r$row")) },
                onSlot = { c.store.go(Route("edithome/add/s$it")) },
                gameOf = { id -> c.games.firstOrNull { it.id == id } },
                folderName = { id -> content.collections.firstOrNull { it.id == id }?.name ?: id },
                folderCover = { id -> c.store.scraping.folderArt(id, dev.yggdrasil.core.data.scrape.MediaKind.Cover) },
                setTabHandler = { c.store.tabInterceptor = it },
                initialPage = c.shell.memory["edithome#page"] ?: 0,
                onPage = { c.store.remember("edithome#page", it) },
                cols = c.zoomCols(),
                rows = c.zoomRows(),
                initialFocus = c.shell.memory["edithome#focus"] ?: -1,
                onFocusIndex = { c.store.remember("edithome#focus", it) },
                interactive = c.options == null,
                modifier = modifier,
            )
        }
        route.path.startsWith("edithome/add/") -> return AddRoute(c, route, modifier)
        route.path.startsWith("edithome/options/") -> {
            val id = "widget:" + route.path.substringAfterLast('/').replace('-', ':')
            val item = c.homeItems().firstOrNull { it.id == id } ?: return false
            val def = WidgetCatalogue.def(item.ref) ?: return false
            val context = androidx.compose.ui.platform.LocalContext.current
            val withSystems =
                def.copy(
                    options =
                        def.options.map {
                            if (it.key == "system") {
                                it.copy(
                                    values =
                                        listOf(RandomPick.ANY_SYSTEM) +
                                            c.library.systems.map {
                                                    s ->
                                                s.name
                                            },
                                )
                            } else {
                                it
                            }
                        },
                )
            WidgetSettingsScreen(
                def.title,
                withSystems,
                item.options,
                onChange = { key, value -> c.content.setHomeLayout(HomeGrid.withOption(c.homeItems(), id, key, value)) },
                notificationAccess = if (def.ref == WidgetCatalogue.NOW_PLAYING) c.widgets.nowPlayingAllowed else null,
                onGrantAccess = {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                    )
                },
                modifier = modifier,
            )
        }
        route.path == "debugmenu" && dev.yggdrasil.app.DevMenu.enabled -> DebugMenu(c, modifier)
        route.path == "scrapers" -> ScraperAccountsScreen(c, modifier)
        route.path == "feedback" -> FeedbackScreen(c, modifier)
        route.path == "licenses" -> LicensesScreen(c, modifier)
        route.path == "privacy" ->
            LicenseTextScreen(LicenseEntry("privacy", "Privacy", "", "What Yggdrasil stores and sends", "PRIVACY.txt"), modifier)
        route.root == "licenses" -> LicenseCatalog.byId(route.arg)?.let { LicenseTextScreen(it, modifier) } ?: return false
        route.root == "launch" -> {
            val game = c.games.firstOrNull { it.id == route.arg } ?: return false
            LaunchedEffect(game.id) { c.store.dispatch(ShellEvent.Focus(FocusedItem.Game(game.id))) }
            val real = !c.store.control.useFake.value
            val emulator = if (real) c.store.launcher.emulatorName(game.systemId, game.path.substringAfterLast('.', "")) else "NetherSX2"
            if (real) {
                LaunchedEffect(game.id) {
                    when (val r = c.store.launcher.launch(game)) {
                        is dev.yggdrasil.app.LaunchResult.Started -> {
                            c.store.setLaunchError(null)
                            // The game has the top screen to itself, so the bottom one shows the in-game panel by itself.
                            if (!c.store.launcher.usesBothScreens(game.systemId)) c.store.openCompanionFor(game.id)
                        }
                        is dev.yggdrasil.app.LaunchResult.Failed ->
                            if (r.errorKey == dev.yggdrasil.app.APP_GONE) {
                                c.store.toast("${game.title} is no longer installed, so it was removed from Android games")
                                c.store.dispatch(ShellEvent.Reset(Route.Home))
                            } else {
                                c.store.setLaunchError(r.errorKey)
                            }
                    }
                }
            }
            LaunchScreen(
                game.title,
                emulator,
                LaunchError.from(c.launchError),
                { err ->
                    when (err) {
                        LaunchError.NotInstalled -> {
                            if (real) {
                                c.store.toast("Install $emulator from your app store, then try again")
                            } else {
                                c.content.installEmulator("nethersx2")
                                c.store.setLaunchError(null)
                                c.store.toast("NetherSX2 installed")
                            }
                        }
                        LaunchError.BiosMissing -> {
                            c.store.setLaunchError(null)
                            c.store.toast("BIOS found")
                        }
                        LaunchError.StartFailed -> c.store.dispatch(ShellEvent.Back)
                        LaunchError.FileMissing -> {
                            if (real) {
                                c.store.scanLibrary()
                                c.store.dispatch(ShellEvent.Back)
                            } else {
                                c.store.setLaunchError(null)
                                c.store.toast("Game file found")
                            }
                        }
                    }
                },
                { c.store.go(Route("options/flows/emulator/${game.id}")) },
                {
                    if (real) c.store.launcher.quit()
                    c.store.dispatch(ShellEvent.Back)
                },
                { c.store.go(Route("overlay/${game.id}")) },
                modifier,
            )
        }
        route.path == "playtime" -> PlaytimeRoute(c, modifier)
        route.root == "emulators" && route.path.endsWith("/profile") -> {
            val emu = content.emulators.firstOrNull { it.id == route.path.substringAfter('/').substringBefore('/') } ?: return false
            EmulatorProfileScreen(
                emu.name,
                {
                    if (emu.packageName.isEmpty() || !c.store.openApp(emu.packageName)) c.store.toast("${emu.name} cannot be opened")
                },
                { c.store.toast("Reset to shared") },
                {
                    c.store.toast("Profile saved")
                    c.store.dispatch(ShellEvent.Back)
                },
                c.store::toast,
                modifier,
                if (emu.custom) {
                    {
                        c.store.customEmulators.remove(emu.id)
                        c.store.toast("${emu.name} removed")
                        c.store.dispatch(ShellEvent.Back)
                    }
                } else {
                    null
                },
            )
        }
        route.root == "emulators" && route.arg.startsWith("rename/") -> {
            val id = route.arg.removePrefix("rename/")
            val current = content.emulators.firstOrNull { it.id == id }?.name ?: return false
            var text by remember { mutableStateOf(current) }
            TextEntryScreen(
                "Rename emulator",
                current,
                text,
                { text = it },
                {
                    c.store.renameEmulator(id, text)
                    c.store.dispatch(ShellEvent.Back)
                },
                modifier,
            )
        }
        route.path == "setup" -> {
            SetupRoute(c, modifier)
        }
        route.path == "theme" -> {
            val themes by c.themeStore.catalogue.collectAsStateWithLifecycle()
            val context = androidx.compose.ui.platform.LocalContext.current
            val picker =
                androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                ) { uri -> if (uri != null) c.store.toast(c.themeStore.importUri(uri)) }
            var imageKind by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("home") }
            val imagePicker =
                androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                ) { uri -> if (uri != null) c.store.toast(c.themeStore.setImage(imageKind, uri)) }
            var soundName by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("focus") }
            val soundPicker =
                androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                ) { uri -> if (uri != null) c.store.toast(c.themeStore.setSound(soundName, uri)) }
            ThemeScreen(
                c.theme,
                themes,
                c.themeStore::set,
                c.store::toast,
                ThemeActions(
                    share = { n, s ->
                        val sheet = c.themeStore.shareIntent(n, s)
                        if (sheet == null) {
                            "Could not prepare the file"
                        } else {
                            runCatching {
                                context.startActivity(
                                    sheet,
                                )
                            }.fold({ "" }, { "No app to share with" })
                        }
                    },
                    pickImport = { picker.launch(arrayOf("*/*")) },
                    pickImage = {
                        imageKind = it
                        imagePicker.launch(arrayOf("image/*"))
                    },
                    clearImage = c.themeStore::clearImage,
                    playSound = {
                            n ->
                        dev.yggdrasil.core.design.UiSound.entries.firstOrNull { it.name.lowercase() == n }?.let(c.store.sounds::preview)
                    },
                    pickSound = {
                        soundName = it
                        soundPicker.launch(arrayOf("audio/*", "application/ogg", "application/octet-stream"))
                    },
                    themeSupplies = c.themeStore::themeSupplies,
                    reload = { c.themeStore.reload { loaded -> c.store.toast("${loaded.themes.size} themes loaded") } },
                    save = c.themeStore::save,
                    export = c.themeStore::export,
                    importable = c.themeStore::importable,
                    import = c.themeStore::importFile,
                    backup = c.themeStore::backup,
                ),
                modifier,
            )
        }
        route.root == "companion" -> {
            LaunchedEffect(route.arg) { c.store.dispatch(ShellEvent.Focus(FocusedItem.Game(route.arg))) }
            val fake by c.store.control.useFake.collectAsStateWithLifecycle()
            val title = c.games.firstOrNull { it.id == route.arg }?.title.orEmpty()
            var reading by remember { mutableStateOf<GuideEntry?>(null) }
            // The game keeps running while the companion shows; the controller stays here so the guide can be read.
            LaunchedEffect(route.arg, fake) { if (!fake) c.store.launcher.resumeGame(giveControls = false) }
            val browser = remember(route.arg) { BrowserHandle() }
            val editor = remember(route.arg) { ShortcutsEditor() }
            val shortcutList by c.store.shortcuts.shortcuts.collectAsStateWithLifecycle()
            DisposableEffect(reading) {
                c.store.backInterceptor = {
                    when {
                        reading != null -> true.also { reading = null }
                        editor.back() -> true
                        browser.active && browser.canGoBack() -> true.also { browser.goBack() }
                        else -> false
                    }
                }
                onDispose { c.store.backInterceptor = null }
            }
            DisposableEffect(browser) {
                c.store.tabInterceptor = browser::stepTab
                onDispose {
                    c.store.tabInterceptor = null
                    browser.destroy()
                }
            }
            // The manual comes from ScreenScraper the first time the companion opens for a game, then from the device.
            var manual by remember(route.arg) { mutableStateOf<GuideEntry?>(null) }
            var status by remember(route.arg) { mutableStateOf("") }
            LaunchedEffect(route.arg, fake) {
                if (fake || c.store.scraping.hasNoManual(route.arg)) return@LaunchedEffect
                status = "Looking for the manual…"
                val path = withContext(Dispatchers.IO) { c.store.scraping.manualFor(route.arg) }
                manual = path?.let { GuideEntry(it, "Game manual", GuideType.Pdf) }
                status = if (path == null) "No manual found for this game" else ""
            }
            val real =
                if (fake) {
                    null
                } else {
                    companionReal(c, route.arg, title, reading, manual, status, browser, shortcutList, editor) { reading = it }
                }
            CompanionScreen(title, c.store::toast, modifier, real)
        }
        route.root == "hotkey" -> {
            val which = LauncherHotkey.byId(route.arg)
            val launcher by c.store.hotkeys.launcher.collectAsStateWithLifecycle()
            val overlayKey by c.store.hotkeys.hotkey.collectAsStateWithLifecycle()
            val hotkey = if (which == null) overlayKey else launcher.getValue(which)
            val capture by c.store.hotkeys.capture.collectAsStateWithLifecycle()
            var serviceOn by remember { mutableStateOf(c.store.hotkeys.serviceEnabled()) }
            // While listening every button is taken, so give up after a quiet moment and hand the controller back.
            LaunchedEffect(capture.listening, capture.held, capture.message) {
                if (!capture.listening) return@LaunchedEffect
                delay(LISTEN_TIMEOUT_MS)
                c.store.hotkeys.stopListening("Stopped listening, nothing pressed")
            }
            LifecycleResumeEffect(Unit) {
                serviceOn = c.store.hotkeys.serviceEnabled()
                onPauseOrDispose { c.store.hotkeys.stopListening() }
            }
            HotkeyScreen(
                hotkey.label,
                (which?.default ?: Hotkey.Default).label,
                capture.listening,
                Hotkey.labelOf(capture.held),
                capture.message,
                serviceOn,
                { c.store.hotkeys.startListening(which) },
                { if (which == null) c.store.hotkeys.reset() else c.store.hotkeys.resetLauncher(which) },
                { c.store.hotkeys.openAccessibilitySettings() },
                modifier,
                title = which?.let { "${it.title} hotkey" } ?: "Overlay hotkey",
                opens = which?.let { if (it == LauncherHotkey.Swap) "Swaps the screens" else "Opens ${it.title}" } ?: "Opens the overlay",
                detail =
                    which?.let { "${it.opens}. ${if (it in LauncherHotkey.everywhere) EVERYWHERE else OWN_SCREENS}" }
                        ?: "While a game runs, hold these buttons together",
                showService = which == null,
            )
        }
        route.root == "overlay" -> {
            LaunchedEffect(route.arg) { c.store.dispatch(ShellEvent.Focus(FocusedItem.Game(route.arg))) }
            val fake by c.store.control.useFake.collectAsStateWithLifecycle()
            val title = c.games.firstOrNull { it.id == route.arg }?.title.orEmpty()
            // Opening the overlay pauses the game: the showcase covers it on the top screen.
            LaunchedEffect(route.arg, fake) { if (!fake) c.store.launcher.pauseGame() }
            val context = androidx.compose.ui.platform.LocalContext.current
            var deviceState by remember { mutableStateOf<DeviceState?>(null) }
            LaunchedEffect(fake) {
                var first = true
                while (!fake) {
                    deviceState = withContext(Dispatchers.IO) { c.store.device.read(refreshFrameRate = first) }
                    first = false
                    delay(DEVICE_REFRESH_MS)
                }
            }
            val reread = { deviceState = c.store.device.read() }
            OverlayScreen(
                title,
                {
                    if (fake) {
                        c.store.toast("Screenshot saved")
                    } else {
                        c.store.screenshots.take(title, EmulatorLauncher.TOP_DISPLAY) {
                            c.store.toast(if (it != null) "Saved Pictures/Yggdrasil/$it" else "Screenshot needs Shizuku")
                        }
                    }
                },
                { c.store.dispatch(ShellEvent.Swap) },
                { c.store.go(Route("companion/${route.arg}")) },
                {
                    if (!fake) c.store.launcher.quit()
                    c.store.dispatch(ShellEvent.Reset(Route.Home))
                },
                c.store::toast,
                modifier,
                real = !fake,
                onResume = c.store::closeOverlay,
                trophies = c.contentState.trophies.firstOrNull { it.gameId == route.arg },
                device =
                    deviceState?.let { state ->
                        DeviceActions(
                            state,
                            onTop = {
                                if (!c.store.device.setTop(
                                        it,
                                    )
                                ) {
                                    c.store.toast("Turn on Change system settings first (Setup, Permissions)")
                                } else {
                                    reread()
                                }
                            },
                            onBottom = { c.store.device.setBottom(it).also { reread() } },
                            onVolume = { c.store.device.setVolume(it).also { reread() } },
                            onAllowWriteSettings = { context.startActivity(c.store.device.writeSettingsIntent()) },
                        )
                    },
            )
        }
        route.path == "library/tools" -> {
            val q by c.store.scraping.queue.collectAsStateWithLifecycle()
            val fake by c.store.control.useFake.collectAsStateWithLifecycle()
            val ui =
                if (fake) {
                    null
                } else {
                    ScrapeUi(
                        "${q.done} of ${q.total} games" + if (q.running) " - working" else "",
                        q.running,
                        q.fraction,
                    ) { if (q.running) c.store.scraping.pause() else c.store.scraping.start() }
                }
            val setup = c.store.setup
            val folderState by setup.folders.collectAsStateWithLifecycle()
            androidx.compose.runtime.LaunchedEffect(fake) { if (!fake) setup.findFolders() }
            LibraryToolsScreen(c.store::toast, modifier, ui, if (fake) null else ToolsFolders(folderState, setup::toggleFolder))
        }
        route.path == "library/collections" ->
            CollectionsScreen(content.collections.map { it.id to it.name }, { c.store.go(Route("library/collection/$it")) }, modifier)
        route.path.startsWith("library/collection/") -> {
            val col = content.collections.firstOrNull { it.id == route.path.substringAfterLast('/') } ?: return false
            CollectionScreen(
                col.name,
                col.sort,
                col.gameIds.map { it to gameTitle(it) },
                { c.store.go(Route.game(it)) },
                { c.store.dispatch(ShellEvent.Focus(FocusedItem.Game(it))) },
                modifier,
            )
        }
        route.root == "options" -> return FlowRoute(c, route, modifier)
        else -> return false
    }
    return true
}

@Composable
private fun PlaytimeRoute(c: HostContext, modifier: Modifier) {
    val games = c.games
    val ranges by androidx.compose.runtime.produceState(emptyList<PlaytimeRange>(), games) {
        val names = c.library.systems.associate { it.id to it.name }
        val byId = games.associateBy { it.id }
        value =
            PlaytimeStats.ranges(
                c.library.sessions(),
                { id -> byId[id]?.let { it.title to (names[it.systemId] ?: it.systemId) } },
                System.currentTimeMillis(),
            )
    }
    PlaytimeScreen(ranges, modifier)
}

/** The name of the platform ("sys:id") or folder ("folder:id") a Find art search is for. */
private fun artTargetName(c: HostContext, target: String): String {
    val id = target.substringAfter(':')
    return if (target.startsWith("folder:")) {
        c.contentState.collections.firstOrNull { it.id == id }?.name ?: id
    } else {
        c.library.systems.firstOrNull { it.id == id }?.name ?: id
    }
}

private fun searchResults(c: HostContext): List<Game> {
    val q = c.searchQuery.trim()
    return if (q.isEmpty()) c.games.take(MAX_RESULTS) else c.games.filter { it.title.contains(q, ignoreCase = true) }.take(MAX_RESULTS)
}

@Composable
@Suppress("ReturnCount")
private fun FlowRoute(c: HostContext, route: Route, modifier: Modifier): Boolean {
    val parts = route.arg.split('/')
    if (parts.size < 3 || parts[0] != "flows") return false
    val flow = parts[1]
    val id = parts[2]
    val back = { c.store.dispatch(ShellEvent.Back) }
    val game = c.games.firstOrNull { it.id == id }
    var picked by remember(route.path) { mutableStateOf(emptySet<String>()) }
    when (flow) {
        "edit" -> {
            game ?: return false
            val fields =
                listOf(
                    DetailField("Title", game.title, "Game title"),
                    DetailField("Developer", game.developer, "Studio"),
                    DetailField("Publisher", game.publisher, "Publisher"),
                    DetailField("Release date", game.released.ifEmpty { if (game.year > 0) game.year.toString() else "" }, DATE_HINT),
                    DetailField("Genre", game.genre, "Genre"),
                    DetailField("Description", game.description, "A short description"),
                )
            EditDetailsScreen(
                game.title,
                fields,
                problem = { label, v ->
                    when {
                        label == "Title" && v.isEmpty() -> "A game needs a title"
                        label == "Release date" && v.isNotEmpty() && !ReleaseDate.valid(v) -> "Release date: use $DATE_HINT"
                        else -> null
                    }
                },
                onSave = { v ->
                    fun changed(i: Int) = v[i].trim().takeIf { it != fields[i].value }
                    c.library.saveEdit(
                        game.id,
                        GameEdit(changed(0), changed(4), changed(1), changed(2), changed(3), changed(5)),
                    )
                    c.store.toast("Details saved")
                    back()
                },
                onReset = {
                    c.library.clearEdit(game.id)
                    c.store.toast("Back to what was scraped")
                    back()
                },
                onProblem = { c.store.toast(it) },
                setBack = { c.store.backInterceptor = it },
                modifier = modifier,
            )
        }
        "art" -> {
            game ?: return false
            ChooseArtScreen(c, route, game, modifier)
        }
        "match" -> {
            game ?: return false
            FixMatchScreen(c, game, modifier)
        }
        "folderart" -> {
            val col = c.contentState.collections.firstOrNull { it.id == id } ?: return false
            ChooseFolderArtScreen(c, route, col.id, col.name, modifier)
        }
        "artsearch" -> ArtSearchScreen(c, id, artTargetName(c, id), modifier)
        "artpick" -> ArtPickScreen(c, route, id, modifier)
        "sources" -> SourceOrderScreen(c, modifier)
        "sysart" -> {
            val system = c.library.systems.firstOrNull { it.id == id } ?: return false
            ChooseSystemArtScreen(c, route, system, modifier)
        }
        "ramatch" -> {
            game ?: return false
            FixRaMatchScreen(c, game, modifier)
        }
        "emulator", "sysemu" -> {
            val systemId = if (flow == "emulator") game?.systemId else id
            systemId ?: return false
            EmulatorChoiceFlow(c, systemId, back, modifier)
        }
        "collection" -> {
            val cols = c.contentState.collections
            ChoiceFlowScreen(
                "Add to a collection",
                game?.title.orEmpty(),
                cols.map { it.name },
                cols.filter { id in it.gameIds }.map { it.name }.toSet(),
                true,
                { name -> cols.firstOrNull { it.name == name }?.let { c.content.toggleInCollection(it.id, id) } },
                back,
                modifier,
            )
        }
        "matchapp" -> {
            val apps = c.contentState.apps.filter { !it.system }.map { it.name }
            ChoiceFlowScreen(
                "Match an app",
                "Link this to an installed app",
                apps,
                picked,
                false,
                { picked = setOf(it) },
                {
                    c.store.toast("Matched")
                    back()
                },
                modifier,
            )
        }
        "reorder" -> {
            val col = c.contentState.collections.firstOrNull { it.id == id } ?: return false
            ReorderScreen(
                col.name,
                col.gameIds.map { c.games.firstOrNull { g -> g.id == it }?.title ?: it },
                col.sort,
                Sorts,
                { applySort(c, id, it) },
                { from, to -> c.content.moveInCollection(id, from, to) },
                modifier,
            )
        }
        else -> return false
    }
    return true
}

/** Applies a sort rule to a collection's order. */
private fun applySort(c: HostContext, collectionId: String, sort: String) {
    val col = c.contentState.collections.firstOrNull { it.id == collectionId } ?: return
    val games = col.gameIds.mapNotNull { id -> c.games.firstOrNull { it.id == id } }
    val sorted =
        when (sort) {
            "A to Z" -> games.sortedBy { it.title }
            "Release date" -> games.sortedBy { it.year }
            "Most played" -> games.sortedByDescending { it.playtimeMinutes }
            "Last played" -> games.sortedBy { it.lastPlayedDaysAgo ?: Int.MAX_VALUE }
            else -> games
        }
    c.content.reorderCollection(collectionId, sorted.map { it.id })
    c.content.setCollectionSort(collectionId, sort)
}

private fun delta(dir: HomeGrid.Dir): Pair<Int, Int> =
    when (dir) {
        HomeGrid.Dir.Left -> -1 to 0
        HomeGrid.Dir.Right -> 1 to 0
        HomeGrid.Dir.Up -> 0 to -1
        HomeGrid.Dir.Down -> 0 to 1
    }

private const val DATE_HINT = "2016, 2016-06 or 2016-06-03"
