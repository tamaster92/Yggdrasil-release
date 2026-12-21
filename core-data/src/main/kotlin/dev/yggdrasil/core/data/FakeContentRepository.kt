@file:Suppress("MagicNumber", "LongMethod")

package dev.yggdrasil.core.data

import dev.yggdrasil.core.model.AppInfo
import dev.yggdrasil.core.model.ContentState
import dev.yggdrasil.core.model.Emulator
import dev.yggdrasil.core.model.EmulatorStatus
import dev.yggdrasil.core.model.GameTrophies
import dev.yggdrasil.core.model.HealthIssue
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeZoom
import dev.yggdrasil.core.model.HotbarSlot
import dev.yggdrasil.core.model.Setting
import dev.yggdrasil.core.model.SettingKind
import dev.yggdrasil.core.model.SettingsCategory
import dev.yggdrasil.core.model.Trophy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Invented content for M1. Resets on restart (settings persistence arrives with DataStore). */
@Suppress("TooManyFunctions")
class FakeContentRepository(private val persistence: ContentPersistence? = null) : ContentRepository {
    private val mutable = MutableStateFlow(restore(seed(), persistence?.load()))
    override val state: StateFlow<ContentState> = mutable

    override fun setShowSystemApps(show: Boolean) = edit { it.copy(showSystemApps = show) }

    override fun installEmulator(id: String) = setEmulatorStatus(id, EmulatorStatus.Installed)

    override fun setEmulatorStatus(id: String, status: EmulatorStatus) =
        edit { s -> s.copy(emulators = s.emulators.map { if (it.id == id) it.copy(status = status) else it }) }

    override fun resetAll() {
        persistence?.clear()
        mutable.value = seed()
    }

    override fun resetSettings() = edit { it.copy(settings = settings()) }

    override fun setHealthPresent(present: Boolean) =
        edit { s -> s.copy(health = s.health.map { it.copy(fixed = !present) }) }

    override fun setHomeLayout(items: List<HomeItem>) = edit { it.copy(homeLayout = items) }

    override fun setHotbar(slots: List<HotbarSlot>) = edit { it.copy(hotbar = slots) }

    override fun setHomeZoom(step: Int) = edit { it.copy(homeZoom = HomeZoom.clamp(step)) }

    override fun setToolApps(packages: List<String>) = edit { it.copy(toolApps = packages.distinct()) }

