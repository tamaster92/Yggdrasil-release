package dev.yggdrasil.core.design

import dev.yggdrasil.core.model.ThemeWidget
import dev.yggdrasil.core.model.WidgetBindings
import dev.yggdrasil.core.model.WidgetIcons
import dev.yggdrasil.core.model.WidgetNode
import dev.yggdrasil.core.model.WidgetSize
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

sealed interface WidgetParse {
    data class Ok(val widget: ThemeWidget, val notes: List<String>) : WidgetParse

    data class Bad(val reason: String) : WidgetParse
}

/**
 * Reads one `widgets/<name>.json`. Like the theme parser it never throws: a value it does not understand is noted and replaced by a
 * default, and a file that cannot be used at all is refused with a reason. Size limits keep a hostile or broken file cheap to draw.
 */
@Suppress("TooManyFunctions")
object WidgetParser {
    const val MAX_DEPTH = 6
    const val MAX_NODES = 60
    private const val MAX_TEXT = 160
    private const val MAX_ERROR = 60
    private const val DEFAULT_GAP = 8
    private const val DEFAULT_ICON = 24
    private const val DEFAULT_BAR = 6
    private const val MAX_SPACING = 32
    private const val MIN_TEXT_SIZE = 8
    private const val MAX_TEXT_SIZE = 72
    private const val MIN_ICON = 12
    private const val MAX_ICON = 96
    private const val MIN_BAR = 2
    private const val MAX_BAR = 24
    private const val MAX_LINES = 3
    private const val MAX_WEIGHT = 10.0
    private const val DEFAULT_BAR_MAX = 100.0
    private val sizes = mapOf("1x1" to WidgetSize.Small, "1x2" to WidgetSize.Tall, "2x1" to WidgetSize.Wide, "2x2" to WidgetSize.Big)
    private val aligns = setOf("start", "center", "end")
    private val justifies = setOf("start", "center", "end", "spread")
    private val styles = setOf("display", "title", "heading", "body", "label")
    val colorTokens =
        setOf("accent", "text", "textMuted", "textSoft", "danger", "ground", "surface", "surfaceRaised", "surfaceHigh", "track")

    /** The home item type for a widget file: letters and digits only, so it survives a route. */
    fun refFor(folder: String, file: String): String = "tw.${clean(folder)}.${clean(file)}"

    private fun clean(s: String) = s.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.ifEmpty { "x" }

    private class Ctx(val notes: MutableList<String>, val needs: MutableSet<String>, var count: Int = 0)

    fun parse(folder: String, file: String, text: String): WidgetParse {
        val root =
            try {
                JSONObject(text)
            } catch (e: JSONException) {
                return WidgetParse.Bad("not valid JSON (${e.message?.take(MAX_ERROR)})")
            }
        val notes = mutableListOf<String>()
        val ctx = Ctx(notes, mutableSetOf())
        val node = root.optJSONObject("root")?.let { node(it, 1, ctx) }
        val title = root.optString("name").trim().ifEmpty { file }
        return if (node == null) {
            WidgetParse.Bad(if (root.has("root")) "the root layout has nothing to draw" else "no \"root\" layout")
        } else {
            val widget =
                ThemeWidget(
                    ref = refFor(folder, file),
                    title = title.take(MAX_TEXT),
                    detail = root.optString("detail").trim().take(MAX_TEXT),
                    sizes = readSizes(root.optJSONArray("sizes"), notes),
                    root = node,
                    needs = ctx.needs,
                )
            WidgetParse.Ok(widget, notes)
        }
    }

    private fun readSizes(array: JSONArray?, notes: MutableList<String>): List<WidgetSize> {
        if (array == null) return listOf(WidgetSize.Wide)
        val found =
            (0 until array.length()).mapNotNull { i ->
                val key = array.optString(i).lowercase().replace(" ", "")
                sizes[key] ?: null.also { notes += "sizes: \"${array.optString(i)}\" is not one of 1x1, 1x2, 2x1, 2x2" }
            }.distinct()
        return found.ifEmpty { listOf(WidgetSize.Wide) }
    }

    private fun node(json: JSONObject, depth: Int, ctx: Ctx): WidgetNode? {
        if (depth > MAX_DEPTH) {
            ctx.notes += "layout nested deeper than $MAX_DEPTH levels, the rest was ignored"
            return null
        }
        if (++ctx.count > MAX_NODES) {
            if (ctx.count == MAX_NODES + 1) ctx.notes += "more than $MAX_NODES items, the rest were ignored"
            return null
        }
        val weight = number(json, "weight", 0.0, MAX_WEIGHT, ctx.notes)?.toFloat() ?: 0f
        return when (val type = json.optString("type")) {
            "row", "column" -> stack(json, type == "row", depth, weight, ctx)
            "text" -> label(json, weight, ctx)
            "icon" -> glyph(json, weight, ctx)
            "progress" -> bar(json, weight, ctx)
            "spacer" -> WidgetNode.Space(int(json, "size", 0, MAX_SPACING, DEFAULT_GAP, ctx.notes), weight)
            else -> {
                ctx.notes += "unknown item type \"$type\", skipped"
                null
            }
        }
    }

