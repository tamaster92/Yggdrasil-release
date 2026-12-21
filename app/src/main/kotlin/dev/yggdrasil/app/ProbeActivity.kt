package dev.yggdrasil.app

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.yggdrasil.app.ui.HostContext
import dev.yggdrasil.app.ui.ProbeActions
import dev.yggdrasil.core.data.ContentRepository
import dev.yggdrasil.core.data.LibraryRepository
import dev.yggdrasil.core.data.ra.RaUnlocks
import dev.yggdrasil.core.design.ThemeResolver
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.input.KeyEvents
import dev.yggdrasil.core.input.KeyMap
import dev.yggdrasil.core.input.KeyResult
import dev.yggdrasil.core.input.LauncherHotkey
import dev.yggdrasil.core.input.LauncherHotkeyDetector
import dev.yggdrasil.core.model.GameSort
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.KeyLogEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

/**
 * Shared behaviour of both activities. Every key and axis is logged for the debug screen, then the Thor key map decides
 * whether it is a launcher action, a duplicate to swallow, or something the focus system should handle (D-pad, A).
 */
@Suppress("TooManyFunctions")
abstract class ProbeActivity : ComponentActivity() {
    @Inject lateinit var shared: SharedState

    @Inject lateinit var boot: BootState

    @Inject lateinit var shell: ShellStore

    @Inject lateinit var sounds: UiSounds

    @Inject lateinit var library: LibraryRepository

    @Inject lateinit var content: ContentRepository

    @Inject lateinit var optionsFactory: OptionsFactory

    @Inject lateinit var themeStore: ThemeStore

    private val activeAxes = mutableSetOf<Int>()

