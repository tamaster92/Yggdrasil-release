package dev.yggdrasil.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.model.ThemeWidget
import org.json.JSONException
import org.json.JSONObject

/** One loaded theme: a name and the tokens it sets. Anything a theme file leaves out comes from the default Yggdrasil theme. */
data class ThemeDef(
    val id: String,
    val name: String,
    val author: String,
    val colors: YggColors,
    val shapes: YggShapeTokens,
    val motion: YggMotionTokens,
    val titleFont: String = DEFAULT_TITLE_FONT,
    val textScale: Float = 1f,
    val images: ThemeImages = ThemeImages(),
)

const val DEFAULT_TITLE_FONT = "Bebas Neue"

/** Something wrong with, or ignored in, one theme folder. The theme either still loads (a note) or is skipped (the whole file). */
data class ThemeProblem(val folder: String, val message: String)

/** Every theme the launcher can use, and what went wrong with the folders that did not load cleanly. */
data class ThemeCatalogue(
    val themes: List<ThemeDef>,
    val problems: List<ThemeProblem> = emptyList(),
    /** Widgets the themes define, each with the name of the theme that holds it. */
    val widgets: List<Pair<String, ThemeWidget>> = emptyList(),
) {
    fun byName(name: String): ThemeDef =
        themes.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: themes.firstOrNull { it.id == "yggdrasil" } ?: themes.first()

    companion object {
        val Fallback = ThemeCatalogue(listOf(YggdrasilTheme.def))
    }
}

sealed interface ThemeParse {
    data class Ok(val def: ThemeDef, val notes: List<String>) : ThemeParse

    data class Bad(val reason: String) : ThemeParse
}

/**
 * Reads a `theme.json`. Missing values take the Yggdrasil defaults, wrong ones are ignored with a note, and a file that cannot be
 * read at all, or that would leave text unreadable, is refused with a reason. It never throws.
 */
@Suppress("TooManyFunctions")
object ThemeParser {
    private const val MAX_NAME = 40
    private const val MIN_CONTRAST = 2.5
    private const val MIN_ACCENT_CONTRAST = 1.4

    private val colorKeys: Map<String, (YggColors, Color) -> YggColors> =
        mapOf(
            "ground" to { c, v -> c.copy(ground = v) },
            "surface" to { c, v -> c.copy(surface = v) },
            "surfaceRaised" to { c, v -> c.copy(surfaceRaised = v) },
            "surfaceHigh" to { c, v -> c.copy(surfaceHigh = v) },
            "text" to { c, v -> c.copy(text = v) },
            "textMuted" to { c, v -> c.copy(textMuted = v) },
            "textSoft" to { c, v -> c.copy(textSoft = v) },
            "accent" to { c, v -> c.copy(accent = v) },
            "danger" to { c, v -> c.copy(danger = v) },
            "track" to { c, v -> c.copy(track = v) },
            "tile" to { c, v -> c.copy(tileOverride = v) },
            "popup" to { c, v -> c.copy(popupOverride = v) },
            "hotbar" to { c, v -> c.copy(hotbarOverride = v) },
            "backdrop" to { c, v -> c.copy(backdropOverride = v) },
            "focus" to { c, v -> c.copy(focusOverride = v) },
            "success" to { c, v -> c.copy(success = v) },
            "warning" to { c, v -> c.copy(warning = v) },
        )

    fun parse(folder: String, json: String): ThemeParse {
        val root =
            try {
                JSONObject(json)
            } catch (e: JSONException) {
                return ThemeParse.Bad("not valid JSON (${e.message?.lineSequence()?.first().orEmpty()})")
            }
        val notes = mutableListOf<String>()
        val name = root.optString("name").trim().take(MAX_NAME).ifEmpty { folder }
        val colors = readColors(root.optJSONObject("colors"), notes)
        val shapes = readShapes(root.optJSONObject("shape"), notes)
        val titleFont = readTitleFont(root.optJSONObject("fonts"), notes)
        val textScale = number(root, "textScale", "root", MIN_TEXT_SCALE, MAX_TEXT_SCALE, notes)?.toFloat() ?: 1f
        val motion = readMotion(root.optJSONObject("motion"), notes)
        val images = readImages(root.optJSONObject("images"), notes)
        val unreadable = readability(colors)
        return if (unreadable != null) {
            ThemeParse.Bad(unreadable)
        } else {
            ThemeParse.Ok(
                ThemeDef(folder.lowercase(), name, root.optString("author").trim(), colors, shapes, motion, titleFont, textScale, images),
                notes,
            )
        }
    }

