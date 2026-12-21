package dev.yggdrasil.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yggdrasil.app.ConfirmRequest
import dev.yggdrasil.app.DevMenu
import dev.yggdrasil.core.design.YggEmptyPage
import dev.yggdrasil.core.input.LauncherHotkey
import dev.yggdrasil.core.model.DraftKind
import dev.yggdrasil.core.model.EmulatorStatus
import dev.yggdrasil.core.model.FocusedItem
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.PassStyle
import dev.yggdrasil.core.model.Route
import dev.yggdrasil.core.model.ShellEvent
import dev.yggdrasil.core.model.ThemeSettings
import dev.yggdrasil.featureapps.AppsScreen
import dev.yggdrasil.featureemulators.AddEmulatorActions
import dev.yggdrasil.featureemulators.AddEmulatorScreen
import dev.yggdrasil.featureemulators.ChooseCoreScreen
import dev.yggdrasil.featureemulators.ChooseSystemsScreen
import dev.yggdrasil.featureemulators.EmulatorsScreen
import dev.yggdrasil.featureemulators.TextEntryScreen
import dev.yggdrasil.featurelibrary.HealthScreen
import dev.yggdrasil.featurelibrary.LibraryScreen
import dev.yggdrasil.featuresettings.SettingsPageScreen
import dev.yggdrasil.featuresettings.SettingsScreen
import dev.yggdrasil.featuretransfer.TransferScreen
import dev.yggdrasil.featuretrophies.TrophiesScreen
import dev.yggdrasil.featuretrophies.TrophyListScreen
import dev.yggdrasil.featuretrophies.TrophyProfile
import dev.yggdrasil.featuretrophies.TrophyProfileScreen

private val EmptyMessages =
    mapOf(
        "apps" to "No apps found.",
        "trophies" to "No achievements yet.",
        "emulators" to "No emulators installed.",
    )

