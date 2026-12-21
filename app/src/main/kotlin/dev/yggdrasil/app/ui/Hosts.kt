@file:Suppress("TooManyFunctions")

package dev.yggdrasil.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yggdrasil.app.AppUpdates
import dev.yggdrasil.app.SharedUiState
import dev.yggdrasil.app.ShellStore
import dev.yggdrasil.app.UiOverlay
import dev.yggdrasil.core.data.ContentRepository
import dev.yggdrasil.core.data.LibraryRepository
import dev.yggdrasil.core.data.playtime.PlaytimeStats
import dev.yggdrasil.core.design.YggConfirm
import dev.yggdrasil.core.design.YggToast
import dev.yggdrasil.core.model.ContentState
import dev.yggdrasil.core.model.EmulatorStatus
import dev.yggdrasil.core.model.FocusedItem
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameFilter
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.HomeZoom
import dev.yggdrasil.core.model.Hotbar
import dev.yggdrasil.core.model.HotbarSlot
import dev.yggdrasil.core.model.PlatformPrefs
import dev.yggdrasil.core.model.Route
import dev.yggdrasil.core.model.ShellEvent
import dev.yggdrasil.core.model.ShellState
import dev.yggdrasil.core.model.Shortcuts
import dev.yggdrasil.core.model.WidgetCatalogue
import dev.yggdrasil.featurehome.GameActions
import dev.yggdrasil.featurehome.GameScreen
import dev.yggdrasil.featurehome.HomeActions
import dev.yggdrasil.featurehome.HomeScreen
import dev.yggdrasil.featurehome.NO_INDEX
import dev.yggdrasil.featurehome.PlaceholderScreen
import dev.yggdrasil.featurehome.PlatformPopup
import dev.yggdrasil.featurehome.PopupActions
import dev.yggdrasil.featurehome.PopupFrame
import dev.yggdrasil.featurehome.PopupSide
import dev.yggdrasil.featurehome.QuickSettingsPanel
import dev.yggdrasil.featurehome.SIDE_QUICK
import dev.yggdrasil.featurehome.SidePopupFrame
import dev.yggdrasil.featurehome.SystemActions
import dev.yggdrasil.featurehome.SystemScreen
import dev.yggdrasil.featurehome.ToolApp
import dev.yggdrasil.featurehome.ToolsPanel
import dev.yggdrasil.featurehome.WeekPlay
import dev.yggdrasil.featurehome.XMenuItems
import dev.yggdrasil.featurehome.XMenuScreen
import dev.yggdrasil.featureshowcase.TopContent
import dev.yggdrasil.featureshowcase.TopScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything a host needs. Hosts only translate state into screens; logic stays in [ShellStore] and the repository. */
@Suppress("LongParameterList")
class HostContext(
    val shell: ShellState,
    val store: ShellStore,
    val library: LibraryRepository,
    val games: List<Game>,
    val shared: SharedUiState,
    val probeActions: ProbeActions,
    val displayId: Int,
    val content: ContentRepository,
    val contentState: ContentState,
    val overlay: UiOverlay,
    val options: dev.yggdrasil.core.model.OptionsMenu?,
    val searchQuery: String,
    val launchError: String?,
    val theme: dev.yggdrasil.core.model.ThemeSettings,
    val themeStore: dev.yggdrasil.app.ThemeStore,
    val flags: dev.yggdrasil.app.DebugFlags,
    val achievements: dev.yggdrasil.core.model.AchievementSummary? = null,
    val widgets: dev.yggdrasil.core.model.WidgetData = dev.yggdrasil.core.model.WidgetData(),
    /** Changes whenever platform or folder art finishes downloading, so the screens that show it are rebuilt. */
    val artVersion: Int = 0,
)

/** The home grid to show: the saved layout, or the default built from the old tile order or the library's systems. */
internal fun HostContext.homeItems() =
    HomeGrid.resolve(contentState.homeLayout, contentState.homeOrder, library.systems.map { it.id })

internal fun HostContext.zoomCols() = HomeZoom.cols(contentState.homeZoom)

internal fun HostContext.zoomRows() = HomeZoom.rows(contentState.homeZoom)

/** The home grid as Edit home shows it: the saved layout flowed into the grid of the current zoom. */
internal fun HostContext.editItems() = HomeGrid.reflow(homeItems(), zoomCols(), zoomRows())

