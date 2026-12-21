package dev.yggdrasil.core.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A widget a theme defines in a `widgets` folder: a small tree of rows, columns, text, icons and bars bound to named data.
 * It holds no code, only values, so a theme folder from anywhere can be loaded safely.
 */
data class ThemeWidget(
    /** The home item type, such as `tw.neon.clockcard`. Letters and digits only between the dots, so it fits a route. */
    val ref: String,
    val title: String,
    val detail: String,
    val sizes: List<WidgetSize>,
    val root: WidgetNode,
    /** The built-in widget types whose data this one reads, so only that data is polled while it is on Home. */
    val needs: Set<String>,
) {
    fun toDef(themeName: String): WidgetDef = WidgetDef(ref, title, "From $themeName. $detail".trim(), sizes)
}

sealed interface WidgetNode {
    /** Share of the free space in a row or column; 0 means the node takes only the room it needs. */
    val weight: Float

    /** A row or a column. [align] is across the direction, [justify] along it: start, center, end or spread. */
    data class Stack(
        val horizontal: Boolean,
        val children: List<WidgetNode>,
        val gap: Int = 0,
        val padding: Int = 0,
        val align: String = "start",
        val justify: String = "start",
        val background: String = "none",
        override val weight: Float = 0f,
    ) : WidgetNode

    /** Text with `{source}` placeholders. A [size] of 0 keeps the size of its [style]. */
    data class Label(
        val text: String,
        val style: String = "body",
        val size: Int = 0,
        val color: String = "text",
        val maxLines: Int = 1,
        override val weight: Float = 0f,
    ) : WidgetNode

    data class Glyph(val name: String, val size: Int = 24, val color: String = "accent", override val weight: Float = 0f) : WidgetNode

    /** A bar filled to [value] out of [max]. [value] is a number or the name of a numeric source. */
    data class Bar(
        val value: String,
        val max: Float = 100f,
        val color: String = "accent",
        val height: Int = 6,
        override val weight: Float = 0f,
    ) : WidgetNode

    data class Space(val size: Int = 8, override val weight: Float = 0f) : WidgetNode
}

/** The icons a theme widget can name. Each is stroke path data on a 24 unit square. */
object WidgetIcons {
    val paths: Map<String, String> =
        mapOf(
            "trophy" to "M7 4h10v5a5 5 0 0 1-10 0z M7 6H3v2a3 3 0 0 0 4 3M17 6h4v2a3 3 0 0 1-4 3 M12 14v4M8 21h8",
            "note" to "M9 18V5l12-2v13 M9 18a3 3 0 1 1-3-3 3 3 0 0 1 3 3z M21 16a3 3 0 1 1-3-3 3 3 0 0 1 3 3z",
            "clock" to "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z M12 7v5l3 2",
            "battery" to "M3 8h15v8H3z M18 11h3v2h-3z",
            "star" to "M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z",
            "bolt" to "M13 2L4 14h7l-1 8 9-12h-7z",
            "heart" to "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z",
            "controller" to
                "M7 9h10a4 4 0 0 1 4 4v1a3 3 0 0 1-5.3 1.9L14.5 14h-5l-1.2 1.9A3 3 0 0 1 3 14v-1a4 4 0 0 1 4-4z M8 11.5v2 M7 12.5h2",
        )
}

/**
 * The named data a theme widget can show. Names are fixed, so a widget file can only ask for things the launcher chooses to offer:
 * `time time12 date longdate battery battery.percent battery.state last.title last.system last.playtime recent.1.title
 * recent.2.title recent.3.title ra.earned ra.total ra.points ra.percent ra.title ra.game ra.progress playtime.week
 * playtime.month playtime.all playtime.week.minutes playtime.month.minutes playtime.all.minutes device.cpu device.fan device.free
 * nowplaying.title nowplaying.artist nowplaying.app`.
 */
@Suppress("TooManyFunctions")
object WidgetBindings {
    private const val MINUTES_PER_HOUR = 60
    private const val PERCENT = 100f
    private val placeholder = Regex("""\{([a-z0-9.]+)\}""")

    val textSources: Set<String> =
        setOf(
            "time", "time12", "date", "longdate", "battery", "battery.state", "last.title", "last.system", "last.playtime",
            "recent.1.title", "recent.2.title", "recent.3.title", "ra.earned", "ra.total", "ra.points", "ra.title", "ra.game",
            "ra.progress", "playtime.week", "playtime.month", "playtime.all", "device.cpu", "device.fan", "device.free",
            "nowplaying.title", "nowplaying.artist", "nowplaying.app",
        )

