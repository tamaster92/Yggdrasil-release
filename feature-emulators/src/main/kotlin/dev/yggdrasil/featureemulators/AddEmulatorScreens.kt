package dev.yggdrasil.featureemulators

import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTextField
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.CoreInfo
import dev.yggdrasil.core.model.DraftKind
import dev.yggdrasil.core.model.EmulatorDraft

/** What each row of the Add emulator form does. */
class AddEmulatorActions(
    val onKind: () -> Unit,
    val onApp: () -> Unit,
    val onCore: () -> Unit,
    val onSystems: () -> Unit,
    val onStyle: () -> Unit,
    val onName: () -> Unit,
    val onSave: () -> Unit,
)

/** What the Add emulator form asks for, one row each; every row opens its own choice, so it works by gamepad alone. */
@Composable
fun AddEmulatorScreen(
    draft: EmulatorDraft,
    systemNames: List<String>,
    actions: AddEmulatorActions,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    val accent = YggTheme.colors.accent
    YggPage("Add emulator", listOf(Hint("B", "Back"), Hint("A", "Choose")), modifier, firstFocus = first) {
        YggList {
            item {
                YggRow(
                    "Type",
                    Modifier.focusRequester(first),
                    detail = "An emulator app of its own, or a core that RetroArch runs",
                    trailing = if (draft.kind == DraftKind.App) "App" else "RetroArch core",
                    trailingColor = accent,
                    onClick = actions.onKind,
                )
            }
            item {
                if (draft.kind == DraftKind.App) {
                    YggRow(
                        "Emulator app",
                        trailing = draft.appName.ifBlank { "Choose" },
                        trailingColor = accent,
                        onClick = actions.onApp,
                    )
                } else {
                    YggRow(
                        "RetroArch core",
                        detail = draft.coreFile.ifBlank { null },
                        trailing = draft.coreTitle.ifBlank { "Choose" },
                        trailingColor = accent,
                        onClick = actions.onCore,
                    )
                }
            }
            item {
                YggRow(
                    "Systems",
                    detail = "The emulator is offered for these systems",
                    trailing = if (systemNames.isEmpty()) "Choose" else systemNames.joinToString(", "),
                    trailingColor = accent,
                    onClick = actions.onSystems,
                )
            }
            if (draft.kind == DraftKind.App) {
                item {
                    YggRow(
                        "Give the game as a",
                        detail = draft.style.detail,
                        trailing = draft.style.label,
                        trailingColor = accent,
                        onClick = actions.onStyle,
                    )
                }
            }
            item { YggRow("Name", trailing = draft.shownName.ifBlank { "Set a name" }, trailingColor = accent, onClick = actions.onName) }
            item { YggRow("Save emulator", trailing = "Save", trailingColor = accent, onClick = actions.onSave) }
        }
    }
}

/** The built-in core list: cores that play the chosen systems come first, and the last row types a core's file name instead. */
@Composable
fun ChooseCoreScreen(
    cores: List<CoreInfo>,
    systemNames: Map<String, String>,
    chosenSystems: Set<String>,
    selectedFile: String,
    onPick: (CoreInfo) -> Unit,
    onType: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    val sorted = cores.sortedBy { if (chosenSystems.isNotEmpty() && it.systems.none { s -> s in chosenSystems }) 1 else 0 }
    YggPage("Choose a core", listOf(Hint("B", "Back"), Hint("A", "Choose")), modifier, "${cores.size} cores", first) {
        YggList {
            itemsIndexed(sorted) { i, c ->
                YggRow(
                    c.title,
                    if (i == 0) Modifier.focusRequester(first) else Modifier,
                    detail = c.systems.joinToString(", ") { systemNames[it] ?: it },
                    trailing = if (c.file == selectedFile) "Selected" else null,
                    trailingColor = YggTheme.colors.accent,
                    onClick = { onPick(c) },
                )
            }
            item {
                YggRow(
                    "Type a file name",
                    detail = "For a core that is not on this list, for example snes9x_libretro_android.so",
                    trailing = "Type",
                    trailingColor = YggTheme.colors.accent,
                    onClick = onType,
                )
            }
        }
    }
}

/** Every system the launcher knows, ticked or not; A flips the one in focus. */
@Composable
fun ChooseSystemsScreen(
    systems: List<Pair<String, String>>,
    chosen: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    YggPage("Choose systems", listOf(Hint("B", "Done"), Hint("A", "Tick")), modifier, "${chosen.size} chosen", first) {
        YggList {
            items(systems, key = { it.first }) { (id, name) ->
                YggRow(
                    name,
                    if (id == systems.first().first) Modifier.focusRequester(first) else Modifier,
                    trailing = if (id in chosen) "\u2713" else null,
                    trailingColor = YggTheme.colors.accent,
                    onClick = { onToggle(id) },
                )
            }
        }
    }
}

/** One line of text typed with the handheld's keyboard (the emulator's name, or a core's file name). */
@Composable
fun TextEntryScreen(
    title: String,
    hint: String,
    value: String,
    onValue: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    YggPage(title, listOf(Hint("B", "Back")), modifier) {
        YggTextField(value, onValue, hint, imeAction = android.view.inputmethod.EditorInfo.IME_ACTION_DONE, onDone = onDone)
        Text("Press the keyboard's check key when you are done.", style = YggTheme.type.label, color = YggTheme.colors.textMuted)
    }
}
