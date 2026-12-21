package dev.yggdrasil.app

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import dagger.hilt.android.AndroidEntryPoint
import dev.yggdrasil.core.input.HotkeyDetector
import dev.yggdrasil.core.input.Shortcut
import dev.yggdrasil.core.input.ShortcutDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Reads the overlay hotkey while a game runs. Home never reaches a normal app on the Thor, so an accessibility service is the
 * one way to see a button combination in another app. It reads button presses only and keeps nothing.
 */
@AndroidEntryPoint
class OverlayHotkeyService : AccessibilityService() {
    @Inject lateinit var hotkeys: HotkeyStore

    @Inject lateinit var tracker: PlayTracker

    @Inject lateinit var shared: SharedState

    @Inject lateinit var shizuku: ShizukuControl

    @Inject lateinit var shortcuts: ShortcutStore

    @Inject lateinit var recorder: ComboRecorder

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val detector = HotkeyDetector()
    private val shortcutDetector = ShortcutDetector()

    /** Whether the game has the buttons right now. Refreshed in the background, since the answer takes a moment. */
    @Volatile private var gameFocused = true
    private var lastCheck = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        scope.launch { hotkeys.hotkey.collect { detector.hotkey = it } }
        scope.launch { shortcuts.shortcuts.collect { shortcutDetector.shortcuts = it } }
        Log.i(TAG, "connected, hotkey ${hotkeys.hotkey.value.label}")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) refreshFocus()
    }

    private fun refreshFocus() {
        val now = SystemClock.uptimeMillis()
        if (now - lastCheck < CHECK_GAP_MS || tracker.activePackage == null) return
        lastCheck = now
        scope.launch(Dispatchers.IO) {
            // Unknown (no Shizuku, odd output) counts as the game being in front, so the hotkey still works.
            gameFocused = shizuku.focusedPackage()?.let { it == tracker.activePackage } ?: true
        }
    }

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // The hotkey screen and the shortcut recorder listen for a new combination by themselves.
        if (hotkeys.listening || recorder.listening) return false
        val involved = event.keyCode in hotkeys.hotkey.value.keys || shortcutDetector.involves(event.keyCode)
        if (event.action == KeyEvent.ACTION_DOWN && involved) refreshFocus()
        val completed = detector.onKey(event.keyCode, event.action, event.repeatCount)
        val shortcut = shortcutDetector.onKey(event.keyCode, event.action, event.repeatCount)
        // Inside Yggdrasil the same buttons mean something else, so the overlay and the shortcuts only act over the game.
        val game = tracker.activeGame.takeIf { gameFocused }
        return when {
            game != null && completed -> true.also { openOverlay(game) }
            game != null && shortcut != null -> true.also { pressKey(shortcut) }
            else -> false
        }
    }

    private fun pressKey(shortcut: Shortcut) {
        val display = shared.state.value.plan.showcaseId ?: 0
        scope.launch(Dispatchers.IO) { shizuku.sendKeyboardKey(display, shortcut.key) }
        Log.i(TAG, "shortcut ${shortcut.label} pressed key ${shortcut.key} on display $display")
    }

    private fun openOverlay(gameId: String) {
        val intent =
            Intent(this, HomeActivity::class.java)
                .putExtra("route", "overlay/$gameId")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(shared.state.value.plan.homeId)
        runCatching { startActivity(intent, options.toBundle()) }.onFailure { Log.w(TAG, "overlay did not open", it) }
        Log.i(TAG, "overlay for $gameId")
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "ygg-hotkey"
        const val CHECK_GAP_MS = 200L
    }
}
