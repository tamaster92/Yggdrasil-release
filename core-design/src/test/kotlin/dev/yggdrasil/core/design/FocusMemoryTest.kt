package dev.yggdrasil.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusMemoryTest {
    @Test
    fun aScreenKeepsItsRowAndScrollUntilItIsForgotten() {
        val memory = FocusMemory()
        memory.setRow("settings", 42)
        memory.setScroll("settings", 3)
        assertEquals(42, memory.row("settings"))
        assertEquals(3, memory.scroll("settings"))
        memory.forget("settings")
        assertNull(memory.row("settings"))
        assertEquals(0, memory.scroll("settings"))
    }

    @Test
    fun screensDoNotShareTheirPlace() {
        val memory = FocusMemory()
        memory.setRow("a", 1)
        memory.setRow("b", 2)
        memory.forget("a")
        assertNull(memory.row("a"))
        assertEquals(2, memory.row("b"))
    }

    @Test
    fun aJustShownScreenIsEnteringOnlyForAMoment() {
        val memory = FocusMemory()
        assertFalse(memory.isEntering("x"))
        memory.enter("x")
        assertTrue(memory.isEntering("x"))
    }

    @Test
    fun focusAndroidHandsOutAfterAPopupClosesIsNotWrittenDown() {
        val memory = FocusMemory()
        memory.setRow("apps", 7)
        memory.popupClosed()
        assertTrue(memory.isQuiet())
        memory.setRow("apps", 1)
        memory.setScroll("apps", 9)
        assertEquals(7, memory.row("apps"))
        assertEquals(0, memory.scroll("apps"))
        assertEquals(1, memory.tick)
    }

    @Test
    fun forgettingEverythingClearsEveryScreen() {
        val memory = FocusMemory()
        memory.setRow("a", 1)
        memory.setRow("b", 2)
        memory.forgetAll()
        assertNull(memory.row("a"))
        assertNull(memory.row("b"))
    }
}
