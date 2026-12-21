package dev.yggdrasil.core.input

import android.view.KeyEvent

/** The shortcuts that work while Yggdrasil is in front. Each has a default and can be re-recorded in Settings > Controls. */
enum class LauncherHotkey(val id: String, val title: String, val opens: String, val default: Hotkey) {
    Swap("swap", "Screen swap", "Swaps what is on the two screens", Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_R2))),
    TaskSwitcher("tasks", "Task switcher", "Android's recent apps, on the top screen", Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_L2))),
    Apps("apps", "All apps", "The list of every installed app", Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_A))),
    Settings("settings", "Settings", "Settings", Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_Y))),
    Search("search", "Search", "Search across every game", Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_X))),
    Transfer(
        "transfer",
        "Transfer",
        "Send games to the Thor over Wi-Fi",
        Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_B)),
    ),
    ;

    companion object {
        fun byId(id: String): LauncherHotkey? = entries.firstOrNull { it.id == id }

        /** The shortcuts that still work over the overlay and the companion, where the others stay out of the way. */
        val everywhere: Set<LauncherHotkey> = setOf(Swap)

        /** Every shortcut with its default, for a store that has nothing saved. */
        val defaults: Map<LauncherHotkey, Hotkey> get() = entries.associateWith { it.default }
    }
}

/**
 * Finds the shortcut a key press completes while Home is in front. It watches every button so it knows what is held; when two
 * shortcuts both match (LT alone and Select + LT), the one with more buttons wins. The key that completed a shortcut is
 * swallowed until it is let go, so the screen never also acts on it.
 */
class LauncherHotkeyDetector(var bindings: Map<LauncherHotkey, Hotkey> = LauncherHotkey.defaults) {
    private val held = mutableSetOf<Int>()
    private val swallowed = mutableSetOf<Int>()

    /** What to do about one key event: [fired] is the shortcut it completed, and [consume] says to keep the key from the screen. */
    data class Result(val fired: LauncherHotkey? = null, val consume: Boolean = false)

    fun onKey(keyCode: Int, action: Int, repeatCount: Int = 0): Result =
        when {
            !Hotkey.isButton(keyCode) -> Result()
            action == KeyEvent.ACTION_UP -> {
                held.remove(keyCode)
                Result(consume = swallowed.remove(keyCode))
            }
            action != KeyEvent.ACTION_DOWN -> Result()
            keyCode in swallowed -> Result(consume = true)
            repeatCount != 0 -> Result()
            // A fresh press of a button already "held" means its release was lost, so it counts as new.
            else -> completed(keyCode.also { held.add(it) })
        }

    /** The shortcut this fresh press completes: the one with the most buttons when several match. */
    private fun completed(keyCode: Int): Result {
        val match =
            bindings.entries
                .filter { (_, key) -> keyCode in key.keys && held.containsAll(key.keys) }
                .maxByOrNull { it.value.keys.size }
                ?.key
        if (match != null) swallowed.add(keyCode)
        return Result(match, consume = match != null)
    }

    /** Forgets one button, for when its release can no longer be trusted to arrive. */
    fun release(keyCode: Int) {
        held.remove(keyCode)
        swallowed.remove(keyCode)
    }

    fun reset() {
        held.clear()
        swallowed.clear()
    }
}
