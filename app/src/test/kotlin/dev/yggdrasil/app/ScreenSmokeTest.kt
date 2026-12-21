@file:Suppress("MagicNumber")

package dev.yggdrasil.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.yggdrasil.core.data.FakeContentRepository
import dev.yggdrasil.core.data.FakeLibraryRepository
import dev.yggdrasil.core.data.playtime.PlaytimeStats
import dev.yggdrasil.core.design.ThemeCatalogue
import dev.yggdrasil.core.design.ThemeProblem
import dev.yggdrasil.core.design.ThemeResolver
import dev.yggdrasil.core.design.WidgetParse
import dev.yggdrasil.core.design.WidgetParser
import dev.yggdrasil.core.design.YggEmptyPage
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.AchievementSummary
import dev.yggdrasil.core.model.DeviceStats
import dev.yggdrasil.core.model.GameFilter
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.NowPlaying
import dev.yggdrasil.core.model.SessionRow
import dev.yggdrasil.core.model.SetupFolders
import dev.yggdrasil.core.model.SetupPermission
import dev.yggdrasil.core.model.SetupWork
import dev.yggdrasil.core.model.ShizukuStage
import dev.yggdrasil.core.model.ThemeSettings
import dev.yggdrasil.core.model.TransferFile
import dev.yggdrasil.core.model.TransferState
import dev.yggdrasil.core.model.WidgetCatalogue
import dev.yggdrasil.core.model.WidgetData
import dev.yggdrasil.core.model.WidgetSize
import dev.yggdrasil.featureapps.AppsScreen
import dev.yggdrasil.featurecompanion.ComboRecording
import dev.yggdrasil.featurecompanion.CompanionReal
import dev.yggdrasil.featurecompanion.CompanionScreen
import dev.yggdrasil.featurecompanion.GuideEntry
import dev.yggdrasil.featurecompanion.GuideReader
import dev.yggdrasil.featurecompanion.GuideType
import dev.yggdrasil.featurecompanion.KeyChoices
import dev.yggdrasil.featurecompanion.RecorderState
import dev.yggdrasil.featurecompanion.ShortcutRow
import dev.yggdrasil.featurecompanion.WidgetReading
import dev.yggdrasil.featureedithome.EditHomeScreen
import dev.yggdrasil.featureedithome.WidgetSettingsScreen
import dev.yggdrasil.featureemulators.EmulatorProfileScreen
import dev.yggdrasil.featureemulators.EmulatorsScreen
import dev.yggdrasil.featurehome.GameActions
import dev.yggdrasil.featurehome.GameScreen
import dev.yggdrasil.featurehome.HomeActions
import dev.yggdrasil.featurehome.HomeScreen
import dev.yggdrasil.featurehome.HomeWidgetView
import dev.yggdrasil.featurehome.SystemActions
import dev.yggdrasil.featurehome.SystemScreen
import dev.yggdrasil.featurehome.XMenuScreen
import dev.yggdrasil.featurelaunch.LaunchError
import dev.yggdrasil.featurelaunch.LaunchScreen
import dev.yggdrasil.featurelibrary.HealthScreen
import dev.yggdrasil.featureoverlay.DeviceActions
import dev.yggdrasil.featureoverlay.DeviceState
import dev.yggdrasil.featureoverlay.OverlayScreen
import dev.yggdrasil.featureplaytime.PlaytimeScreen
import dev.yggdrasil.featuresearch.SearchScreen
import dev.yggdrasil.featuresettings.HotkeyScreen
import dev.yggdrasil.featuresettings.SettingsScreen
import dev.yggdrasil.featuresetup.SetupActions
import dev.yggdrasil.featuresetup.SetupScreen
import dev.yggdrasil.featuresetup.SetupState
import dev.yggdrasil.featuretheme.ThemeActions
import dev.yggdrasil.featuretheme.ThemeScreen
import dev.yggdrasil.featuretransfer.TransferScreen
import dev.yggdrasil.featuretrophies.TrophiesScreen
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders each screen with fake data at the Thor's bottom-screen size (1240x1080) and checks its key text is present
 * (Robolectric cannot capture images reliably here, so screenshots stay manual on the device.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1240dp-h1080dp-mdpi")
class ScreenSmokeTest {
    @get:Rule
    val rule = createComposeRule()

    private val library = FakeLibraryRepository()
    private val content = FakeContentRepository().state.value
    private val game = library.game("g-ashen-meridian")!!

    private fun show(body: @Composable () -> Unit) {
        rule.setContent {
            val theme = ThemeSettings()
            YggTheme(ThemeResolver.colors(theme), ThemeResolver.shapes(theme)) { body() }
        }
        rule.waitForIdle()
    }

    private val noThemeActions = ThemeActions({}, { _, _ -> "" }, { _, _ -> "" }, { emptyList() }, { "" }, { "" })

    private fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).onFirst().assertExists()

    @Test
    fun home() {
        val items = HomeGrid.defaultLayout(library.systems.map { it.id })
        show {
            HomeScreen(
                items,
                library.systems,
                WidgetData(continueGame = library.continuePlaying()),
                dev.yggdrasil.core.model.Hotbar.default,
                0,
                HomeActions(onOpenSystem = {}, onOpenWidget = {}, onFocus = { _, _ -> }),
            )
        }
        seen("Resume")
    }

    @Test
    fun system() {
        val system = library.systems.first { !it.isAllGames }
        show {
            SystemScreen(system, library.gamesFor(system.id), GameFilter.entries.first(), 0, SystemActions({}, {}, {}, {}))
        }
        seen(system.name)
    }

    @Test
    fun gamePage() {
        show { GameScreen(game, 0, GameActions({}, {}, {}, {})) }
        seen(game.title)
    }

    @Test
    fun xMenu() {
        show { XMenuScreen(0, {}, {}) }
        seen("Apps")
        seen("Edit home")
    }

    @Test
    fun apps() {
        show { AppsScreen(content.apps.filter { !it.system }, false, {}, {}, {}) }
        seen("Show system apps")
    }

    @Test
    fun hiddenAppsStayOutOfTheListUntilShown() {
        val list = content.apps.filter { !it.system }
        val hidden = list.first().copy(hidden = true)
        val apps = listOf(hidden) + list.drop(1)
        show { AppsScreen(apps, false, {}, {}, {}) }
        seen("Show hidden apps")
        rule.onAllNodesWithText(hidden.name).assertCountEquals(0)
    }

    @Test
    fun hiddenAppsAppearWhenShown() {
        val list = content.apps.filter { !it.system }
        val hidden = list.first().copy(hidden = true)
        show { AppsScreen(listOf(hidden) + list.drop(1), false, {}, {}, {}, showHidden = true) }
        seen("Hidden apps shown")
        seen(hidden.name)
    }

    @Test
    fun trophies() {
        show { TrophiesScreen(content.trophies, { library.game(it)?.title ?: it }, 0, {}, {}, {}, {}) }
        seen("Playtime stats")
    }

    @Test
    fun trophiesShowLauncherAchievementsWithProgress() {
        val list =
            listOf(
                dev.yggdrasil.core.model.LauncherAchievement("a", "First launch", "Start a game", 1, 1, 1_700_000_000_000),
                dev.yggdrasil.core.model.LauncherAchievement("b", "Ten games played", "Play ten games", 4, 10, 0),
            )
        show { TrophiesScreen(emptyList(), { it }, 1, {}, {}, {}, {}, launcher = list) }
        seen("First launch")
        seen("Play ten games · 4 / 10")
        seen("Locked")
    }

    @Test
    fun trophiesExplainAnEmptyRetroAchievementsList() {
        show { TrophiesScreen(emptyList(), { it }, 0, {}, {}, {}, {}, emptyHint = "Add your keys first") }
        seen("No achievements yet")
        seen("Add your keys first")
    }

    @Test
    fun settings() {
        show { SettingsScreen(content.settings, {}) }
        seen(content.settings.first().title)
    }

    @Test
    fun emulators() {
        show { EmulatorsScreen(content.emulators, {}, {}) }
        seen(content.emulators.first().name)
    }

    @Test
    fun emulatorProfileOpensTheEmulatorFromTheGeneralTab() {
        var opened = 0
        show { EmulatorProfileScreen("Azahar RF", { opened++ }, {}, {}, {}) }
        seen("Open Azahar RF")
        rule.onNodeWithText("Open Azahar RF").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun health() {
        show { HealthScreen(content.health, {}, {}, {}) }
        seen("Fix all")
    }

    @Test
    fun search() {
        show { SearchScreen("ash", library.games.value.filter { "ash" in it.title.lowercase() }, {}, {}, {}) }
        seen("matches")
    }

    @Test
    fun editHome() {
        val items = HomeGrid.defaultLayout(library.systems.map { it.id })
        show {
            EditHomeScreen(
                items,
                library.systems,
                WidgetData(),
                dev.yggdrasil.core.model.Hotbar.default,
                onMove = { _, _ -> },
                onFocus = {},
                onAdd = {},
                onAddAt = { _, _ -> },
                onSlot = {},
            )
        }
        seen("Add to home")
    }

    @Test
    fun widgetSettings() {
        val clock = WidgetCatalogue.def(WidgetCatalogue.CLOCK)!!
        show { WidgetSettingsScreen("Clock", clock, mapOf("hours" to "24 hour"), { _, _ -> }, null, {}) }
        seen("24 hour")
    }

    @Test
    fun nowPlayingSettingsShowTheAccessRow() {
        val playing = WidgetCatalogue.def(WidgetCatalogue.NOW_PLAYING)!!
        show { WidgetSettingsScreen("Now playing", playing, emptyMap(), { _, _ -> }, false, {}) }
        seen("Notification access")
    }

    private val widgetData
        get() =
            WidgetData(
                nowMillis = 1_700_000_000_000L,
                batteryPercent = 80,
                charging = true,
                continueGame = library.continuePlaying(),
                recent = library.games.value.take(3),
                weekMinutes = 372,
                monthMinutes = 1500,
                allMinutes = 9000,
                randomGames = WidgetSize.entries.associate { "w:random:${it.name}" to library.games.value.first() },
                device = DeviceStats("40.0 °C", "0 rpm", "10.0 GB free"),
                nowPlaying = NowPlaying("Aurora", "Someone", "Music", true),
                nowPlayingAllowed = true,
            )

    @Test
    fun everyWidgetDrawsAtEverySize() {
        show {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WidgetCatalogue.builtIn.forEach { def ->
                    def.sizes.forEach { size ->
                        HomeWidgetView(
                            HomeItem("w:${def.ref}:${size.name}", HomeItemKind.Widget, def.ref, size, 0, 0),
                            widgetData,
                            Modifier,
                        ) {}
                    }
                }
            }
        }
        listOf("6h 12m", "80%", "Aurora", "40.0", "CONTINUE", "BATTERY", "THIS WEEK", "RANDOM").forEach(::seen)
    }

    @Test
    fun themeWidgetDrawsItsTreeFromLiveData() {
        val json =
            """{"name":"Card","sizes":["2x1"],"root":{"type":"column","padding":8,"background":"surface","children":[
            {"type":"text","text":"Battery {battery}","style":"heading"},
            {"type":"row","gap":4,"children":[{"type":"icon","name":"trophy","size":16},
              {"type":"text","text":"{ra.progress} unlocked","weight":1}]},
            {"type":"progress","value":"battery.percent"}]}}"""
        val widget = (WidgetParser.parse("neon", "card", json) as WidgetParse.Ok).widget
        val item = HomeItem("widget:${widget.ref}:1", HomeItemKind.Widget, widget.ref, WidgetSize.Wide, 0, 0)
        show {
            HomeWidgetView(
                item,
                widgetData.copy(
                    themeWidgets = mapOf(widget.ref to widget),
                    achievements = AchievementSummary(true, "First", "Game", "today", 3, 9, 20),
                ),
                Modifier,
            ) {}
        }
        seen("Battery 80%")
        seen("3 / 9 unlocked")
    }

    @Test
    fun aThemeWidgetWhoseFolderIsGoneSaysSo() {
        val item = HomeItem("widget:tw.gone.card:1", HomeItemKind.Widget, "tw.gone.card", WidgetSize.Wide, 0, 0)
        show { HomeWidgetView(item, WidgetData(), Modifier) {} }
        seen("Widget not found")
    }

    @Test
    fun randomWidgetSaysWhenNothingMatches() {
        val item = HomeItem("w:r", HomeItemKind.Widget, WidgetCatalogue.RANDOM, WidgetSize.Wide, 0, 0)
        show { HomeWidgetView(item, WidgetData(), Modifier) {} }
        seen("No game matches")
    }

    @Test
    fun optionsChangeWhatWidgetsShow() {
        val clock =
            HomeItem(
                "w:c",
                HomeItemKind.Widget,
                WidgetCatalogue.CLOCK,
                WidgetSize.Wide,
                0,
                0,
                mapOf("hours" to "24 hour", "date" to "Hidden"),
            )
        val play = HomeItem("w:p", HomeItemKind.Widget, WidgetCatalogue.PLAYTIME, WidgetSize.Wide, 0, 0, mapOf("period" to "All time"))
        val device =
            HomeItem(
                "w:d",
                HomeItemKind.Widget,
                WidgetCatalogue.DEVICE,
                WidgetSize.Wide,
                0,
                0,
                mapOf("cpu" to "Hidden", "storage" to "Hidden"),
            )
        show {
            Column {
                HomeWidgetView(clock, widgetData, Modifier) {}
                HomeWidgetView(play, widgetData, Modifier) {}
                HomeWidgetView(device, widgetData, Modifier) {}
            }
        }
        seen("ALL TIME")
        seen("150h 00m")
        rule.onAllNodesWithText("Thu", substring = true).assertCountEquals(0)
        rule.onAllNodesWithText("CPU", substring = true).assertCountEquals(0)
        seen("Fan")
    }

    @Test
    fun nowPlayingExplainsWhatItNeeds() {
        val item = HomeItem("w:np", HomeItemKind.Widget, WidgetCatalogue.NOW_PLAYING, WidgetSize.Wide, 0, 0)
        show { HomeWidgetView(item, widgetData.copy(nowPlayingAllowed = false), Modifier) {} }
        seen("Needs notification access")
    }

    @Test
    fun nowPlayingSaysWhenNothingPlays() {
        val item = HomeItem("w:np", HomeItemKind.Widget, WidgetCatalogue.NOW_PLAYING, WidgetSize.Wide, 0, 0)
        show { HomeWidgetView(item, widgetData.copy(nowPlaying = null), Modifier) {} }
        seen("Nothing is playing")
    }

    @Test
    fun launchErrors() {
        show { LaunchScreen("Ashen Meridian", "NetherSX2", LaunchError.BiosMissing, {}, {}, {}, {}) }
        seen("BIOS")
    }

    @Test
    fun companion() {
        show { CompanionScreen("Tidebreaker", {}) }
        seen("Guides")
    }

    @Test
    fun overlay() {
        show { OverlayScreen("Ashen Meridian", {}, {}, {}, {}, {}) }
        seen("Quit game")
    }

    @Test
    fun realOverlayShowsOnlyWhatIsBuilt() {
        show { OverlayScreen("Ashen Meridian", {}, {}, {}, {}, {}, real = true) }
        seen("Resume game")
        seen("Screenshot")
        seen("Quit game")
    }

    private val noReader =
        object : GuideReader {
            override fun pageCount(guide: GuideEntry) = 1

            override fun page(guide: GuideEntry, index: Int, widthPx: Int): ImageBitmap? = null

            override fun text(guide: GuideEntry) = "Wait for the lights."
        }

    private fun companion(guides: List<GuideEntry>, reading: GuideEntry? = null) =
        CompanionReal(
            guides = guides,
            reader = noReader,
            widgets = { listOf(WidgetReading("Time", "", "14:58"), WidgetReading("Battery", "", "100%")) },
            guideFolder = "/sdcard/Yggdrasil/guides",
            reading = reading,
            onOpenGuide = {},
        )

    @Test
    fun shortcutsTabListsThemAndTheirPageHasTestChangeRemove() {
        val removed = mutableListOf<Int>()
        val tested = mutableListOf<Int>()
        show {
            CompanionScreen(
                "Burnout",
                {},
                real =
                    companion(emptyList()).copy(
                        shortcuts = listOf(ShortcutRow("Select + RB", "F5"), ShortcutRow("Select + LB", "F7")),
                        onRemoveShortcut = { removed += it },
                        onTestShortcut = { tested += it },
                    ),
            )
        }
        rule.onNodeWithText("Shortcuts").performClick()
        seen("Select + RB")
        seen("Presses F7")
        seen("Add a shortcut")
        rule.onNodeWithText("Select + LB").performClick()
        seen("Select + LB presses F7")
        rule.onNodeWithText("Test").performClick()
        assertEquals(listOf(1), tested)
        rule.onNodeWithText("Remove shortcut").performClick()
        assertEquals(listOf(1), removed)
    }

    @Test
    fun shortcutsTabWarnsWhenTheServiceIsOff() {
        show { CompanionScreen("Burnout", {}, real = companion(emptyList()).copy(serviceOn = false)) }
        rule.onNodeWithText("Shortcuts").performClick()
        seen("Shortcuts need the Yggdrasil accessibility service")
    }

    @Test
    fun aRecordedComboLeadsToTheKeyListAndAddsTheShortcut() {
        val added = mutableListOf<Pair<Set<Int>, String>>()
        val recorder =
            object : ComboRecording {
                override val state = MutableStateFlow(RecorderState())

                override fun start(onDone: (Set<Int>) -> Unit) = onDone(setOf(109, 103))

                override fun cancel() = Unit
            }
        show {
            CompanionScreen(
                "Burnout",
                {},
                real =
                    companion(emptyList()).copy(
                        recorder = recorder,
                        comboLabel = { "Select + RB" },
                        onAddShortcut = { keys, choice -> added += keys to choice.name },
                    ),
            )
        }
        rule.onNodeWithText("Shortcuts").performClick()
        rule.onNodeWithText("Add a shortcut").performClick()
        seen("Which key should Select + RB press?")
        rule.onNodeWithText("F5").performClick()
        assertEquals(listOf(setOf(109, 103) to "F5"), added)
    }

    @Test
    fun keyChoicesStartWithTheFKeysAndKnowTheirNames() {
        assertEquals("F1", KeyChoices.All.first().name)
        assertEquals(131, KeyChoices.All.first().keyCode)
        assertEquals("F5", KeyChoices.nameOf(135))
        assertEquals("A", KeyChoices.nameOf(29))
        assertEquals("Z", KeyChoices.nameOf(54))
        assertEquals("key 9999", KeyChoices.nameOf(9999))
    }

    @Test
    fun realCompanionListsTheGuidesAndTheButtons() {
        show { CompanionScreen("Burnout", {}, real = companion(listOf(GuideEntry("/g/walk.pdf", "Walkthrough", GuideType.Pdf)))) }
        rule.onNodeWithText("Guides").performClick()
        seen("Web")
        rule.onNodeWithText("My files (1)").performClick()
        seen("Walkthrough")
        seen("Pdf")
        rule.onNodeWithText("Widgets").performClick()
        seen("14:58")
        seen("Battery")
    }

    @Test
    fun realCompanionShowsTheManualOnItsOwnTab() {
        val manual = GuideEntry("/m/manual.pdf", "Game manual", GuideType.Pdf)
        show { CompanionScreen("Burnout", {}, real = companion(emptyList()).copy(manual = manual)) }
        rule.onNodeWithText("Manual").performClick()
        seen("Game manual")
        seen("Pdf")
    }

    @Test
    fun realCompanionManualTabSaysWhenThereIsNone() {
        show { CompanionScreen("Burnout", {}, real = companion(emptyList()).copy(status = "No manual found for this game")) }
        rule.onNodeWithText("Manual").performClick()
        seen("No manual found for this game")
    }

    @Test
    fun realCompanionWithoutGuidesSaysWhereToPutThem() {
        show { CompanionScreen("Burnout", {}, real = companion(emptyList())) }
        rule.onNodeWithText("Guides").performClick()
        rule.onNodeWithText("My files (0)").performClick()
        seen("No guides for this game yet")
        seen("/sdcard/Yggdrasil/guides")
    }

    @Test
    fun realCompanionShowsAnOpenTextGuide() {
        show { CompanionScreen("Burnout", {}, real = companion(emptyList(), GuideEntry("/g/n.txt", "Notes", GuideType.Text))) }
        seen("Wait for the lights.")
    }

    @Test
    fun realOverlayDeviceTabShowsTheReadings() {
        val state = DeviceState(34, null, 45, true, 20, "100% · 28.0 °C · charging", "4500 rpm", "30 fps", "41.0 °C", "38.0 °C")
        show { OverlayScreen("Ashen Meridian", {}, {}, {}, {}, {}, real = true, device = DeviceActions(state, {}, {}, {}, {})) }
        rule.onNodeWithText("Device").performClick()
        seen("Top screen brightness")
        seen("◀  34%  ▶")
        seen("◀  45%  ▶")
        seen("◀  20%  ▶")
        seen("100% · 28.0 °C · charging")
    }

    @Test
    fun realOverlayDeviceTabSaysWhyTopBrightnessIsBlocked() {
        val state =
            DeviceState(
                34,
                "Needs the Change system settings permission",
                34,
                false,
                20,
                "100%",
                "Not readable",
                "Not available",
                "Not readable",
                "Not readable",
            )
        show { OverlayScreen("Ashen Meridian", {}, {}, {}, {}, {}, real = true, device = DeviceActions(state, {}, {}, {}, {})) }
        rule.onNodeWithText("Device").performClick()
        seen("Needs the Change system settings permission")
        seen("Allow")
        seen("◀  System  ▶")
    }

    @Test
    fun realOverlayPerformanceTabShowsTheFanReading() {
        val state = DeviceState(34, null, 34, false, 20, "100%", "4500 rpm", "30 fps", "41.0 °C", "38.0 °C")
        show { OverlayScreen("Ashen Meridian", {}, {}, {}, {}, {}, real = true, device = DeviceActions(state, {}, {}, {}, {})) }
        rule.onNodeWithText("Performance").performClick()
        seen("Frame rate")
        seen("30 fps")
        seen("CPU temperature")
        seen("41.0 °C")
        seen("GPU temperature")
        seen("Fan speed")
        seen("4500 rpm")
    }

    @Test
    fun hotkeyScreenShowsTheComboAndTheService() {
        show { HotkeyScreen("Select + Y", "Select + Y", false, "", "", false, {}, {}, {}) }
        seen("Overlay hotkey")
        seen("Select + Y")
        seen("Record a new combination")
        seen("Turn on")
    }

    @Test
    fun aLauncherHotkeyScreenHasNoAccessibilityRow() {
        show {
            HotkeyScreen(
                "LT", "LT", false, "", "", false, {}, {}, {},
                title = "Task switcher hotkey",
                opens = "Opens Task switcher",
                detail = "Android's recent apps",
                showService = false,
            )
        }
        seen("Task switcher hotkey")
        seen("Opens Task switcher")
        rule.onAllNodesWithText("Accessibility service", substring = true).assertCountEquals(0)
    }

    @Test
    fun hotkeyScreenShowsWhatIsHeldWhileListening() {
        show { HotkeyScreen("Select + Y", "Select + Y", true, "Start + A", "", true, {}, {}, {}) }
        seen("Listening")
        seen("Holding: Start + A. Let go to save.")
    }

    @Test
    fun setup() {
        val actions =
            SetupActions(
                {}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> },
                {}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, {}, { 0f },
            )
        val state =
            SetupState(
                listOf(SetupPermission("files", "Access to all files", "Needed", true, false)),
                ShizukuStage.Missing,
                null,
                true,
                emptyList(),
                emptyList(),
                false,
                SetupFolders(),
                emptyList(),
                0,
                0,
                SetupWork(),
            )
        show { SetupScreen(state, actions) }
        seen("Step 1 of 9: Welcome")
        seen("Next")
    }

    @Test
    fun theme() {
        show { ThemeScreen(ThemeSettings(), ThemeCatalogue.Fallback, {}, {}, noThemeActions) }
        seen("Save theme")
        seen("Yggdrasil")
    }

    @Test
    fun themeEditorTabsShowTheirChoices() {
        show { ThemeScreen(ThemeSettings(), ThemeCatalogue.Fallback, {}, {}, noThemeActions) }
        seen("Accent")
        seen("Background")
        rule.onNodeWithText("Type").performClick()
        seen("Title font")
        seen("Text size")
        rule.onNodeWithText("Shape").performClick()
        seen("Corners")
        seen("Tiles")
        seen("Motion")
        rule.onNodeWithText("Share").performClick()
        seen("Back up all themes")
        seen("Export")
        seen("Import")
    }

    @Test
    fun themeEditorOffersFilesToImport() {
        val actions = ThemeActions({}, { _, _ -> "" }, { _, _ -> "" }, { listOf("coral.yggtheme") }, { "" }, { "" })
        show { ThemeScreen(ThemeSettings(), ThemeCatalogue.Fallback, {}, {}, actions) }
        rule.onNodeWithText("Share").performClick()
        seen("1 file")
        rule.onNodeWithText("Import from Downloads").performClick()
        seen("coral.yggtheme")
    }

    @Test
    fun themeScreenShowsFolderProblems() {
        val catalogue = ThemeCatalogue(ThemeCatalogue.Fallback.themes, listOf(ThemeProblem("neon", "theme skipped: not valid JSON")))
        show { ThemeScreen(ThemeSettings(), catalogue, {}, {}, noThemeActions) }
        seen("1 note about theme files")
    }

    @Test
    fun transfer() {
        val files =
            listOf(TransferFile(1, "Game.sfc", "SNES", 50, 100, "uploading"), TransferFile(2, "Disc.iso", "PlayStation 2", 9, 9, "done"))
        show { TransferScreen(TransferState(true, "http://192.168.1.5:8080", "4821", files)) }
        seen("4821")
        seen("50%")
    }

    @Test
    fun transferWithoutWifiExplainsWhy() {
        show { TransferScreen(TransferState(message = "Connect the Thor to Wi-Fi first.")) }
        seen("Wi-Fi")
    }

    @Test
    fun playtime() {
        val now = System.currentTimeMillis()
        val ranges = PlaytimeStats.ranges(listOf(SessionRow("g1", now, 3600)), { "Tidebreaker" to "PlayStation 2" }, now)
        show { PlaytimeScreen(ranges) }
        seen("Week")
    }

    @Test
    fun emptyState() {
        show { YggEmptyPage("Achievements", "No achievements yet.") }
        seen("No achievements yet")
    }

    @Test
    fun largeLibraryStillBuilds() {
        val big = FakeLibraryRepository(FakeLibraryRepository.LARGE_SIZE)
        assert(big.games.value.size == FakeLibraryRepository.LARGE_SIZE)
        assert(big.games.value.map { it.id }.toSet().size == FakeLibraryRepository.LARGE_SIZE)
        show {
            val s = big.systems.first { !it.isAllGames }
            SystemScreen(s, big.gamesFor(s.id), GameFilter.entries.first(), 0, SystemActions({}, {}, {}, {}))
        }
    }
}
