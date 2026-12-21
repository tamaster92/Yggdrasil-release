package dev.yggdrasil.featuretheme

import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.ColourMath
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.ThemeCatalogue
import dev.yggdrasil.core.design.ThemeResolver
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggColors
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTextField
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.ThemeSettings

private val Tabs = listOf("Colours", "Type", "Shape", "Images", "Sounds", "Share")

/** What the Share tab and the theme folders can do. Each returns a short message for the toast. */
class ThemeActions(
    val reload: () -> Unit,
    val save: (name: String, settings: ThemeSettings) -> String,
    val export: (name: String, settings: ThemeSettings) -> String,
    val importable: () -> List<String>,
    val import: (fileName: String) -> String,
    val backup: () -> String,
    /** Opens the share sheet for the current look; returns a toast message, or "" when the sheet opened. */
    val share: (name: String, settings: ThemeSettings) -> String = { _, _ -> "" },
    /** Opens Android's file picker to import a theme file from anywhere. */
    val pickImport: () -> Unit = {},
    /** Opens Android's picture picker for the Home ("home") or top screen ("top") background. */
    val pickImage: (kind: String) -> Unit = {},
    /** Hides the Home or top screen background picture. */
    val clearImage: (kind: String) -> Unit = {},
    /** Plays the interface sound [name] now, so the editor can let you hear it. */
    val playSound: (name: String) -> Unit = {},
    /** Opens Android's file picker for a sound or the music track. */
    val pickSound: (name: String) -> Unit = {},
    /** The sounds the theme with this id supplies itself. */
    val themeSupplies: (themeId: String) -> Set<String> = { emptySet() },
)

/** Theme editor. Every change is live on both screens at once; the top screen draws a small home from the tokens being edited. */
@Composable
fun ThemeScreen(
    settings: ThemeSettings,
    themes: ThemeCatalogue,
    onChange: (ThemeSettings) -> Unit,
    onToast: (String) -> Unit,
    actions: ThemeActions,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    var tab by remember { mutableStateOf("Colours") }
    var name by remember { mutableStateOf("My Theme") }
    var typing by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<String?>(null) }
    var soundOpen by remember { mutableStateOf<String?>(null) }
    val theme = themes.byName(settings.preset)
    YggPage("Theme", listOf(Hint("B", "Back"), Hint("A", "Choose")), modifier, "Changes apply live", first, scrolls = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tabs.forEachIndexed { i, t -> YggChip(t, t == tab, { tab = t }, if (i == 0) Modifier.focusRequester(first) else Modifier) }
        }
        when (tab) {
            "Colours" -> {
                val colours = ThemeResolver.colors(settings, themes)
                val role = picking
                if (role == null) {
                    ColoursTab(settings, themes, colours, onChange, actions.reload) { picking = it }
                } else {
                    val own = ThemeResolver.colors(settings.copy(colours = emptyMap()), themes)
                    val picker = PickerColours(ThemeResolver.roleColor(colours, role), ThemeResolver.roleColor(own, role), colours.ground)
                    ColourPicker(role, settings, picker, onChange) { picking = null }
                }
            }
            "Type" -> {
                Chips(
                    "Title font",
                    ThemeSettings.TitleFonts,
                    settings.titleFont.ifEmpty { theme.titleFont },
                ) { onChange(settings.copy(titleFont = it)) }
                Chips("Text size", ThemeSettings.TextSizes, settings.textSize.ifEmpty { ThemeResolver.textSizeLabel(theme.textScale) }) {
                    onChange(settings.copy(textSize = it))
                }
            }
            "Sounds" -> SoundsTab(settings, actions.themeSupplies(theme.id), soundOpen, { soundOpen = it }, onChange, actions)
            "Images" -> ImagesTab(settings, ThemeResolver.resolve(settings, themes).images, onChange, actions)
            "Shape" -> {
                Chips("Corners", ThemeSettings.Corners, settings.corners.ifEmpty { ThemeResolver.cornerLabel(theme.shapes.cornerRadius) }) {
                    onChange(settings.copy(corners = it))
                }
                Chips(
                    "Tiles",
                    ThemeSettings.TileStyles,
                    settings.tileStyle.ifEmpty { if (theme.shapes.outlineTiles) "Outline" else "Filled" },
                ) {
                    onChange(settings.copy(tileStyle = it))
                }
                Chips("Motion", ThemeSettings.Motions, settings.motion.ifEmpty { ThemeResolver.motionLabel(theme.motion) }) {
                    onChange(settings.copy(motion = it))
                }
                Chips("Focus", ThemeSettings.FocusStyles, settings.focusStyle.ifEmpty { theme.shapes.focusStyle.name }) {
                    onChange(settings.copy(focusStyle = it))
                }
                Chips("Tile gap", ThemeSettings.TileGaps, settings.tileGap.ifEmpty { ThemeResolver.gapLabel(theme.shapes.tileGap) }) {
                    onChange(settings.copy(tileGap = it))
                }
                Chips(
                    "Outline",
                    ThemeSettings.Borders,
                    settings.borderWidth.ifEmpty { ThemeResolver.borderLabel(theme.shapes.borderWidth) },
                ) {
                    onChange(settings.copy(borderWidth = it))
                }
                Chips("Shadow", ThemeSettings.Shadows, settings.shadow.ifEmpty { ThemeResolver.shadowLabel(theme.shapes.shadow) }) {
                    onChange(settings.copy(shadow = it))
                }
                Chips("App icons", ThemeSettings.IconShapes, settings.iconShape.ifEmpty { theme.shapes.iconShape.name }) {
                    onChange(settings.copy(iconShape = it))
                }
            }
            else -> ShareTab(name, typing, importing, { name = it }, { typing = it }, { importing = it }, settings, onToast, actions)
        }
        if (!typing && !importing) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YggChip("Reset", false, {
                    onChange(ThemeSettings())
                    onToast("Theme reset")
                })
                YggChip("Save theme", false, { onToast(actions.save(name, settings)) })
            }
        }
    }
}

