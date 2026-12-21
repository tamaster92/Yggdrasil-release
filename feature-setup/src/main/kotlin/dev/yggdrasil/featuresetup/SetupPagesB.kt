package dev.yggdrasil.featuresetup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.YggButton
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.SetupEmuOption
import dev.yggdrasil.core.model.SetupFolders
import dev.yggdrasil.core.model.SetupPlatform
import kotlinx.coroutines.delay

private const val EMU_PREFIX = "emu:"
private const val CHIPS_SHOWN = 12
private const val REFOCUS_MS = 120L

/** Page 5: every platform with its emulators. A opens a platform's pop-up to tick, install and pick the default. */
@Composable
internal fun EmulatorsPage(state: SetupState, actions: SetupActions, first: FocusRequester, popup: String?, setPopup: (String?) -> Unit) {
    LaunchedEffect(Unit) { actions.onEnterEmulators() }
    val open = state.platforms.firstOrNull { popup == EMU_PREFIX + it.id }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    var lastOpened by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(popup) {
        val id = lastOpened
        if (popup == null && id != null) {
            delay(REFOCUS_MS)
            runCatching { requesters[id]?.requestFocus() }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().blockedWhen(popup != null)) {
            val chosen = state.platforms.sumOf { it.ticked.size }
            GroupLabel("${state.platforms.size} platforms", trailing = "$chosen emulators chosen")
            ScrollList(Modifier.weight(1f)) {
                state.platforms.forEachIndexed { i, p ->
                    item(key = p.id) {
                        val requester = if (i == 0) first else requesters.getOrPut(p.id) { FocusRequester() }
                        if (i == 0) requesters[p.id] = first
                        PlatformRow(p, Modifier.focusRequester(requester)) {
                            lastOpened = p.id
                            setPopup(EMU_PREFIX + p.id)
                        }
                    }
                }
            }
        }
        if (open != null) EmulatorPopup(open, state, actions) { setPopup(null) }
    }
}

@Composable
private fun PlatformRow(p: SetupPlatform, modifier: Modifier, onOpen: () -> Unit) {
    val ticked = p.ticked
    val label =
        when {
            ticked.isEmpty() -> "None chosen"
            else ->
                (ticked.firstOrNull { it.isDefault } ?: ticked.first()).name.replace("RetroArch \u00b7 ", "RA \u00b7 ") +
                    if (ticked.size > 1) " +${ticked.size - 1}" else ""
        }
    SetupRow(
        p.name,
        modifier,
        trailing = label,
        trailingColor = if (ticked.isEmpty()) YggTheme.colors.danger else YggTheme.colors.accent,
        onClick = onOpen,
    )
}

@Composable
private fun EmulatorPopup(platform: SetupPlatform, state: SetupState, actions: SetupActions, onClose: () -> Unit) {
    var focused by remember { mutableStateOf<String?>(null) }
    val latestFocus = rememberUpdatedState(focused)
    DisposableEffect(platform.id) {
        actions.setOptions {
            latestFocus.value?.let { actions.onMakeDefault(platform.id, it) }
            true
        }
        onDispose { actions.setOptions(null) }
    }
    val firstOption = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(REFOCUS_MS)
        runCatching { firstOption.requestFocus() }
    }
    OverlayPanel {
        Text(platform.name.uppercase(), style = YggTheme.type.title, color = YggTheme.colors.accent)
        Note("Tick the emulators you want for this platform. One that is not installed has to be installed first.")
        val askAccess = !state.coresGranted && platform.options.any { it.retro && it.installed }
        ScrollArea(Modifier.weight(1f, fill = false), PaddingValues(horizontal = 4.dp), LocalStick.current) {
            if (askAccess) {
                SetupRow(
                    "Allow access to RetroArch's cores",
                    Modifier.focusRequester(firstOption),
                    detail = "Lets Setup see which cores are installed and download the missing ones",
                    trailing = "Allow",
                    trailingColor = YggTheme.colors.accent,
                    onFocus = { focused = null },
                    onClick = actions.onAllowCores,
                )
            }
            platform.options.forEachIndexed { i, o ->
                val mod = if (i == 0 && !askAccess) Modifier.focusRequester(firstOption) else Modifier
                OptionRow(platform, o, state, actions, mod) { focused = o.id }
            }
        }
        Note("A tick or install  \u00b7  Y make default  \u00b7  B back")
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { YggButton("Done", onClose) }
    }
}

