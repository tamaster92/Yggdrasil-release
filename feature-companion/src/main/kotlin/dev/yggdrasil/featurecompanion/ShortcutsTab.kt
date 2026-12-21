package dev.yggdrasil.featurecompanion

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme

/** The Shortcuts tab: held button combinations that press a keyboard key in the game. */
@Composable
internal fun ColumnScope.RealShortcuts(real: CompanionReal) {
    val editor = real.editor
    DisposableEffect(editor) {
        onDispose {
            editor.reset()
            real.recorder.cancel()
        }
    }
    val newCombo = editor.newCombo
    val selected = editor.selected
    when {
        newCombo != null ->
            KeyPicker("Which key should ${editor.newLabel} press?") { choice ->
                real.onAddShortcut(newCombo, choice)
                editor.newCombo = null
            }
        editor.changingKey && selected != null ->
            KeyPicker("Which key should this shortcut press?") { choice ->
                real.onChangeKey(selected, choice)
                editor.changingKey = false
            }
        selected != null -> ShortcutPage(real, editor, selected)
        else -> ShortcutList(real, editor)
    }
}

@Composable
private fun ColumnScope.ShortcutList(real: CompanionReal, editor: ShortcutsEditor) {
    val recording by real.recorder.state.collectAsState()
    YggList(Modifier.weight(1f)) {
        if (!real.serviceOn) {
            item {
                Text(
                    "Shortcuts need the Yggdrasil accessibility service. Switch it on in Android's Accessibility settings.",
                    style = YggTheme.type.body,
                    color = YggTheme.colors.accent,
                )
            }
        }
        item {
            Text(
                "Hold a combination in the game and Yggdrasil presses a keyboard key. " +
                    "Bind that key to save, load or fast forward in the emulator's own settings.",
                style = YggTheme.type.body,
                color = YggTheme.colors.textMuted,
            )
        }
        itemsIndexed(real.shortcuts) { i, s ->
            YggRow(s.combo, detail = "Presses ${s.keyName}", trailing = "Open", onClick = { editor.selected = i })
        }
        item {
            YggRow(
                "Add a shortcut",
                detail = recording.message.ifBlank { "Hold two or more buttons together, then let go" },
                trailing = if (recording.listening) "Listening" else "Record",
                onClick = {
                    if (recording.listening) {
                        real.recorder.cancel()
                    } else {
                        real.recorder.start { keys ->
                            editor.newLabel = real.comboLabel(keys)
                            editor.newCombo = keys
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun ColumnScope.ShortcutPage(real: CompanionReal, editor: ShortcutsEditor, index: Int) {
    val row = real.shortcuts.getOrNull(index)
    if (row == null) {
        editor.selected = null
        return
    }
    YggList(Modifier.weight(1f)) {
        item { Text("${row.combo} presses ${row.keyName}", style = YggTheme.type.heading, color = YggTheme.colors.text) }
        item {
            YggRow("Test", detail = "Presses ${row.keyName} in the game now", trailing = "Send", onClick = { real.onTestShortcut(index) })
        }
        item { YggRow("Change key", detail = "Pick a different keyboard key", trailing = "Pick", onClick = { editor.changingKey = true }) }
        item {
            YggRow("Remove shortcut", trailing = "Remove", onClick = {
                real.onRemoveShortcut(index)
                editor.selected = null
            })
        }
    }
}

@Composable
private fun ColumnScope.KeyPicker(title: String, onPick: (KeyChoice) -> Unit) {
    Text(title, style = YggTheme.type.heading, color = YggTheme.colors.text)
    YggList(Modifier.weight(1f)) {
        items(KeyChoices.All) { c -> YggRow(c.name, trailing = "Use", onClick = { onPick(c) }) }
    }
}