/** Saves an edit made on [editItems], flowed back into the normal layout. */
internal fun HostContext.saveEdit(items: List<HomeItem>) = content.setHomeLayout(HomeGrid.unflow(items, zoomCols(), zoomRows()))

/** The games of one system (or all of them) with their achievement counts, in library order. */
internal fun HostContext.gamesIn(systemId: String) =
    if (systemId == GameSystem.ALL_ID) games else games.filter { it.systemId == systemId }

/** True in fake mode, where the sign-out row is still the sample one. */
internal fun HostContext.achievementsOff() = achievements == null

/** The route of each X menu item. Achievements keeps the route `trophies`, which saved state and deep links already use. */
private val XMenuRoutes = XMenuItems.associateWith { if (it == "Achievements") "trophies" else it.lowercase().replace(" ", "") }

internal fun routeTitle(route: Route): String =
    XMenuRoutes.entries.firstOrNull {
        it.value == route.root
    }?.key ?: route.root.replaceFirstChar { it.uppercase() }

/** Whatever the bottom (control) surface shows for the current route. */
@Composable
fun BottomHost(c: HostContext, modifier: Modifier = Modifier) {
    Box(modifier) {
        androidx.compose.runtime.CompositionLocalProvider(
            dev.yggdrasil.core.design.LocalFocusMemory provides c.store.focusMemory,
            dev.yggdrasil.core.design.LocalScreenKey provides c.shell.current.path,
        ) { BottomRoutes(c, Modifier) }
        c.options?.let { dev.yggdrasil.featureoptions.OptionsOverlay(it, c.store::pickOption) }
        if (c.overlay.feedback) {
            FeedbackOverlay(
                "${c.shell.current.path} · ${c.shell.focus ?: "no focus"}",
                { text ->
                    c.store.feedbackStore.save(c.shell.current.path, c.shell.focus?.toString().orEmpty(), text)
                    c.store.closeFeedback()
                    c.store.toast("Note saved")
                },
                { text ->
                    c.store.closeFeedback()
                    c.store.openFeedbackForm(text, "${c.shell.current.path} · ${c.shell.focus ?: "no focus"}")
                },
                c.store::closeFeedback,
            )
        }
        c.overlay.confirm?.let {
            YggConfirm(
                it.title,
                it.body,
                it.confirmLabel,
                it.onConfirm,
                c.store::dismissConfirm,
                danger = it.danger,
                secondaryLabel = it.secondaryLabel,
                onSecondary = it.onSecondary,
            )
        }
        c.overlay.toast?.let { YggToast(it) }
        c.overlay.achievement?.let { YggToast("★ $it") }
    }
}

@Composable
private fun BottomRoutes(c: HostContext, modifier: Modifier) {
    val route = c.shell.current
    val popup = inPopup(c.shell.stack)
    if (route.root == Route.Home.root || popup) {
        HomeLayer(c, popup, modifier)
        return
    }
    when (route.root) {
        "system" -> SystemRoute(c, route, modifier)
        "game" -> GameRoute(c, route, modifier)
        Route.XMenu.root ->
            XMenuScreen(
                initialIndex = c.shell.memory[route.path] ?: 0,
                onOpen = { label -> c.store.go(Route(XMenuRoutes.getValue(label))) },
                onFocus = { c.store.remember(route.path, it) },
                modifier = modifier,
            )

        Route.Debug.root -> ControlSurface(c.shared, c.probeActions, c.displayId, modifier)
        else ->
            if (!MenuRoute(c, route, modifier)) {
                PlaceholderScreen(
                    routeTitle(route),
                    "This screen is not available yet.",
                    { c.store.dispatch(ShellEvent.Back) },
                    modifier,
                )
            }
    }
}

/** A platform opened from Home, and a game opened from it, show as a popup over Home instead of a screen of their own. */
private fun inPopup(stack: List<Route>): Boolean =
    stack.size in 2..3 && stack[0] == Route.Home && stack[1].root in POPUP_ROOTS &&
        (stack.size == 2 || (stack[1].root != "game" && stack[2].root == "game"))

private val POPUP_ROOTS = setOf("system", "folder", "game", "quick", "tools")

