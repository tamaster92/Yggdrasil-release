package dev.yggdrasil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {
    @Test fun backOnHomeDoesNothing() {
        val s = ShellState().reduce(ShellEvent.Back)
        assertEquals(Route.Home, s.current)
        assertFalse(s.canGoBack)
    }

    @Test fun backOnALoneScreenGoesHome() {
        val s = ShellState().reduce(ShellEvent.Reset(Route("apps"))).reduce(ShellEvent.Back)
        assertEquals(Route.Home, s.current)
        assertFalse(s.canGoBack)
    }

    @Test fun navigateThenBackReturnsOneLevel() {
        val s =
            ShellState()
                .reduce(ShellEvent.Navigate(Route.system("ps2")))
                .reduce(ShellEvent.Navigate(Route.game("g-1")))
        assertEquals(3, s.stack.size)
        assertEquals(Route.system("ps2"), s.reduce(ShellEvent.Back).current)
    }

    @Test fun navigatingToTheCurrentRouteDoesNotStack() {
        val s = ShellState().reduce(ShellEvent.Navigate(Route.XMenu)).reduce(ShellEvent.Navigate(Route.XMenu))
        assertEquals(2, s.stack.size)
    }

    @Test fun navigationClearsFocusAndKeepsMemory() {
        val s =
            ShellState()
                .reduce(ShellEvent.Remember("home", 4))
                .reduce(ShellEvent.Focus(FocusedItem.System("ps2")))
                .reduce(ShellEvent.Navigate(Route.system("ps2")))
        assertEquals(null, s.focus)
        assertEquals(4, s.memory["home"])
    }

    @Test fun swapToggles() {
        assertTrue(ShellState().reduce(ShellEvent.Swap).swapped)
        assertFalse(ShellState().reduce(ShellEvent.Swap).reduce(ShellEvent.Swap).swapped)
    }

    @Test fun routeParts() {
        assertEquals("system", Route.system("ps2").root)
        assertEquals("ps2", Route.system("ps2").arg)
        assertEquals("", Route.Home.arg)
    }

    @Test fun popToDropsEverythingAfterThatScreen() {
        val state =
            ShellState().reduce(ShellEvent.Navigate(Route("edithome"))).reduce(ShellEvent.Navigate(Route("edithome/add/auto")))
                .reduce(ShellEvent.Navigate(Route("edithome/add/auto/folder")))
        val out = state.reduce(ShellEvent.PopTo("edithome"))
        assertEquals(listOf(Route.Home, Route("edithome")), out.stack)
        assertEquals(state, state.reduce(ShellEvent.PopTo("nowhere")))
    }
}
