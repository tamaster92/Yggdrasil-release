package dev.yggdrasil.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.yggdrasil.core.model.CoverPalette
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import java.io.File

private fun Long.color() = Color(this)

/** Generated cover: a gradient, a sun and mountains, plus the title in Bebas Neue. No real art anywhere. */
@Composable
fun GeneratedCover(title: String, palette: CoverPalette, modifier: Modifier = Modifier, showTitle: Boolean = true) {
    Box(
        modifier
            .clip(RoundedCornerShape(YggTheme.shapes.cornerRadius - 2.dp))
            .background(Brush.linearGradient(listOf(palette.cover1.color(), palette.cover2.color()))),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                palette.sun.color().copy(alpha = 0.55f),
                radius = size.width * 0.22f,
                center = Offset(size.width * 0.65f, size.height * 0.32f),
            )
            val h = size.height
            val w = size.width
            val ridge =
                Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, h * 0.72f)
                    when (palette.shape) {
                        0 -> {
                            lineTo(w * 0.35f, h * 0.55f)
                            lineTo(w * 0.6f, h * 0.7f)
                            lineTo(w * 0.85f, h * 0.5f)
                            lineTo(w, h * 0.65f)
                        }
                        1 -> {
                            lineTo(w * 0.25f, h * 0.6f)
                            lineTo(w * 0.5f, h * 0.68f)
                            lineTo(w * 0.75f, h * 0.52f)
                            lineTo(w, h * 0.7f)
                        }
                        else -> {
                            lineTo(w * 0.4f, h * 0.62f)
                            lineTo(w * 0.7f, h * 0.74f)
                            lineTo(w, h * 0.58f)
                        }
                    }
                    lineTo(w, h)
                    close()
                }
            drawPath(ridge, Color(0xFF0A0A12).copy(alpha = 0.45f))
        }
        if (showTitle) {
            Text(
                title.uppercase(),
                style = YggTheme.type.title.copy(fontSize = 15.sp, lineHeight = 15.sp, textAlign = TextAlign.Start),
                color = YggTheme.colors.text,
                maxLines = 3,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
            )
        }
    }
}

/** System glyph drawn from the SVG path data on a 64x64 viewport. */
@Composable
fun SystemIcon(system: GameSystem, modifier: Modifier = Modifier, color: Color = system.tileFg.color()) {
    val path = remember(system.iconPath) { PathParser().parsePathString(system.iconPath).toPath() }
    Canvas(modifier) {
        val factor = size.minDimension / ICON_VIEWPORT
        scale(factor, factor, pivot = Offset.Zero) {
            drawPath(
                path,
                color,
                style =
                    androidx.compose.ui.graphics.drawscope.Stroke(
                        width = ICON_STROKE,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    ),
            )
        }
    }
}

private const val ICON_VIEWPORT = 64f
private const val ICON_STROKE = 3f

/** Stroked glyph from SVG path data, for icons like the trophy. [viewport] is the SVG viewBox size. */
@Composable
fun StrokeIcon(pathData: String, viewport: Float, color: Color, modifier: Modifier = Modifier, strokeWidth: Float = 2f) {
    val path = remember(pathData) { PathParser().parsePathString(pathData).toPath() }
    Canvas(modifier) {
        val factor = size.minDimension / viewport
        scale(factor, factor, pivot = Offset.Zero) {
            drawPath(
                path,
                color,
                style =
                    androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeWidth,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round,
                    ),
            )
        }
    }
}

/** The generated cover with the app's own icon on it, for an Android game that has no downloaded art yet. */
@Composable
private fun AppIconCover(game: Game, packageName: String, modifier: Modifier, showTitle: Boolean) {
    Box(modifier, contentAlignment = Alignment.Center) {
        GeneratedCover(game.title, game.palette, Modifier.fillMaxSize(), showTitle)
        AppIcon(packageName, Modifier.fillMaxSize(ICON_COVER_SHARE).clip(RoundedCornerShape(ICON_CORNER)), fallback = {})
    }
}

private const val ICON_COVER_SHARE = 0.5f
private val ICON_CORNER = 16.dp

/** A game's cover: the downloaded art when there is some, otherwise the generated one. */
@Composable
fun GameCover(game: Game, modifier: Modifier = Modifier, showTitle: Boolean = true) {
    val path = game.coverPath
    Box(modifier) {
        val appPackage = game.androidPackage
        if (path == null && appPackage != null) {
            AppIconCover(game, appPackage, Modifier.fillMaxSize(), showTitle)
        } else if (path == null) {
            GeneratedCover(game.title, game.palette, Modifier.fillMaxSize(), showTitle)
        } else {
            ArtImage(path, Modifier.fillMaxSize().clip(RoundedCornerShape(YggTheme.shapes.cornerRadius - 2.dp)))
        }
        if (game.mastered) MasteryBadge(Modifier.align(Alignment.TopEnd).padding(4.dp))
    }
}

/** A small gold star on a cover whose achievements are all earned. */
@Composable
fun MasteryBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.size(18.dp).background(YggTheme.colors.accent, androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("★", style = YggTheme.type.label.copy(fontSize = 11.sp), color = YggTheme.colors.surface)
    }
}

/** An image from a local file, cropped to fill by default. */
@Composable
fun ArtImage(
    path: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
) {
    AsyncImage(model = File(path), contentDescription = null, modifier = modifier, contentScale = contentScale, alignment = alignment)
}

/** An image fetched from the network (a scraper link), cropped to fill by default. Used only for choosing art. */
@Composable
fun RemoteImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    AsyncImage(model = url, contentDescription = null, modifier = modifier, contentScale = contentScale)
}
