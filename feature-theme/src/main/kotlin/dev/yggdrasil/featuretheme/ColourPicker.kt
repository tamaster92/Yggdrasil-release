package dev.yggdrasil.featuretheme

import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.ColourMath
import dev.yggdrasil.core.design.Hsv
import dev.yggdrasil.core.design.ThemeParser
import dev.yggdrasil.core.design.YggLevelRow
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTextField
import dev.yggdrasil.core.model.ThemeSettings
import kotlin.math.roundToInt

/** The colour a role has now, what its theme gives it, and the background to judge contrast against. */
internal class PickerColours(val current: Color, val theme: Color, val ground: Color)

private const val PICKER_STEP = 2
private const val HUE_PER_PERCENT = 3.6f
private const val FULL = 100f

/**
 * Sets one colour role exactly: hue, saturation and brightness move with Left and Right, or a hex colour is typed. Each change is
 * written to [ThemeSettings.colours] at once, so both screens show it live. [themeColour] is what the theme itself has, for Reset.
 */
@Composable
internal fun ColourPicker(
    role: String,
    settings: ThemeSettings,
    colours: PickerColours,
    onChange: (ThemeSettings) -> Unit,
    onDone: () -> Unit,
) {
    val label = ThemeSettings.ColourRoles.first { it.first == role }.second
    val current = colours.current
    val themeColour = colours.theme
    val ground = colours.ground
    var hsv by remember(role) { mutableStateOf(ColourMath.toHsv(current)) }
    var typing by remember(role) { mutableStateOf(false) }
    var hexText by remember(role) { mutableStateOf(ColourMath.hex(current)) }
    val colour = ColourMath.fromHsv(hsv)

    fun apply(next: Hsv) {
        hsv = next
        onChange(settings.copy(colours = settings.colours + (role to ColourMath.hex(ColourMath.fromHsv(next)))))
    }
    if (typing) {
        YggTextField(
            hexText,
            {
                hexText = it
                ThemeParser.parseColor(it)?.let { c -> apply(ColourMath.toHsv(c)) }
            },
            "#RRGGBB",
            maxLength = HEX_MAX,
            imeAction = EditorInfo.IME_ACTION_DONE,
            onDone = { typing = false },
        )
        YggRow("Done", detail = "Keep ${ColourMath.hex(colour)}", trailing = "Done", onClick = { typing = false })
        return
    }
    YggRow(
        label,
        detail = if (role == "ground") null else "Contrast with the background ${"%.1f".format(ThemeParser.contrast(colour, ground))} to 1",
        trailing = ColourMath.hex(colour),
        leading = { Box(Modifier.size(SWATCH).background(colour, RoundedCornerShape(SWATCH_RADIUS))) },
    )
    YggLevelRow(
        "Hue",
        (hsv.hue / HUE_PER_PERCENT).roundToInt().coerceIn(0, 100),
        { apply(hsv.copy(hue = it * HUE_PER_PERCENT)) },
        shown = "${hsv.hue.roundToInt()}°",
        showHint = false,
        step = PICKER_STEP,
    )
    YggLevelRow(
        "Saturation",
        (hsv.saturation * FULL).roundToInt(),
        { apply(hsv.copy(saturation = it / FULL)) },
        showHint = false,
        step = PICKER_STEP,
    )
    YggLevelRow(
        "Brightness",
        (hsv.value * FULL).roundToInt(),
        { apply(hsv.copy(value = it / FULL)) },
        showHint = false,
        step = PICKER_STEP,
    )
    YggRow("Type a hex colour", detail = "For example #E8B65C", trailing = "Type", onClick = {
        hexText = ColourMath.hex(colour)
        typing = true
    })
    YggRow("Reset to theme", detail = "Use the colour ${ColourMath.hex(themeColour)} again", trailing = "Reset", onClick = {
        hsv = ColourMath.toHsv(themeColour)
        onChange(settings.copy(colours = settings.colours - role))
    })
    YggRow("Done", trailing = "Done", onClick = onDone)
}

private const val HEX_MAX = 9
private val SWATCH = 28.dp
private val SWATCH_RADIUS = 8.dp