    val numberSources: Set<String> =
        setOf(
            "battery.percent",
            "ra.earned",
            "ra.total",
            "ra.points",
            "ra.percent",
            "playtime.week.minutes",
            "playtime.month.minutes",
            "playtime.all.minutes",
        )

    fun isKnown(source: String) = source in textSources || source in numberSources

    fun sourcesIn(template: String): List<String> = placeholder.findAll(template).map { it.groupValues[1] }.toList()

    /** The built-in widget type whose data a source needs, or null when it comes from data that is always there. */
    fun needs(source: String): String? =
        when {
            source in setOf("time", "time12", "date", "longdate") -> WidgetCatalogue.CLOCK
            source.startsWith("battery") -> WidgetCatalogue.BATTERY
            source.startsWith("device.") -> WidgetCatalogue.DEVICE
            source.startsWith("nowplaying.") -> WidgetCatalogue.NOW_PLAYING
            source.startsWith("playtime.") -> WidgetCatalogue.PLAYTIME
            else -> null
        }

    /** Replaces each `{source}` in [template] with its current value; an unknown or empty source becomes nothing. */
    fun expand(template: String, data: WidgetData, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
        placeholder.replace(template) { text(it.groupValues[1], data, zone, locale) }

    @Suppress("CyclomaticComplexMethod", "ComplexMethod")
    fun text(source: String, data: WidgetData, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
        val at = Instant.ofEpochMilli(data.nowMillis).atZone(zone)

        fun time(pattern: String) = at.format(DateTimeFormatter.ofPattern(pattern, locale))
        val ra = data.achievements
        return when (source) {
            "time" -> time("HH:mm")
            "time12" -> time("h:mm a")
            "date" -> time("EEE d MMM")
            "longdate" -> time("EEEE d MMMM")
            "battery" -> if (data.batteryPercent < 0) "—" else "${data.batteryPercent}%"
            "battery.state" -> if (data.charging) "Charging" else "On battery"
            "last.title" -> data.continueGame?.title.orEmpty()
            "last.system" -> data.continueGame?.systemId?.uppercase().orEmpty()
            "last.playtime" -> data.continueGame?.let { minutes(it.playtimeMinutes) }.orEmpty()
            "recent.1.title", "recent.2.title", "recent.3.title" -> data.recent.getOrNull(source[SOURCE_INDEX_AT] - '1')?.title.orEmpty()
            "ra.earned" -> ra?.earned?.toString().orEmpty()
            "ra.total" -> ra?.total?.toString().orEmpty()
            "ra.points" -> ra?.points?.toString().orEmpty()
            "ra.title" -> ra?.title.orEmpty()
            "ra.game" -> ra?.game.orEmpty()
            "ra.progress" -> ra?.let { "${it.earned} / ${it.total}" }.orEmpty()
            "playtime.week" -> minutes(data.weekMinutes)
            "playtime.month" -> minutes(data.monthMinutes)
            "playtime.all" -> minutes(data.allMinutes)
            "device.cpu" -> data.device?.cpu.orEmpty()
            "device.fan" -> data.device?.fan.orEmpty()
            "device.free" -> data.device?.free.orEmpty()
            "nowplaying.title" -> data.nowPlaying?.title.orEmpty()
            "nowplaying.artist" -> data.nowPlaying?.artist.orEmpty()
            "nowplaying.app" -> data.nowPlaying?.app.orEmpty()
            else -> ""
        }
    }

    /** A number for a bar: a literal such as "40", or one of the numeric sources. Null when it is neither. */
    @Suppress("CyclomaticComplexMethod")
    fun number(source: String, data: WidgetData): Float? {
        val ra = data.achievements
        return when (source) {
            "battery.percent" -> data.batteryPercent.coerceAtLeast(0).toFloat()
            "ra.earned" -> ra?.earned?.toFloat() ?: 0f
            "ra.total" -> ra?.total?.toFloat() ?: 0f
            "ra.points" -> ra?.points?.toFloat() ?: 0f
            "ra.percent" -> if (ra == null || ra.total == 0) 0f else ra.earned * PERCENT / ra.total
            "playtime.week.minutes" -> data.weekMinutes.toFloat()
            "playtime.month.minutes" -> data.monthMinutes.toFloat()
            "playtime.all.minutes" -> data.allMinutes.toFloat()
            else -> source.toFloatOrNull()
        }
    }

    /** "3h 05m" from an hour up, otherwise "45m", the same as the Playtime widget. */
    fun minutes(total: Int): String =
        if (total >= MINUTES_PER_HOUR) "${total / MINUTES_PER_HOUR}h ${"%02d".format(total % MINUTES_PER_HOUR)}m" else "${total}m"

    private const val SOURCE_INDEX_AT = 7
}
