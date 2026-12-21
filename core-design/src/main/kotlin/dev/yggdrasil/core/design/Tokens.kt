package dev.yggdrasil.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Colour tokens. Screens read these through [YggTheme]; never hard-code a colour in a screen. */
@Suppress("MagicNumber")
data class YggColors(
    val ground: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val danger: Color,
    val surfaceHigh: Color,
    val track: Color,
    val textSoft: Color,
    /** Roles a theme may pin. Left out, each follows the colour it sits on: tiles the raised surface, popups and the hotbar the surface. */
    val tileOverride: Color? = null,
    val popupOverride: Color? = null,
    val hotbarOverride: Color? = null,
    val backdropOverride: Color? = null,
    val focusOverride: Color? = null,
    val success: Color = Color(0xFF4ADE80),
    val warning: Color = Color(0xFFF5B942),
) {
    val tile: Color get() = tileOverride ?: surfaceRaised
    val popup: Color get() = popupOverride ?: surface
    val hotbar: Color get() = hotbarOverride ?: tile

    /** The top screen's backdrop, which has always been near black whatever the theme. */
    val backdrop: Color get() = backdropOverride ?: DEFAULT_BACKDROP

    /** What a focused thing is outlined, glowed or underlined in. */
    val focus: Color get() = focusOverride ?: accent

    companion object {
        val DEFAULT_BACKDROP = Color(0xFF050506)
    }
}

enum class FocusStyle { Ring, Glow, Underline, Fill }

/** How app icons are cut: as the app drew them, with rounded corners, or as circles. */
enum class IconShape { Original, Rounded, Round }

data class YggShapeTokens(
    val cornerRadius: androidx.compose.ui.unit.Dp,
    val focusRingWidth: androidx.compose.ui.unit.Dp,
    /** Tiles and cards are drawn as an outline instead of a filled surface. */
    val outlineTiles: Boolean = false,
    val focusStyle: FocusStyle = FocusStyle.Ring,
    /** The outline of unfocused tiles when Tiles is Outline. */
    val borderWidth: androidx.compose.ui.unit.Dp = 2.dp,
    /** How far tiles and cards lift off the background. Zero is flat. */
    val shadow: androidx.compose.ui.unit.Dp = 0.dp,
    /** The gap between Home tiles, as a multiple of the usual gap. */
    val tileGap: Float = 1f,
    val iconShape: IconShape = IconShape.Original,
)

data class YggMotionTokens(
    val focusMillis: Int,
    val heroCrossfadeMillis: Int,
    val focusScale: Float,
)

/** The default theme, mirrored by `themes/yggdrasil/theme.json`. */
object YggdrasilTheme {
    val colors =
        YggColors(
            ground = Color(0xFF0B0C10),
            surface = Color(0xFF14161C),
            surfaceRaised = Color(0xFF171920),
            text = Color(0xFFF2F4F8),
            textMuted = Color(0xFFA9ADB8),
            accent = Color(0xFFE8B65C),
            danger = Color(0xFFE5484D),
            surfaceHigh = Color(0xFF262932),
            track = Color(0xFF3A3D48),
            textSoft = Color(0xFFD5D8E0),
        )
    val shapes = YggShapeTokens(cornerRadius = 14.dp, focusRingWidth = 3.dp)
    val motion = YggMotionTokens(focusMillis = 200, heroCrossfadeMillis = 300, focusScale = 1.08f)
}

/** The default theme as a loaded theme, used when no theme file can be read. */
val YggdrasilTheme.def: ThemeDef
    get() = ThemeDef("yggdrasil", "Yggdrasil", "Yggdrasil", colors, shapes, motion)

/** What the app draws with, after the chosen theme and the editor's overrides are combined. */
data class ResolvedTheme(
    val colors: YggColors,
    val shapes: YggShapeTokens,
    val motion: YggMotionTokens,
    val titleFont: String,
    val textScale: Float,
    val images: ThemeImages = ThemeImages(),
)

/** Turns the chosen theme plus the editor's overrides into real tokens. */
@Suppress("MagicNumber", "TooManyFunctions")
object ThemeResolver {
    private val accents =
        mapOf(
            "Gold" to 0xFFE8B65C,
            "Teal" to 0xFF4FD1C5,
            "Rose" to 0xFFF0708A,
            "Violet" to 0xFFA78BFA,
            "Orange" to 0xFFFB923C,
            "Blue" to 0xFF60A5FA,
            "Green" to 0xFF4ADE80,
            "Red" to 0xFFF87171,
        )