    private fun readImages(json: JSONObject?, notes: MutableList<String>): ThemeImages {
        json ?: return ThemeImages()

        fun file(key: String): String {
            val name = json.optString(key)
            if (name.isNotEmpty() && !ThemeImages.valid(name)) notes += "images.$key must be a PNG or JPEG file name, ignored"
            return if (ThemeImages.valid(name)) name else ""
        }
        return ThemeImages(
            file("home"),
            file("top"),
            number(json, "dim", "images", 0.0, ThemeImages.MAX_DIM.toDouble(), notes)?.toInt() ?: ThemeImages.DEFAULT_DIM,
            number(json, "blur", "images", 0.0, ThemeImages.MAX_BLUR.toDouble(), notes)?.toInt() ?: 0,
        )
    }

    private fun readColors(json: JSONObject?, notes: MutableList<String>): YggColors {
        var out = YggdrasilTheme.colors
        json ?: return out
        for (key in json.keys()) {
            val apply = colorKeys[key]
            if (apply == null) {
                notes += "colors.$key is not a known colour, ignored"
                continue
            }
            val color = parseColor(json.optString(key))
            if (color == null) {
                notes += "colors.$key (${json.optString(key)}) is not a colour like #E8B65C, kept the default"
            } else {
                out = apply(out, color)
            }
        }
        return out
    }

    private fun readShapes(json: JSONObject?, notes: MutableList<String>): YggShapeTokens {
        val base = YggdrasilTheme.shapes
        json ?: return base
        val radius = number(json, "cornerRadius", "shape", 0.0, MAX_RADIUS, notes)
        val ring = number(json, "focusRingWidth", "shape", 1.0, MAX_RING, notes)
        val style = json.optString("tileStyle").lowercase()
        if (json.has("tileStyle") && style != "filled" && style != "outline") {
            notes += "shape.tileStyle must be filled or outline, kept the default"
        }
        return YggShapeTokens(
            radius?.toFloat()?.dp ?: base.cornerRadius,
            ring?.toFloat()?.dp ?: base.focusRingWidth,
            if (json.has("tileStyle")) style == "outline" else base.outlineTiles,
            choice(json, "focusStyle", FocusStyle.entries, notes) ?: base.focusStyle,
            number(json, "borderWidth", "shape", 1.0, MAX_BORDER, notes)?.toFloat()?.dp ?: base.borderWidth,
            number(json, "shadow", "shape", 0.0, MAX_SHADOW, notes)?.toFloat()?.dp ?: base.shadow,
            number(json, "tileGap", "shape", MIN_GAP, MAX_GAP, notes)?.toFloat() ?: base.tileGap,
            choice(json, "iconShape", IconShape.entries, notes) ?: base.iconShape,
        )
    }

    /** The entry of [options] a shape value names, ignoring case, or null (with a note when the value is there but wrong). */
    private fun <E : Enum<E>> choice(json: JSONObject, key: String, options: List<E>, notes: MutableList<String>): E? {
        if (!json.has(key)) return null
        val found = options.firstOrNull { it.name.equals(json.optString(key), ignoreCase = true) }
        if (found == null) notes += "shape.$key must be one of ${options.joinToString { it.name }}, kept the default"
        return found
    }

    private fun readTitleFont(json: JSONObject?, notes: MutableList<String>): String {
        val name = json?.optString("title").orEmpty()
        if (json == null || !json.has("title")) return DEFAULT_TITLE_FONT
        val known = TITLE_FONTS.firstOrNull { it.equals(name, ignoreCase = true) }
        if (known == null) notes += "fonts.title must be one of ${TITLE_FONTS.joinToString()}, kept $DEFAULT_TITLE_FONT"
        return known ?: DEFAULT_TITLE_FONT
    }