/** Bottom-screen routes behind the X menu. Returns false when the route is not one of them. */
@Composable
fun MenuRoute(c: HostContext, route: Route, modifier: Modifier): Boolean {
    val content = c.contentState
    val title = { id: String ->
        c.games.firstOrNull { it.id == id }?.title
            ?: content.emulators.firstOrNull { "emu:" + it.id == id }?.name
            ?: id
    }
    val sub = route.arg
    if (c.flags.emptyStates && route.path in EmptyMessages) {
        YggEmptyPage(routeTitle(route), EmptyMessages.getValue(route.path), modifier)
        return true
    }
    when (route.path) {
        "apps/games" -> {
            val showHidden = (c.shell.memory["apps#hidden"] ?: 0) == 1
            val marked = c.games.mapNotNull { it.androidPackage }.toSet()
            AppsScreen(
                content.apps,
                content.showSystemApps,
                { c.content.setShowSystemApps(!content.showSystemApps) },
                { c.store.toggleAndroidGame(it.id, it.name, it.id !in marked) },
                { app -> c.store.dispatch(ShellEvent.Focus(app?.let { FocusedItem.App(it.id) })) },
                modifier,
                showHidden = showHidden,
                onToggleHidden = { c.store.remember("apps#hidden", if (showHidden) 0 else 1) },
                marked = marked,
            )
        }
        "tools/add" -> {
            val showHidden = (c.shell.memory["apps#hidden"] ?: 0) == 1
            val chosen = content.toolApps
            AppsScreen(
                content.apps,
                content.showSystemApps,
                { c.content.setShowSystemApps(!content.showSystemApps) },
                { app -> c.content.setToolApps(if (app.id in chosen) chosen - app.id else chosen + app.id) },
                { app -> c.store.dispatch(ShellEvent.Focus(app?.let { FocusedItem.App(it.id) })) },
                modifier,
                showHidden = showHidden,
                onToggleHidden = { c.store.remember("apps#hidden", if (showHidden) 0 else 1) },
                marked = chosen.toSet(),
                pickTitle = "Add to Tools",
            )
        }
        "apps" -> {
            val showHidden = (c.shell.memory["apps#hidden"] ?: 0) == 1
            AppsScreen(
                content.apps,
                content.showSystemApps,
                { c.content.setShowSystemApps(!content.showSystemApps) },
                { if (!c.store.openApp(it.id)) c.store.toast("${it.name} cannot be opened") },
                { app -> c.store.dispatch(ShellEvent.Focus(app?.let { FocusedItem.App(it.id) })) },
                modifier,
                showHidden = showHidden,
                onToggleHidden = { c.store.remember("apps#hidden", if (showHidden) 0 else 1) },
                onChooseGames = { c.store.go(Route("apps/games")) },
            )
        }
        "trophies" -> {
            val launcherList by c.store.launcherAchievements.list.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { c.store.launcherAchievements.evaluate() }
            TrophiesScreen(
                content.trophies,
                title,
                c.shell.memory["trophies#tab"] ?: 0,
                { c.store.remember("trophies#tab", it) },
                { c.store.go(Route("trophies/${it.gameId}")) },
                { c.store.go(Route("playtime")) },
                { id -> c.store.dispatch(ShellEvent.Focus(id?.let { FocusedItem.Game(it) })) },
                modifier,
                onProfile = if (c.achievements == null) null else ({ c.store.go(Route("trophies/profile")) }),
                launcher = if (c.achievements == null) null else launcherList,
                emptyHint = "Add your RetroAchievements keys, match your games and read progress in Settings > Accounts.",
            )
        }
        "settings" -> SettingsScreen(content.settings, { c.store.go(Route("settings/${it.id}")) }, modifier)
        "emulators/add" -> AddEmulatorRoute(c, modifier)
        "emulators/add/app" -> {
            val draft by c.store.customEmulators.draft.collectAsStateWithLifecycle()
            AppsScreen(
                content.apps,
                content.showSystemApps,
                { c.content.setShowSystemApps(!content.showSystemApps) },
                { app ->
                    c.store.customEmulators.edit { it.copy(packageName = app.id, appName = app.name) }
                    c.store.dispatch(ShellEvent.Back)
                },
                { app -> c.store.dispatch(ShellEvent.Focus(app?.let { FocusedItem.App(it.id) })) },
                modifier,
                marked = draft.packageName.takeIf { it.isNotEmpty() }?.let { setOf(it) }.orEmpty(),
                pickTitle = "Choose the emulator app",
            )
        }
        "emulators/add/core" -> {
            val draft by c.store.customEmulators.draft.collectAsStateWithLifecycle()
            ChooseCoreScreen(
                c.store.customEmulators.cores,
                c.library.systems.associate { it.id to it.name },
                draft.systems,
                draft.coreFile,
                { core ->
                    c.store.customEmulators.edit {
                        it.copy(coreFile = core.file, coreTitle = core.title, systems = it.systems.ifEmpty { core.systems })
                    }
                    c.store.dispatch(ShellEvent.Back)
                },
                { c.store.go(Route("emulators/add/corefile")) },
                modifier,
            )
        }
        "emulators/add/corefile" -> {
            val draft by c.store.customEmulators.draft.collectAsStateWithLifecycle()
            TextEntryScreen(
                "Core file name",
                "snes9x_libretro_android.so",
                draft.coreFile,
                {
                        v ->
                    c.store.customEmulators.edit {
                        it.copy(
                            coreFile = v,
                            coreTitle = v.removeSuffix(".so").removeSuffix("_libretro_android"),
                        )
                    }
                },
                { c.store.dispatch(ShellEvent.Back) },
                modifier,
            )
        }
        "emulators/add/name" -> {
            val draft by c.store.customEmulators.draft.collectAsStateWithLifecycle()
            TextEntryScreen(
                "Emulator name",
                draft.defaultName.ifBlank { "Name" },
                draft.name,
                { v -> c.store.customEmulators.edit { it.copy(name = v) } },
                { c.store.dispatch(ShellEvent.Back) },
                modifier,
            )
        }
        "emulators/add/systems" -> {
            val draft by c.store.customEmulators.draft.collectAsStateWithLifecycle()
            ChooseSystemsScreen(
                c.library.systems.filter { it.id != "all" && it.id != "android" }.map { it.id to it.name },
                draft.systems,
                { id -> c.store.customEmulators.edit { it.copy(systems = if (id in it.systems) it.systems - id else it.systems + id) } },
                modifier,
            )
        }
        "emulators" -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            val setup = c.store.setup
            val jobs by setup.installJobs.collectAsStateWithLifecycle()
            // Report a download when it ends, but not one that had already ended before this page opened.
            val reported = remember { jobs.filter { it.stage.isOver() }.map { it.id }.toMutableSet() }
            LaunchedEffect(jobs) {
                jobs.forEach { job ->
                    if (!job.stage.isOver()) {
                        reported -= job.id
                    } else if (reported.add(job.id) && !job.id.startsWith("tool.")) {
                        c.store.toast(if (job.stage == InstallStage.Done) "${job.name} installed" else "${job.name}: ${job.detail}")
                    }
                }
            }
            val updates = c.store.appUpdates
            val waiting by updates.available.collectAsStateWithLifecycle()
            val checking by updates.checking.collectAsStateWithLifecycle()
            val checkedAt by updates.checkedAt.collectAsStateWithLifecycle()
            val marks = remember(waiting, checkedAt, content.emulators) { updates.emulatorMarks() }
            EmulatorsScreen(
                content.emulators,
                { c.store.go(Route("emulators/${it.id}/profile")) },
                { e ->
                    if (c.store.control.useFake.value) {
                        c.content.setEmulatorStatus(e.id, EmulatorStatus.Installed)
                        c.store.toast("${e.name} installed")
                    } else {
                        val start = setup.installEmulator(e.id, c.displayId)
                        start.message?.let(c.store::toast)
                        start.intent?.let {
                            context.startActivity(it, android.app.ActivityOptions.makeBasic().setLaunchDisplayId(c.displayId).toBundle())
                        }
                    }
                },
                modifier,
                { e -> c.store.dispatch(ShellEvent.Focus(FocusedItem.Emulator(e.id))) },
                jobs.associateBy { it.id },
                marks,
                if (waiting.isNotEmpty()) "Update all (${waiting.size})" else "Check for updates",
                when {
                    checking -> "Checking now"
                    waiting.isNotEmpty() -> waiting.joinToString(", ") { it.name }
                    else -> checkedText(checkedAt)
                },
                {
                    if (waiting.isNotEmpty()) {
                        c.store.updateAll()
                    } else if (!checking) {
                        c.store.checkForUpdates()
                    }
                },
                { c.store.dispatch(ShellEvent.Focus(null)) },
            )
        }
        "library" ->
            LibraryScreen(
                c.library.systems.size - 1,
                c.library.systems.sumOf { it.gameCount } - (c.library.systems.firstOrNull { it.id == "all" }?.gameCount ?: 0),
                content.health,
                { c.store.scanLibrary() },
                { c.store.go(Route("library/tools")) },
                { c.store.go(Route("library/collections")) },
                { c.store.go(Route("library/health")) },
                { c.store.go(Route("setup")) },
                modifier,
            )
        "transfer" -> {
            val transfer by c.store.transfer.state.collectAsState()
            val view = LocalView.current
            DisposableEffect(Unit) {
                c.store.transfer.start()
                // The Thor's sleep manager turns Wi-Fi off about 2 s after the screen does, which would cut an upload.
                view.keepScreenOn = true
                onDispose {
                    view.keepScreenOn = false
                    c.store.transfer.stop()
                }
            }
            TransferScreen(transfer, modifier)
        }
        else -> return subRoute(c, route, sub, title, modifier)
    }
    return true
}