    /** The accent colour a name stands for, or null for "Theme". */
    fun accentColor(name: String): Color? = accents[name]?.let { Color(it) }

    private val backgrounds: Map<String, (YggColors) -> YggColors> =
        listOf(
            "Midnight" to longArrayOf(0xFF0B0C10, 0xFF14161C, 0xFF171920, 0xFF262932, 0xFF3A3D48),
            "Ink" to longArrayOf(0xFF050506, 0xFF0D0E12, 0xFF121318, 0xFF1E2027, 0xFF30323C),
            "Plum" to longArrayOf(0xFF120B18, 0xFF1B1224, 0xFF21172C, 0xFF2E2240, 0xFF463A5C),
            "Forest" to longArrayOf(0xFF0A130F, 0xFF111C16, 0xFF16231C, 0xFF22332A, 0xFF36493F),
        ).associate { (name, v) ->
            name to { c: YggColors ->
                c.copy(
                    ground = Color(v[0]),
                    surface = Color(v[1]),
                    surfaceRaised = Color(v[2]),
                    surfaceHigh = Color(v[3]),
                    track = Color(v[4]),
                    text = YggdrasilTheme.colors.text,
                    textMuted = YggdrasilTheme.colors.textMuted,
                    textSoft = YggdrasilTheme.colors.textSoft,
                )
            }
        }

    private val corners = mapOf("Sharp" to 4.dp, "Soft" to 14.dp, "Round" to 26.dp)
    private val gaps = mapOf("Tight" to 0.6f, "Normal" to 1f, "Roomy" to 1.5f)
    private val borders = mapOf("Thin" to 1.dp, "Normal" to 2.dp, "Thick" to 4.dp)
    private val shadows = mapOf("None" to 0.dp, "Soft" to 6.dp, "Deep" to 14.dp)
    private val textSizes = mapOf("Small" to 0.9f, "Normal" to 1f, "Large" to 1.15f)

    fun resolve(settings: dev.yggdrasil.core.model.ThemeSettings, catalogue: ThemeCatalogue = ThemeCatalogue.Fallback): ResolvedTheme {
        val theme = catalogue.byName(settings.preset)
        var colors = backgrounds[settings.background]?.invoke(theme.colors) ?: theme.colors
        accentColor(settings.accent)?.let { colors = colors.copy(accent = it) }
        settings.colours.forEach { (role, hex) -> ThemeParser.parseColor(hex)?.let { colors = withRole(colors, role, it) } }
        val shapes = shapesFor(settings, theme.shapes)
        val motion =
            when (settings.motion) {
                "Full" -> YggdrasilTheme.motion
                "Subtle" -> YggdrasilTheme.motion.copy(focusMillis = 120, focusScale = 1.03f)
                "Off" -> YggMotionTokens(focusMillis = 0, heroCrossfadeMillis = 0, focusScale = 1f)
                else -> theme.motion
            }
        return ResolvedTheme(
            colors,
            shapes,
            motion,
            settings.titleFont.ifEmpty { theme.titleFont },
            textSizes[settings.textSize] ?: theme.textScale,
            imagesFor(settings, theme.images),
        )
    }

    private fun imagesFor(settings: dev.yggdrasil.core.model.ThemeSettings, base: ThemeImages): ThemeImages {
        fun pick(choice: String, themes: String) =
            when (choice) {
                "" -> themes
                "none" -> ""
                else -> choice
            }
        return ThemeImages(
            pick(settings.homeImage, base.home),
            pick(settings.topImage, base.top),
            if (settings.imageDim >= 0) minOf(settings.imageDim, ThemeImages.MAX_DIM) else base.dim,
            if (settings.imageBlur >= 0) minOf(settings.imageBlur, ThemeImages.MAX_BLUR) else base.blur,
        )
    }

    fun colors(settings: dev.yggdrasil.core.model.ThemeSettings, catalogue: ThemeCatalogue = ThemeCatalogue.Fallback) =
        resolve(settings, catalogue).colors

    fun shapes(settings: dev.yggdrasil.core.model.ThemeSettings, catalogue: ThemeCatalogue = ThemeCatalogue.Fallback) =
        resolve(settings, catalogue).shapes

