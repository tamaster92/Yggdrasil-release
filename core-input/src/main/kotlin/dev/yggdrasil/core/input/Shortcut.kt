package dev.yggdrasil.core.input

import android.view.KeyEvent

/** A held button combination that makes Yggdrasil press one keyboard key (an Android key code) in the running game. */
data class Shortcut(val buttons: Set<Int>, val key: Int) {
    val valid: Boolean get() = Hotkey(buttons).valid

    /** "Select + RB": the buttons in a fixed, readable order. */
    val label: String get() = Hotkey(buttons).label
}

/**
 * Watches key events and says which shortcut the last button of a combination just completed, while the others are already
 * held. It only reads: the caller decides what to do with the key.
 */
class ShortcutDetector(var shortcuts: List<Shortcut> = emptyList()) {
    private val held = mutableSetOf<Int>()

    /** The shortcut this event completes, or null. */
    fun onKey(keyCode: Int, action: Int, repeatCount: Int = 0): Shortcut? {
        if (action == KeyEvent.ACTION_UP) held.remove(keyCode)
        val fresh = action == KeyEvent.ACTION_DOWN && held.add(keyCode) && repeatCount == 0
        return if (fresh) shortcuts.firstOrNull { keyCode in it.buttons && held.containsAll(it.buttons) } else null
    }

    /** True when [keyCode] is a button in some shortcut. */
    fun involves(keyCode: Int) = shortcuts.any { keyCode in it.buttons }

    fun reset() = held.clear()
}
