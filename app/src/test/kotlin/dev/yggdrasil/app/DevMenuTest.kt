package dev.yggdrasil.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevMenuTest {
    @Test
    fun aPublicBuildRefusesTheDeveloperScreens() {
        assertFalse(DevMenu.allowsRoute("debugmenu", enabled = false))
        assertFalse(DevMenu.allowsRoute("debug", enabled = false))
        assertFalse(DevMenu.allowsRoute("debug/keys", enabled = false))
    }

    @Test
    fun aPublicBuildKeepsEveryOrdinaryScreen() {
        listOf("home", "settings/about", "licenses/gpl-3.0", "feedback", "overlay/g1").forEach {
            assertTrue(it, DevMenu.allowsRoute(it, enabled = false))
        }
    }

    @Test
    fun aDevelopmentBuildOpensEverything() {
        assertTrue(DevMenu.allowsRoute("debugmenu", enabled = true))
        assertTrue(DevMenu.allowsJump("settings/about", enabled = true))
    }

    @Test
    fun anotherAppCanOnlyAskForTheOverlayInAPublicBuild() {
        assertTrue(DevMenu.allowsJump("overlay/g1", enabled = false))
        assertFalse(DevMenu.allowsJump("debugmenu", enabled = false))
        assertFalse(DevMenu.allowsJump("scrapers", enabled = false))
        assertFalse(DevMenu.allowsJump("settings/about", enabled = false))
    }
}