/** The Controls rows that open a launcher shortcut's screen. */
private val LAUNCHER_ROWS =
    mapOf(
        "c12" to LauncherHotkey.Swap,
        "c7" to LauncherHotkey.TaskSwitcher,
        "c8" to LauncherHotkey.Apps,
        "c9" to LauncherHotkey.Settings,
        "c10" to LauncherHotkey.Search,
        "c11" to LauncherHotkey.Transfer,
    )

@Suppress("ReturnCount")
@Composable
private fun subRoute(c: HostContext, route: Route, sub: String, title: (String) -> String, modifier: Modifier): Boolean {
    val content = c.contentState
    when {
        route.root == "settings" -> {
            val stored = content.settings.firstOrNull { it.id == sub } ?: return false
            // The theme rows mirror the live theme, so the editor and this page never disagree.
            val category =
                if (stored.id == "about") {
                    stored.copy(
                        rows =
                            stored.rows
                                // Exporting the owner's local notes is a development tool; public builds only have Send feedback.
                                .filter { DevMenu.enabled || it.id != "b3" }
                                .map { if (it.id == "b1") it.copy(title = c.store.updates.versionLabel) else it },
                    )
                } else if (stored.id == "sounds") {
                    // The Music row lists the built-in loops and whatever is in Yggdrasil/Music, read each time the page opens.
                    val names = listOf("Off", "Shuffle all") + c.store.bgm.tracks().map { it.name }
                    stored.copy(rows = stored.rows.map { if (it.id == "s3") it.copy(options = names) else it })
                } else if (stored.id == "themes" || stored.id == "controls") {
                    stored.copy(
                        rows =
                            stored.rows.map {
                                when (it.id) {
                                    "t1" -> it.copy(value = c.theme.preset)
                                    "t3" -> it.copy(value = c.theme.corners.ifEmpty { "Soft" })
                                    "c3" -> it.copy(value = c.store.hotkeys.hotkey.value.label)
                                    in LAUNCHER_ROWS ->
                                        it.copy(
                                            value = c.store.hotkeys.launcher.value.getValue(LAUNCHER_ROWS.getValue(it.id)).label,
                                        )
                                    else -> it
                                }
                            },
                    )
                } else {
                    stored
                }
            SettingsPageScreen(
                category,
                {
                    if (it.id == "c3") {
                        c.store.go(Route("hotkey"))
                        return@SettingsPageScreen
                    }
                    LAUNCHER_ROWS[it.id]?.let { which ->
                        c.store.go(Route("hotkey/${which.id}"))
                        return@SettingsPageScreen
                    }
                    c.content.updateSetting(category.id, it)
                    if (it.id == "t1") c.themeStore.set(ThemeSettings(preset = it.value))
                    if (it.id == "t3") c.themeStore.set(c.theme.copy(corners = it.value))
                },
                { s ->
                    if (s.id == "b1") {
                        c.store.toast(c.store.updates.versionLabel)
                        return@SettingsPageScreen
                    }
                    if (s.id == "b2") {
                        c.store.openFeedbackForm()
                        return@SettingsPageScreen
                    }
                    if (s.id == "b3") {
                        c.store.exportFeedbackNotes()
                        return@SettingsPageScreen
                    }
                    if (s.id == "b4") {
                        c.store.confirm(
                            ConfirmRequest(
                                s.title,
                                "Put every setting back to its default? Your games, favourites, Home layout, logins and folders stay.",
                                "Reset",
                                danger = true,
                            ) {
                                c.store.dismissConfirm()
                                c.content.resetSettings()
                                c.store.toast("All settings are back to their defaults")
                            },
                        )
                        return@SettingsPageScreen
                    }
                    if (s.id == "p6") {
                        c.store.device.openDeviceSettings()
                        return@SettingsPageScreen
                    }
                    if (s.id == "l5") {
                        if (c.store.control.useFake.value) c.store.toast("Rescanning works on the real library") else c.store.scanLibrary()
                        return@SettingsPageScreen
                    }
                    if (s.id == "b8") {
                        c.store.go(Route("privacy"))
                        return@SettingsPageScreen
                    }
                    if (s.id == "b6") {
                        c.store.go(Route("licenses"))
                        return@SettingsPageScreen
                    }
                    if (s.id == "b7") {
                        c.store.toast("Checking for updates...")
                        c.store.updates.check { c.store.toast(it) }
                        return@SettingsPageScreen
                    }
                    if (s.title == "Edit theme") {
                        c.store.go(Route("theme"))
                        return@SettingsPageScreen
                    }
                    if (s.title == "Edit scraper key" || s.title == "Scraper accounts" || s.title.startsWith("RetroAchievements keys")) {
                        c.store.go(Route("scrapers"))
                        return@SettingsPageScreen
                    }
                    if (s.title == "Sign out of RetroAchievements" && !c.achievementsOff()) {
                        c.store.confirm(
                            ConfirmRequest(
                                s.title,
                                "Remove your RetroAchievements keys, matches and progress from this device?",
                                "Sign out",
                                danger = true,
                            ) {
                                c.store.dismissConfirm()
                                c.store.ra.signOut()
                                c.store.toast("Signed out of RetroAchievements")
                            },
                        )
                        return@SettingsPageScreen
                    }
                    // Every real action row is handled above. A row with no handler does nothing instead of pretending to.
                },
                modifier,
            )
        }
        route.root == "trophies" && sub == "profile" -> {
            val t = content.trophies
            val launcherList by c.store.launcherAchievements.list.collectAsStateWithLifecycle()
            TrophyProfileScreen(
                TrophyProfile(
                    c.store.ra.account.value.user,
                    t.size,
                    t.count { it.unlocked == it.trophies.size },
                    t.sumOf { it.unlocked },
                    t.sumOf { it.trophies.size },
                    t.sumOf { g -> g.trophies.filter { it.unlocked }.sumOf { it.points } },
                    launcherList.count { it.unlocked },
                    launcherList.size,
                ),
                modifier,
            )
        }
        route.root == "trophies" -> {
            val game = content.trophies.firstOrNull { it.gameId == sub } ?: return false
            LaunchedEffect(sub) { c.store.dispatch(ShellEvent.Focus(FocusedItem.Game(sub))) }
            TrophyListScreen(title(sub), game, modifier)
        }
        route.path == "library/health" ->
            HealthScreen(
                content.health,
                { c.store.fixHealth(it) },
                { c.store.fixHealth(null) },
                { c.store.toast("No new issues found") },
                modifier,
            )
        else -> return ExtraRoute(c, route, modifier)
    }
    return true
}

