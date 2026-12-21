package dev.yggdrasil.featuresetup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.YggButton
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.SetupAccount
import dev.yggdrasil.core.model.SetupFolders
import dev.yggdrasil.core.model.SetupInstall
import dev.yggdrasil.core.model.SetupPermission
import dev.yggdrasil.core.model.SetupPlatform
import dev.yggdrasil.core.model.SetupSettingRow
import dev.yggdrasil.core.model.SetupTool
import dev.yggdrasil.core.model.SetupWork
import dev.yggdrasil.core.model.ShizukuStage

private val Steps =
    listOf("Welcome", "Permissions", "Shizuku", "Launcher settings", "Emulators", "Game folders", "Tools", "Accounts", "Finalize")

private const val PERMISSIONS = 1
private const val SHIZUKU = 2
private const val LAUNCHER = 3
private const val EMULATORS = 4
private const val FOLDERS = 5
private const val TOOLS = 6
private const val ACCOUNTS = 7
private const val FINALIZE = 8

/** Everything the wizard shows, read from the app's stores. */
data class SetupState(
    val permissions: List<SetupPermission>,
    val shizuku: ShizukuStage,
    val shizukuInstall: SetupInstall?,
    val canInstall: Boolean,
    val settings: List<SetupSettingRow>,
    val platforms: List<SetupPlatform>,
    val installing: Boolean,
    val folders: SetupFolders,
    val accounts: List<SetupAccount>,
    val gameCount: Int,
    val systemCount: Int,
    val work: SetupWork,
    /** True once the owner has allowed access to RetroArch's cores folder. */
    val coresGranted: Boolean = true,
    /** The optional apps on the Tools step. */
    val tools: List<SetupTool> = emptyList(),
)

/** What the wizard asks the app to do. Every step is real. */
@Suppress("LongParameterList")
class SetupActions(
    val onPermission: (String) -> Unit,
    val onInstallShizuku: () -> Unit,
    val onOpenShizuku: () -> Unit,
    val onAllowShizuku: () -> Unit,
    val onSetting: (String) -> Unit,
    val onEnterEmulators: () -> Unit,
    val onToggleTick: (String, String) -> Unit,
    val onMakeDefault: (String, String) -> Unit,
    val onInstallOption: (String, String) -> Unit,
    val onAllowCores: () -> Unit,
    val onEnterTools: () -> Unit,
    val onInstallTool: (String) -> Unit,
    val onFindFolders: () -> Unit,
    val onToggleFolder: (String) -> Unit,
    val onAddFolder: () -> Unit,
    val onSaveAccount: (String, Map<String, String>) -> Unit,
    val onTestAccount: (String, (Boolean) -> Unit) -> Unit,
    val onStartWork: (scan: Boolean, fetch: Boolean) -> Unit,
    val onFinish: () -> Unit,
    /** Lets the wizard take the Back button for itself (close a pop-up, then step back a page). */
    val setBack: ((() -> Boolean)?) -> Unit,
    /** Lets the wizard take the Y button while a pop-up is open. */
    val setOptions: ((() -> Boolean)?) -> Unit,
    /** How far the right stick is pushed: -1 up, 1 down. Scrolls the pages and pop-ups that scroll. */
    val stickY: () -> Float,
)

/** First-run wizard: eight pages, each one a screen of its own, with a Next button and a row of dots. */
@Composable
fun SetupScreen(state: SetupState, actions: SetupActions, modifier: Modifier = Modifier) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var welcomePlayed by rememberSaveable { mutableStateOf(false) }
    var popup by remember { mutableStateOf<String?>(null) }
    val needed = state.permissions.filter { it.required }
    val canNext =
        when (page) {
            PERMISSIONS -> needed.all { it.granted }
            FOLDERS -> !state.folders.searching
            else -> true
        }
    DisposableEffect(page, popup) {
        actions.setBack {
            if (popup != null) {
                popup = null
            } else if (page > 0) {
                page -= 1
            }
            true
        }
        onDispose { actions.setBack(null) }
    }
    val first = remember(page) { FocusRequester() }
    // A new page starts with nothing open, and the Emulators and folder pages read the device when they open.
    key(page) {
        YggPage("Setup", emptyList(), modifier, "Step ${page + 1} of ${Steps.size}: ${Steps[page]}", first) {
            val none: () -> Float = { 0f }
            CompositionLocalProvider(
                LocalStick provides actions.stickY,
                LocalPageStick provides if (popup != null) none else actions.stickY,
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    PageBody(page, state, actions, first, popup, { popup = it }, welcomePlayed) { welcomePlayed = true }
                }
            }
            // A pop-up has the whole page, so the button and dots step out of its way.
            if (popup == null) {
                if (page < FINALIZE) NextButton(canNext, if (page == 0) first else null) { page += 1 }
                Dots(page)
            }
        }
    }
}

@Suppress("LongParameterList")
@Composable
private fun PageBody(
    page: Int,
    state: SetupState,
    actions: SetupActions,
    first: FocusRequester,
    popup: String?,
    setPopup: (String?) -> Unit,
    welcomePlayed: Boolean,
    onPlayed: () -> Unit,
) {
    when (page) {
        0 -> WelcomePage(welcomePlayed, onPlayed)
        PERMISSIONS -> PermissionsPage(state.permissions, actions.onPermission, first)
        SHIZUKU -> ShizukuPage(state, actions, first)
        LAUNCHER -> LauncherPage(state.settings, actions.onSetting, first)
        EMULATORS -> EmulatorsPage(state, actions, first, popup, setPopup)
        FOLDERS -> FoldersPage(state.folders, actions, first)
        TOOLS -> ToolsPage(state, actions, first)
        ACCOUNTS -> AccountsPage(state.accounts, actions, first, popup, setPopup)
        else -> FinalizePage(state, actions, first)
    }
}

/** The button under every page but the last. Until the page allows it, it shows dimmed and cannot be reached. */
@Composable
private fun NextButton(enabled: Boolean, first: FocusRequester?, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        if (enabled) {
            YggButton("Next", onClick, if (first != null) Modifier.focusRequester(first) else Modifier)
        } else {
            Box(Modifier.background(YggTheme.colors.surfaceHigh, RoundedCornerShape(22.dp)).padding(horizontal = 22.dp, vertical = 10.dp)) {
                Text("Next", style = YggTheme.type.heading, color = YggTheme.colors.textMuted)
            }
        }
    }
}

/** One dot per page, the current one gold. */
@Composable
private fun Dots(page: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), horizontalArrangement = Arrangement.Center) {
        Steps.indices.forEach { i ->
            val color = if (i == page) YggTheme.colors.accent else YggTheme.colors.track
            Box(Modifier.padding(horizontal = 4.dp).size(7.dp).background(color, CircleShape))
        }
    }
}

/** A small grey heading above a group of rows. */
@Composable
internal fun GroupLabel(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text.uppercase(), style = YggTheme.type.label, color = YggTheme.colors.textMuted)
        if (trailing != null) Text(trailing, style = YggTheme.type.label, color = YggTheme.colors.accent)
    }
}
