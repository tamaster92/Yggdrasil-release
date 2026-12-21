package dev.yggdrasil.app.ui

import android.app.ActivityOptions
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yggdrasil.core.model.Route
import dev.yggdrasil.core.model.Setting
import dev.yggdrasil.core.model.SettingKind
import dev.yggdrasil.core.model.SetupSettingRow
import dev.yggdrasil.core.model.ShellEvent
import dev.yggdrasil.core.model.ThemeSettings
import dev.yggdrasil.featuresetup.SetupActions
import dev.yggdrasil.featuresetup.SetupScreen
import dev.yggdrasil.featuresetup.SetupState

private const val LOOK = "Look and sound"
private const val BEHAVIOUR = "Behaviour"

/** The settings page 4 shows: the setting's id, the group it sits in and a line saying what it does. */
private val LAUNCHER_SETTINGS =
    listOf(
        Triple("t1", LOOK, "How Yggdrasil looks. The preview shows it"),
        Triple("s1", LOOK, "Soft clicks as you move around"),
        Triple("s3", LOOK, "Background music on Home"),
        Triple("d8", LOOK, "A short animation when Yggdrasil starts"),
        Triple("d7", BEHAVIOUR, "Which screen apps and games open on"),
        Triple("d5", BEHAVIOUR, "The clock in the corner"),
    )

/** Hosts the first-run wizard: reads the app's stores into [SetupState] and passes the actions back to them. */
@Composable
internal fun SetupRoute(c: HostContext, modifier: Modifier) {
    val setup = c.store.setup
    val context = LocalContext.current
    val permissions by setup.permissions.collectAsStateWithLifecycle()
    val shizuku by setup.shizukuStage.collectAsStateWithLifecycle()
    val shizukuInstall by setup.shizukuInstall.collectAsStateWithLifecycle()
    val platforms by setup.platforms.collectAsStateWithLifecycle()
    val installing by setup.installing.collectAsStateWithLifecycle()
    val folders by setup.folders.collectAsStateWithLifecycle()
    val scraper by c.store.scraping.accounts.collectAsStateWithLifecycle()
    val ra by c.store.ra.account.collectAsStateWithLifecycle()
    val tested by setup.testedAccounts.collectAsStateWithLifecycle()
    val work by setup.work.collectAsStateWithLifecycle()
    val coresGranted by setup.coresGranted.collectAsStateWithLifecycle()
    val tools by setup.tools.collectAsStateWithLifecycle()
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null && !setup.addFolder(uri)) c.store.toast("That folder is not on shared storage")
        }
    val corePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) setup.grantCores(uri)?.let(c.store::toast)
        }
    DisposableEffect(Unit) { onDispose { c.store.optionsInterceptor = null } }
    val settings = LAUNCHER_SETTINGS.mapNotNull { (id, group, detail) -> settingRow(c, id, group, detail) }
    val state =
        SetupState(
            permissions,
            shizuku,
            shizukuInstall,
            setup.canInstall(),
            settings,
            platforms,
            installing,
            folders,
            setup.accounts(tested, scraper, ra.ready),
            c.library.systems.firstOrNull { it.id == "all" }?.gameCount ?: 0,
            (c.library.systems.size - 1).coerceAtLeast(0),
            work,
            coresGranted,
            tools,
        )
    val actions =
        SetupActions(
            onPermission = { id -> setup.settingsIntent(id)?.let(context::startActivity) },
            onInstallShizuku = { setup.installShizuku(c.displayId) },
            onOpenShizuku = { setup.openShizuku()?.let(context::startActivity) },
            onAllowShizuku = setup::allowShizuku,
            onSetting = { id -> changeSetting(c, id) },
            onEnterEmulators = setup::enterEmulators,
            onToggleTick = setup::toggleTick,
            onMakeDefault = setup::makeDefault,
            onInstallOption = { system, option ->
                val store = setup.storeIntent(system, option)
                if (store != null) {
                    context.startActivity(store, ActivityOptions.makeBasic().setLaunchDisplayId(c.displayId).toBundle())
                } else {
                    setup.installOption(system, option, c.displayId)
                }
            },
            onAllowCores = { corePicker.launch(setup.coresPickerStart()) },
            onEnterTools = setup::enterTools,
            onInstallTool = { id ->
                val store = setup.installTool(id, c.displayId)
                if (store != null) {
                    context.startActivity(store, ActivityOptions.makeBasic().setLaunchDisplayId(c.displayId).toBundle())
                }
            },
            onFindFolders = setup::findFolders,
            onToggleFolder = setup::toggleFolder,
            onAddFolder = { picker.launch(null) },
            onSaveAccount = setup::saveAccount,
            onTestAccount = setup::testAccount,
            onStartWork = { scan, fetch -> setup.startWork(scan, fetch) { c.store.scanLibrary() } },
            onFinish = {
                setup.finish()
                c.store.dispatch(ShellEvent.Reset(Route.Home))
            },
            setBack = { c.store.backInterceptor = it },
            setOptions = { c.store.optionsInterceptor = it },
            stickY = { c.store.rightStickY },
        )
    SetupScreen(state, actions, modifier)
}

private fun settingRow(c: HostContext, id: String, group: String, detail: String): SetupSettingRow? {
    val stored = c.contentState.settings.flatMap { it.rows }.firstOrNull { it.id == id } ?: return null
    val toggle = stored.kind == SettingKind.Toggle
    val value = if (id == "t1") c.theme.preset else stored.value
    return SetupSettingRow(id, group, stored.title, detail, toggle, toggle && value == "on", if (toggle) "" else value)
}

/** Flips a switch or steps a cycle setting to its next value, the same way the Settings page does. */
private fun changeSetting(c: HostContext, id: String) {
    val category = c.contentState.settings.firstOrNull { cat -> cat.rows.any { it.id == id } } ?: return
    val row = category.rows.first { it.id == id }
    val next: Setting =
        when (row.kind) {
            SettingKind.Toggle -> row.copy(value = if (row.value == "on") "off" else "on")
            SettingKind.Cycle -> {
                val options = if (id == "s3") listOf("Off", "Shuffle all") + c.store.bgm.tracks().map { it.name } else row.options
                val current = if (id == "t1") c.theme.preset else row.value
                row.copy(value = options[(options.indexOf(current) + 1).mod(options.size)], options = options)
            }
            else -> return
        }
    c.content.updateSetting(category.id, next)
    if (id == "t1") c.themeStore.set(ThemeSettings(preset = next.value))
}