/** The Add emulator form: each row opens its own choice, and Save adds the emulator to the list. */
@Composable
private fun AddEmulatorRoute(c: HostContext, modifier: Modifier) {
    val control = c.store.customEmulators
    val draft by control.draft.collectAsStateWithLifecycle()
    val names = c.library.systems.associate { it.id to it.name }
    AddEmulatorScreen(
        draft,
        draft.systems.map { names[it] ?: it },
        AddEmulatorActions(
            { control.edit { it.copy(kind = if (it.kind == DraftKind.App) DraftKind.Core else DraftKind.App) } },
            { c.store.go(Route("emulators/add/app")) },
            { c.store.go(Route("emulators/add/core")) },
            { c.store.go(Route("emulators/add/systems")) },
            { control.edit { it.copy(style = PassStyle.entries[(it.style.ordinal + 1) % PassStyle.entries.size]) } },
            { c.store.go(Route("emulators/add/name")) },
            {
                val missing = control.save()
                if (missing != null) {
                    c.store.toast(missing)
                } else {
                    c.store.toast("Emulator added")
                    c.store.dispatch(ShellEvent.Back)
                }
            },
        ),
        modifier,
    )
}

private fun InstallStage.isOver(): Boolean = this == InstallStage.Done || this == InstallStage.Failed

/** When the last update check ran, in words. It also says that the check repeats on its own. */
private fun checkedText(checkedAt: Long): String {
    val every = "Checked on its own every week"
    if (checkedAt <= 0) return "Never checked. $every"
    val hours = (System.currentTimeMillis() - checkedAt) / MILLIS_PER_HOUR
    val ago =
        when {
            hours < 1 -> "just now"
            hours < HOURS_PER_DAY -> "$hours h ago"
            else -> "${hours / HOURS_PER_DAY} days ago"
        }
    return "Last checked $ago. $every"
}

private const val MILLIS_PER_HOUR = 3_600_000L
private const val HOURS_PER_DAY = 24
