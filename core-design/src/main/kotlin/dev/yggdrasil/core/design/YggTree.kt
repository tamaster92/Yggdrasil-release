@file:Suppress("MagicNumber")

package dev.yggdrasil.core.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** How much of a stroke that runs from [start] to [end] is drawn at [progress] (0 to 1), eased out. */
internal fun strokeFraction(progress: Float, start: Float, end: Float): Float {
    val linear = ((progress - start) / (end - start)).coerceIn(0f, 1f)
    return 1f - (1f - linear) * (1f - linear)
}

/** One curved line of the tree, in tree units: x across, y up from the ground, the crown about 1 tall. */
private class Branch(
    val from: Offset,
    val bend: Offset,
    val to: Offset,
    val start: Float,
    val end: Float,
    val width: Float,
    val tip: Boolean,
)

private const val CROWN_DEPTH = 4
private const val ROOT_DEPTH = 3
private const val SPREAD_DEGREES = 27f
private const val SHRINK = 0.7f

private val tree: List<Branch> =
    buildList {
        @Suppress("LongParameterList")
        fun grow(x: Float, y: Float, degrees: Float, length: Float, depth: Int, maxDepth: Int, up: Float, first: Float, step: Float) {
            val radians = Math.toRadians(degrees.toDouble())
            val x2 = x + sin(radians).toFloat() * length
            val y2 = y + up * cos(radians).toFloat() * length
            val side = if (degrees >= 0f) 1f else -1f
            // A small sideways push so the branches curve instead of being ruler-straight.
            val bend = Offset((x + x2) / 2f + side * length * 0.14f, (y + y2) / 2f)
            val start = first + depth * step
            add(Branch(Offset(x, y), bend, Offset(x2, y2), start, start + 0.24f, 0.034f * 0.66f.pow(depth), up > 0 && depth == maxDepth))
            if (depth < maxDepth) {
                grow(x2, y2, degrees - SPREAD_DEGREES, length * SHRINK, depth + 1, maxDepth, up, first, step)
                grow(x2, y2, degrees + SPREAD_DEGREES, length * SHRINK, depth + 1, maxDepth, up, first, step)
            }
        }
        // The trunk and crown, then the roots mirrored below the ground line.
        grow(0f, 0f, 0f, 0.36f, 0, CROWN_DEPTH, 1f, 0f, 0.15f)
        grow(0f, 0f, -34f, 0.17f, 0, ROOT_DEPTH, -1f, 0.1f, 0.13f)
        grow(0f, 0f, 34f, 0.17f, 0, ROOT_DEPTH, -1f, 0.1f, 0.13f)
        grow(0f, 0f, 0f, 0.14f, 0, ROOT_DEPTH, -1f, 0.1f, 0.13f)
    }

private const val CURVE_STEPS = 14

/** The Yggdrasil tree, drawn stroke by stroke as [progress] goes from 0 to 1. Used by the boot animation and the setup welcome page. */
fun DrawScope.drawYggTree(progress: Float, color: Color, top: Boolean) {
    val height = size.height * if (top) 0.5f else 0.38f
    val origin = Offset(size.width / 2f, size.height * if (top) 0.58f else 0.52f)

    fun at(p: Offset) = Offset(origin.x + p.x * height, origin.y - p.y * height)
    tree.forEach { b ->
        val fraction = strokeFraction(progress, b.start, b.end)
        if (fraction <= 0f) return@forEach
        val path = Path()
        val steps = (CURVE_STEPS * fraction).toInt().coerceAtLeast(1)
        for (i in 0..steps) {
            val t = fraction * i / steps
            val u = 1f - t
            val p =
                Offset(u * u * b.from.x + 2 * u * t * b.bend.x + t * t * b.to.x, u * u * b.from.y + 2 * u * t * b.bend.y + t * t * b.to.y)
            val point = at(p)
            if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        val w = (b.width * height).coerceAtLeast(2f)
        // A soft glow under the line, then the line itself.
        drawPath(path, color.copy(alpha = 0.14f), style = Stroke(w * 3.4f, cap = StrokeCap.Round))
        drawPath(path, color.copy(alpha = 0.3f), style = Stroke(w * 1.8f, cap = StrokeCap.Round))
        drawPath(path, color, style = Stroke(w, cap = StrokeCap.Round))
        if (b.tip && fraction >= 1f) {
            val glow = ((progress - b.end) / 0.12f).coerceIn(0f, 1f)
            drawCircle(color.copy(alpha = glow), radius = w * 1.6f, center = at(b.to))
        }
    }
}
