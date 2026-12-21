package dev.yggdrasil.core.input

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutTest {
    private val down = KeyEvent.ACTION_DOWN
    private val up = KeyEvent.ACTION_UP
    private val select = KeyEvent.KEYCODE_BUTTON_SELECT
    private val rb = KeyEvent.KEYCODE_BUTTON_R1
    private val lb = KeyEvent.KEYCODE_BUTTON_L1
    private val save = Shortcut(setOf(select, rb), KeyEvent.KEYCODE_F5)
    private val load = Shortcut(setOf(select, lb), KeyEvent.KEYCODE_F7)

    @Test fun labelIsReadable() {
        assertEquals("Select + RB", save.label)
        assertTrue(save.valid)
        assertFalse(Shortcut(setOf(select), KeyEvent.KEYCODE_F5).valid)
    }

    @Test fun firesWhenTheLastButtonGoesDownInEitherOrder() {
        val d = ShortcutDetector(listOf(save, load))
        assertNull(d.onKey(select, down))
        assertEquals(save, d.onKey(rb, down))
        d.onKey(rb, up)
        d.onKey(select, up)
        assertNull(d.onKey(rb, down))
        assertEquals(save, d.onKey(select, down))
    }

    @Test fun picksTheShortcutWhoseButtonsAreAllHeld() {
        val d = ShortcutDetector(listOf(save, load))
        d.onKey(select, down)
        assertEquals(load, d.onKey(lb, down))
    }

    @Test fun aHeldButtonDoesNotFireAgainUntilItIsReleased() {
        val d = ShortcutDetector(listOf(save))
        d.onKey(select, down)
        assertEquals(save, d.onKey(rb, down))
        assertNull(d.onKey(rb, down, repeatCount = 1))
        assertNull(d.onKey(rb, down))
    }

    @Test fun nothingFiresWithoutShortcuts() {
        val d = ShortcutDetector()
        d.onKey(select, down)
        assertNull(d.onKey(rb, down))
        assertFalse(d.involves(rb))
    }

    @Test fun involvesOnlyButtonsInAShortcut() {
        val d = ShortcutDetector(listOf(save))
        assertTrue(d.involves(rb))
        assertFalse(d.involves(lb))
    }
}
