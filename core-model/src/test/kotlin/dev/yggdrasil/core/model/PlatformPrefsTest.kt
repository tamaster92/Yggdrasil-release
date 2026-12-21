package dev.yggdrasil.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformPrefsTest {
    @Test
    fun anUnsetPlatformUsesTheGridAndAllGames() {
        assertEquals(PopupView.Grid, PlatformPrefs.view(emptyMap(), "switch"))
        assertEquals(GameFilter.All, PlatformPrefs.filter(emptyMap(), "switch"))
    }

    @Test
    fun eachPlatformKeepsItsOwnChoice() {
        val prefs =
            mapOf(PlatformPrefs.viewKey("switch") to PopupView.List.ordinal, PlatformPrefs.filterKey("ps2") to GameFilter.Unplayed.ordinal)
        assertEquals(PopupView.List, PlatformPrefs.view(prefs, "switch"))
        assertEquals(PopupView.Grid, PlatformPrefs.view(prefs, "ps2"))
        assertEquals(GameFilter.Unplayed, PlatformPrefs.filter(prefs, "ps2"))
        assertEquals(GameFilter.All, PlatformPrefs.filter(prefs, "switch"))
    }

    @Test
    fun aBadStoredNumberFallsBackToTheDefault() {
        val prefs = mapOf(PlatformPrefs.viewKey("n64") to 99, PlatformPrefs.filterKey("n64") to -1)
        assertEquals(PopupView.Grid, PlatformPrefs.view(prefs, "n64"))
        assertEquals(GameFilter.All, PlatformPrefs.filter(prefs, "n64"))
    }
}