    private fun readMotion(json: JSONObject?, notes: MutableList<String>): YggMotionTokens {
        val base = YggdrasilTheme.motion
        json ?: return base
        return YggMotionTokens(
            number(json, "focusMillis", "motion", 0.0, MAX_FOCUS_MS, notes)?.toInt() ?: base.focusMillis,
            number(json, "heroCrossfadeMillis", "motion", 0.0, MAX_FADE_MS, notes)?.toInt() ?: base.heroCrossfadeMillis,
            number(json, "focusScale", "motion", 1.0, MAX_SCALE, notes)?.toFloat() ?: base.focusScale,
        )
    }

    private fun number(json: JSONObject, key: String, group: String, min: Double, max: Double, notes: MutableList<String>): Double? {
        if (!json.has(key)) return null
        val value = json.optDouble(key, Double.NaN)
        return if (value.isNaN() || value < min || value > max) {
            notes += "$group.$key must be a number from $min to $max, kept the default"
            null
        } else {
            value
        }
    }

    /** `#RRGGBB` or `#AARRGGBB`. */
    fun parseColor(text: String): Color? {
        val hex = text.trim().removePrefix("#")
        val ok = (hex.length == RGB_LENGTH || hex.length == ARGB_LENGTH) && hex.all { it in "0123456789abcdefABCDEF" }
        if (!ok) return null
        val value = hex.toLong(HEX_RADIX)
        return Color(if (hex.length == RGB_LENGTH) OPAQUE or value else value)
    }

    private fun readability(c: YggColors): String? =
        when {
            contrast(c.text, c.ground) < MIN_CONTRAST -> "the text and ground colours are too close to read"
            contrast(c.text, c.surface) < MIN_CONTRAST -> "the text and surface colours are too close to read"
            contrast(c.accent, c.ground) < MIN_ACCENT_CONTRAST && contrast(c.accent, c.surface) < MIN_ACCENT_CONTRAST ->
                "the accent colour would not show against the ground or the surface"
            else -> null
        }

    /** WCAG contrast ratio between two colours. */
    fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + LUM_OFFSET) / (lo + LUM_OFFSET)
    }

    @Suppress("MagicNumber")
    private fun luminance(c: Color): Double {
        fun lin(v: Float): Double = if (v <= 0.03928f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        return 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    }

    val TITLE_FONTS =
        listOf("Bebas Neue", "Inter", "Serif", "Mono", "Pixel", "Orbitron", "Oswald", "Playfair") +
            listOf("Silkscreen", "Terminal", "Bungee", "Audiowide")
    private const val MAX_BORDER = 6.0
    private const val MAX_SHADOW = 16.0
    private const val MIN_GAP = 0.5
    private const val MAX_GAP = 2.0
    private const val MIN_TEXT_SCALE = 0.8
    private const val MAX_TEXT_SCALE = 1.4
    private const val MAX_RADIUS = 40.0
    private const val MAX_RING = 8.0
    private const val MAX_FOCUS_MS = 1000.0
    private const val MAX_FADE_MS = 2000.0
    private const val MAX_SCALE = 1.2
    private const val RGB_LENGTH = 6
    private const val ARGB_LENGTH = 8
    private const val HEX_RADIX = 16
    private const val OPAQUE = 0xFF000000
    private const val LUM_OFFSET = 0.05
}

/** Puts the built-in themes and the folders found on shared storage into one list. A theme that fails never removes another. */
object ThemeLoader {
    /** [builtIns] and [user] are (folder name, contents of its theme.json or null when the file is missing). */
    fun load(
        builtIns: List<Pair<String, String?>>,
        user: List<Pair<String, String?>>,
        /** Each theme folder's widget files, as (file name without .json, contents or null). */
        widgetFiles: Map<String, List<Pair<String, String?>>> = emptyMap(),
    ): ThemeCatalogue {
        val problems = mutableListOf<ThemeProblem>()
        val themes = linkedMapOf<String, ThemeDef>()

        fun add(folder: String, text: String?, label: String) {
            if (text == null) {
                problems += ThemeProblem(folder, "no theme.json in this folder")
                return
            }
            when (val parsed = ThemeParser.parse(folder, text)) {
                is ThemeParse.Ok -> {
                    themes[parsed.def.id] = parsed.def
                    parsed.notes.forEach { problems += ThemeProblem(folder, it) }
                }
                is ThemeParse.Bad -> problems += ThemeProblem(folder, "$label skipped: ${parsed.reason}")
            }
        }
        builtIns.forEach { (folder, text) -> add(folder, text, "built-in theme") }
        user.forEach { (folder, text) -> add(folder, text, "theme") }
        if (themes.isEmpty()) themes[YggdrasilTheme.def.id] = YggdrasilTheme.def
        val widgets = loadWidgets(themes.values.toList(), widgetFiles, problems)
        return ThemeCatalogue(themes.values.toList(), problems, widgets)
    }
}