@Composable
private fun HomeLayer(c: HostContext, popup: Boolean, modifier: Modifier) {
    val homePath = Route.Home.path
    val toolUpdates by c.store.appUpdates.available.collectAsStateWithLifecycle()
    Box(modifier) {
        HomeScreen(
            items = HomeGrid.reflow(c.homeItems(), HomeZoom.cols(c.contentState.homeZoom), HomeZoom.rows(c.contentState.homeZoom)),
            cols = HomeZoom.cols(c.contentState.homeZoom),
            rows = HomeZoom.rows(c.contentState.homeZoom),
            systems = c.library.systems,
            data = c.widgets,
            hotbar = Hotbar.resolve(c.contentState.hotbar),
            initialIndex = c.shell.memory[homePath] ?: 0,
            gameOf = { id -> c.games.firstOrNull { it.id == id } },
            folderName = { id -> c.contentState.collections.firstOrNull { it.id == id }?.name ?: id },
            folderCover = { id -> c.store.scraping.folderArt(id, dev.yggdrasil.core.data.scrape.MediaKind.Cover) },
            interactive = !popup && c.options == null,
            sideReturn = c.shell.memory[SIDE_MEMORY] ?: 0,
            toolsBadge = toolUpdates.any { it.id.startsWith(AppUpdates.TOOL) },
            actions =
                HomeActions(
                    onOpenSystem = { c.store.go(Route.system(it)) },
                    onOpenWidget = { c.store.homeWidgetAction(it, c) },
                    onOpenTile = { c.store.hotbarAction(HotbarSlot(it.kind, it.ref), c) },
                    onFocus = { item, index ->
                        c.store.dispatch(ShellEvent.Focus(item))
                        if (index != NO_INDEX) c.store.remember(homePath, index)
                    },
                    onHotbar = { c.store.hotbarAction(it, c) },
                    onSide = { side ->
                        c.store.remember(SIDE_MEMORY, side)
                        c.store.remember(if (side == SIDE_QUICK) QUICK_ROW_MEMORY else TOOLS_TILE_MEMORY, 0)
                        c.store.go(Route(if (side == SIDE_QUICK) "quick" else "tools"))
                    },
                    onSideReturned = { c.store.remember(SIDE_MEMORY, 0) },
                    setTabHandler = { c.store.tabInterceptor = it },
                ),
        )
        if (popup) {
            val close = { c.store.dispatch(ShellEvent.Back) }
            when (c.shell.current.root) {
                "quick" -> SidePopupFrame(PopupSide.Left, close) { QuickPopup(c) }
                "tools" -> SidePopupFrame(PopupSide.Right, close) { ToolsPopup(c) }
                else -> PopupFrame(onClose = close) { PopupContent(c) }
            }
        }
    }
}

private const val RADIO_REFRESH_MS = 1000L

/** The row or tile a side popup has focused, so it comes back to it when Swap moves Home to the other screen. */
private const val QUICK_ROW_MEMORY = "quick#row"
private const val TOOLS_TILE_MEMORY = "tools#tile"

/** Where Home keeps which side button's popup was open, so focus goes back to that button when it closes. */
private const val SIDE_MEMORY = "home#side"

