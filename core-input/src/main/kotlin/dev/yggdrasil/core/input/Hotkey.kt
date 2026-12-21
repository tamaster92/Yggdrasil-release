package dev.yggdrasil.core.input

import android.view.KeyEvent

/** A button combination, as Android BUTTON_ key codes. Two or more buttons, so a single press never opens the overlay. */
data class Hotkey(val keys: Set<Int>) {
    val valid: Boolean get() = keys.size >= MIN_KEYS && keys.all { it in NAMES }

    /** For a launcher shortcut: one button is enough, but only a button that does nothing else on Home (LT, L3, R3). */
    val validForLauncher: Boolean
        get() = keys.isNotEmpty() && keys.all { it in NAMES } && (keys.size >= MIN_KEYS || keys.single() in SINGLES)

    /** "Select + Y": the buttons in a fixed, readable order. */
    val label: String get() = ORDER.filter { it in keys }.joinToString(" + ") { NAMES.getValue(it) }

    fun encode(): String = keys.sorted().joinToString(",")

    companion object {
        private const val MIN_KEYS = 2
        val Default = Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_Y))

        private val NAMES =
            linkedMapOf(
                KeyEvent.KEYCODE_BUTTON_SELECT to "Select",
                KeyEvent.KEYCODE_BUTTON_START to "Start",
                KeyEvent.KEYCODE_BUTTON_A to "A",
                KeyEvent.KEYCODE_BUTTON_B to "B",
                KeyEvent.KEYCODE_BUTTON_X to "X",
                KeyEvent.KEYCODE_BUTTON_Y to "Y",
                KeyEvent.KEYCODE_BUTTON_L1 to "LB",
                KeyEvent.KEYCODE_BUTTON_R1 to "RB",
                KeyEvent.KEYCODE_BUTTON_L2 to "LT",
                KeyEvent.KEYCODE_BUTTON_R2 to "RT",
                KeyEvent.KEYCODE_BUTTON_THUMBL to "L3",
                KeyEvent.KEYCODE_BUTTON_THUMBR to "R3",
            )
        private val ORDER = NAMES.keys.toList()
        private val SINGLES =
            setOf(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR)

        /** The buttons a combination can use. */
        fun isButton(keyCode: Int) = keyCode in NAMES

        fun nameOf(keyCode: Int): String? = NAMES[keyCode]

        fun labelOf(keys: Collection<Int>) = Hotkey(keys.toSet()).label

        /** Reads a saved launcher shortcut; anything unusable gives [default]. */
        fun parseLauncher(text: String?, default: Hotkey): Hotkey {
            val keys = text?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.toSet().orEmpty()
            return Hotkey(keys).takeIf { it.validForLauncher } ?: default
        }

        /** Reads what [encode] wrote; anything unusable gives the default. */
        fun parse(text: String?): Hotkey {
            val keys = text?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.toSet().orEmpty()
            return Hotkey(keys).takeIf { it.valid } ?: Default
        }
    }
}

/**
 * Watches key events and says when the last button of the combination goes down while the others are already held.
 * It only reads: the caller decides what to do with the key.
 */
class HotkeyDetector(var hotkey: Hotkey = Hotkey.Default) {
    private val held = mutableSetOf<Int>()

    /** True when this event completes the combination. */
    fun onKey(keyCode: Int, action: Int, repeatCount: Int = 0): Boolean {
        if (action == KeyEvent.ACTION_UP) {
            held.remove(keyCode)
            return false
        }
        if (action != KeyEvent.ACTION_DOWN) return false
        val fresh = held.add(keyCode) && repeatCount == 0
        return fresh && keyCode in hotkey.keys && held.containsAll(hotkey.keys)
    }

    fun reset() = held.clear()
}
