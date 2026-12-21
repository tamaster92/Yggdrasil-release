package dev.yggdrasil.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Background pictures a theme names, as file names inside the theme's images folder, with how far they are dimmed (percent) and
 * blurred (0 to [MAX_BLUR]). An empty name means no picture for that screen.
 */
data class ThemeImages(
    val home: String = "",
    val top: String = "",
    val dim: Int = DEFAULT_DIM,
    val blur: Int = 0,
) {
    val any: Boolean get() = home.isNotEmpty() || top.isNotEmpty()

    companion object {
        const val DEFAULT_DIM = 40
        const val MAX_DIM = 90
        const val MAX_BLUR = 20
        private val fileName = Regex("""[A-Za-z0-9._-]{1,60}\.(png|jpe?g)""", RegexOption.IGNORE_CASE)

        /** Whether [name] is a plain PNG or JPEG file name, with no folder part. */
        fun valid(name: String): Boolean = fileName.matches(name)
    }
}

enum class BackdropKind { Home, Top }

/** The pictures once loaded and sized for their screens. [dim] is the 0 to 1 strength of the background colour laid over them. */
class Backdrops(val home: ImageBitmap? = null, val top: ImageBitmap? = null, val dim: Float = 0f) {
    companion object {
        val None = Backdrops()
    }
}

internal val LocalBackdrops = staticCompositionLocalOf { Backdrops.None }

/**
 * Draws the theme's picture for [kind] over the plain background colour, cropped to fill and dimmed. Put it right after
 * `.background(ground)`. With no picture it does nothing, so a theme without images looks as it always did.
 */
@Composable
fun Modifier.themeBackdrop(kind: BackdropKind): Modifier {
    val backdrops = LocalBackdrops.current
    val image = (if (kind == BackdropKind.Home) backdrops.home else backdrops.top) ?: return this
    val ground = YggTheme.colors.ground
    val dim = backdrops.dim
    return drawBehind {
        val scale = maxOf(size.width / image.width, size.height / image.height)
        val w = (image.width * scale).toInt()
        val h = (image.height * scale).toInt()
        drawImage(
            image,
            IntOffset.Zero,
            IntSize(image.width, image.height),
            IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
            IntSize(w, h),
            filterQuality = FilterQuality.High,
        )
        if (dim > 0f) drawRect(ground.copy(alpha = dim))
    }
}