/** The popup left of the hotbar: brightness and volume sliders, and shortcuts to swap screens and open Wi-Fi and Bluetooth. */
@Composable
private fun QuickPopup(c: HostContext) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val device = c.store.device
    var levels by remember { mutableStateOf(device.levels()) }
    var radios by remember { mutableStateOf(device.radios()) }
    // The radios take a moment to change after the command, and can change from outside too, so they are read again while this is open.
    LaunchedEffect(Unit) {
        while (true) {
            radios = device.radios()
            delay(RADIO_REFRESH_MS)
        }
    }
    val open = { intent: android.content.Intent ->
        runCatching { context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { c.store.toast("Android could not open that") }
        Unit
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val switch = { name: String, on: Boolean, set: (Boolean) -> Boolean, panel: android.content.Intent ->
        if (radios.canSwitch) {
            scope.launch {
                val done = withContext(Dispatchers.IO) { set(!on) }
                if (!done) c.store.toast("Could not switch $name")
                radios = device.radios()
            }
        } else {
            open(panel)
        }
        Unit
    }
    QuickSettingsPanel(
        levels,
        radios,
        onTop = {
            if (device.setTop(it)) levels = device.levels() else c.store.toast("Turn on Change system settings first (Setup, Permissions)")
        },
        onBottom = {
            device.setBottom(it)
            levels = device.levels()
        },
        onVolume = {
            device.setVolume(it)
            levels = device.levels()
        },
        onSwap = { c.store.dispatch(ShellEvent.Swap) },
        onWifi = {
            switch(
                "Wi-Fi",
                radios.wifi,
                device::setWifi,
                android.content.Intent(android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
            )
        },
        onBluetooth = {
            switch(
                "Bluetooth",
                radios.bluetooth,
                device::setBluetooth,
                android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS),
            )
        },
        initialRow = c.shell.memory[QUICK_ROW_MEMORY] ?: 0,
        onRow = { c.store.remember(QUICK_ROW_MEMORY, it) },
    )
}

/** The popup right of the hotbar: the apps you added, opening on the top screen like any app. */
@Composable
private fun ToolsPopup(c: HostContext) {
    val names = androidx.compose.runtime.remember(c.contentState.apps) { c.contentState.apps.associate { it.id to it.name } }
    val waiting by c.store.appUpdates.available.collectAsStateWithLifecycle()
    val apps =
        androidx.compose.runtime.remember(names, waiting, c.contentState.toolApps) {
            c.contentState.toolApps.mapNotNull { pkg ->
                names[pkg]?.let {
                    ToolApp(
                        pkg,
                        it,
                        update =
                            waiting.any {
                                    u ->
                                u.id == AppUpdates.TOOL + c.store.appUpdates.toolIdOf(pkg)
                            },
                    )
                }
            }
        }
    ToolsPanel(
        apps,
        onOpen = { app ->
            if (c.store.openApp(app.pkg)) c.store.dispatch(ShellEvent.Back) else c.store.toast("${app.name} cannot be opened")
        },
        onAdd = { c.store.go(Route("tools/add")) },
        onFocus = { app -> c.store.dispatch(ShellEvent.Focus(app?.let { FocusedItem.App(it.pkg) })) },
        initialTile = c.shell.memory[TOOLS_TILE_MEMORY] ?: 0,
        onTile = { c.store.remember(TOOLS_TILE_MEMORY, it) },
    )
}

@Composable
private fun PopupContent(c: HostContext) {
    val route = c.shell.current
    when (route.root) {
        "system" -> SystemPopup(c, route)
        "folder" -> FolderPopup(c, route)
        else -> {
            val parent = c.shell.stack[1]
            val name =
                when (parent.root) {
                    "system" -> c.library.systems.firstOrNull { it.id == parent.arg }?.name.orEmpty()
                    "folder" -> c.contentState.collections.firstOrNull { it.id == parent.arg }?.name.orEmpty()
                    else -> "Home"
                }
            GameRoute(c, route, Modifier, backLabel = name)
        }
    }
}

@Composable
private fun FolderPopup(c: HostContext, route: Route) {
    val col = c.contentState.collections.firstOrNull { it.id == route.arg } ?: return
    val games = col.gameIds.mapNotNull { id -> c.games.firstOrNull { it.id == id } }
    PopupList(c, route, "folder:${col.id}", col.name, games)
}

@Composable
private fun SystemPopup(c: HostContext, route: Route) {
    val system = c.library.systems.firstOrNull { it.id == route.arg } ?: return
    PopupList(c, route, system.id, system.name, c.gamesIn(system.id), system.gameCount)
}

/** The popup for one list of games. [prefKey] names the remembered view and filter. */
@Composable
private fun PopupList(c: HostContext, route: Route, prefKey: String, title: String, all: List<Game>, total: Int = all.size) {
    val prefs = c.contentState.platformPrefs
    val view = PlatformPrefs.view(prefs, prefKey)
    val filter = PlatformPrefs.filter(prefs, prefKey)
    val games = filter.apply(all)
    val indexKey = ShellStore.indexKey(route, filter.ordinal)
    val index = (c.shell.memory[indexKey] ?: 0).coerceIn(0, (games.size - 1).coerceAtLeast(0))
    LaunchedEffect(games.getOrNull(index)?.id) {
        c.store.dispatch(ShellEvent.Focus(games.getOrNull(index)?.let { FocusedItem.Game(it.id) }))
    }
    PlatformPopup(
        title,
        total,
        games,
        view,
        filter,
        index,
        PopupActions(
            onClose = { c.store.dispatch(ShellEvent.Back) },
            onOpenGame = { c.store.go(Route.game(it)) },
            onView = { c.content.setPlatformPref(PlatformPrefs.viewKey(prefKey), it.ordinal) },
            onFilter = { c.content.setPlatformPref(PlatformPrefs.filterKey(prefKey), it.ordinal) },
            onIndex = { c.store.remember(indexKey, it) },
            setTabHandler = { c.store.tabInterceptor = it },
            setStartHandler = { c.store.startInterceptor = it },
        ),
    )
}

@Composable
private fun SystemRoute(c: HostContext, route: Route, modifier: Modifier) {
    val system = c.library.systems.firstOrNull { it.id == route.arg } ?: return
    val filter = PlatformPrefs.filter(c.contentState.platformPrefs, system.id)
    // c.games carries the RetroAchievements counts, which the raw library list does not.
    val games = filter.apply(c.gamesIn(system.id))
    val indexKey = ShellStore.indexKey(route, filter.ordinal)
    val index = (c.shell.memory[indexKey] ?: 0).coerceIn(0, (games.size - 1).coerceAtLeast(0))
    LaunchedEffect(games.getOrNull(index)?.id) {
        c.store.dispatch(ShellEvent.Focus(games.getOrNull(index)?.let { FocusedItem.Game(it.id) }))
    }
    SystemScreen(
        system = system,
        games = games,
        filter = filter,
        index = index,
        actions =
            SystemActions(
                onBack = { c.store.dispatch(ShellEvent.Back) },
                onOpenGame = { c.store.go(Route.game(it)) },
                onFilter = { c.content.setPlatformPref(PlatformPrefs.filterKey(system.id), it.ordinal) },
                onIndex = { c.store.remember(indexKey, it) },
            ),
        modifier = modifier,
    )
}

@Composable
private fun GameRoute(c: HostContext, route: Route, modifier: Modifier, backLabel: String? = null) {
    val game = c.games.firstOrNull { it.id == route.arg } ?: return
    // A fresh read of the person's RetroAchievements progress, skipped if one was made in the last ten minutes.
    if (c.achievements != null) LaunchedEffect(game.id) { c.store.ra.refreshGame(game.id) }
    // IGDB's time to beat, asked once per game and kept.
    LaunchedEffect(game.id) {
        c.store.scraping.loadTimeToBeat(game.id, game.title)
        c.store.scraping.loadDetails(game.id)
    }
    val timeLines by c.store.scraping.timeLines.collectAsStateWithLifecycle()
    val week by androidx.compose.runtime.produceState(
        WeekPlay(PlaytimeStats.dayLabels(System.currentTimeMillis()), List(WEEK_DAYS) { 0 }),
        game.id,
        game.playtimeMinutes,
    ) {
        val now = System.currentTimeMillis()
        value = WeekPlay(PlaytimeStats.dayLabels(now), PlaytimeStats.lastDays(c.library.sessions(), game.id, now))
    }
    GameScreen(
        game = game,
        systemName = c.library.systems.firstOrNull { it.id == game.systemId }?.name.orEmpty(),
        timeToBeat = timeLines[game.id],
        week = week,
        tab = c.shell.memory[ShellStore.tabKey(route)] ?: 0,
        focusSlot = c.shell.memory["${route.path}#focus"] ?: 0,
        trophyLines =
            if (c.achievements == null) {
                null
            } else {
                dev.yggdrasil.app.RaMapping.lines(
                    c.contentState.trophies.firstOrNull {
                        it.gameId == game.id
                    },
                )
            },
        actions =
            GameActions(
                onBack = { c.store.dispatch(ShellEvent.Back) },
                onPlay = { c.store.go(Route("launch/${game.id}")) },
                onFavourite = { c.library.toggleFavourite(game.id) },
                onTab = { c.store.remember(ShellStore.tabKey(route), it) },
                onFocusSlot = { c.store.remember("${route.path}#focus", it) },
            ),
        backLabel = backLabel,
        stickY = { c.store.rightStickY },
        modifier = modifier,
    )
}

/** Whatever the top (showcase) surface shows. It follows the bottom screen's focus. */
@Composable
fun TopHost(c: HostContext, modifier: Modifier = Modifier) {
    Box(modifier) {
        TopRoutes(c, Modifier)
        c.overlay.achievement?.let { YggToast("★ $it") }
    }
}

@Composable
private fun TopRoutes(c: HostContext, modifier: Modifier) {
    // Settings > Display > Show clock: the time on the top screen's status strip. The wifi and battery icons stay.
    val showClock = c.contentState.settings.firstOrNull { it.id == "display" }?.rows?.firstOrNull { it.id == "d5" }?.value != "off"
    val route = c.shell.current
    when (route.root) {
        Route.Debug.root -> ShowcaseSurface(c.shared, c.displayId, modifier)
        "transfer" -> {
            val transfer by c.store.transfer.state.collectAsState()
            val view = androidx.compose.ui.platform.LocalView.current
            DisposableEffect(Unit) {
                view.keepScreenOn = true
                onDispose { view.keepScreenOn = false }
            }
            TopScreen(TopContent.Transfer(transfer), modifier, showClock)
        }
        else -> {
            val times by c.store.scraping.timeLines.collectAsStateWithLifecycle()
            val content =
                topContent(c, route).let {
                    if (it is TopContent.GameHero) it.copy(progress = it.game.progressLine(times[it.game.id])) else it
                }
            (content as? TopContent.GameHero)?.let {
                LaunchedEffect(
                    it.game.id,
                ) { c.store.scraping.loadTimeToBeat(it.game.id, it.game.title) }
            }
            TopScreen(content, modifier, showClock, onNeedVideo = { c.store.scraping.fetchVideo(it.id) })
        }
    }
}

/** Systems that have a tile on the home grid, in grid order. */
private fun homeSystems(c: HostContext): List<GameSystem> =
    c.homeItems().filter { it.kind == HomeItemKind.System }.mapNotNull { item -> c.library.systems.firstOrNull { it.id == item.ref } }

/** What pressing A on a hotbar slot does. Resume opens the page of the game played last, with Play ready. */
private fun ShellStore.hotbarAction(slot: HotbarSlot, c: HostContext) {
    when (slot.kind) {
        HomeItemKind.System -> go(Route.system(slot.ref))
        HomeItemKind.Game -> go(Route.game(slot.ref))
        HomeItemKind.Shortcut -> shortcutAction(slot.ref, c)
        HomeItemKind.App -> if (!openApp(slot.ref)) toast("That app cannot be opened")
        HomeItemKind.Folder -> go(Route("folder/${slot.ref}"))
        else -> Unit
    }
}

private fun ShellStore.shortcutAction(key: String, c: HostContext) {
    when (key) {
        Shortcuts.RESUME -> c.library.continuePlaying()?.let { go(Route.game(it.id)) }
        Shortcuts.FAVOURITES -> {
            c.content.setPlatformPref(PlatformPrefs.filterKey(GameSystem.ALL_ID), GameFilter.Favourites.ordinal)
            go(Route.system(GameSystem.ALL_ID))
        }
        else -> Shortcuts.def(key)?.route?.takeIf { it.isNotEmpty() }?.let { go(Route(it)) }
    }
}

/** What pressing A on a widget does: games open their page, playtime opens its screen, the rest only take focus. */
private fun ShellStore.homeWidgetAction(item: HomeItem, c: HostContext) {
    val target =
        when (item.ref) {
            WidgetCatalogue.CONTINUE, WidgetCatalogue.RA -> c.widgets.continueGame?.let { Route.game(it.id) }
            WidgetCatalogue.RECENT -> c.widgets.recent.firstOrNull()?.let { Route.game(it.id) }
            WidgetCatalogue.RANDOM -> c.widgets.randomGames[item.id]?.let { Route.game(it.id) }
            WidgetCatalogue.PLAYTIME -> Route("playtime")
            else -> null
        }
    target?.let(::go)
}

private const val FOLDER_TILE_BG = 0xFF20242CL
private const val FOLDER_TILE_FG = 0xFFE0B25AL

/** A Home folder on the top screen: its backdrop and cover if it has them, with its games fanned out. Null if there is no such folder. */
private fun folderHero(c: HostContext, id: String): TopContent? {
    val col = c.contentState.collections.firstOrNull { it.id == id } ?: return null
    val games = col.gameIds.mapNotNull { gid -> c.games.firstOrNull { it.id == gid } }
    val scraping = c.store.scraping
    val shown =
        GameSystem(
            "folder:$id", col.name, "Folder", 0, games.size, 0, FOLDER_TILE_BG, FOLDER_TILE_FG, "",
            scraping.folderArt(id, dev.yggdrasil.core.data.scrape.MediaKind.Cover),
            scraping.folderArt(id, dev.yggdrasil.core.data.scrape.MediaKind.Hero),
        )
    return TopContent.SystemHero(shown, games.take(FAN_SIZE))
}

private fun systemHero(c: HostContext, system: GameSystem) =
    TopContent.SystemHero(system, c.gamesIn(system.id).take(FAN_SIZE))

private fun gameHero(c: HostContext, id: String): TopContent {
    val game = c.games.firstOrNull { it.id == id } ?: return TopContent.Message("Yggdrasil", "No game focused")
    return TopContent.GameHero(game, c.library.systems.firstOrNull { it.id == game.systemId }?.name.orEmpty())
}

private val GAME_WIDGETS = setOf(WidgetCatalogue.CONTINUE, WidgetCatalogue.RA, WidgetCatalogue.RECENT)

/** What the top screen shows for [focus]: a platform, a game, a folder, a widget's game or an app. Null if nothing of its own. */
private fun heroFor(c: HostContext, focus: FocusedItem?, systems: List<GameSystem>): TopContent? =
    when (focus) {
        is FocusedItem.System -> systems.firstOrNull { it.id == focus.id }?.let { systemHero(c, it) }
        is FocusedItem.Game -> gameHero(c, focus.id)
        is FocusedItem.App -> c.contentState.apps.firstOrNull { it.id == focus.id }?.let { TopContent.Message(it.name, "App", it.id) }
        is FocusedItem.HomeWidget ->
            if (focus.id.startsWith("folder:")) {
                folderHero(c, focus.ref)
            } else if (focus.ref == WidgetCatalogue.RANDOM) {
                c.widgets.randomGames[focus.id]?.let { gameHero(c, it.id) }
            } else if (focus.ref in GAME_WIDGETS) {
                c.library.continuePlaying()?.let { gameHero(c, it.id) }
            } else {
                null
            }
        else -> null
    }

/**
 * The top screen for Home, and for every screen that has nothing of its own to show. When nothing that shows something is focused
 * (a clock tile, the hotbar, a screen that was just opened) it keeps what it last showed instead of dropping back to the first
 * platform in the list.
 */
private fun homeTop(c: HostContext): TopContent {
    val systems = homeSystems(c).ifEmpty { c.library.systems }
    heroFor(c, c.shell.focus, systems)?.let {
        c.store.lastTopFocus = c.shell.focus
        return it
    }
    // The library can still be empty for a moment after a cold start, so there may be no system to show yet.
    val first = systems.firstOrNull()?.let { systemHero(c, it) } ?: TopContent.Message("Yggdrasil", "")
    return heroFor(c, c.store.lastTopFocus, systems) ?: first
}

/** The Tools popup and its add screen: the focused app by name, or how many apps are in it. */
private fun toolsTop(c: HostContext): TopContent {
    val content = c.contentState
    val app = (c.shell.focus as? FocusedItem.App)?.let { f -> content.apps.firstOrNull { it.id == f.id } }
    return if (app != null) {
        TopContent.Message(
            app.name,
            "Tools",
            app.id,
        )
    } else {
        TopContent.Message("Tools", if (content.toolApps.size == 1) "1 app" else "${content.toolApps.size} apps")
    }
}

private fun systemTop(c: HostContext, route: Route): TopContent {
    val focused = (c.shell.focus as? FocusedItem.Game)?.let { gameHero(c, it.id) }
    val own =
        if (route.root == "folder") {
            folderHero(
                c,
                route.arg,
            )
        } else {
            c.library.systems.firstOrNull { it.id == route.arg }?.let { systemHero(c, it) }
        }
    return focused ?: own ?: TopContent.Message("Yggdrasil", "")
}

private fun topContent(c: HostContext, route: Route): TopContent =
    when (route.root) {
        Route.Home.root -> homeTop(c)
        "system", "folder" -> systemTop(c, route)
        "game" -> gameHero(c, route.arg)
        Route.XMenu.root -> TopContent.Message("Menu", "Apps, Achievements, Settings, Emulators, Library, Search, Edit home, Transfer")
        "apps", "trophies", "settings", "emulators", "library", "quick", "tools" -> menuTop(c, route)
        "overlay" -> overlayTop(c)
        "theme" -> TopContent.ThemePreview(c.theme.preset)
        "options" -> optionsTop(c, route)
        "search", "edithome", "launch", "companion" ->
            (c.shell.focus as? FocusedItem.Game)?.let {
                gameHero(c, it.id)
            } ?: homeTop(c)
        else -> TopContent.Message(routeTitle(route), "")
    }

/** A platform's own options (art, default emulator) keep that platform on the top screen; a game's keep the focused game. */
private fun optionsTop(c: HostContext, route: Route): TopContent {
    val last = route.path.substringAfterLast('/')
    // A game's own screens (edit, art, fix match) name the game in the route, so they do not depend on what Home last focused.
    val gameFlow = listOf("edit", "art", "match").any { route.path.startsWith("options/flows/$it/") }
    if (gameFlow && c.games.any { it.id == last }) return gameHero(c, last)
    val target = last.takeIf { route.path.startsWith("options/flows/artsearch/") || route.path.startsWith("options/flows/artpick/") }
    val systemId = if (route.path.startsWith("options/flows/sys")) last else target?.takeIf { it.startsWith("sys:") }?.substringAfter(':')
    val folderId =
        if (route.path.startsWith("options/flows/folderart/")) {
            last
        } else {
            target?.takeIf {
                it.startsWith("folder:")
            }?.substringAfter(':')
        }
    val system = systemId?.let { id -> c.library.systems.firstOrNull { it.id == id } }
    return system?.let { systemHero(c, it) }
        ?: folderId?.let { folderHero(c, it) }
        ?: (c.shell.focus as? FocusedItem.Game)?.let { gameHero(c, it.id) }
        ?: homeTop(c)
}

/** While the overlay is open over a running game the top screen says Paused; otherwise it shows the focused game. */
private fun overlayTop(c: HostContext): TopContent {
    val id = (c.shell.focus as? FocusedItem.Game)?.id ?: return homeTop(c)
    val hero = gameHero(c, id)
    return if (hero is TopContent.GameHero && c.store.launcher.playing) {
        TopContent.Paused(hero.game, hero.systemName, c.store.launcher.sessionMinutes())
    } else {
        hero
    }
}

private fun focusedGameId(focus: FocusedItem?): String? =
    when (focus) {
        is FocusedItem.Game -> focus.id
        else -> null
    }

private fun menuTop(c: HostContext, route: Route): TopContent {
    val content = c.contentState
    val focus = c.shell.focus
    return when (route.root) {
        "apps" -> {
            val app = (focus as? FocusedItem.App)?.let { f -> content.apps.firstOrNull { it.id == f.id } }
            if (app != null) {
                TopContent.Message(
                    app.name,
                    "${app.sizeMb} MB",
                    app.id,
                )
            } else {
                TopContent.Message("Apps", "${content.apps.count { !it.system }} apps")
            }
        }
        "quick" -> homeTop(c)
        "tools" -> toolsTop(c)
        "trophies" -> focusedGameId(focus)?.let { gameHero(c, it) } ?: TopContent.Message(routeTitle(route), "")
        "settings" -> TopContent.Message("Settings", "Display, controls, library, accounts, performance, themes")
        "emulators" -> TopContent.Message("Emulators", "${content.emulators.count { it.status == EmulatorStatus.Installed }} installed")
        else -> TopContent.Message("Library", "${c.library.games.value.size} games")
    }
}

private const val FAN_SIZE = 3
private const val WEEK_DAYS = 7

/** One display: showcase above, controls below. Also how the app runs on a phone or emulator. */
@Composable
fun SingleScreenHost(c: HostContext) {
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
        TopHost(c, Modifier.weight(SINGLE_TOP_SHARE))
        BottomHost(c, Modifier.weight(1f - SINGLE_TOP_SHARE))
    }
}

private const val SINGLE_TOP_SHARE = 0.38f
