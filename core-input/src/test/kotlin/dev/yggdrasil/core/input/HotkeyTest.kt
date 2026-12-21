package dev.yggdrasil.core.input

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HotkeyTest {
    private val down = KeyEvent.ACTION_DOWN
    private val up = KeyEvent.ACTION_UP
    private val select = KeyEvent.KEYCODE_BUTTON_SELECT
    private val y = KeyEvent.KEYCODE_BUTTON_Y
    private val start = KeyEvent.KEYCODE_BUTTON_START

    @Test fun defaultIsSelectAndY() {
        assertEquals("Select + Y", Hotkey.Default.label)
    }

    @Test fun comboFiresWhenTheLastButtonGoesDownInEitherOrder() {
        val d = HotkeyDetector()
        assertFalse(d.onKey(select, down))
        assertTrue(d.onKey(y, down))
        d.onKey(y, up)
        d.onKey(select, up)
        assertFalse(d.onKey(y, down))
        assertTrue(d.onKey(select, down))
    }

    @Test fun aSingleButtonOrTheWrongPairDoesNotFire() {
        val d = HotkeyDetector()
        assertFalse(d.onKey(y, down))
        d.onKey(y, up)
        assertFalse(d.onKey(select, down))
        assertFalse(d.onKey(start, down))
    }

    @Test fun holdingTheComboDoesNotFireAgainOnRepeat() {
        val d = HotkeyDetector()
        d.onKey(select, down)
        assertTrue(d.onKey(y, down))
        assertFalse(d.onKey(y, down, repeatCount = 1))
        assertFalse(d.onKey(y, down))
    }

    @Test fun aReleasedButtonMustBePressedAgain() {
        val d = HotkeyDetector()
        d.onKey(select, down)
        d.onKey(select, up)
        assertFalse(d.onKey(y, down))
    }

    @Test fun aChangedComboIsUsedAtOnce() {
        val d = HotkeyDetector()
        d.hotkey = Hotkey(setOf(select, start))
        d.onKey(select, down)
        assertFalse(d.onKey(y, down))
        d.onKey(y, up)
        assertTrue(d.onKey(start, down))
    }

    @Test fun savedTextRoundTripsAndBadTextFallsBack() {
        val h = Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR))
        assertEquals(h, Hotkey.parse(h.encode()))
        assertEquals("L3 + R3", h.label)
        assertEquals(Hotkey.Default, Hotkey.parse(null))
        assertEquals(Hotkey.Default, Hotkey.parse("109"))
        assertEquals(Hotkey.Default, Hotkey.parse("1,2"))
        assertEquals(Hotkey.Default, Hotkey.parse("banana"))
    }

    @Test fun labelsFollowAFixedOrder() {
        assertEquals("Select + X", Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_X, select)).label)
        assertEquals("Start + A + LB", Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_A, start)).label)
    }

    @Test fun onlyRealButtonsCount() {
        assertTrue(Hotkey.isButton(select))
        assertFalse(Hotkey.isButton(KeyEvent.KEYCODE_MENU))
        assertFalse(Hotkey.isButton(KeyEvent.KEYCODE_DPAD_CENTER))
    }
}

class LauncherHotkeyTest {
    private val down = KeyEvent.ACTION_DOWN
    private val up = KeyEvent.ACTION_UP
    private val select = KeyEvent.KEYCODE_BUTTON_SELECT
    private val a = KeyEvent.KEYCODE_BUTTON_A
    private val y = KeyEvent.KEYCODE_BUTTON_Y
    private val lt = KeyEvent.KEYCODE_BUTTON_L2

    @Test fun defaultsAreTheAgreedCombos() {
        assertEquals("RT", LauncherHotkey.Swap.default.label)
        assertEquals("LT", LauncherHotkey.TaskSwitcher.default.label)
        assertEquals("Select + A", LauncherHotkey.Apps.default.label)
        assertEquals("Select + Y", LauncherHotkey.Settings.default.label)
        assertEquals("Select + X", LauncherHotkey.Search.default.label)
        assertEquals("Select + B", LauncherHotkey.Transfer.default.label)
    }

    @Test fun aComboFiresOnTheLastButtonAndSwallowsItUntilLetGo() {
        val d = LauncherHotkeyDetector()
        assertEquals(LauncherHotkeyDetector.Result(), d.onKey(select, down))
        assertEquals(LauncherHotkeyDetector.Result(LauncherHotkey.Apps, true), d.onKey(a, down))
        assertEquals(LauncherHotkeyDetector.Result(consume = true), d.onKey(a, down, repeatCount = 1))
        assertEquals(LauncherHotkeyDetector.Result(consume = true), d.onKey(a, up))
        assertEquals(LauncherHotkeyDetector.Result(), d.onKey(select, up))
    }

    @Test fun aButtonPressedAloneStillGoesToTheScreen() {
        val d = LauncherHotkeyDetector()
        assertEquals(LauncherHotkeyDetector.Result(), d.onKey(a, down))
        assertEquals(LauncherHotkeyDetector.Result(), d.onKey(y, down))
    }

    @Test fun ltAloneOpensTheTaskSwitcher() {
        val d = LauncherHotkeyDetector()
        assertEquals(LauncherHotkey.TaskSwitcher, d.onKey(lt, down).fired)
    }

    @Test fun theLongerComboWinsWhenTwoMatch() {
        val d =
            LauncherHotkeyDetector(
                mapOf(LauncherHotkey.TaskSwitcher to Hotkey(setOf(lt)), LauncherHotkey.Apps to Hotkey(setOf(select, lt))),
            )
        d.onKey(select, down)
        assertEquals(LauncherHotkey.Apps, d.onKey(lt, down).fired)
    }

    @Test fun onlyLtAndTheStickClicksCanBeASingleButton() {
        assertTrue(Hotkey(setOf(lt)).validForLauncher)
        assertTrue(Hotkey(setOf(KeyEvent.KEYCODE_BUTTON_THUMBL)).validForLauncher)
        assertFalse(Hotkey(setOf(a)).validForLauncher)
        assertTrue(Hotkey(setOf(select, a)).validForLauncher)
        assertFalse(Hotkey(emptySet()).validForLauncher)
    }

    @Test fun anUnusableSavedValueGivesTheDefault() {
        val saved = Hotkey.parseLauncher("304", LauncherHotkey.Apps.default)
        assertEquals(LauncherHotkey.Apps.default, saved)
        assertEquals(Hotkey(setOf(lt)), Hotkey.parseLauncher(lt.toString(), LauncherHotkey.Apps.default))
    }
}

class LauncherHotkeyStaleTest {
    private val down = KeyEvent.ACTION_DOWN
    private val select = KeyEvent.KEYCODE_BUTTON_SELECT
    private val b = KeyEvent.KEYCODE_BUTTON_B

    @Test fun aButtonWhoseReleaseWasLostCountsAsNewWhenPressedAgain() {
        val d = LauncherHotkeyDetector()
        d.onKey(b, down)
        // The release never arrived. Pressing it again is a new press, not a repeat.
        assertEquals(LauncherHotkeyDetector.Result(), d.onKey(b, down))
        d.onKey(select, down)
        assertEquals(LauncherHotkey.Transfer, d.onKey(b, down).fired)
    }

    @Test fun releasingAButtonByHandForgetsIt() {
        val d = LauncherHotkeyDetector()
        d.onKey(b, down)
        d.release(b)
        assertEquals(LauncherHotkeyDetector.Result(), d.onKey(select, down))
    }
}
