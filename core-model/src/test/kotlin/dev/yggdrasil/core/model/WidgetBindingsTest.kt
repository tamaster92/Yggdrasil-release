package dev.yggdrasil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

class WidgetBindingsTest {
    private val zone = ZoneId.of("UTC")
    private val at = 1_766_000_000_000L // 2025-12-17 19:33:20 UTC

    private val game =
        Game(
            "g1", "Chrono Trigger", "snes", "RPG", 1995, "", "", 4f, 125, 2, false, false, 3, 10,
            CoverPalette(0L, 0L, 0L, 0L, 0L, 0L, 0),
        )

    private fun data(
        batteryPercent: Int = 80,
        game: Game? = this.game,
        achievements: AchievementSummary? = AchievementSummary(true, "First blood", "Chrono Trigger", "today", 3, 10, 45),
    ) = WidgetData(
        nowMillis = at,
        batteryPercent = batteryPercent,
        charging = true,
        continueGame = game,
        recent = listOfNotNull(game, game?.copy(title = "Second")),
        achievements = achievements,
        weekMinutes = 45,
        monthMinutes = 200,
        allMinutes = 3000,
        device = DeviceStats("47.3 °C", "0 rpm", "39 GB free"),
        nowPlaying = NowPlaying("Song", "Artist", "Player", true),
    )

    private fun text(source: String, d: WidgetData = data()) = WidgetBindings.text(source, d, zone, Locale.US)

    @Test
    fun timeAndDateFollowTheClockAndZone() {
        assertEquals("19:33", text("time"))
        assertEquals("7:33 PM", text("time12"))
        assertEquals("Wed 17 Dec", text("date"))
        assertEquals("Wednesday 17 December", text("longdate"))
    }

    @Test
    fun batteryShowsADashWhenUnknown() {
        assertEquals("80%", text("battery"))
        assertEquals("—", text("battery", data(batteryPercent = -1)))
        assertEquals("Charging", text("battery.state"))
        assertEquals(0f, WidgetBindings.number("battery.percent", data(batteryPercent = -1)))
    }

    @Test
    fun gameAndAchievementValuesComeFromTheData() {
        assertEquals("Chrono Trigger", text("last.title"))
        assertEquals("SNES", text("last.system"))
        assertEquals("2h 05m", text("last.playtime"))
        assertEquals("Second", text("recent.2.title"))
        assertEquals("", text("recent.3.title"))
        assertEquals("3 / 10", text("ra.progress"))
        assertEquals("45", text("ra.points"))
        assertEquals(30f, WidgetBindings.number("ra.percent", data()))
    }

    @Test
    fun missingDataGivesEmptyTextNotACrash() {
        val empty = WidgetData()
        WidgetBindings.textSources.forEach { WidgetBindings.text(it, empty, zone, Locale.US) }
        assertEquals("", text("last.title", data(game = null)))
        assertEquals("", text("ra.progress", data(achievements = null)))
        assertEquals("", text("not.a.source"))
    }

    @Test
    fun playtimeAndDeviceAndNowPlaying() {
        assertEquals("45m", text("playtime.week"))
        assertEquals("3h 20m", text("playtime.month"))
        assertEquals(3000f, WidgetBindings.number("playtime.all.minutes", data()))
        assertEquals("47.3 °C", text("device.cpu"))
        assertEquals("Artist", text("nowplaying.artist"))
    }

    @Test
    fun expandFillsPlaceholdersAndLeavesTheRest() {
        assertEquals("19:33 · 80%", WidgetBindings.expand("{time} · {battery}", data(), zone, Locale.US))
        assertEquals("No {braces here", WidgetBindings.expand("No {braces here", data(), zone, Locale.US))
        assertEquals(listOf("time", "battery"), WidgetBindings.sourcesIn("{time} x {battery}"))
    }

    @Test
    fun numbersAcceptLiteralsAndRefuseUnknownNames() {
        assertEquals(42f, WidgetBindings.number("42", data()))
        assertNull(WidgetBindings.number("nope", data()))
    }

    @Test
    fun needsNameTheDataThatMustBePolled() {
        assertEquals(WidgetCatalogue.CLOCK, WidgetBindings.needs("time"))
        assertEquals(WidgetCatalogue.BATTERY, WidgetBindings.needs("battery.percent"))
        assertEquals(WidgetCatalogue.DEVICE, WidgetBindings.needs("device.fan"))
        assertEquals(WidgetCatalogue.PLAYTIME, WidgetBindings.needs("playtime.week"))
        assertNull(WidgetBindings.needs("last.title"))
    }

    @Test
    fun themeWidgetsJoinTheCatalogueAndCanBeResized() {
        val def = WidgetDef("tw.neon.card", "Card", "From Neon", listOf(WidgetSize.Wide, WidgetSize.Big))
        try {
            WidgetCatalogue.themeWidgets = listOf(def)
            assertTrue(WidgetCatalogue.available().contains(def))
            assertEquals(def, WidgetCatalogue.def("tw.neon.card"))
            assertTrue(WidgetCatalogue.isThemeWidget("tw.neon.card"))
            assertFalse(WidgetCatalogue.isThemeWidget("clock"))
            assertFalse(WidgetCatalogue.builtIn.contains(def))
        } finally {
            WidgetCatalogue.themeWidgets = emptyList()
        }
        assertNull(WidgetCatalogue.def("tw.neon.card"))
    }
}
