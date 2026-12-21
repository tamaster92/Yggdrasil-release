package dev.yggdrasil.core.design

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Bebas Neue for titles, Inter (variable) for interface text, plus Source Serif 4 and JetBrains Mono (both variable) for the
 * theme editor's Serif and Mono title fonts. All are bundled, licences in `assets/licenses/`.
 */
object YggFonts {
    val title = FontFamily(Font(R.font.bebas_neue_regular))

    @OptIn(ExperimentalTextApi::class)
    @Suppress("MagicNumber")
    private fun variable(resId: Int) =
        FontFamily(
            listOf(400, 500, 600, 700).map { weight ->
                Font(
                    resId = resId,
                    weight = FontWeight(weight),
                    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
                )
            },
        )

    val ui = variable(R.font.inter_variable)

    val serif = variable(R.font.source_serif_4_variable)

    val mono = variable(R.font.jetbrains_mono_variable)

    val pixel = FontFamily(Font(R.font.press_start_2p_regular))

    val orbitron = variable(R.font.orbitron_variable)

    val oswald = variable(R.font.oswald_variable)

    val playfair = variable(R.font.playfair_display_variable)

    val silkscreen = FontFamily(Font(R.font.silkscreen_regular))

    val terminal = FontFamily(Font(R.font.vt323_regular))

    val bungee = FontFamily(Font(R.font.bungee_regular))

    val audiowide = FontFamily(Font(R.font.audiowide_regular))
}

/** The title fonts the editor offers. */
fun titleFamily(name: String): FontFamily =
    when (name) {
        "Inter" -> YggFonts.ui
        "Serif" -> YggFonts.serif
        "Mono" -> YggFonts.mono
        "Pixel" -> YggFonts.pixel
        "Orbitron" -> YggFonts.orbitron
        "Oswald" -> YggFonts.oswald
        "Playfair" -> YggFonts.playfair
        "Silkscreen" -> YggFonts.silkscreen
        "Terminal" -> YggFonts.terminal
        "Bungee" -> YggFonts.bungee
        "Audiowide" -> YggFonts.audiowide
        else -> YggFonts.title
    }

/** Wide fonts get smaller titles, so a title that fits in Bebas Neue still fits. */
@Suppress("MagicNumber")
private fun titleScale(name: String): Float =
    when (name) {
        "Pixel" -> 0.55f
        "Silkscreen" -> 0.7f
        "Terminal" -> 1.15f
        "Bungee" -> 0.8f
        "Audiowide" -> 0.85f
        "Orbitron" -> 0.8f
        "Playfair" -> 0.9f
        else -> 1f
    }

data class YggTypography(
    val display: TextStyle,
    val title: TextStyle,
    val heading: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val mono: TextStyle,
)

fun yggTypography(titleFont: String = DEFAULT_TITLE_FONT): YggTypography =
    YggTypography(
        display =
            TextStyle(
                fontFamily = titleFamily(titleFont),
                fontSize = (64 * titleScale(titleFont)).sp,
                letterSpacing = if (titleFont == DEFAULT_TITLE_FONT) 2.sp else 0.sp,
            ),
        title =
            TextStyle(
                fontFamily = titleFamily(titleFont),
                fontSize = (36 * titleScale(titleFont)).sp,
                letterSpacing = if (titleFont == DEFAULT_TITLE_FONT) 1.sp else 0.sp,
            ),
        heading = TextStyle(fontFamily = YggFonts.ui, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
        body = TextStyle(fontFamily = YggFonts.ui, fontWeight = FontWeight.Normal, fontSize = 16.sp),
        label = TextStyle(fontFamily = YggFonts.ui, fontWeight = FontWeight.Medium, fontSize = 13.sp),
        mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
    )
