package dev.yggdrasil.core.input

import android.view.KeyEvent
import dev.yggdrasil.core.model.GamepadAction

sealed interface KeyResult {
    /** Let the focus system handle it (D-pad moves, A clicks). */
    data object Pass : KeyResult

    /** A duplicate or unused key: swallow it so it cannot trigger a second action. */
    data object Consume : KeyResult

    data class Act(val action: GamepadAction) : KeyResult

    /** Deliver this key to the focus system as a different key code (A -> DPAD_CENTER, so it clicks). */
    data class Remap(val keyCode: Int) : KeyResult
}

/**
 * Maps the Thor's "Odin Controller" keys (measured in M0, see docs/HARDWARE.md) to launcher actions.
 * Face buttons also send a second key with the same scan code (A -> DPAD_CENTER, X -> DEL, Y -> SPACE, Select -> MENU,
 * R3 -> DPAD_CENTER). Those duplicates would click or navigate twice, so they are consumed here.
 */
object KeyMap {
    private const val SCAN_X = 307
    private const val SCAN_Y = 308
    private const val SCAN_A = 304
    private const val SCAN_B = 305
    private const val SCAN_SELECT = 314
    private const val SCAN_L3 = 317
    private const val SCAN_R3 = 318

    private val actions =
        mapOf(
            KeyEvent.KEYCODE_BACK to GamepadAction.Back,
            KeyEvent.KEYCODE_BUTTON_B to GamepadAction.Back,
            KeyEvent.KEYCODE_BUTTON_X to GamepadAction.XMenu,
            KeyEvent.KEYCODE_BUTTON_Y to GamepadAction.Options,
            KeyEvent.KEYCODE_BUTTON_L1 to GamepadAction.TabPrevious,
            KeyEvent.KEYCODE_BUTTON_R1 to GamepadAction.TabNext,
            KeyEvent.KEYCODE_BUTTON_START to GamepadAction.Start,
            KeyEvent.KEYCODE_BUTTON_SELECT to GamepadAction.SelectButton,
        )

    /** A and B send BUTTON_A / BUTTON_B plus a duplicate (DPAD_CENTER / BACK, same scan code). The BUTTON_ key is the one we act on. */
    private val alwaysConsumed =
        setOf(
            KeyEvent.KEYCODE_BUTTON_THUMBL,
            KeyEvent.KEYCODE_BUTTON_THUMBR,
        )

    private val secondaryKeys =
        setOf(KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BACK)
    private val secondaryScans = setOf(SCAN_A, SCAN_B, SCAN_X, SCAN_Y, SCAN_SELECT, SCAN_L3, SCAN_R3)

    /** [invertAB] swaps the two face buttons: A goes back and B confirms (Settings > Controls > Invert A and B). */
    fun translate(keyCode: Int, scanCode: Int, invertAB: Boolean = false): KeyResult =
        when {
            keyCode == KeyEvent.KEYCODE_BUTTON_A && invertAB -> KeyResult.Act(GamepadAction.Back)
            keyCode == KeyEvent.KEYCODE_BUTTON_B && invertAB -> KeyResult.Remap(KeyEvent.KEYCODE_DPAD_CENTER)
            keyCode == KeyEvent.KEYCODE_BUTTON_A -> KeyResult.Remap(KeyEvent.KEYCODE_DPAD_CENTER)
            keyCode in alwaysConsumed -> KeyResult.Consume
            keyCode in secondaryKeys && scanCode in secondaryScans -> KeyResult.Consume
            else -> actions[keyCode]?.let { KeyResult.Act(it) } ?: KeyResult.Pass
        }
}