    fun motion(settings: dev.yggdrasil.core.model.ThemeSettings, catalogue: ThemeCatalogue = ThemeCatalogue.Fallback) =
        resolve(settings, catalogue).motion

    /** The current look written out as a theme, for Save theme and Export. */
    fun bake(settings: dev.yggdrasil.core.model.ThemeSettings, catalogue: ThemeCatalogue, name: String, author: String): ThemeDef {
        val r = resolve(settings, catalogue)
        return ThemeDef(
            name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty {
                "my-theme"
            },
            name,
            author,
            r.colors,
            r.shapes,
            r.motion,
            r.titleFont,
            r.textScale,
            r.images,
        )
    }

    /** The editor's chip that matches the value a theme (or override) really has. */
    fun cornerLabel(radius: androidx.compose.ui.unit.Dp) =
        if (radius <= 8.dp) {
            "Sharp"
        } else if (radius <= 20.dp) {
            "Soft"
        } else {
            "Round"
        }

    fun motionLabel(m: YggMotionTokens) =
        if (m.focusScale <= 1f) {
            "Off"
        } else if (m.focusScale < 1.06f) {
            "Subtle"
        } else {
            "Full"
        }

    private fun shapesFor(settings: dev.yggdrasil.core.model.ThemeSettings, base: YggShapeTokens): YggShapeTokens =
        base.copy(
            cornerRadius = corners[settings.corners] ?: base.cornerRadius,
            outlineTiles =
                when (settings.tileStyle) {
                    "Outline" -> true
                    "Filled" -> false
                    else -> base.outlineTiles
                },
            focusStyle = FocusStyle.entries.firstOrNull { it.name == settings.focusStyle } ?: base.focusStyle,
            borderWidth = borders[settings.borderWidth] ?: base.borderWidth,
            shadow = shadows[settings.shadow] ?: base.shadow,
            tileGap = gaps[settings.tileGap] ?: base.tileGap,
            iconShape = IconShape.entries.firstOrNull { it.name == settings.iconShape } ?: base.iconShape,
        )

    /** [colors] with the role the picker names set to [color]. An unknown role changes nothing. */
    fun withRole(colors: YggColors, role: String, color: Color): YggColors =
        when (role) {
            "accent" -> colors.copy(accent = color)
            "focus" -> colors.copy(focusOverride = color)
            "ground" -> colors.copy(ground = color)
            "surface" -> colors.copy(surface = color)
            "tile" -> colors.copy(tileOverride = color)
            "popup" -> colors.copy(popupOverride = color)
            "hotbar" -> colors.copy(hotbarOverride = color)
            "backdrop" -> colors.copy(backdropOverride = color)
            "text" -> colors.copy(text = color)
            "success" -> colors.copy(success = color)
            "warning" -> colors.copy(warning = color)
            "danger" -> colors.copy(danger = color)
            else -> colors
        }

    /** The colour a picker role has right now. */
    fun roleColor(colors: YggColors, role: String): Color =
        when (role) {
            "accent" -> colors.accent
            "focus" -> colors.focus
            "ground" -> colors.ground
            "surface" -> colors.surface
            "tile" -> colors.tile
            "popup" -> colors.popup
            "hotbar" -> colors.hotbar
            "backdrop" -> colors.backdrop
            "text" -> colors.text
            "success" -> colors.success
            "warning" -> colors.warning
            else -> colors.danger
        }

    fun gapLabel(scale: Float) = gaps.minByOrNull { kotlin.math.abs(it.value - scale) }?.key ?: "Normal"

    fun borderLabel(width: androidx.compose.ui.unit.Dp) =
        borders.minByOrNull { kotlin.math.abs(it.value.value - width.value) }?.key ?: "Normal"

    fun shadowLabel(depth: androidx.compose.ui.unit.Dp) =
        shadows.minByOrNull { kotlin.math.abs(it.value.value - depth.value) }?.key ?: "None"

    fun textSizeLabel(scale: Float) = textSizes.minByOrNull { kotlin.math.abs(it.value - scale) }?.key ?: "Normal"

    /** The background chip whose ground colour a theme has, or "Theme" when it matches none. */
    fun backgroundLabel(
        ground: Color,
    ) = backgrounds.entries.firstOrNull { it.value(YggdrasilTheme.colors).ground == ground }?.key ?: "Theme"
}
