package dev.yggdrasil.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.yggdrasil.app.SharedUiState
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable

/** Events from the control surface. No logic in composables: HomeActivity decides what each one does. */
data class ProbeActions(
    val onCount: () -> Unit,
    val onLaunchShowcase: () -> Unit,
    val onCopyReport: () -> Unit,
    val onOverlayProbe: () -> Unit,
    val onControlsProbe: () -> Unit,
    val onOverlayPermission: () -> Unit,
    val onWriteSettingsPermission: () -> Unit,
    val onAllFilesPermission: () -> Unit = {},
)

private val SafeMargin = 24.dp

/** Top screen: big title, which display this is, the shared counter and the last key. */
@Composable
fun ShowcaseSurface(ui: SharedUiState, displayId: Int, modifier: Modifier = Modifier) {
    val info = ui.displays.firstOrNull { it.id == displayId }
    Column(
        modifier.fillMaxSize().background(YggTheme.colors.ground).padding(SafeMargin),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("YGGDRASIL", style = YggTheme.type.display, color = YggTheme.colors.accent)
        Text("Showcase surface on display $displayId", style = YggTheme.type.heading, color = YggTheme.colors.text)
        Text(
            info?.let { "${it.sizeLabel} at ${it.densityDpi} dpi, ${it.refreshRate} Hz" } ?: "display info not available",
            style = YggTheme.type.body,
            color = YggTheme.colors.textMuted,
        )
        Text("Shared counter: ${ui.counter}", style = YggTheme.type.title, color = YggTheme.colors.text)
        val last = ui.keyLog.firstOrNull()
        Text(
            last?.let { "Last input: ${it.keyName} ${it.action} (code ${it.keyCode}, d${it.displayId})" } ?: "Last input: none yet",
            style = YggTheme.type.mono,
            color = YggTheme.colors.textMuted,
        )
        Text("Display events: ${ui.displayEvents.firstOrNull() ?: "none"}", style = YggTheme.type.mono, color = YggTheme.colors.textMuted)
    }
}

/** Bottom screen: everything the owner presses to run the M0 probes. All of it reachable by D-pad. */
@Composable
fun ControlSurface(ui: SharedUiState, actions: ProbeActions, displayId: Int, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier.fillMaxSize().background(YggTheme.colors.ground).padding(SafeMargin),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Text("M0 probes (display $displayId)", style = YggTheme.type.title, color = YggTheme.colors.accent) }
        item { Text("Plan: ${planText(ui)}. Showcase: ${ui.launchStatus}", style = YggTheme.type.body, color = YggTheme.colors.text) }
        items(ui.displays) { d ->
            Text(
                "display ${d.id} ${d.sizeLabel} ${d.densityDpi}dpi ${d.refreshRate}Hz${if (d.isDefault) " (default)" else ""}",
                style = YggTheme.type.mono,
                color = YggTheme.colors.textMuted,
            )
        }
        item { ActionRow("Shared counter +1 (${ui.counter})", "Open showcase", actions.onCount, actions.onLaunchShowcase) }
        item { ActionRow("Run overlay probe", "Overlay permission", actions.onOverlayProbe, actions.onOverlayPermission) }
        item {
            ActionRow(
                "Run brightness / volume / performance probe",
                "Write-settings permission",
                actions.onControlsProbe,
                actions.onWriteSettingsPermission,
            )
        }
        item { ActionRow("Copy report for HARDWARE.md", null, actions.onCopyReport, null) }
        items(ui.probes.values.toList()) { section ->
            Column(Modifier.fillMaxWidth().yggFocusable().padding(12.dp)) {
                Text(section.title, style = YggTheme.type.heading, color = YggTheme.colors.accent)
                section.lines.forEach { Text("- $it", style = YggTheme.type.mono, color = YggTheme.colors.text) }
            }
        }
        item { Text("Display events", style = YggTheme.type.heading, color = YggTheme.colors.text) }
        items(ui.displayEvents) { Text(it, style = YggTheme.type.mono, color = YggTheme.colors.textMuted) }
        item { Text("Key log (newest first). Press every button.", style = YggTheme.type.heading, color = YggTheme.colors.text) }
        items(ui.keyLog.take(KEY_ROWS)) { e ->
            Text(
                "${e.action} ${e.keyName} code=${e.keyCode} scan=${e.scanCode} ${e.source} d${e.displayId} [${e.deviceName}]",
                style = YggTheme.type.mono,
                color = YggTheme.colors.textMuted,
            )
        }
    }
}

@Composable
private fun ActionRow(first: String, second: String?, onFirst: () -> Unit, onSecond: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionButton(first, onFirst, Modifier.weight(1f))
        if (second != null && onSecond != null) ActionButton(second, onSecond, Modifier.weight(1f))
    }
}

@Composable
private fun ActionButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.yggFocusable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
        Text(label, style = YggTheme.type.heading, color = YggTheme.colors.text)
    }
}

private fun planText(ui: SharedUiState): String =
    if (ui.plan.isSingleScreen) "single screen on ${ui.plan.homeId}" else "home on ${ui.plan.homeId}, showcase on ${ui.plan.showcaseId}"

private const val KEY_ROWS = 25