    protected val displayIdOrZero: Int get() = display?.displayId ?: 0

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        shell.optionsFactory = optionsFactory
        hideSystemBars()
        applyBottomBrightness()
        // Touch back gestures follow the same rule as B: one level up, nothing on Home.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = shell.onAction(dev.yggdrasil.core.model.GamepadAction.Back)
            },
        )
    }

    /**
     * The bottom screen's backlight is only reachable through the brightness of a window shown on it, so whichever of our
     * activities hosts the bottom-screen UI asks for the chosen level, and the other one leaves it alone.
     */
    private fun applyBottomBrightness() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(shell.device.bottomOverride, shell.state.map { it.swapped }) { level, swapped -> level to swapped }
                    .collect { (level, swapped) ->
                        val hostsBottom = (this@ProbeActivity is HomeActivity) != swapped
                        val attrs = window.attributes
                        val none = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        attrs.screenBrightness = if (hostsBottom && level != null) level else none
                        window.attributes = attrs
                    }
            }
        }
    }

    /** The launcher draws its own status strip, so the system bars stay hidden (swipe from an edge to peek). */
    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /** Brings another of our activities to the front on its display, which also moves the controller's input focus there. */
    protected fun bringToFront(target: Class<out ProbeActivity>, displayId: Int) {
        val options = android.app.ActivityOptions.makeBasic().setLaunchDisplayId(displayId)
        val intent =
            android.content.Intent(this, target)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        startActivity(intent, options.toBundle())
    }

    /** The app theme, live from the theme editor. */
    @Composable
    protected fun AppTheme(content: @Composable () -> Unit) {
        val theme by themeStore.state.collectAsStateWithLifecycle()
        val themes by themeStore.catalogue.collectAsStateWithLifecycle()
        val look = remember(theme, themes) { ThemeResolver.resolve(theme, themes) }
        val backdrops by themeStore.backdrops.collectAsStateWithLifecycle()
        val swapped by shell.invertAB.collectAsStateWithLifecycle()
        YggTheme(look.colors, look.shapes, look.motion, look.titleFont, look.textScale, backdrops) {
            androidx.compose.runtime.CompositionLocalProvider(
                dev.yggdrasil.core.design.LocalUiSounds provides sounds,
                dev.yggdrasil.core.design.LocalButtonsSwapped provides swapped,
                content = content,
            )
        }
    }

    @Composable
    protected fun rememberHostContext(probeActions: ProbeActions): HostContext {
        val ui by shared.state.collectAsStateWithLifecycle()
        val shellState by shell.state.collectAsStateWithLifecycle()
        val rawGames by library.games.collectAsStateWithLifecycle()
        val rawTrophies by shell.ra.progress.collectAsStateWithLifecycle()
        val raAccount by shell.ra.account.collectAsStateWithLifecycle()
        val baseContent by content.state.collectAsStateWithLifecycle()
        val useFake by shell.control.useFake.collectAsStateWithLifecycle()
        val real by shell.realContent.state.collectAsStateWithLifecycle()
        val hardcoreOnly = baseContent.settings.firstOrNull { it.id == "accounts" }?.rows?.firstOrNull { it.id == "a2" }?.value == "on"
        // Everything below is rebuilt only when its inputs change. A focus move changes none of them, and rebuilding the trophy
        // lists (thousands of achievements) on every key press made Home scroll slowly on both screens.
        val trophyMap = remember(rawTrophies, hardcoreOnly) { rawTrophies.mapValues { RaUnlocks.view(it.value, hardcoreOnly) } }
        val games =
            remember(useFake, rawGames, trophyMap) {
                if (useFake) {
                    rawGames
                } else {
                    rawGames.map { g -> trophyMap[g.id]?.let { g.copy(trophiesUnlocked = it.earned, trophiesTotal = it.total) } ?: g }
                }
            }
        // Settings > Library: hidden games stay out of the lists unless "Show hidden games" is on, in the chosen default order.
        val libraryRows = baseContent.settings.firstOrNull { it.id == "library" }?.rows
        val showHidden = libraryRows?.firstOrNull { it.id == "l2" }?.value == "on"
        val sortMode = libraryRows?.firstOrNull { it.id == "l3" }?.value ?: "A to Z"
        val shownGames = remember(games, showHidden, sortMode) { GameSort.apply(games.filter { showHidden || !it.hidden }, sortMode) }
        val contentState =
            remember(useFake, baseContent, real, trophyMap, rawGames, raAccount.ready) {
                if (useFake) {
                    baseContent
                } else {
                    val titles = rawGames.associate { it.id to it.title }
                    shell.realContent.merge(baseContent, real)
                        .let { merged ->
                            merged.copy(
                                trophies = RaMapping.all(trophyMap) { id -> titles[id] ?: id },
                                settings = RaMapping.realAccountSettings(merged.settings, raAccount.ready),
                            )
                        }
                }
            }
        val minute = System.currentTimeMillis() / MILLIS_PER_MINUTE
        val achievements =
            remember(useFake, trophyMap, rawGames, raAccount.ready, minute) {
                if (useFake) null else RaMapping.summary(trophyMap, rawGames, raAccount.ready, System.currentTimeMillis())
            }
        val systemIds = remember(library) { library.systems.map { it.id } }
        val layout =
            remember(contentState.homeLayout, contentState.homeOrder, systemIds) {
                HomeGrid.resolve(contentState.homeLayout, contentState.homeOrder, systemIds)
            }
        val refs = remember(layout) { layout.map { it.ref }.toSet() }
        val themes by themeStore.catalogue.collectAsStateWithLifecycle()
        val themeWidgets = remember(themes) { themes.widgets.associate { it.second.ref to it.second } }
        val widgets =
            rememberWidgetData(this, shell.device, library, refs, games, achievements, layout, library.systems, themeWidgets)
        val overlay by shell.overlay.collectAsStateWithLifecycle()
        val options by shell.options.collectAsStateWithLifecycle()
        val query by shell.searchQuery.collectAsStateWithLifecycle()
        val launchError by shell.launchError.collectAsStateWithLifecycle()
        val theme by themeStore.state.collectAsStateWithLifecycle()
        val flags by shell.flags.collectAsStateWithLifecycle()
        val artVersion by shell.scraping.artChanges.collectAsStateWithLifecycle()
        val actions =
            remember(probeActions) { probeActions.copy(onAllFilesPermission = { startActivity(shell.control.requestAllFiles()) }) }
        return HostContext(
            shellState, shell, library, shownGames, ui, actions, displayIdOrZero,
            content, contentState, overlay, options, query, launchError, theme, themeStore, flags, achievements, widgets, artVersion,
        )
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        shared.log(listOf(KeyEvents.fromKey(event, displayIdOrZero)))
        trackSelect(event)
        if (takenBeforeKeyMap(event)) return true
        return when (
            val result =
                if (launcherShortcut(
                        event,
                    )
                ) {
                    KeyResult.Consume
                } else {
                    KeyMap.translate(event.keyCode, event.scanCode, shell.invertAB.value)
                }
        ) {
            KeyResult.Consume -> true
            is KeyResult.Act -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) act(result.action, event.keyCode)
                true
            }

            is KeyResult.Remap -> super.dispatchKeyEvent(remapped(event, result.keyCode))
            KeyResult.Pass -> super.dispatchKeyEvent(event)
        }
    }

    /**
     * Keys that never reach the key map: any button ends the start-up animation (and is not also pressed on the screen
     * underneath), and while the hotkey screens listen every button press goes to them and nothing else acts on it.
     */
    private fun takenBeforeKeyMap(event: KeyEvent): Boolean {
        if (boot.playing.value) {
            if (event.action == KeyEvent.ACTION_DOWN) boot.end()
            return true
        }
        if (shell.recorder.listening) shell.recorder.onKey(event)
        if (shell.hotkeys.listening) {
            launcherKeys.reset()
            shell.hotkeys.onCaptureKey(event)
        }
        return shell.recorder.listening || shell.hotkeys.listening
    }

    private fun act(action: dev.yggdrasil.core.model.GamepadAction, keyCode: Int) {
        if (action == dev.yggdrasil.core.model.GamepadAction.Start && selectHeld) return shell.openFeedback()
        shell.onAction(action)
        // Leaving a screen with a text field can lose the button's release, so it must not stay "held".
        if (action == dev.yggdrasil.core.model.GamepadAction.Back) launcherKeys.release(keyCode)
    }

    private val launcherKeys = LauncherHotkeyDetector()

    /** The launcher shortcuts (Settings > Controls): true when this key press completed one, or is the rest of one. */
    private fun launcherShortcut(event: KeyEvent): Boolean {
        // Over the overlay, the companion and a starting game only the screen swap stays on, as RT always did.
        val all = shell.hotkeys.launcher.value
        launcherKeys.bindings = if (shell.launcherHotkeysAllowed()) all else all.filterKeys { it in LauncherHotkey.everywhere }
        val hit = launcherKeys.onKey(event.keyCode, event.action, event.repeatCount)
        when (val which = hit.fired) {
            null -> Unit
            LauncherHotkey.Swap -> shell.onAction(dev.yggdrasil.core.model.GamepadAction.SwapScreens)
            LauncherHotkey.TaskSwitcher -> openRecents()
            else -> shell.openLauncherScreen(which.id)
        }
        return hit.consume
    }

    private fun openRecents() {
        lifecycleScope.launch(Dispatchers.IO) {
            if (!shell.device.openRecents()) shell.toast("The task switcher needs Shizuku (Setup)")
        }
    }

    private var selectHeld = false

    /** Select + Start opens the feedback box, so Select's own press state is tracked here. */
    private fun trackSelect(event: KeyEvent) {
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_SELECT) selectHeld = event.action == KeyEvent.ACTION_DOWN
    }

    private fun remapped(e: KeyEvent, keyCode: Int) =
        KeyEvent(e.downTime, e.eventTime, e.action, keyCode, e.repeatCount, e.metaState, e.deviceId, e.scanCode, e.flags, e.source)

    private var stickArmed = true
    private var lastZoomAt = 0L

    /** The right stick pushed up makes Home tiles bigger and down makes them smaller, one step per push. */
    private fun zoomFromStick(event: MotionEvent) {
        if (event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK || event.action != MotionEvent.ACTION_MOVE) return
        val y = event.getAxisValue(MotionEvent.AXIS_RZ)
        shell.rightStickY = y
        if (abs(y) < STICK_REARM) stickArmed = true
        val now = event.eventTime
        if (stickArmed && abs(y) > STICK_PUSH && now - lastZoomAt > ZOOM_REPEAT_MS) {
            stickArmed = false
            lastZoomAt = now
            shell.zoomHome(if (y < 0) -1 else 1)
        }
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (this is HomeActivity) zoomFromStick(event)
        val entries = KeyEvents.axisEntries(event, displayIdOrZero, activeAxes)
        if (entries.isNotEmpty()) shared.log(entries)
        return super.dispatchGenericMotionEvent(event)
    }

    /** Home and other system keys never reach the app; the lifecycle lines show what did happen. */
    protected fun logLifecycle(name: String) {
        shared.log(listOf(KeyLogEntry(System.currentTimeMillis(), displayIdOrZero, "LIFECYCLE", 0, name, -1, "app", javaClass.simpleName)))
    }

    override fun onPause() {
        logLifecycle("onPause")
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        logLifecycle("onResume")
        shell.control.refreshPermission()
        shell.setup.refresh()
        shell.realContent.refresh()
        shell.launcher.shizuku.refresh()
        shell.launcher.resume()
    }
}

private const val MILLIS_PER_MINUTE = 60_000L
private const val STICK_PUSH = 0.6f
private const val STICK_REARM = 0.3f
private const val ZOOM_REPEAT_MS = 250L
