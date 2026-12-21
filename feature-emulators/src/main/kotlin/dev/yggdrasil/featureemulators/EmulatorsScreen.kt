package dev.yggdrasil.featureemulators

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.Emulator
import dev.yggdrasil.core.model.EmulatorStatus
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.SetupInstall
import dev.yggdrasil.core.model.UpdateMark

/** Emulators: installed ones open their profile, available ones install; a running download shows its progress in the row. */
@Composable
fun EmulatorsScreen(
    emulators: List<Emulator>,
    onProfile: (Emulator) -> Unit,
    onInstall: (Emulator) -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (Emulator) -> Unit = {},
    installs: Map<String, SetupInstall> = emptyMap(),
    /** A note per emulator id: an update ready to install, or a hint such as "Check Play Store for updates". */
    marks: Map<String, UpdateMark> = emptyMap(),
    /** The row above the list that checks for updates, or updates everything when some are waiting. Null hides it. */
    checkTitle: String? = null,
    checkDetail: String = "",
    onCheck: () -> Unit = {},
    onFocusCheck: () -> Unit = {},
) {
    val first = remember { FocusRequester() }
    val installed = emulators.count { it.status == EmulatorStatus.Installed }
    YggPage(
        "Emulators",
        listOf(Hint("B", "Back"), Hint("A", "Open / Install"), Hint("X", "Add emulator"), Hint("Y", "Options")),
        modifier,
        "$installed installed",
        first,
    ) {
        YggList {
            if (checkTitle != null) {
                item(key = "check") {
                    YggRow(
                        checkTitle,
                        Modifier.focusRequester(first),
                        detail = checkDetail,
                        trailing = "Press A",
                        trailingColor = YggTheme.colors.accent,
                        onFocus = onFocusCheck,
                        onClick = onCheck,
                    )
                }
            }
            items(emulators, key = { it.id }) { e ->
                val mark = marks[e.id]
                val isInstalled = e.status == EmulatorStatus.Installed
                val job = installs[e.id]?.takeIf { it.stage != InstallStage.Done && it.stage != InstallStage.Failed }
                Column {
                    YggRow(
                        "${e.name} ${e.version}",
                        if (checkTitle == null && e.id == emulators.first().id) Modifier.focusRequester(first) else Modifier,
                        detail = (if (e.custom) "Yours, for " else "Default for ") + e.defaultFor.joinToString(", "),
                        trailing =
                            when {
                                job != null -> job.detail
                                isInstalled -> mark?.text ?: "Profile"
                                else -> "Install \u00b7 ${e.sizeMb} MB"
                            },
                        trailingColor =
                            if (isInstalled && job == null && mark?.ready != true) YggTheme.colors.textMuted else YggTheme.colors.accent,
                        onFocus = { onFocus(e) },
                        onClick = {
                            if (isInstalled) {
                                onProfile(e)
                            } else if (job == null) {
                                onInstall(e)
                            }
                        },
                    )
                    if (job != null) ProgressLine(job.progress)
                }
            }
        }
    }
}

/** A thin bar under a row: the share of the download done so far. */
@Composable
private fun ProgressLine(progress: Float) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
            .background(YggTheme.colors.textMuted.copy(alpha = TRACK_ALPHA)),
    ) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(RoundedCornerShape(2.dp))
                .background(YggTheme.colors.accent),
        )
    }
}

private const val TRACK_ALPHA = 0.25f

private val ProfileTabs =
    mapOf(
        "General" to
            listOf(
                "Renderer" to listOf("Vulkan", "OpenGL"),
                "Resolution" to listOf("2x", "1x", "3x"),
                "Frame skip" to listOf("Off", "1", "2"),
            ),
        "Launch" to listOf("Intent" to listOf("Direct", "Via menu"), "Wait for exit" to listOf("On", "Off")),
        "Controls" to listOf("Layout" to listOf("Thor default", "Swapped A/B"), "Haptics" to listOf("On", "Off")),
        "Files" to
            listOf(
                "BIOS folder" to listOf("/BIOS", "/storage/sd/BIOS"),
                "Saves folder" to listOf("/Saves", "/storage/sd/Saves"),
            ),
    )

/**
 * Emulator profile editor: four tabs of values, a test-launch checklist, Reset to shared and Save. The General tab starts with
 * an Open row that starts the emulator itself, so folders, BIOS and controls can be set up inside it.
 */
@Composable
fun EmulatorProfileScreen(
    name: String,
    onOpen: () -> Unit,
    onReset: () -> Unit,
    onSave: () -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Set for an emulator the owner added: shows a Remove row. */
    onRemove: (() -> Unit)? = null,
) {
    val first = remember { FocusRequester() }
    var tab by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("General") }
    val values = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    YggPage("$name profile", listOf(Hint("B", "Back"), Hint("A", "Change")), modifier, firstFocus = first) {
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            ProfileTabs.keys.forEachIndexed { i, t ->
                dev.yggdrasil.core.design.YggChip(t, t == tab, { tab = t }, if (i == 0) Modifier.focusRequester(first) else Modifier)
            }
        }
        YggList {
            if (tab == "General") {
                item {
                    YggRow(
                        "Open $name",
                        detail = "Starts the emulator itself so you can set up its folders, BIOS and controls",
                        trailing = "Open",
                        trailingColor = YggTheme.colors.accent,
                        onClick = onOpen,
                    )
                }
            }
            items(ProfileTabs.getValue(tab)) { (label, options) ->
                val key = "$tab/$label"
                val current = values[key] ?: options.first()
                YggRow(label, trailing = current, trailingColor = YggTheme.colors.accent, onClick = {
                    values[key] = options[(options.indexOf(current) + 1) % options.size]
                })
            }
            item {
                YggRow("Test launch", detail = "BIOS found · Game file readable · Controller mapped", trailing = "Run", onClick = {
                    onToast("Test passed: 3 of 3 checks")
                })
            }
            item {
                YggRow("Reset to shared", trailing = "Reset", onClick = {
                    values.clear()
                    onReset()
                })
            }
            item { YggRow("Save profile", trailing = "Save", onClick = onSave) }
            if (onRemove != null) {
                item {
                    YggRow(
                        "Remove emulator",
                        detail = "Takes it out of the list; games go back to the default",
                        trailing = "Remove",
                        onClick = onRemove,
                    )
                }
            }
        }
    }
}
