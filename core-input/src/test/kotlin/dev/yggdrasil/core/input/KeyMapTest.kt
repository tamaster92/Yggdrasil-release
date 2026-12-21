package dev.yggdrasil.core.input

import android.view.KeyEvent
import dev.yggdrasil.core.model.GamepadAction
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyMapTest {
    private fun t(code: Int, scan: Int) = KeyMap.translate(code, scan)

    @Test fun aClicksOnceThroughDpadCenter() {
        assertEquals(KeyResult.Consume, t(KeyEvent.KEYCODE_DPAD_CENTER, 304))
        assertEquals(KeyResult.Remap(KeyEvent.KEYCODE_DPAD_CENTER), t(KeyEvent.KEYCODE_BUTTON_A, 304))
    }

    @Test fun bGoesBackOnceThroughBack() {
        assertEquals(KeyResult.Act(GamepadAction.Back), t(KeyEvent.KEYCODE_BUTTON_B, 305))
        assertEquals(KeyResult.Consume, t(KeyEvent.KEYCODE_BACK, 305))
    }

    @Test fun invertingTheFaceButtonsSwapsConfirmAndBack() {
        assertEquals(KeyResult.Act(GamepadAction.Back), KeyMap.translate(KeyEvent.KEYCODE_BUTTON_A, 304, invertAB = true))
        assertEquals(KeyResult.Remap(KeyEvent.KEYCODE_DPAD_CENTER), KeyMap.translate(KeyEvent.KEYCODE_BUTTON_B, 305, invertAB = true))
        // The duplicate keys each button sends are still swallowed, so nothing fires twice.
        assertEquals(KeyResult.Consume, KeyMap.translate(KeyEvent.KEYCODE_DPAD_CENTER, 304, invertAB = true))
        assertEquals(KeyResult.Consume, KeyMap.translate(KeyEvent.KEYCODE_BACK, 305, invertAB = true))
        // The other buttons are untouched.
        assertEquals(KeyResult.Act(GamepadAction.XMenu), KeyMap.translate(KeyEvent.KEYCODE_BUTTON_X, 307, invertAB = true))
    }

    @Test fun xAndYOpenMenusAndTheirDuplicatesAreSwallowed() {
        assertEquals(KeyResult.Act(GamepadAction.XMenu), t(KeyEvent.KEYCODE_BUTTON_X, 307))
        assertEquals(KeyResult.Consume, t(KeyEvent.KEYCODE_DEL, 307))
        assertEquals(KeyResult.Act(GamepadAction.Options), t(KeyEvent.KEYCODE_BUTTON_Y, 308))
        assertEquals(KeyResult.Consume, t(KeyEvent.KEYCODE_SPACE, 308))
    }

    @Test fun rightStickClickDoesNotClick() {
        assertEquals(KeyResult.Consume, t(KeyEvent.KEYCODE_DPAD_CENTER, 318))
        assertEquals(KeyResult.Consume, t(KeyEvent.KEYCODE_BUTTON_THUMBR, 318))
    }

    @Test fun triggersAndShoulders() {
        // RT is a launcher hotkey now (Settings > Controls), so the key map leaves it alone.
        assertEquals(KeyResult.Pass, t(KeyEvent.KEYCODE_BUTTON_R2, 313))
        assertEquals(KeyResult.Act(GamepadAction.TabPrevious), t(KeyEvent.KEYCODE_BUTTON_L1, 310))
        assertEquals(KeyResult.Act(GamepadAction.TabNext), t(KeyEvent.KEYCODE_BUTTON_R1, 311))
    }

    @Test fun dpadMovesPass() {
        assertEquals(KeyResult.Pass, t(KeyEvent.KEYCODE_DPAD_UP, 0))
    }

    @Test fun keyboardEnterStillClicks() {
        assertEquals(KeyResult.Pass, t(KeyEvent.KEYCODE_DPAD_CENTER, 28))
    }
}
