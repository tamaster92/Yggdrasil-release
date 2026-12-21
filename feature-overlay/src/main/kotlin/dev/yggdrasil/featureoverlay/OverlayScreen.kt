package dev.yggdrasil.featureoverlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggLevelRow
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme

private const val OVERLAY_ROWS = 12

private val Tabs = listOf("Quick", "Achievements", "Performance", "Device")

/** What the Device and Performance tabs show, read from the Thor. [topBlocked] says why the top screen's brightness cannot change. */
data class DeviceState(
    val topPercent: Int,
    val topBlocked: String?,
    val bottomPercent: Int,
    val bottomSet: Boolean,
    val volumePercent: Int,
    val battery: String,
    val fan: String,
    val frameRate: String,
    val cpuTemp: String,
    val gpuTemp: String,
)

/** The device readings and what each control does. */
data class DeviceActions(
    val state: DeviceState,
    val onTop: (Int) -> Unit,
    val onBottom: (Int) -> Unit,
    val onVolume: (Int) -> Unit,
    val onAllowWriteSettings: () -> Unit,
)

/** A row that Left and Right change in steps of ten percent. */
@Composable
private fun LevelRow(title: String, percent: Int, onChange: (Int) -> Unit, detail: String? = null, shown: String = "$percent%") =
    YggLevelRow(title, percent, onChange, detail = detail, shown = shown)

/**
 * In-game overlay on the bottom screen while the game stays on top. With [real] off everything is the M1 sample;
 * with it on, only what is built is shown, and the rest says so.
 */
