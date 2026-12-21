package dev.yggdrasil.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** Hue (0 to 360), saturation and brightness (both 0 to 1) of a colour, for the editor's colour picker. */
data class Hsv(val hue: Float, val saturation: Float, val value: Float)

/** Colour conversions the theme editor needs, kept free of Android classes so they can be tested. */
@Suppress("MagicNumber")
object ColourMath {
    fun toHsv(color: Color): Hsv {
        val r = color.red
        val g = color.green
        val b = color.blue
        val max = maxOf(r, g, b)
        val delta = max - minOf(r, g, b)
        val hue =
            when {
                delta == 0f -> 0f
                max == r -> 60f * (((g - b) / delta + 6f) % 6f)
                max == g -> 60f * ((b - r) / delta + 2f)
                else -> 60f * ((r - g) / delta + 4f)
            }
        return Hsv(hue, if (max == 0f) 0f else delta / max, max)
    }

    fun fromHsv(hsv: Hsv): Color {
        val h = ((hsv.hue % 360f) + 360f) % 360f
        val s = hsv.saturation.coerceIn(0f, 1f)
        val v = hsv.value.coerceIn(0f, 1f)
        val c = v * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = v - c
        val (r, g, b) =
            when ((h / 60f).toInt()) {
                0 -> Triple(c, x, 0f)
                1 -> Triple(x, c, 0f)
                2 -> Triple(0f, c, x)
                3 -> Triple(0f, x, c)
                4 -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
        return Color(r + m, g + m, b + m)
    }

    /** `#RRGGBB`, the form a theme file uses. */
    fun hex(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)
}