    private fun stack(json: JSONObject, horizontal: Boolean, depth: Int, weight: Float, ctx: Ctx): WidgetNode {
        val kids = json.optJSONArray("children")
        val children = (0 until (kids?.length() ?: 0)).mapNotNull { kids?.optJSONObject(it)?.let { c -> node(c, depth + 1, ctx) } }
        return WidgetNode.Stack(
            horizontal,
            children,
            int(json, "gap", 0, MAX_SPACING, 0, ctx.notes),
            int(json, "padding", 0, MAX_SPACING, 0, ctx.notes),
            choice(json, "align", aligns, "start", ctx.notes),
            choice(json, "justify", justifies, "start", ctx.notes),
            color(json, "background", "none", ctx.notes, allowNone = true),
            weight,
        )
    }

    private fun label(json: JSONObject, weight: Float, ctx: Ctx): WidgetNode {
        val text = json.optString("text").take(MAX_TEXT)
        checkSources(WidgetBindings.sourcesIn(text), ctx, number = false)
        return WidgetNode.Label(
            text,
            choice(json, "style", styles, "body", ctx.notes),
            int(json, "size", MIN_TEXT_SIZE, MAX_TEXT_SIZE, 0, ctx.notes),
            color(json, "color", "text", ctx.notes),
            int(json, "maxLines", 1, MAX_LINES, 1, ctx.notes),
            weight,
        )
    }

    private fun glyph(json: JSONObject, weight: Float, ctx: Ctx): WidgetNode? {
        val name = json.optString("name")
        if (name !in WidgetIcons.paths) {
            ctx.notes += "icon \"$name\" is not one of ${WidgetIcons.paths.keys.joinToString()}, skipped"
            return null
        }
        return WidgetNode.Glyph(
            name,
            int(json, "size", MIN_ICON, MAX_ICON, DEFAULT_ICON, ctx.notes),
            color(json, "color", "accent", ctx.notes),
            weight,
        )
    }

    private fun bar(json: JSONObject, weight: Float, ctx: Ctx): WidgetNode {
        val value = json.optString("value", "0")
        checkSources(listOf(value).filter { it.toFloatOrNull() == null }, ctx, number = true)
        return WidgetNode.Bar(
            value,
            (number(json, "max", Float.MIN_VALUE.toDouble(), Float.MAX_VALUE.toDouble(), ctx.notes) ?: DEFAULT_BAR_MAX).toFloat(),
            color(json, "color", "accent", ctx.notes),
            int(json, "height", MIN_BAR, MAX_BAR, DEFAULT_BAR, ctx.notes),
            weight,
        )
    }

    private fun checkSources(sources: List<String>, ctx: Ctx, number: Boolean) {
        sources.forEach { s ->
            val known = if (number) s in WidgetBindings.numberSources else WidgetBindings.isKnown(s)
            if (!known) ctx.notes += "unknown data \"$s\", it shows nothing" else WidgetBindings.needs(s)?.let { ctx.needs += it }
        }
    }

    private fun number(json: JSONObject, key: String, min: Double, max: Double, notes: MutableList<String>): Double? {
        if (!json.has(key)) return null
        val v = json.optDouble(key, Double.NaN)
        if (v.isNaN() || v < min || v > max) {
            notes += "$key must be a number from $min to $max, kept the default"
            return null
        }
        return v
    }

    private fun int(json: JSONObject, key: String, min: Int, max: Int, default: Int, notes: MutableList<String>): Int =
        number(json, key, min.toDouble(), max.toDouble(), notes)?.toInt() ?: default

    private fun choice(json: JSONObject, key: String, allowed: Set<String>, default: String, notes: MutableList<String>): String {
        if (!json.has(key)) return default
        val v = json.optString(key)
        if (v in allowed) return v
        notes += "$key \"$v\" must be one of ${allowed.joinToString()}, kept $default"
        return default
    }

    private fun color(json: JSONObject, key: String, default: String, notes: MutableList<String>, allowNone: Boolean = false): String {
        if (!json.has(key)) return default
        val v = json.optString(key)
        val ok = v in colorTokens || (allowNone && v == "none") || ThemeParser.parseColor(v) != null
        if (ok) return v
        notes += "$key \"$v\" is not a colour name or #RRGGBB, kept $default"
        return default
    }
}