    override fun createCollection(name: String): String {
        val taken = state.value.collections.map { it.id }.toSet()
        val base = name.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "folder" }
        val id = generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base-$it" }.first { it !in taken }
        edit { it.copy(collections = it.collections + dev.yggdrasil.core.model.Collection(id, name, emptyList())) }
        return id
    }

    override fun setPlatformPref(key: String, value: Int) = edit { it.copy(platformPrefs = it.platformPrefs + (key to value)) }

    override fun moveInCollection(id: String, from: Int, to: Int) =
        edit { s ->
            s.copy(
                collections =
                    s.collections.map { c ->
                        if (c.id != id || from !in c.gameIds.indices || to !in c.gameIds.indices) {
                            c
                        } else {
                            c.copy(gameIds = c.gameIds.toMutableList().apply { add(to, removeAt(from)) }, sort = "Manual")
                        }
                    },
            )
        }

    override fun reorderCollection(id: String, gameIds: List<String>) =
        edit { s -> s.copy(collections = s.collections.map { if (it.id == id) it.copy(gameIds = gameIds) else it }) }

    override fun setCollectionSort(id: String, sort: String) =
        edit { s -> s.copy(collections = s.collections.map { if (it.id == id) it.copy(sort = sort) else it }) }

    override fun toggleInCollection(id: String, gameId: String) =
        edit { s ->
            s.copy(
                collections =
                    s.collections.map {
                        if (it.id != id) it else it.copy(gameIds = if (gameId in it.gameIds) it.gameIds - gameId else it.gameIds + gameId)
                    },
            )
        }

    override fun fixHealthIssue(id: String?) =
        edit { s -> s.copy(health = s.health.map { if (id == null || it.id == id) it.copy(fixed = true) else it }) }

    override fun updateSetting(categoryId: String, setting: Setting) =
        edit { s ->
            s.copy(
                settings =
                    s.settings.map { c ->
                        if (c.id == categoryId) c.copy(rows = c.rows.map { if (it.id == setting.id) setting else it }) else c
                    },
            )
        }

    /** Every change goes through here so it is saved straight away. */
    private fun edit(change: (ContentState) -> ContentState) {
        mutable.update(change)
        persistence?.save(snapshot(mutable.value, persistence.load().favourites))
    }

    private fun seed(): ContentState =
        ContentState(
            apps = apps(),
            trophies = trophies(),
            emulators = emulators(),
            health = health(),
            settings = settings(),
            collections = collections(),
        )

    private fun apps(): List<AppInfo> {
        val user =
            listOf(
                "Browser" to 214, "Maps" to 96, "Music" to 58, "Notes" to 12, "Photos" to 88, "Podcasts" to 41, "Reader" to 33,
                "Radio" to 27, "Weather" to 18, "Clock" to 6, "Calculator" to 4, "Files" to 22, "Torch" to 3, "Recorder" to 9,
                "Calendar" to 31, "Contacts" to 14, "Wallet" to 52, "Voice" to 19, "Stream Deck" to 64, "Remote Play" to 77,
            )
        val system =
            listOf(
                "Settings" to 20,
                "Package Installer" to 8,
                "Print Spooler" to 5,
                "Bluetooth" to 11,
                "Setup Wizard" to 14,
                "Carrier Services" to 40,
            )
        return user.mapIndexed { i, (n, s) -> AppInfo("app-$i", n, s, false, (i * 47f) % 360f) } +
            system.mapIndexed { i, (n, s) -> AppInfo("sys-$i", n, s, true, (i * 71f) % 360f) }
    }

    private fun trophies(): List<GameTrophies> {
        val names =
            listOf("First Steps", "Ash Walker", "Warden Slayer", "Hidden Path", "Last Light", "Crown Bearer", "Ember Keeper", "Stormcaller")

        fun make(game: String, total: Int, done: Int) =
            GameTrophies(
                game,
                List(total) { i ->
                    Trophy(
                        "$game-$i",
                        "${names[i % names.size]}${if (i >= names.size) " ${i / names.size + 1}" else ""}",
                        5 + (i % 5) * 10,
                        i < done,
                        if (i < done) "${i + 1} days ago" else null,
                    )
                },
            )
        return listOf(
            make("g-ashen-meridian", 42, 19),
            make("g-hollow-crown", 24, 6),
            make("g-starfall-chronicle", 30, 12),
            make("g-iron-circuit", 12, 12),
            make("g-tidebreaker", 18, 2),
        )
    }

    private fun emulators(): List<Emulator> =
        listOf(
            Emulator("retroarch", "RetroArch", "1.19.1", EmulatorStatus.Installed, 0, listOf("SNES", "Genesis", "PS1")),
            Emulator("nethersx2", "NetherSX2", "2.0", EmulatorStatus.Installed, 0, listOf("PS2")),
            Emulator("dolphin", "Dolphin", "2412", EmulatorStatus.Installed, 0, listOf("GameCube", "Wii")),
            Emulator("ppsspp", "PPSSPP", "1.17", EmulatorStatus.Installed, 0, listOf("PSP")),
            Emulator("eden", "Eden", "0.9", EmulatorStatus.Available, 38, listOf("Switch")),
            Emulator("azahar", "Azahar", "2.0", EmulatorStatus.Available, 24, listOf("3DS")),
            Emulator("flycast", "Flycast", "2.4", EmulatorStatus.Available, 18, listOf("Dreamcast")),
        )

    private fun collections(): List<dev.yggdrasil.core.model.Collection> {
        val heroes = listOf("g-ashen-meridian", "g-hollow-crown", "g-starfall-chronicle", "g-iron-circuit", "g-tidebreaker")
        return listOf(
            dev.yggdrasil.core.model.Collection("favourites", "Favourites", heroes.take(3)),
            dev.yggdrasil.core.model.Collection("backlog", "Backlog", heroes + List(7) { "g-${it + 1}" }),
            dev.yggdrasil.core.model.Collection("coop", "Co-op", List(8) { "g-${it + 20}" }, "A to Z"),
        )
    }

    private fun health(): List<HealthIssue> =
        listOf(
            HealthIssue("h1", "12 games without art", "Scrape again or choose art by hand"),
            HealthIssue("h2", "3 unmatched files", "Files that did not match a known game"),
            HealthIssue("h3", "PS2 BIOS missing", "NetherSX2 needs a BIOS to run PS2 games"),
            HealthIssue("h4", "2 duplicate games", "Same game found in two folders"),
            HealthIssue("h5", "Folder not found", "/storage/sd/Roms/Saturn is no longer there"),
            HealthIssue("h6", "5 games with no emulator", "Choose a default emulator for Vita"),
        )

    private fun settings(): List<SettingsCategory> {
        fun t(id: String, title: String, on: Boolean) = Setting(id, title, SettingKind.Toggle, if (on) "on" else "off")

        fun c(id: String, title: String, options: List<String>) = Setting(id, title, SettingKind.Cycle, options.first(), options)

        fun a(id: String, title: String) = Setting(id, title, SettingKind.Action)
        return listOf(
            SettingsCategory(
                "display",
                "Display",
                "Brightness, screens and layout",
                listOf(
                    c("d1", "Screen swap hotkey works", listOf("Always", "Home only", "Never")),
                    t("d5", "Show clock", true),
                    c("d7", "Open apps on", listOf("Ask each time", "Top screen", "Bottom screen")),
                    t("d8", "Boot animation", true),
                ),
            ),
            SettingsCategory(
                "controls",
                "Controls",
                "Buttons and hotkeys",
                listOf(
                    c("c3", "Overlay hotkey", listOf("Select + Y")),
                    t("c4", "Invert A and B", false),
                    c("c12", "Screen swap hotkey", listOf("RT")),
                    c("c7", "Task switcher hotkey", listOf("LT")),
                    c("c8", "All apps hotkey", listOf("Select + A")),
                    c("c9", "Settings hotkey", listOf("Select + Y")),
                    c("c10", "Search hotkey", listOf("Select + X")),
                    c("c11", "Transfer hotkey", listOf("Select + B")),
                ),
            ),
            SettingsCategory(
                "sounds",
                "Sounds",
                "Soft interface sounds",
                listOf(
                    t("s1", "Interface sounds", true),
                    c("s2", "Volume", listOf("Soft", "Medium", "Loud")),
                    c("s3", "Music", listOf("Off", "Shuffle all")),
                    c("s4", "Music volume", listOf("Soft", "Medium", "Loud")),
                ),
            ),
            SettingsCategory(
                "library",
                "Library",
                "Folders and scanning",
                listOf(
                    t("l1", "Scan on start", false),
                    t("l2", "Show hidden games", false),
                    c("l3", "Default sort", listOf("A to Z", "Last played", "Release date", "Most played")),
                    a("l5", "Rescan library"),
                ),
            ),
            SettingsCategory(
                "accounts",
                "Accounts",
                "RetroAchievements and scraper",
                listOf(
                    t("a1", "RetroAchievements", true),
                    t("a2", "Hardcore mode", false),
                    t("a3", "Scraper account", true),
                    t("a4", "Show achievement toasts", true),
                    a("a5", "Sign out of RetroAchievements"),
                    a("a6", "Edit scraper key"),
                ),
            ),
            SettingsCategory(
                "performance",
                "Performance",
                "Android's own device settings",
                listOf(
                    a("p6", "Open device settings"),
                ),
            ),
            SettingsCategory(
                "themes",
                "Themes",
                "Look and feel",
                listOf(
                    c("t1", "Theme", listOf("Yggdrasil", "Console Light", "Amber CRT")),
                    c("t3", "Corner style", listOf("Soft", "Sharp", "Round")),
                    a("t5", "Edit theme"),
                    a("t6", "Share theme"),
                ),
            ),
            SettingsCategory(
                "about",
                "About",
                "Version and tools",
                listOf(
                    a("b1", "Version"),
                    a("b7", "Check for updates"),
                    a("b2", "Send feedback"),
                    a("b3", "Export feedback file"),
                    a("b4", "Reset all settings"),
                    a("b6", "Licences"),
                    a("b8", "Privacy"),
                ),
            ),
        )
    }
}