private fun loadWidgets(
    themes: List<ThemeDef>,
    widgetFiles: Map<String, List<Pair<String, String?>>>,
    problems: MutableList<ThemeProblem>,
): List<Pair<String, ThemeWidget>> =
    themes.flatMap { theme ->
        widgetFiles[theme.id].orEmpty().mapNotNull { (file, text) -> loadWidget(theme, file, text, problems) }
    }.distinctBy { it.second.ref }

private fun loadWidget(theme: ThemeDef, file: String, text: String?, problems: MutableList<ThemeProblem>): Pair<String, ThemeWidget>? {
    val label = "widgets/$file.json"
    val parsed = text?.let { WidgetParser.parse(theme.id, file, it) }
    if (parsed is WidgetParse.Ok) parsed.notes.forEach { problems += ThemeProblem(theme.id, "$label: $it") }
    problems +=
        when (parsed) {
            null -> listOf(ThemeProblem(theme.id, "$label could not be read"))
            is WidgetParse.Bad -> listOf(ThemeProblem(theme.id, "$label skipped: ${parsed.reason}"))
            is WidgetParse.Ok -> emptyList()
        }
    return (parsed as? WidgetParse.Ok)?.let { theme.name to it.widget }
}

/** Writes a theme back to the `theme.json` format, so a theme made in the editor can be saved, exported and edited by hand. */
object ThemeWriter {
    private const val INDENT = 2
    private const val RGB_MASK = 0xFFFFFF
    private const val ROUND_TO = 100

    fun toJson(def: ThemeDef): String {
        val c = def.colors
        val colors =
            JSONObject()
                .put("ground", hex(c.ground)).put("surface", hex(c.surface)).put("surfaceRaised", hex(c.surfaceRaised))
                .put("surfaceHigh", hex(c.surfaceHigh)).put("text", hex(c.text)).put("textMuted", hex(c.textMuted))
                .put("textSoft", hex(c.textSoft)).put("accent", hex(c.accent)).put("danger", hex(c.danger)).put("track", hex(c.track))
                .put("success", hex(c.success)).put("warning", hex(c.warning))
        c.tileOverride?.let { colors.put("tile", hex(it)) }
        c.popupOverride?.let { colors.put("popup", hex(it)) }
        c.hotbarOverride?.let { colors.put("hotbar", hex(it)) }
        c.backdropOverride?.let { colors.put("backdrop", hex(it)) }
        c.focusOverride?.let { colors.put("focus", hex(it)) }
        val shape =
            JSONObject().put(
                "cornerRadius",
                round(def.shapes.cornerRadius.value),
            ).put("focusRingWidth", round(def.shapes.focusRingWidth.value))
                .put("tileStyle", if (def.shapes.outlineTiles) "outline" else "filled")
                .put("focusStyle", def.shapes.focusStyle.name).put("borderWidth", round(def.shapes.borderWidth.value))
                .put("shadow", round(def.shapes.shadow.value)).put("tileGap", round(def.shapes.tileGap))
                .put("iconShape", def.shapes.iconShape.name)
        val motion =
            JSONObject().put("focusMillis", def.motion.focusMillis).put("heroCrossfadeMillis", def.motion.heroCrossfadeMillis)
                .put("focusScale", round(def.motion.focusScale))
        val out =
            JSONObject().put("name", def.name).put("author", def.author).put("version", 1).put("colors", colors).put("shape", shape)
                .put("motion", motion).put("fonts", JSONObject().put("title", def.titleFont)).put("textScale", round(def.textScale))
        if (def.images.any) {
            out.put(
                "images",
                JSONObject().put(
                    "home",
                    def.images.home,
                ).put("top", def.images.top).put("dim", def.images.dim).put("blur", def.images.blur),
            )
        }
        return out.toString(INDENT) + "\n"
    }

    private fun round(v: Float): Double = Math.round(v * ROUND_TO) / ROUND_TO.toDouble()

    private fun hex(color: Color): String = "#%06X".format(color.toArgb() and RGB_MASK)
}
