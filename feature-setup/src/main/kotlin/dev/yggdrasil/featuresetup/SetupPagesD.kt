package dev.yggdrasil.featuresetup

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.SetupTool

private const val PERCENT_OF_ONE = 100

/** Page 7: optional apps, in groups. Nothing here is needed to go on; each one installed is added to the Tools popup on Home. */
@Composable
internal fun ToolsPage(state: SetupState, actions: SetupActions, first: FocusRequester) {
    LaunchedEffect(Unit) { actions.onEnterTools() }
    ScrollArea(Modifier.fillMaxSize(), PaddingValues(horizontal = 4.dp), LocalStick.current) {
        Note(
            "Apps you might want on your handheld. Each one you install is added to the Tools menu on Home.",
            Modifier.padding(bottom = 4.dp),
        )
        var last = ""
        state.tools.forEachIndexed { i, tool ->
            if (tool.group != last) {
                GroupLabel(tool.group)
                last = tool.group
            }
            ToolRow(tool, state, actions, if (i == 0) Modifier.focusRequester(first) else Modifier)
        }
    }
}

@Composable
private fun ToolRow(tool: SetupTool, state: SetupState, actions: SetupActions, modifier: Modifier) {
    val job = tool.install
    val working = job != null && job.stage in setOf(InstallStage.Waiting, InstallStage.Downloading, InstallStage.Installing)
    val failed = job != null && job.stage == InstallStage.Failed
    SetupRow(
        tool.name,
        modifier,
        detail = if (working || failed) job?.detail else tool.detail,
        trailing =
            when {
                tool.installed -> "\u2713 Installed"
                working -> "${((job?.progress ?: 0f) * PERCENT_OF_ONE).toInt()}%"
                failed -> "Retry"
                tool.viaStore -> "Play Store"
                else -> "Install  \u00b7  ${tool.sizeMb} MB"
            },
        trailingColor = if (working) YggTheme.colors.textMuted else YggTheme.colors.accent,
        onClick = {
            when {
                tool.installed || working -> Unit
                tool.viaStore -> actions.onInstallTool(tool.id)
                state.installing -> Unit
                state.canInstall -> actions.onInstallTool(tool.id)
                else -> actions.onPermission("install")
            }
        },
    )
}
