package dev.yggdrasil.app

import dev.yggdrasil.core.model.Setting
import dev.yggdrasil.core.model.SettingKind
import dev.yggdrasil.core.model.SettingsCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class RaMappingTest {
    private val fake =
        listOf(
            SettingsCategory("display", "Display", "", listOf(Setting("d1", "Brightness", SettingKind.Cycle, "high"))),
            SettingsCategory(
                "accounts",
                "Accounts",
                "fake",
                listOf(
                    Setting("a1", "RetroAchievements", SettingKind.Toggle, "on"),
                    Setting("a2", "Hardcore mode", SettingKind.Toggle, "off"),
                    Setting("a4", "Show trophy toasts", SettingKind.Toggle, "off"),
                    Setting("a5", "Sign out of RetroAchievements", SettingKind.Action),
                ),
            ),
        )

    @Test
    fun accountsPageKeepsOnlyRowsThatDoSomething() {
        val rows = RaMapping.realAccountSettings(fake, raReady = false).first { it.id == "accounts" }.rows
        assertEquals(
            listOf(
                "RetroAchievements keys (missing)",
                "Scraper accounts",
                "Show achievement toasts",
                "Count hardcore unlocks only",
                "Sign out of RetroAchievements",
            ),
            rows.map { it.title },
        )
    }

    @Test
    fun theToastSwitchKeepsTheSavedValueAndOtherPagesAreUntouched() {
        val out = RaMapping.realAccountSettings(fake, raReady = true)
        assertEquals("off", out.first { it.id == "accounts" }.rows.first { it.id == "a4" }.value)
        assertEquals("off", out.first { it.id == "accounts" }.rows.first { it.id == "a2" }.value)
        assertEquals("RetroAchievements keys (set)", out.first { it.id == "accounts" }.rows.first().title)
        assertEquals(fake.first(), out.first())
    }

    @Test
    fun anAccountsPageWithoutTheSwitchStillGetsOneOn() {
        val bare = listOf(SettingsCategory("accounts", "Accounts", "", emptyList()))
        assertEquals("on", RaMapping.realAccountSettings(bare, true).first().rows.first { it.id == "a4" }.value)
    }
}
