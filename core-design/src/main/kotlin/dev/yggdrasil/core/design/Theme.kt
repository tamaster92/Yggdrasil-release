package dev.yggdrasil.core.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

private val LocalColors = androidx.compose.runtime.compositionLocalOf { YggdrasilTheme.colors }
private val LocalShapes = androidx.compose.runtime.compositionLocalOf { YggdrasilTheme.shapes }
private val LocalMotion = staticCompositionLocalOf { YggdrasilTheme.motion }
private val LocalType = staticCompositionLocalOf<YggTypography> { error("YggTheme not provided") }

/** Entry point to the tokens: `YggTheme.colors.accent`, `YggTheme.type.title`. */
object YggTheme {
    val colors: YggColors
        @Composable @ReadOnlyComposable
        get() = LocalColors.current
    val shapes: YggShapeTokens
        @Composable @ReadOnlyComposable
        get() = LocalShapes.current
    val motion: YggMotionTokens
        @Composable @ReadOnlyComposable
        get() = LocalMotion.current
    val type: YggTypography
        @Composable @ReadOnlyComposable
        get() = LocalType.current
}

@Composable
fun YggTheme(
    colors: YggColors = YggdrasilTheme.colors,
    shapes: YggShapeTokens = YggdrasilTheme.shapes,
    motion: YggMotionTokens = YggdrasilTheme.motion,
    titleFont: String = DEFAULT_TITLE_FONT,
    textScale: Float = 1f,
    backdrops: Backdrops = Backdrops.None,
    content: @Composable () -> Unit,
) {
    val scheme =
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.ground,
            background = colors.ground,
            onBackground = colors.text,
            surface = colors.surface,
            onSurface = colors.text,
            error = colors.danger,
        )
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalShapes provides shapes,
        LocalMotion provides motion,
        LocalBackdrops provides backdrops,
        LocalType provides remember(titleFont) { yggTypography(titleFont) },
        LocalDensity provides Density(LocalDensity.current.density, LocalDensity.current.fontScale * textScale),
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** True while a screen is handing focus back to a tile, so a tile that gets it for a moment on the way does not show the ring. */
val LocalFocusRingHidden = androidx.compose.runtime.compositionLocalOf { false }

/** Focusable with the gold ring and 1.08 scale from the design tokens. */
@Composable
fun Modifier.yggFocusable(
    onClick: (() -> Unit)? = null,
    shapeRadiusScale: Float = 1f,
    background: Color = YggTheme.colors.tile,
    cornerRadius: androidx.compose.ui.unit.Dp = YggTheme.shapes.cornerRadius,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val rawFocus by source.collectIsFocusedAsState()
    val focused = rawFocus && !LocalFocusRingHidden.current
    val sounds = LocalUiSounds.current
    // A soft tick when focus lands here, but not while a screen is only handing focus back to a tile.
    androidx.compose.runtime.LaunchedEffect(focused) { if (focused) sounds.play(UiSound.Focus) }
    val motion = YggTheme.motion
    val scale by animateFloatAsState(
        targetValue = if (focused) motion.focusScale else 1f,
        animationSpec = tween(motion.focusMillis),
        label = "focusScale",
    )
    return this
        .graphicsLayer {
            // A wide row must not grow past the screen edge: cap how far it can grow sideways.
            val room = if (size.width > 0f) 1f + MAX_FOCUS_GROW.toPx() / size.width else scale
            scaleX = minOf(scale, room)
            scaleY = scale
        }
        .yggTileLook(focused, background, shapeRadiusScale, cornerRadius)
        .then(
            if (onClick != null) {
                Modifier.clickable(interactionSource = source, indication = null) {
                    sounds.play(UiSound.Select)
                    onClick()
                }
            } else {
                Modifier.focusable(interactionSource = source)
            },
        )
}

/**
 * How a tile looks under the current theme: shadow, fill, outline and the focus style when [focused]. Shared by real tiles and the
 * theme editor's preview on the top screen, so the preview always draws what the tiles will.
 */
@Composable
fun Modifier.yggTileLook(
    focused: Boolean,
    background: Color = YggTheme.colors.tile,
    shapeRadiusScale: Float = 1f,
    cornerRadius: androidx.compose.ui.unit.Dp = YggTheme.shapes.cornerRadius,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius * shapeRadiusScale)
    // Outline style replaces surface fills only; an accent fill (a selected chip) stays filled so its text stays readable.
    val outline = YggTheme.shapes.outlineTiles && background != YggTheme.colors.accent
    val shapes = YggTheme.shapes
    val focusColor = YggTheme.colors.focus
    val trackColor = YggTheme.colors.track
    return this
        .then(if (shapes.shadow > 0.dp && !outline) Modifier.shadow(shapes.shadow, shape, clip = false) else Modifier)
        .then(if (background == Color.Unspecified || outline) Modifier else Modifier.background(background, shape))
        .then(
            when {
                focused && shapes.focusStyle == FocusStyle.Glow ->
                    Modifier.shadow(GLOW_DEPTH, shape, clip = false, ambientColor = focusColor, spotColor = focusColor)
                        .border(GLOW_EDGE, focusColor.copy(alpha = GLOW_EDGE_ALPHA), shape)
                // Drawn over the content, not behind it, so a tile with a full-bleed picture still shows the fill and the underline.
                focused && shapes.focusStyle == FocusStyle.Fill ->
                    Modifier.drawWithContent {
                        drawContent()
                        val corner = CornerRadius(shape.topStart.toPx(size, this))
                        drawRoundRect(focusColor.copy(alpha = FILL_ALPHA), cornerRadius = corner)
                    }
                focused && shapes.focusStyle == FocusStyle.Underline ->
                    Modifier.drawWithContent {
                        drawContent()
                        val line = UNDERLINE.toPx()
                        val inset = size.width * UNDERLINE_INSET
                        drawLine(
                            focusColor,
                            Offset(inset, size.height - line),
                            Offset(size.width - inset, size.height - line),
                            line,
                            StrokeCap.Round,
                        )
                    }
                focused -> Modifier.border(shapes.focusRingWidth, focusColor, shape)
                outline -> Modifier.border(shapes.borderWidth, trackColor, shape)
                else -> Modifier
            },
        )
}

private val GLOW_DEPTH = 14.dp
private val GLOW_EDGE = 2.dp
private val UNDERLINE = 3.dp
private const val GLOW_EDGE_ALPHA = 0.7f
private const val FILL_ALPHA = 0.3f
private const val UNDERLINE_INSET = 0.1f

/** The most a focused wide row grows sideways, in total, so its ring stays on screen. */
private val MAX_FOCUS_GROW = 24.dp
