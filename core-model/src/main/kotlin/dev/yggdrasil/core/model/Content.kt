package dev.yggdrasil.core.model

data class AppInfo(
    val id: String,
    val name: String,
    val sizeMb: Int,
    val system: Boolean,
    val hue: Float,
    /** Hidden apps stay out of the Apps list until "Show hidden apps" is on. */
    val hidden: Boolean = false,
)

data class Trophy(
    val id: String,
    val title: String,
    val points: Int,
    val unlocked: Boolean,
    val dateText: String?,
    val description: String = "",
)

/** A launcher achievement with how far along it is. [unlockedAt] is 0 while it is locked. */
data class LauncherAchievement(
    val id: String,
    val title: String,
    val description: String,
    val current: Int,
    val target: Int,
    val unlockedAt: Long,
) {
    val unlocked get() = unlockedAt > 0
}

/** What the Home achievements widget shows. [connected] is false until RetroAchievements keys are set. */
data class AchievementSummary(
    val connected: Boolean,
    val title: String,
    val game: String,
    val whenText: String,
    val earned: Int,
    val total: Int,
    val points: Int,
)

data class GameTrophies(val gameId: String, val trophies: List<Trophy>) {
    val unlocked: Int get() = trophies.count { it.unlocked }
}

enum class EmulatorStatus { Installed, Available }

data class Emulator(
    val id: String,
    val name: String,
    val version: String,
    val status: EmulatorStatus,
    val sizeMb: Int,
    val defaultFor: List<String>,
    /** The emulator's Android package, so the profile screen can open the app itself. Empty for the sample data. */
    val packageName: String = "",
    /** True for an emulator the owner added themselves; its profile screen offers Remove. */
    val custom: Boolean = false,
)

data class HealthIssue(val id: String, val title: String, val detail: String, val fixed: Boolean = false)

data class Setting(
    val id: String,
    val title: String,
    val kind: SettingKind,
    val value: String = "",
    val options: List<String> = emptyList(),
)

enum class SettingKind { Toggle, Cycle, Action }

data class SettingsCategory(val id: String, val title: String, val summary: String, val rows: List<Setting>)

data class Collection(val id: String, val name: String, val gameIds: List<String>, val sort: String = "Manual")

/** Everything the X-menu screens show besides games. Mutated only through the repository. */
data class ContentState(
    val apps: List<AppInfo>,
    val showSystemApps: Boolean = false,
    val trophies: List<GameTrophies>,
    val emulators: List<Emulator>,
    val health: List<HealthIssue>,
    val settings: List<SettingsCategory>,
    val collections: List<Collection> = emptyList(),
    /** System ids in home order. Null means the default order. Removed tiles are simply absent. */
    val homeOrder: List<String>? = null,
    /** The home grid: tiles and widgets with their footprints. Null means the default layout built from [homeOrder] or the systems. */
    val homeLayout: List<HomeItem>? = null,
    /** The five quick slots under the grid. Null means [Hotbar.default]. */
    val hotbar: List<HotbarSlot>? = null,
    /** The view and filter each platform last used in its popup, by [PlatformPrefs] key. */
    val platformPrefs: Map<String, Int> = emptyMap(),
    /** The Home zoom step, an index into [HomeZoom.steps]. The layout stays the one set in Edit home; zoom only reflows it. */
    val homeZoom: Int = HomeZoom.DEFAULT,
    /** The apps in the Tools popup beside the hotbar, as package names in the order shown. */
    val toolApps: List<String> = emptyList(),
)

/** One line in the Options menu. */
data class OptionItem(val label: String, val danger: Boolean = false, val onSelect: () -> Unit)

/** The Options menu (Y) for whatever is focused. [context] is one of Game, In a collection, System, App, Home tile, Save. */
data class OptionsMenu(val context: String, val title: String, val items: List<OptionItem>)

/**
 * What the theme editor changes on top of the chosen theme. Persisted by the app, resolved to tokens in core-design.
 * An empty value (or "Theme" for the two colour choices) means the theme's own setting,
 * so a theme file keeps working until you override it.
 */
data class ThemeSettings(
    val preset: String = "Yggdrasil",
    val accent: String = "Theme",
    val background: String = "Theme",
    val corners: String = "",
    val titleFont: String = "",
    val textSize: String = "",
    val tileStyle: String = "",
    val motion: String = "",
    val focusStyle: String = "",
    val tileGap: String = "",
    val borderWidth: String = "",
    val shadow: String = "",
    val iconShape: String = "",
    /** Exact colours set in the picker, as role key to #RRGGBB (see [ColourRoles]). They sit on top of every other colour choice. */
    val colours: Map<String, String> = emptyMap(),
    /** A picture chosen in the editor: "app:" and a file name, "none" to hide the theme's own, or empty to use the theme's. */
    val homeImage: String = "",
    val topImage: String = "",
    /** How dim (0 to 90 percent) and blurred (0 to 20) the pictures are, or -1 to use the theme's. */
    val imageDim: Int = -1,
    val imageBlur: Int = -1,
    /** Sounds chosen in the editor: sound name to "app:" and a file name. One not listed uses the theme's own, or the built-in one. */
    val sounds: Map<String, String> = emptyMap(),
) {
    /** True when nothing is overridden, so the chosen theme is shown exactly as its file says. */
    val untouched: Boolean get() = copy(preset = "") == ThemeSettings(preset = "")

    companion object {
        val Presets = listOf("Yggdrasil", "Console Light", "Amber CRT")
        val Accents = listOf("Theme", "Gold", "Teal", "Rose", "Violet", "Orange", "Blue", "Green", "Red")
        val Backgrounds = listOf("Theme", "Midnight", "Ink", "Plum", "Forest")
        val Corners = listOf("Sharp", "Soft", "Round")
        val TitleFonts =
            listOf("Bebas Neue", "Inter", "Serif", "Mono", "Pixel", "Orbitron", "Oswald", "Playfair") +
                listOf("Silkscreen", "Terminal", "Bungee", "Audiowide")
        val FocusStyles = listOf("Ring", "Glow", "Underline", "Fill")
        val TileGaps = listOf("Tight", "Normal", "Roomy")
        val Borders = listOf("Thin", "Normal", "Thick")
        val Shadows = listOf("None", "Soft", "Deep")
        val IconShapes = listOf("Original", "Rounded", "Round")

        /** The colours the picker can set: the key a theme file uses, and the name the editor shows. */
        val ColourRoles =
            listOf(
                "accent" to "Accent",
                "focus" to "Focus",
                "ground" to "Background",
                "surface" to "Surface",
                "tile" to "Tiles",
                "popup" to "Popups",
                "hotbar" to "Hotbar",
                "backdrop" to "Top screen backdrop",
                "text" to "Text",
                "success" to "Success",
                "warning" to "Warning",
                "danger" to "Danger",
            )
        val TextSizes = listOf("Small", "Normal", "Large")
        val TileStyles = listOf("Filled", "Outline")
        val Motions = listOf("Full", "Subtle", "Off")
    }
}

/** A newer version of an installed emulator or tool. [id] is the profile id, or `tool.` and the tool id. */
data class AppUpdate(val id: String, val name: String, val tag: String, val sizeMb: Int)

/** A note on a row: [ready] is true when an update can be installed from Yggdrasil, false for a hint such as "Check Play Store". */
data class UpdateMark(val text: String, val ready: Boolean)