@Composable
private fun ColoursTab(
    settings: ThemeSettings,
    themes: ThemeCatalogue,
    colours: YggColors,
    onChange: (ThemeSettings) -> Unit,
    onReload: () -> Unit,
    onPick: (String) -> Unit,
) {
    // Picking another theme starts from that theme as its file says, so earlier overrides do not hide it.
    Chips("Theme", themes.themes.map { it.name }, themes.byName(settings.preset).name) { onChange(ThemeSettings(preset = it)) }
    Chips("Accent", ThemeSettings.Accents, settings.accent) { onChange(settings.copy(accent = it)) }
    Chips("Background", ThemeSettings.Backgrounds, settings.background) { onChange(settings.copy(background = it)) }
    ThemeSettings.ColourRoles.forEach { (role, label) ->
        YggRow(
            label,
            detail = if (role in settings.colours) "Changed" else null,
            trailing = ColourMath.hex(ThemeResolver.roleColor(colours, role)),
            onClick = { onPick(role) },
            leading = { Box(Modifier.size(SWATCH).background(ThemeResolver.roleColor(colours, role), RoundedCornerShape(SWATCH_RADIUS))) },
        )
    }
    val n = themes.problems.size
    YggRow(
        if (n == 0) "Theme files" else "$n note${if (n == 1) "" else "s"} about theme files",
        detail = themes.problems.firstOrNull()?.let { "${it.folder}: ${it.message}" } ?: "Folders in Yggdrasil/themes on shared storage",
        trailing = "Reload",
        onClick = onReload,
    )
}

@Composable
@Suppress("LongParameterList")
private fun ShareTab(
    name: String,
    typing: Boolean,
    importing: Boolean,
    onName: (String) -> Unit,
    onTyping: (Boolean) -> Unit,
    onImporting: (Boolean) -> Unit,
    settings: ThemeSettings,
    onToast: (String) -> Unit,
    actions: ThemeActions,
) {
    if (typing) {
        YggTextField(name, onName, "Type a name…", imeAction = EditorInfo.IME_ACTION_DONE, onDone = { onTyping(false) })
        YggRow("Done", detail = "Keep the name \"$name\"", trailing = "Done", onClick = { onTyping(false) })
        return
    }
    val files = remember { actions.importable() }
    if (importing) {
        files.take(MAX_IMPORTS).forEach { f ->
            YggRow(f, trailing = "Import", onClick = {
                onToast(actions.import(f))
                onImporting(false)
            })
        }
        YggRow("Cancel", onClick = { onImporting(false) })
        return
    }
    YggRow("Name", detail = "Used for Save theme and Export", trailing = name, onClick = { onTyping(true) })
    YggRow("Share", detail = "Sends the theme, with its widgets, as a .yggtheme file", trailing = "Share", onClick = {
        actions.share(name, settings).takeIf { it.isNotEmpty() }?.let(onToast)
    })
    YggRow("Export", detail = "Writes the theme as a .yggtheme file in Downloads", trailing = "Export", onClick = {
        onToast(actions.export(name, settings))
    })
    YggRow(
        "Import from a file",
        detail = "Choose a .yggtheme file from anywhere on the device",
        trailing = "Choose",
        onClick = actions.pickImport,
    )
    YggRow("Back up all themes", detail = "Copies your theme folders to Yggdrasil/Backups", trailing = "Back up", onClick = {
        onToast(actions.backup())
    })
    YggRow(
        "Import from Downloads",
        detail =
            if (files.isEmpty()) "No .yggtheme files in Downloads or Yggdrasil/themes" else "Choose a file to add",
        trailing = if (files.isEmpty()) "" else "${files.size} file${if (files.size == 1) "" else "s"}",
        onClick = if (files.isEmpty()) null else ({ onImporting(true) }),
    )
}

private const val MAX_IMPORTS = 6
private val SWATCH = 22.dp
private val SWATCH_RADIUS = 6.dp

@Composable
private fun Chips(label: String, options: List<String>, selected: String, onPick: (String) -> Unit) {
    Text(label, style = YggTheme.type.label, color = YggTheme.colors.textMuted)
    val scroll = rememberScrollState()
    Row(
        // The padding sits inside the scroller so a focused chip's ring and growth are not cut off at the row's edges.
        Modifier.fadeWhenMore(scroll.canScrollForward).horizontalScroll(scroll).padding(horizontal = CHIP_ROOM, vertical = CHIP_ROOM),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { YggChip(it, it == selected, { onPick(it) }) }
    }
}

/** Fades the right edge while the row has more chips to scroll to, so a cut-off chip reads as "more". */
private fun Modifier.fadeWhenMore(more: Boolean): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            if (more) {
                val fade = FADE_WIDTH.toPx()
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - fade, endX = size.width),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

private val FADE_WIDTH = 48.dp
private val CHIP_ROOM = 6.dp
