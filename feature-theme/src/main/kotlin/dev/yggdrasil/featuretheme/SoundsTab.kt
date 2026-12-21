package dev.yggdrasil.featuretheme

import androidx.compose.runtime.Composable
import dev.yggdrasil.core.design.ThemeSounds
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.model.ThemeSettings

private fun label(name: String) = if (name == ThemeSounds.MUSIC) "Music track" else name.replaceFirstChar { it.uppercase() }

private fun status(name: String, settings: ThemeSettings, themeSupplies: Set<String>): String =
    when {
        settings.sounds[name]?.startsWith("app:") == true -> "Your file"
        name in themeSupplies -> "From the theme"
        name == ThemeSounds.MUSIC -> "None"
        else -> "Built-in"
    }

/**
 * The interface sounds and the music track. A sound opens its own page: play it, choose a WAV or OGG file to replace it, or go
 * back to the theme's own (or the built-in) one. [open] is the sound being edited, or null for the list.
 */
@Composable
internal fun SoundsTab(
    settings: ThemeSettings,
    themeSupplies: Set<String>,
    open: String?,
    onOpen: (String?) -> Unit,
    onChange: (ThemeSettings) -> Unit,
    actions: ThemeActions,
) {
    if (open == null) {
        ThemeSounds.names.forEach { name ->
            YggRow(label(name), detail = status(name, settings, themeSupplies), trailing = "Edit", onClick = { onOpen(name) })
        }
        return
    }
    val own =
        if (open in themeSupplies) {
            "the theme's sound"
        } else if (open == ThemeSounds.MUSIC) {
            "no track"
        } else {
            "the built-in sound"
        }
    YggRow(label(open), detail = status(open, settings, themeSupplies))
    if (open != ThemeSounds.MUSIC) YggRow("Play", trailing = "Play", onClick = { actions.playSound(open) })
    val kinds = if (open == ThemeSounds.MUSIC) "OGG or MP3, up to 5 MB" else "WAV or OGG, up to 300 KB"
    YggRow("Choose a file", detail = kinds, trailing = "Choose", onClick = { actions.pickSound(open) })
    if (open in settings.sounds) {
        YggRow("Use $own", trailing = "Use", onClick = { onChange(settings.copy(sounds = settings.sounds - open)) })
    }
    YggRow("Done", trailing = "Done", onClick = { onOpen(null) })
}