@Composable
private fun OptionRow(
    platform: SetupPlatform,
    o: SetupEmuOption,
    state: SetupState,
    actions: SetupActions,
    modifier: Modifier,
    onFocus: () -> Unit,
) {
    val job = o.install
    val working = job != null && job.stage in setOf(InstallStage.Waiting, InstallStage.Downloading, InstallStage.Installing)
    val failed = job != null && job.stage == InstallStage.Failed
    SetupRow(
        o.name + if (o.isDefault) "   \u2605 default" else "",
        modifier,
        detail =
            when {
                o.installed -> "Installed on this device"
                job != null && !failed && job.stage != InstallStage.Done -> job.detail
                failed -> job?.detail
                o.retro && state.coresGranted -> "Not installed. Select it to download the core"
                o.viaStore -> "Not installed. Opens the Play Store to install it"
                o.canDownload -> "Not installed. Select it to install"
                else -> "Not installed. No download set up yet"
            },
        trailing =
            when {
                o.installed -> null
                working -> "${((job?.progress ?: 0f) * PERCENT).toInt()}%"
                failed -> "Retry"
                o.viaStore -> "Play Store"
                o.canDownload -> "Install"
                else -> null
            },
        trailingColor = YggTheme.colors.accent,
        onFocus = onFocus,
        onClick = {
            when {
                o.installed -> actions.onToggleTick(platform.id, o.id)
                o.viaStore -> actions.onInstallOption(platform.id, o.id)
                working || state.installing || !o.canDownload -> Unit
                state.canInstall -> actions.onInstallOption(platform.id, o.id)
                else -> actions.onPermission("install")
            }
        },
        leading = { TickBox(o.ticked, o.installed) },
    )
}

@Composable
private fun TickBox(ticked: Boolean, enabled: Boolean) {
    val c = YggTheme.colors
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(22.dp).then(
            if (ticked) Modifier.background(c.accent, shape) else Modifier.border(2.dp, if (enabled) c.textMuted else c.track, shape),
        ),
        contentAlignment = Alignment.Center,
    ) {
        if (ticked) Text("\u2713", style = YggTheme.type.label, color = c.surface)
    }
}

/** Page 6: the ROM folders found on the device. A includes or skips one; a folder Yggdrasil missed can be added. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FoldersPage(folders: SetupFolders, actions: SetupActions, first: FocusRequester) {
    LaunchedEffect(Unit) { if (!folders.searched) actions.onFindFolders() }
    when {
        folders.searching ->
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("Looking for your game folders\u2026", style = YggTheme.type.heading, color = YggTheme.colors.text)
                Note("Checking internal storage and any SD card.", Modifier.padding(top = 6.dp), center = true)
            }
        folders.rows.isEmpty() ->
            Column(
                Modifier.fillMaxSize().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("No game folders found", style = YggTheme.type.heading, color = YggTheme.colors.text)
                Note(
                    "Put your games in a folder named ROMs with one folder per platform (for example ROMs/snes), " +
                        "or add the folder yourself.",
                    Modifier.padding(vertical = 8.dp),
                    center = true,
                )
                YggButton("Add a folder\u2026", actions.onAddFolder, Modifier.focusRequester(first), primary = false)
            }
        else -> FolderList(folders, actions, first)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderList(folders: SetupFolders, actions: SetupActions, first: FocusRequester) {
    val included = folders.rows.filter { it.included }
    ScrollArea(Modifier.fillMaxSize(), PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
        GroupLabel(
            "${folders.rows.size} folders found",
            trailing = "${included.sumOf { it.games }} games \u00b7 ${folders.platforms.size} platforms",
        )
        folders.rows.forEachIndexed { i, f ->
            SetupRow(
                f.path,
                if (i == 0) Modifier.focusRequester(first) else Modifier,
                detail = "${f.volume} \u00b7 ${f.games} games in ${f.systems} platforms",
                trailing = if (f.included) "Included" else "Skipped",
                trailingColor = if (f.included) YggTheme.colors.accent else YggTheme.colors.textMuted,
                onClick = { actions.onToggleFolder(f.path) },
            )
        }
        if (folders.platforms.isNotEmpty()) {
            GroupLabel("Platforms found", Modifier.padding(top = 8.dp), trailing = "from the included folders")
            FlowRow(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                folders.platforms.take(CHIPS_SHOWN).forEach { Chip("${it.name}  ${it.games}") }
                if (folders.platforms.size > CHIPS_SHOWN) Chip("+ ${folders.platforms.size - CHIPS_SHOWN} more")
            }
        }
        if (folders.unmatched.isNotEmpty()) {
            Note(
                "${folders.unmatched.size} folders were not recognised: ${folders.unmatched.take(3).joinToString(", ")}" +
                    (if (folders.unmatched.size > 3) " and more" else "") + ". You can map them later in Settings.",
                Modifier.padding(vertical = 6.dp),
            )
        }
        SetupRow("Add a folder\u2026", trailing = "Choose", onClick = actions.onAddFolder)
    }
}

@Composable
private fun Chip(text: String) {
    Row(Modifier.background(YggTheme.colors.surfaceHigh, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, style = YggTheme.type.label, color = YggTheme.colors.text)
    }
}

private const val PERCENT = 100
