package dev.yggdrasil.featuresettings

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.LocalUiSounds
import dev.yggdrasil.core.design.UiSound
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggSwitch
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.Setting
import dev.yggdrasil.core.model.SettingKind
import dev.yggdrasil.core.model.SettingsCategory

/** Settings: eight categories at a glance. */
@Composable
fun SettingsScreen(categories: List<SettingsCategory>, onOpen: (SettingsCategory) -> Unit, modifier: Modifier = Modifier) {
    val first = remember { FocusRequester() }
    YggPage("Settings", listOf(Hint("B", "Back"), Hint("A", "Open")), modifier, firstFocus = first) {
        YggList {
            items(categories, key = { it.id }) { c ->
                YggRow(
                    c.title,
                    if (c == categories.first()) Modifier.focusRequester(first) else Modifier,
                    detail = c.summary,
                    onClick = { onOpen(c) },
                )
            }
        }
    }
}

/** One category: six rows. Toggles flip, cycling values step through their options, actions ask for confirmation. */
@Composable
fun SettingsPageScreen(
    category: SettingsCategory,
    onChange: (Setting) -> Unit,
    onAction: (Setting) -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    YggPage(category.title, listOf(Hint("B", "Back"), Hint("A", "Change")), modifier, category.summary, first) {
        YggList {
            items(category.rows, key = { it.id }) { s ->
                val sounds = LocalUiSounds.current
                val mod = if (s == category.rows.first()) Modifier.focusRequester(first) else Modifier
                when (s.kind) {
                    SettingKind.Toggle ->
                        YggRow(
                            s.title,
                            mod,
                            onClick = {
                                val next = if (s.value == "on") "off" else "on"
                                sounds.play(if (next == "on") UiSound.On else UiSound.Off)
                                onChange(s.copy(value = next))
                            },
                            leading = { YggSwitch(s.value == "on") },
                        )
                    SettingKind.Cycle ->
                        YggRow(
                            s.title,
                            mod,
                            trailing = s.value,
                            trailingColor = YggTheme.colors.accent,
                            onClick = { onChange(s.copy(value = s.options[(s.options.indexOf(s.value) + 1) % s.options.size])) },
                        )
                    SettingKind.Action -> YggRow(s.title, mod, trailing = "Run", onClick = { onAction(s) })
                }
            }
        }
    }
}