@Composable
fun OverlayScreen(
    gameTitle: String,
    onScreenshot: () -> Unit,
    onSwap: () -> Unit,
    onCompanion: () -> Unit,
    onQuit: () -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier,
    real: Boolean = false,
    onResume: () -> Unit = {},
    device: DeviceActions? = null,
    trophies: dev.yggdrasil.core.model.GameTrophies? = null,
) {
    val first = remember { FocusRequester() }
    var tab by remember { mutableStateOf("Quick") }
    var cycle by remember { mutableStateOf(mapOf<String, Int>()) }

    fun next(key: String, options: List<String>): String = options[(cycle[key] ?: 0) % options.size]

    fun step(key: String) {
        cycle = cycle + (key to (cycle[key] ?: 0) + 1)
    }
    YggPage("Overlay", listOf(Hint("B", if (real) "Resume game" else "Back to game"), Hint("A", "Select")), modifier, gameTitle, first) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tabs.forEachIndexed { i, t -> YggChip(t, t == tab, { tab = t }, if (i == 0) Modifier.focusRequester(first) else Modifier) }
        }
        YggList(Modifier.weight(1f)) {
            when (tab) {
                "Quick" -> {
                    if (real) {
                        item {
                            YggRow(
                                "Resume game",
                                trailing = "Resume",
                                trailingColor = YggTheme.colors.accent,
                                onClick = onResume,
                            )
                        }
                    }
                    item { YggRow("Screenshot", trailing = "Take", onClick = onScreenshot) }
                    item { YggRow("Swap screens", trailing = "Swap", onClick = onSwap) }
                    item { YggRow("Companion", trailing = "Open", onClick = onCompanion) }
                    item { YggRow("Quit game", trailing = "Quit", trailingColor = YggTheme.colors.danger, onClick = onQuit) }
                }
                "Achievements" ->
                    if (real) {
                        val list = trophies?.trophies.orEmpty()
                        if (list.isEmpty()) {
                            item {
                                YggRow(
                                    "No achievements for this game",
                                    detail = "Add your RetroAchievements keys in Settings > Accounts, then match your games",
                                )
                            }
                        } else {
                            val points = list.filter { it.unlocked }.sumOf { it.points }
                            item {
                                YggRow(
                                    "This game",
                                    detail = "$points points earned",
                                    trailing = "${list.count { it.unlocked }} / ${list.size}",
                                )
                            }
                            items(list.take(OVERLAY_ROWS)) { t ->
                                YggRow(
                                    t.title,
                                    detail = t.description.ifBlank { "${t.points} points" },
                                    trailing = if (t.unlocked) t.dateText else "Locked",
                                    trailingColor = if (t.unlocked) YggTheme.colors.accent else YggTheme.colors.textMuted,
                                )
                            }
                        }
                    } else {
                        item { YggRow("Warden Slayer", detail = "Defeat the Warden", trailing = "Unlocked 2 days ago") }
                        item { YggRow("Ash Walker", detail = "Walk 10 km", trailing = "Locked") }
                        item { YggRow("Crown Bearer", detail = "Find the crown", trailing = "Locked") }
                    }
                "Performance" ->
                    if (real) {
                        val ds = device?.state
                        item { YggRow("Frame rate", detail = "What the game was running at", trailing = ds?.frameRate ?: "Not available") }
                        item { YggRow("CPU temperature", trailing = ds?.cpuTemp ?: "Not readable") }
                        item { YggRow("GPU temperature", trailing = ds?.gpuTemp ?: "Not readable") }
                        item { YggRow("Battery", trailing = ds?.battery ?: "Unknown") }
                        item { YggRow("Fan speed", trailing = ds?.fan ?: "Not readable") }
                    } else {
                        val modes = listOf("Balanced", "Quiet", "Performance")
                        val fans = listOf("Auto", "Low", "High")
                        item {
                            YggRow(
                                "Performance mode",
                                trailing = next("mode", modes),
                                trailingColor = YggTheme.colors.accent,
                                onClick = { step("mode") },
                            )
                        }
                        item {
                            YggRow(
                                "Fan",
                                trailing = next("fan", fans),
                                trailingColor = YggTheme.colors.accent,
                                onClick = { step("fan") },
                            )
                        }
                        item { YggRow("Frame rate", trailing = "60 fps") }
                    }
                else ->
                    if (real && device != null) {
                        val ds = device.state
                        if (ds.topBlocked == null) {
                            item { LevelRow("Top screen brightness", ds.topPercent, device.onTop) }
                        } else {
                            item {
                                YggRow(
                                    "Top screen brightness",
                                    detail = ds.topBlocked,
                                    trailing = "Allow",
                                    trailingColor = YggTheme.colors.accent,
                                    onClick = device.onAllowWriteSettings,
                                )
                            }
                        }
                        item {
                            LevelRow(
                                "Bottom screen brightness",
                                ds.bottomPercent,
                                device.onBottom,
                                "Left and Right to change. Applies while Yggdrasil is on this screen.",
                                if (ds.bottomSet) "${ds.bottomPercent}%" else "System",
                            )
                        }
                        item { LevelRow("Volume", ds.volumePercent, device.onVolume) }
                        item { YggRow("Battery", trailing = ds.battery) }
                    } else if (real) {
                        item { YggRow("Brightness, volume and battery", detail = "Not available") }
                    } else {
                        val levels = listOf("Medium", "High", "Low")
                        item {
                            YggRow(
                                "Top brightness",
                                trailing = next("tb", levels),
                                trailingColor = YggTheme.colors.accent,
                                onClick = { step("tb") },
                            )
                        }
                        item {
                            YggRow(
                                "Bottom brightness",
                                trailing = next("bb", levels),
                                trailingColor = YggTheme.colors.accent,
                                onClick = { step("bb") },
                            )
                        }
                        item {
                            YggRow(
                                "Volume",
                                trailing = next("vol", listOf("60%", "80%", "40%")),
                                trailingColor = YggTheme.colors.accent,
                                onClick = { step("vol") },
                            )
                        }
                        item { YggRow("Battery", trailing = "96% · 4 h 10 m", onClick = { onToast("Battery info is real in M2") }) }
                    }
            }
        }
    }
}
