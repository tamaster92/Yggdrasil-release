package dev.yggdrasil.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.input.Hotkey
import dev.yggdrasil.core.input.LauncherHotkey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** What the hotkey screen shows while it listens for a new combination. */
data class HotkeyCapture(
    val listening: Boolean = false,
    val held: List<Int> = emptyList(),
    val message: String = "",
)

/**
 * The overlay hotkey and the launcher shortcuts: saved in SharedPreferences, changed on the hotkey screen. The overlay one is read by
 * the accessibility service over a game; the launcher ones are read by the home activity while Yggdrasil is in front.
 */
@Singleton
@Suppress("TooManyFunctions")
class HotkeyStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val prefs = context.getSharedPreferences("overlay_hotkey", Context.MODE_PRIVATE)
        private val hotkeyMutable = MutableStateFlow(Hotkey.parse(prefs.getString(KEY, null)))
        val hotkey: StateFlow<Hotkey> = hotkeyMutable.asStateFlow()

        private val launcherPrefs = context.getSharedPreferences("launcher_hotkeys", Context.MODE_PRIVATE)
        private val launcherMutable = MutableStateFlow(readLauncher())
        val launcher: StateFlow<Map<LauncherHotkey, Hotkey>> = launcherMutable.asStateFlow()

        private fun readLauncher(): Map<LauncherHotkey, Hotkey> =
            LauncherHotkey.entries.associateWith { Hotkey.parseLauncher(launcherPrefs.getString(it.id, null), it.default) }

        /** Which hotkey the listener is recording for: null for the overlay one, else a launcher shortcut. */
        private var target: LauncherHotkey? = null

        private val captureMutable = MutableStateFlow(HotkeyCapture())
        val capture: StateFlow<HotkeyCapture> = captureMutable.asStateFlow()

        /** Every button pressed since the last time none were held, and the ones held right now. */
        private val sweep = linkedSetOf<Int>()
        private val down = mutableSetOf<Int>()

        /** True when the accessibility service that reads the hotkey is switched on in Android's settings. */
        fun serviceEnabled(): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val mine = ComponentName(context, OverlayHotkeyService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == mine }
        }

        /** Opens Android's accessibility page, where the user switches the service on. */
        fun openAccessibilitySettings() {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        fun set(value: Hotkey) {
            if (!value.valid) return
            prefs.edit().putString(KEY, value.encode()).apply()
            hotkeyMutable.value = value
        }

        fun reset() {
            set(Hotkey.Default)
            captureMutable.value = HotkeyCapture(message = "Back to ${Hotkey.Default.label}")
        }

        /** Puts one launcher shortcut back to its default. */
        fun resetLauncher(which: LauncherHotkey) {
            setLauncher(which, which.default)
            captureMutable.value = HotkeyCapture(message = "Back to ${which.default.label}")
        }

        private fun setLauncher(which: LauncherHotkey, value: Hotkey) {
            if (!value.validForLauncher) return
            launcherPrefs.edit().putString(which.id, value.encode()).apply()
            launcherMutable.update { it + (which to value) }
        }

        /** Starts recording; [which] is the launcher shortcut to change, or null for the overlay hotkey. */
        fun startListening(which: LauncherHotkey? = null) {
            clear()
            target = which
            val hint = if (which == null) HINT_OVERLAY else HINT_LAUNCHER
            captureMutable.value = HotkeyCapture(listening = true, message = hint)
        }

        fun stopListening(message: String = "") {
            clear()
            captureMutable.value = HotkeyCapture(message = message)
        }

        val listening: Boolean get() = captureMutable.value.listening

        private fun clear() {
            sweep.clear()
            down.clear()
        }

        /** Feeds a key event to the listener. Only real buttons count; the duplicates a button also sends are ignored. */
        fun onCaptureKey(event: KeyEvent) {
            if (!Hotkey.isButton(event.keyCode)) return
            if (event.action == KeyEvent.ACTION_DOWN) {
                sweep.add(event.keyCode)
                down.add(event.keyCode)
                captureMutable.update { it.copy(held = sweep.toList(), message = "") }
            } else if (event.action == KeyEvent.ACTION_UP) {
                down.remove(event.keyCode)
                if (down.isEmpty()) finish()
            }
        }

        private fun finish() {
            val candidate = Hotkey(sweep.toSet())
            val which = target
            when {
                which == null && candidate.valid -> {
                    set(candidate)
                    stopListening("Saved: ${candidate.label}")
                }
                which == null -> retry("Use two or more buttons together")
                !candidate.validForLauncher -> retry("Use two or more buttons together (LT, L3 or R3 work alone)")
                else -> {
                    val taken = launcherMutable.value.entries.firstOrNull { it.key != which && it.value == candidate }
                    if (taken != null) {
                        retry("${candidate.label} already opens ${taken.key.title}")
                    } else {
                        setLauncher(which, candidate)
                        stopListening("Saved: ${candidate.label}")
                    }
                }
            }
        }

        private fun retry(message: String) {
            clear()
            captureMutable.value = HotkeyCapture(listening = true, message = message)
        }

        private companion object {
            const val KEY = "combo"
            const val HINT_OVERLAY = "Hold two or more buttons together, then let go"
            const val HINT_LAUNCHER = "Hold the buttons together (LT works alone), then let go"
        }
    }
