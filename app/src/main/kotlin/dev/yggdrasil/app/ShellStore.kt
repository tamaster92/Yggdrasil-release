package dev.yggdrasil.app

import dev.yggdrasil.core.data.ra.RaUnlocks
import dev.yggdrasil.core.model.GamepadAction
import dev.yggdrasil.core.model.HomeZoom
import dev.yggdrasil.core.model.OptionsMenu
import dev.yggdrasil.core.model.Route
import dev.yggdrasil.core.model.ShellEvent
import dev.yggdrasil.core.model.ShellState
import dev.yggdrasil.core.model.reduce
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** A modal question. Red when [danger]. B cancels. */
data class ConfirmRequest(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val danger: Boolean = false,
    /** An optional second choice, shown between the confirm button and Cancel. */
    val secondaryLabel: String? = null,
    val onSecondary: () -> Unit = {},
    val onConfirm: () -> Unit,
)

/** Toast and confirm dialog, shared by every screen. */
data class UiOverlay(
    val toast: String? = null,
    val confirm: ConfirmRequest? = null,
    val feedback: Boolean = false,
    val achievement: String? = null,
)

/** Debug switches from the debug menu. */
data class DebugFlags(val emptyStates: Boolean = false, val offline: Boolean = false)

/** The shared state holder for navigation and focus. Both displays read it; neither talks to the other through intents. */
@Singleton
@Suppress("TooManyFunctions", "LongParameterList")
class ShellStore
    @Inject
    constructor(
        val feedbackStore: FeedbackStore,
        private val content: dev.yggdrasil.core.data.ContentRepository,
        val control: LibraryControl,
        val launcher: EmulatorLauncher,
        val realContent: RealContent,
        val scraping: ScrapingControl,
        val ra: RaControl,
        val launcherAchievements: LauncherAchievementsControl,
        val setup: SetupControl,
        val transfer: TransferControl,
        val hotkeys: HotkeyStore,
        val boot: BootState,
        val screenshots: ScreenshotControl,
        val device: DeviceControl,
        val guides: GuideStore,
        val shortcuts: ShortcutStore,
        val recorder: ComboRecorder,
        val updates: UpdateControl,
        val customEmulators: CustomEmulatorControl,
        val sounds: UiSounds,
        val bgm: BgmPlayer,
        val appUpdates: AppUpdates,
        val feedbackSender: FeedbackSender,
    ) {
        /** What the top screen last showed, so a screen with nothing of its own keeps it instead of the first platform. */
        var lastTopFocus: dev.yggdrasil.core.model.FocusedItem? = null

        /** A screen with its own inner step (an open guide) sets this so Back closes that first. Returns true when it used the press. */
        var backInterceptor: (() -> Boolean)? = null

        /** A screen that takes the Y button for itself (Choose art opens the file picker) sets this; true means it used the press. */
        var optionsInterceptor: (() -> Boolean)? = null

        /** A screen with its own tabs (the companion) sets this so LB and RB move them. Returns true when it used the press. */
        var tabInterceptor: ((Int) -> Boolean)? = null

        /** The platform popup sets this so Start steps its filter, not the debug menu. True when it used the press. */
        var startInterceptor: (() -> Boolean)? = null

        private val mutable = MutableStateFlow(if (setup.done.value) ShellState() else ShellState(stack = listOf(Route("setup"))))
        val state: StateFlow<ShellState> = mutable.asStateFlow()

        private val optionsMutable = MutableStateFlow<OptionsMenu?>(null)
        val options: StateFlow<OptionsMenu?> = optionsMutable.asStateFlow()
        private val launchErrorMutable = MutableStateFlow<String?>(null)
        val launchError: StateFlow<String?> = launchErrorMutable.asStateFlow()

        fun setLaunchError(key: String?) {
            if (key != null) sounds.play(dev.yggdrasil.core.design.UiSound.Error)
            launchErrorMutable.update { key }
        }

        private val flagsMutable = MutableStateFlow(DebugFlags())
        val flags: StateFlow<DebugFlags> = flagsMutable.asStateFlow()

        fun updateFlags(change: (DebugFlags) -> DebugFlags) = flagsMutable.update(change)

        /** Scans the ROM folder and tells the owner what it found. */
        fun scanLibrary(systemId: String? = null) {
            toast("Scanning ROMs…")
            control.scan(systemId) {
                realContent.refresh()
                toast(it)
                scraping.startIfReady()
                launcherAchievements.evaluate()
            }
        }

        /** Rescans the game folders of one system only, so a big library does not have to be read again. */
        fun rescanSystem(id: String, name: String) {
            if (control.useFake.value) return toast("$name: nothing new")
            toast("Scanning $name…")
            control.scan(id) {
                realContent.refresh()
                toast("$name: $it")
                scraping.startIfReady()
            }
        }

        /** Marks an installed app as an Android game, or takes it out of the games again. */
        fun toggleAndroidGame(packageName: String, name: String, mark: Boolean) {
            realContent.setAndroidGame(packageName, name, mark)
            toast(if (mark) "$name added to Android games" else "$name removed from Android games")
        }

        /** Makes an emulator the one every game of its systems opens in. */
        fun makePrimaryEmulator(id: String, name: String) {
            val systems = launcher.makePrimary(id)
            toast(if (systems.isEmpty()) "$name has no systems" else "$name is now the emulator for ${systems.joinToString(", ")}")
        }

        fun renameEmulator(id: String, name: String) {
            customEmulators.rename(id, name)
            realContent.refresh()
            toast(if (name.isBlank()) "Name reset" else "Renamed to ${name.trim()}")
        }

        /** Takes an emulator the owner added out of the list, after asking. */
        fun removeCustomEmulator(id: String, name: String) =
            confirm(
                ConfirmRequest("Remove $name?", "Its games go back to the default emulator.", "Remove", danger = true) {
                    dismissConfirm()
                    customEmulators.remove(id)
                    toast("$name removed")
                },
            )

        /** Hides or unhides an app in the Apps list. */
        fun hideApp(id: String, name: String, hidden: Boolean) {
            if (control.useFake.value) return toast("Hiding apps works on the real library")
            realContent.setAppHidden(id, hidden)
            toast(if (hidden) "$name hidden. Show hidden apps on the Apps screen to bring it back" else "$name is back in the list")
        }

        /** Android shows its own uninstall dialog; the list updates when Yggdrasil is next in front. */
        fun uninstallApp(id: String, name: String) {
            if (control.useFake.value) return toast("Uninstalling works on the real library")
            if (realContent.uninstall(id)) toast("Android will ask you to confirm") else toast("$name cannot be uninstalled from here")
        }

        /** Asks every installed emulator and tool's project for its newest version, then says what it found. */
        fun checkForUpdates() {
            toast("Checking for updates")
            scope.launch { toast(appUpdates.check()) }
        }

        /** Updates one emulator: installs the newest file, or opens its Play Store page when it comes from there. */
        fun updateEmulator(id: String) {
            if (control.useFake.value) return toast("Updating works on the real library")
            val start = setup.installEmulator(id, realContent.otherDisplayId())
            start.message?.let(::toast)
            start.intent?.let { realContent.startOnOtherDisplay(it) }
        }

        /** Updates one tool from its release file. */
        fun updateTool(toolId: String) {
            if (!setup.canInstall()) {
                toast("Allow installs from Yggdrasil, then press Update again")
                realContent.startOnOtherDisplay(setup.allowInstallsIntent())
                return
            }
            setup.installTool(toolId, realContent.otherDisplayId())
            toast("Downloading, then confirm the install on screen")
        }

        /** Asks first, because every update is a download and an install screen, then updates every app that has one. */
        fun updateAll() {
            val waiting = appUpdates.available.value
            if (waiting.isEmpty()) return toast("Everything is up to date")
            val count = if (waiting.size == 1) "1 app" else "${waiting.size} apps"
            confirm(
                ConfirmRequest(
                    "Update $count?",
                    "About ${waiting.sumOf { it.sizeMb }} MB to download. Android asks you to confirm each install, one after another.",
                    "Update all",
                ) {
                    dismissConfirm()
                    startUpdateAll()
                },
            )
        }

        private fun startUpdateAll() {
            if (!setup.canInstall()) {
                toast("Allow installs from Yggdrasil, then press Update all again")
                realContent.startOnOtherDisplay(setup.allowInstallsIntent())
                return
            }
            toast(appUpdates.installAll(realContent.otherDisplayId()))
        }

        /** Settings → Display → "Boot animation": on unless switched off. */
        fun bootAnimationEnabled(): Boolean =
            content.state.value.settings.firstOrNull { it.id == "display" }?.rows?.firstOrNull { it.id == "d8" }?.value != "off"

        /**
         * Settings → Display → "Open apps on": the top screen, this screen, or a question each time. With one screen there is nothing
         * to choose. Returns false when the app has no launch entry; when it asks, the answer decides and this returns true.
         */
        fun openApp(id: String): Boolean {
            if (control.useFake.value) return false.also { toast("Apps open here in the real library") }
            val mode = content.state.value.settings.firstOrNull { it.id == "display" }?.rows?.firstOrNull { it.id == "d7" }?.value
            return when {
                !realContent.hasSecondScreen() || mode == "Bottom screen" -> realContent.open(id)
                mode == "Top screen" -> realContent.open(id, EmulatorLauncher.TOP_DISPLAY)
                else -> askWhichScreen(id)
            }
        }

        private fun askWhichScreen(id: String): Boolean {
            val name = realContent.appName(id) ?: id
            confirm(
                ConfirmRequest(
                    "Open $name",
                    "Which screen should it open on?",
                    "Top screen",
                    secondaryLabel = "This screen",
                    onSecondary = {
                        dismissConfirm()
                        if (!realContent.open(id)) toast("$name cannot be opened")
                    },
                ) {
                    dismissConfirm()
                    if (!realContent.open(id, EmulatorLauncher.TOP_DISPLAY)) toast("$name cannot be opened")
                },
            )
            return true
        }

        /** Fake mode marks the issue fixed; real mode fixes what it can by rescanning. */
        fun fixHealth(id: String?) {
            if (control.useFake.value) {
                content.fixHealthIssue(id)
            } else if (id?.startsWith("emu-") == true) {
                toast("Install it on the Emulators step")
                go(Route("setup"))
            } else {
                scanLibrary()
            }
        }

        fun openFeedback() = overlayMutable.update { it.copy(feedback = true) }

        private var feedbackDraft = ""
        private var feedbackWhere = ""

        /** Opens the sending form. [draft] is a note already typed (from the Select + Start box); [where] says what was on screen. */
        fun openFeedbackForm(draft: String = "", where: String = "") {
            feedbackDraft = draft
            feedbackWhere = where.ifBlank { state.value.current.path }
            go(Route("feedback"))
        }

        /** The note typed before the form opened, handed over once. */
        fun takeFeedbackDraft(): String = feedbackDraft.also { feedbackDraft = "" }

        /** What was on screen when feedback started, for the report. */
        fun feedbackOrigin(): String = feedbackWhere.ifBlank { state.value.current.path }

        fun screenCount(): Int = realContent.screenCount()

        /** Opens Android's share sheet for [report] on the bottom screen. */
        fun shareFeedback(report: dev.yggdrasil.core.data.feedback.FeedbackReport) {
            if (!realContent.startOnOtherDisplay(feedbackSender.shareIntent(report))) toast("Nothing can share it on this device")
        }

        /** Settings > About > Export feedback file: copies your own test notes to Downloads. */
        fun exportFeedbackNotes() = toast(if (feedbackStore.export()) "Copied to Downloads" else "No notes saved yet")

        fun closeFeedback() {
            overlayMutable.update { it.copy(feedback = false) }
            focusMemory.popupClosed()
        }

        private val queryMutable = MutableStateFlow("")
        val searchQuery: StateFlow<String> = queryMutable.asStateFlow()
        lateinit var optionsFactory: OptionsFactory

        fun closeOptions() {
            sounds.play(dev.yggdrasil.core.design.UiSound.Close)
            optionsMutable.update { null }
            focusMemory.popupClosed()
        }

        fun pickOption(index: Int) {
            val item = optionsMutable.value?.items?.getOrNull(index) ?: return
            optionsMutable.update { null }
            focusMemory.popupClosed()
            item.onSelect()
        }

        /** Sets the search text from the handheld's keyboard. */
        fun setQuery(text: String) = queryMutable.update { text }

        private val overlayMutable = MutableStateFlow(UiOverlay())
        val overlay: StateFlow<UiOverlay> = overlayMutable.asStateFlow()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        /** Settings > Controls > Invert A and B: A goes back and B confirms. */
        val invertAB: StateFlow<Boolean> =
            content.state
                .map { s -> s.settings.firstOrNull { it.id == "controls" }?.rows?.firstOrNull { it.id == "c4" }?.value == "on" }
                .stateIn(scope, SharingStarted.Eagerly, false)
        private var toastJob: Job? = null

        private var achievementJob: Job? = null

        /** The Accounts setting for achievement toasts; on until the person turns it off. */
        private fun achievementToastsOn() = accountSetting("a4") != "off"

        private fun accountSetting(id: String) =
            content.state.value.settings.firstOrNull {
                it.id == "accounts"
            }?.rows?.firstOrNull { it.id == id }?.value

        /** The Sounds setting, and whether a game is running (the sounds stay out of its audio). */
        private fun soundPolicy(): SoundPolicy {
            val rows = content.state.value.settings.firstOrNull { it.id == "sounds" }?.rows
            return SoundPolicy(
                enabled = rows?.firstOrNull { it.id == "s1" }?.value != "off",
                volume = SoundPolicy.volumeOf(rows?.firstOrNull { it.id == "s2" }?.value),
                muted = launcher.playing,
            )
        }

        /** The Music settings, and whether a game is running (the music stays out of its audio). */
        private fun bgmPolicy(): BgmPolicy {
            val rows = content.state.value.settings.firstOrNull { it.id == "sounds" }?.rows
            return BgmPolicy(
                choice = rows?.firstOrNull { it.id == "s3" }?.value ?: BgmPolicy.OFF,
                volume = BgmPolicy.volumeOf(rows?.firstOrNull { it.id == "s4" }?.value),
                muted = launcher.playing,
            )
        }

        /** Shows an unlock on both screens for about four seconds. */
        fun achievementToast(title: String) {
            sounds.play(dev.yggdrasil.core.design.UiSound.Achievement)
            overlayMutable.update { it.copy(achievement = title) }
            achievementJob?.cancel()
            achievementJob =
                scope.launch {
                    delay(ACHIEVEMENT_MILLIS)
                    overlayMutable.update { it.copy(achievement = null) }
                }
        }

        init {
            // Settings > Library > Scan on start: look for new games a moment after launch, quietly.
            scope.launch {
                delay(SCAN_ON_START_MILLIS)
                val on = content.state.value.settings.firstOrNull { it.id == "library" }?.rows?.firstOrNull { it.id == "l1" }?.value == "on"
                if (on && setup.done.value && !control.useFake.value) {
                    control.scan {
                        realContent.refresh()
                        scraping.startIfReady()
                        launcherAchievements.evaluate()
                    }
                }
            }
            sounds.policy = ::soundPolicy
            bgm.policy = ::bgmPolicy
            scope.launch {
                while (true) {
                    delay(BGM_TICK_MILLIS)
                    bgm.tick()
                }
            }
            scope.launch {
                launcherAchievements.unlocks.collect {
                    if (achievementToastsOn()) {
                        achievementToast(
                            "Achievement unlocked: $it",
                        )
                    }
                }
            }
            scope.launch {
                ra.unlocks.collect { event ->
                    if (achievementToastsOn()) RaUnlocks.message(event, accountSetting("a2") == "on")?.let { achievementToast(it) }
                }
            }
        }

        /** Shows a message for about three seconds. */
        fun toast(text: String) {
            overlayMutable.update { it.copy(toast = text) }
            toastJob?.cancel()
            toastJob =
                scope.launch {
                    delay(TOAST_MILLIS)
                    overlayMutable.update { it.copy(toast = null) }
                }
        }

        fun confirm(request: ConfirmRequest) = overlayMutable.update { it.copy(confirm = request) }

        fun dismissConfirm() {
            overlayMutable.update { it.copy(confirm = null) }
            focusMemory.popupClosed()
        }

        /** Which row each open screen had focus on, so a screen you come back to keeps your place. */
        val focusMemory = dev.yggdrasil.core.design.FocusMemory()

        fun dispatch(event: ShellEvent) {
            if (event == ShellEvent.Back && setup.installing.value) return
            when (event) {
                // Opening a screen anew starts it at the top; going back to one keeps its place.
                is ShellEvent.Navigate -> if (event.route != mutable.value.current) focusMemory.forget(event.route.path)
                is ShellEvent.Reset -> focusMemory.forgetAll()
                else -> Unit
            }
            mutable.update { it.reduce(event) }
            android.util.Log.d("ygg-route", mutable.value.stack.joinToString(" > ") { it.path })
        }

        /** How far the right stick is pushed up (-1) or down (1), for screens that scroll with it. */
        @Volatile
        var rightStickY: Float = 0f

        fun go(route: Route) {
            if (!DevMenu.allowsRoute(route.path)) return
            // A game page always opens on its first tab, whichever one it was left on.
            if (route.root == "game") dispatch(ShellEvent.Remember(tabKey(route), 0))
            soundFor(route)?.let(sounds::play)
            dispatch(ShellEvent.Navigate(route))
        }

        private fun soundFor(route: Route): dev.yggdrasil.core.design.UiSound? =
            when {
                route.root == "launch" -> dev.yggdrasil.core.design.UiSound.Launch
                route.root in setOf("quick", "tools", Route.XMenu.root) -> dev.yggdrasil.core.design.UiSound.Open
                // X on the Emulators list opens the add form.
                route.path == "emulators/add" -> dev.yggdrasil.core.design.UiSound.Open
                else -> null
            }

        /** Steps Home zoom: -1 for bigger tiles, +1 for smaller ones. Only on plain Home; Edit home and the popups ignore it. */
        fun zoomHome(delta: Int) {
            if (state.value.stack != listOf(Route.Home)) return
            val now = content.state.value.homeZoom
            val next = HomeZoom.clamp(now + delta)
            if (next != now) content.setHomeZoom(next)
        }

        /** Closes the in-game overlay: the game comes back to the front on its screen and Home is shown again. */
        fun closeOverlay() {
            launcher.resumeGame()
            dispatch(ShellEvent.Reset(Route.Home))
        }

        /** Shows the in-game panel for a game that has just started. Back from it leaves to Home, as from the Options menu. */
        fun openCompanionFor(gameId: String) {
            dispatch(ShellEvent.Reset(Route.Home))
            go(Route("companion/$gameId"))
        }

        /** Leaves the companion: Home is shown again and the controller goes back to the game. */
        fun closeCompanion() {
            launcher.focusGame()
            dispatch(ShellEvent.Reset(Route.Home))
        }

        fun remember(key: String, value: Int) = dispatch(ShellEvent.Remember(key, value))

        /** Gamepad actions after key de-duplication. Screens add their own handling as later M1 steps land. */
        @Suppress("CyclomaticComplexMethod")
        fun onAction(action: GamepadAction) {
            when (action) {
                GamepadAction.Back -> {
                    // Closing a menu or popup has its own sound; leaving a screen has the back sound.
                    val closing = overlayMutable.value.feedback || optionsMutable.value != null || overlayMutable.value.confirm != null
                    if (!closing) sounds.play(dev.yggdrasil.core.design.UiSound.Back)
                    when {
                        overlayMutable.value.feedback -> closeFeedback()
                        optionsMutable.value != null -> closeOptions()
                        overlayMutable.value.confirm != null -> dismissConfirm()
                        backInterceptor?.invoke() == true -> Unit
                        state.value.current.root == "overlay" && launcher.playing -> closeOverlay()
                        state.value.current.root == "companion" && launcher.playing -> closeCompanion()
                        else -> dispatch(ShellEvent.Back)
                    }
                }
                GamepadAction.XMenu ->
                    when {
                        // On the Emulators list X adds an emulator instead of opening the menu.
                        state.value.current.path == "emulators" -> {
                            customEmulators.startDraft()
                            go(Route("emulators/add"))
                        }
                        state.value.current.root != Route.XMenu.root -> go(Route.XMenu)
                    }
                GamepadAction.SwapScreens ->
                    if (swapAllowed()) {
                        sounds.play(dev.yggdrasil.core.design.UiSound.Swap)
                        dispatch(ShellEvent.Swap)
                    }
                GamepadAction.Start ->
                    if (startInterceptor?.invoke() != true && state.value.current.path != "debugmenu") go(Route("debugmenu"))
                GamepadAction.TabPrevious -> shiftTab(-1)
                GamepadAction.TabNext -> shiftTab(1)
                GamepadAction.Options ->
                    if (optionsMutable.value == null && overlayMutable.value.confirm == null && optionsInterceptor?.invoke() != true) {
                        optionsMutable.update { optionsFactory.build(state.value, this) }
                        if (optionsMutable.value != null) sounds.play(dev.yggdrasil.core.design.UiSound.Open)
                    }
                GamepadAction.SelectButton -> if (state.value.current.root == "launch") go(Route("overlay/${state.value.current.arg}"))
            }
        }

        /** The launcher shortcuts only act on Yggdrasil's own screens, not on the in-game overlay, the companion or while a game starts. */
        fun launcherHotkeysAllowed(): Boolean = state.value.current.root !in GAME_ROOTS && !overlayMutable.value.feedback

        /** Opens a screen from a shortcut: from wherever you are, with Home underneath, so Back comes straight home. */
        fun openLauncherScreen(path: String) {
            if (optionsMutable.value != null) closeOptions()
            if (overlayMutable.value.confirm != null) dismissConfirm()
            if (state.value.current.path == path) return
            dispatch(ShellEvent.Reset(Route.Home))
            go(Route(path))
        }

        /** Settings → Display → "Screen swap hotkey works": Always, Home only, or Never. */
        private fun swapAllowed(): Boolean =
            when (content.state.value.settings.firstOrNull { it.id == "display" }?.rows?.firstOrNull { it.id == "d1" }?.value) {
                "Never" -> false
                "Home only" -> state.value.current.root == Route.Home.root
                else -> true
            }

        private fun shiftTab(delta: Int) {
            sounds.play(dev.yggdrasil.core.design.UiSound.Select)
            if (tabInterceptor?.invoke(delta) == true) return
            val current = state.value.current
            if (current.root == "system") {
                val n = dev.yggdrasil.core.model.GameFilter.entries.size
                val key = dev.yggdrasil.core.model.PlatformPrefs.filterKey(current.arg)
                val at = content.state.value.platformPrefs[key] ?: 0
                content.setPlatformPref(key, (at + delta + n) % n)
                return
            }
            val count = TAB_COUNTS[current.root] ?: return
            val key = tabKey(current)
            val next = ((state.value.memory[key] ?: 0) + delta).coerceIn(0, count - 1)
            remember(key, next)
        }

        companion object {
            /** Routes with LB and RB tabs, and how many tabs each has. */
            private val TAB_COUNTS = mapOf("game" to GAME_TABS, "trophies" to TROPHY_TABS, "options" to OPTION_TABS)
            private const val TROPHY_TABS = 2
            private const val GAME_TABS = 4
            private const val OPTION_TABS = 5

            /** Screens that belong to a running game, where the launcher shortcuts stay out of the way. */
            private val GAME_ROOTS = setOf("overlay", "companion", "launch")
            private const val TOAST_MILLIS = 3000L
            private const val ACHIEVEMENT_MILLIS = 4000L
            private const val BGM_TICK_MILLIS = 100L
            private const val SCAN_ON_START_MILLIS = 4_000L

            fun tabKey(route: Route) = "${route.path}#tab"

            /** Selected game per system and filter, so each filter remembers its own position. */
            fun indexKey(route: Route, filter: Int) = "${route.path}#$filter"

            fun filterKey(route: Route) = "${route.path}#filter"
        }
    }