private fun settingKey(categoryId: String, id: String) = "$categoryId/$id"

private fun restore(base: ContentState, saved: SavedContent?): ContentState {
    if (saved == null) return base
    return base.copy(
        settings =
            base.settings.map { c ->
                c.copy(rows = c.rows.map { r -> saved.settings[settingKey(c.id, r.id)]?.let { r.copy(value = it) } ?: r })
            },
        homeOrder = saved.homeOrder ?: base.homeOrder,
        homeLayout = saved.homeLayout ?: base.homeLayout,
        hotbar = saved.hotbar ?: base.hotbar,
        platformPrefs = saved.platformPrefs ?: base.platformPrefs,
        homeZoom = saved.homeZoom?.let(HomeZoom::clamp) ?: base.homeZoom,
        collections = saved.collections ?: base.collections,
        showSystemApps = saved.showSystemApps ?: base.showSystemApps,
        toolApps = saved.toolApps ?: base.toolApps,
    )
}

private fun snapshot(state: ContentState, favourites: Set<String>?) =
    SavedContent(
        settings =
            state.settings.flatMap {
                    c ->
                c.rows.filter { it.kind != SettingKind.Action }.map { settingKey(c.id, it.id) to it.value }
            }.toMap(),
        homeOrder = state.homeOrder,
        homeLayout = state.homeLayout,
        hotbar = state.hotbar,
        platformPrefs = state.platformPrefs,
        homeZoom = state.homeZoom,
        collections = state.collections,
        favourites = favourites,
        showSystemApps = state.showSystemApps,
        toolApps = state.toolApps,
    )
