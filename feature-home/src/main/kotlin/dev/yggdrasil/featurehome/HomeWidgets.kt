@file:Suppress("TooManyFunctions")

package dev.yggdrasil.featurehome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.GameCover
import dev.yggdrasil.core.design.StrokeIcon
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.AchievementSummary
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.WidgetCatalogue
import dev.yggdrasil.core.model.WidgetData
import dev.yggdrasil.core.model.WidgetSize
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val FAKE_FRACTION = 0.43f
private const val TROPHY_PATH = "M7 4h10v5a5 5 0 0 1-10 0z M7 6H3v2a3 3 0 0 0 4 3M17 6h4v2a3 3 0 0 1-4 3 M12 14v4M8 21h8"
private const val NOTE_PATH = "M9 18V5l12-2v13 M9 18a3 3 0 1 1-3-3 3 3 0 0 1 3 3z M21 16a3 3 0 1 1-3-3 3 3 0 0 1 3 3z"
private const val MINUTES_PER_HOUR = 60
private const val DEFAULT_CELL = 90
private const val DEFAULT_GAP = 10
private val CardShape = RoundedCornerShape(14.dp)

/** How big one grid cell is and how far apart cells sit. The grid measures the screen and provides this to everything it draws. */
@Immutable
data class HomeMetrics(val cell: Dp, val gap: Dp) {
    val step: Dp get() = cell + gap

    fun width(size: WidgetSize): Dp = cell * size.cols + gap * (size.cols - 1)

    fun height(size: WidgetSize): Dp = cell * size.rows + gap * (size.rows - 1)
}

val LocalHomeMetrics = compositionLocalOf { HomeMetrics(DEFAULT_CELL.dp, DEFAULT_GAP.dp) }

/** Width of a footprint on the home grid. */
@Composable
fun widthOf(size: WidgetSize): Dp = LocalHomeMetrics.current.width(size)

@Composable
fun heightOf(size: WidgetSize): Dp = LocalHomeMetrics.current.height(size)

/** Distance between the top-left corners of neighbouring cells. */
@Composable
fun cellStep(): Dp = LocalHomeMetrics.current.step

/** Type sizes and padding for a footprint: the same widget reads at 1 x 1 as well as 2 x 2. */
private class Look(val head: Int, val body: Int, val pad: Dp)

@Suppress("MagicNumber")
private fun look(size: WidgetSize) =
    when (size) {
        WidgetSize.Small -> Look(17, 10, 8.dp)
        WidgetSize.Tall -> Look(15, 10, 8.dp)
        WidgetSize.Wide -> Look(17, 11, 10.dp)
        WidgetSize.Big -> Look(22, 12, 12.dp)
    }

/** Draws one built-in widget at the footprint of [item]. */
@Composable
fun HomeWidgetView(item: HomeItem, data: WidgetData, modifier: Modifier, onClick: () -> Unit) {
    val size = item.size
    val box = modifier.size(widthOf(size), heightOf(size))
    when (item.ref) {
        WidgetCatalogue.CONTINUE -> ContinueWidget(data.continueGame, size, box, onClick)
        WidgetCatalogue.RA -> RaWidget(data.continueGame, data.achievements, size, box, onClick)
        WidgetCatalogue.RECENT -> RecentWidget(data.recent.take(if (item.options["count"] == "2 games") 2 else 3), size, box, onClick)
        WidgetCatalogue.CLOCK ->
            ClockWidget(data.nowMillis, item.options["hours"] == "24 hour", item.options["date"] != "Hidden", size, box, onClick)
        WidgetCatalogue.BATTERY -> BatteryWidget(data, item.options["bar"] != "Hidden", size, box, onClick)
        WidgetCatalogue.PLAYTIME -> PlaytimeWidget(data, item.options["period"].orEmpty(), size, box, onClick)
        WidgetCatalogue.DEVICE -> DeviceWidget(data, item.options, size, box, onClick)
        WidgetCatalogue.NOW_PLAYING -> NowPlayingWidget(data, size, box, onClick)
        WidgetCatalogue.RANDOM -> RandomWidget(data.randomGames[item.id], size, box, onClick)
        else -> ThemeWidgetCard(data.themeWidgets[item.ref], data, box, onClick)
    }
}

@Composable
private fun Card(modifier: Modifier, onClick: () -> Unit, pad: Dp, content: @Composable () -> Unit) {
    Box(modifier.yggFocusable(onClick = onClick, cornerRadius = 14.dp).clip(CardShape).padding(pad)) { content() }
}

@Composable
private fun Kicker(text: String, size: Int = 10) =
    Text(
        text,
        style = YggTheme.type.label.copy(fontSize = size.sp, letterSpacing = 1.sp),
        color = YggTheme.colors.accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )

@Composable
private fun Head(text: String, size: Int, lines: Int = 1) =
    Text(
        text,
        style = YggTheme.type.heading.copy(fontSize = size.sp, lineHeight = (size * 1.15f).sp),
        color = YggTheme.colors.text,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )

@Composable
private fun Line(text: String, size: Int = 11, soft: Boolean = false, lines: Int = 1) =
    Text(
        text,
        style = YggTheme.type.label.copy(fontSize = size.sp),
        color = if (soft) YggTheme.colors.textSoft else YggTheme.colors.textMuted,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )

@Composable
private fun Badge(path: String, box: Dp) =
    Box(Modifier.size(box).background(Color(0xFF2B2418), CircleShape), contentAlignment = Alignment.Center) {
        StrokeIcon(path, 24f, YggTheme.colors.accent, Modifier.size(box * 0.55f))
    }

/**
 * The general widget layout, drawn for all four footprints: 1 x 1 shows the icon and the headline, 2 x 1 puts the icon beside the
 * text, 1 x 2 stacks them, 2 x 2 adds the extra line and a bar. Anything a widget has no value for is simply left out.
 */
@Composable
private fun Panel(
    size: WidgetSize,
    modifier: Modifier,
    onClick: () -> Unit,
    kicker: String?,
    headline: String,
    detail: String?,
    fraction: Float? = null,
    extra: String? = null,
    icon: String? = null,
) {
    val l = look(size)
    Card(modifier, onClick, l.pad) {
        when (size) {
            WidgetSize.Small ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    icon?.let { Badge(it, 28.dp) }
                    Head(headline, l.head)
                    (kicker ?: detail)?.let { Line(it, l.body) }
                }
            WidgetSize.Wide ->
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    icon?.let { Badge(it, 44.dp) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        kicker?.let { Kicker(it, 9) }
                        Head(headline, l.head, lines = 2)
                        detail?.let { Line(it, l.body) }
                        fraction?.let { ProgressBar(it, Modifier.padding(top = 2.dp)) }
                    }
                }
            WidgetSize.Tall ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    icon?.let { Badge(it, 34.dp) }
                    kicker?.let { Kicker(it, 9) }
                    Head(headline, l.head, lines = 2)
                    detail?.let { Line(it, l.body, lines = 3) }
                    fraction?.let { ProgressBar(it, Modifier.padding(top = 2.dp)) }
                }
            WidgetSize.Big ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    icon?.let { Badge(it, 46.dp) }
                    kicker?.let { Kicker(it) }
                    Head(headline, l.head, lines = 2)
                    detail?.let { Line(it, l.body, lines = 2) }
                    extra?.let { Line(it, l.body, soft = true) }
                    fraction?.let { ProgressBar(it, Modifier.padding(top = 4.dp)) }
                }
        }
    }
}

/** A widget built around a game cover (Continue, Random): the cover fills a 1 x 1, sits beside the text in a 2 x 1, above it otherwise. */
@Composable
private fun CoverCard(
    game: Game?,
    size: WidgetSize,
    modifier: Modifier,
    onClick: () -> Unit,
    kicker: String,
    empty: String,
    detail: String,
    fraction: Float? = null,
    resume: Boolean = false,
) {
    Box(modifier.yggFocusable(onClick = onClick, cornerRadius = 14.dp).clip(CardShape)) {
        val cover: @Composable (Modifier) -> Unit = { m ->
            Box(m) {
                if (game != null) GameCover(game, Modifier.fillMaxSize(), showTitle = false)
                Text(
                    kicker,
                    Modifier.padding(
                        6.dp,
                    ).background(Color(0x99050506), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                    color = YggTheme.colors.accent,
                    style = YggTheme.type.label.copy(fontSize = 8.sp, letterSpacing = 1.sp),
                )
            }
        }
        val title = game?.title ?: empty
        when (size) {
            WidgetSize.Small -> cover(Modifier.fillMaxSize())
            WidgetSize.Wide ->
                Row(Modifier.fillMaxSize()) {
                    cover(Modifier.fillMaxHeight().aspectRatio1())
                    Column(Modifier.padding(10.dp).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Head(title, 15, lines = 2)
                            Line(detail, 11)
                        }
                        if (resume) ResumePill(26.dp)
                    }
                }
            WidgetSize.Tall ->
                Column(Modifier.fillMaxSize()) {
                    cover(Modifier.fillMaxWidth().weight(1f))
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Head(title, 13, lines = 2)
                        Line(detail, 10)
                    }
                }
            WidgetSize.Big ->
                Column(Modifier.fillMaxSize()) {
                    cover(Modifier.fillMaxWidth().weight(1f))
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Head(title, 16, lines = 2)
                        Line(detail, 11)
                        fraction?.let { ProgressBar(it, Modifier.padding(top = 2.dp)) }
                        if (resume) ResumePill(30.dp)
                    }
                }
        }
    }
}

private fun Modifier.aspectRatio1(): Modifier = this.then(Modifier.aspectRatio(1f))

@Composable
private fun ResumePill(height: Dp) =
    Box(
        Modifier.fillMaxWidth().height(height).background(YggTheme.colors.accent, RoundedCornerShape(height / 2)),
        contentAlignment = Alignment.Center,
    ) {
        Text("Resume", style = YggTheme.type.heading.copy(fontSize = 13.sp), color = YggTheme.colors.surface)
    }

@Composable
private fun ContinueWidget(game: Game?, size: WidgetSize, modifier: Modifier, onClick: () -> Unit) =
    CoverCard(
        game,
        size,
        modifier,
        onClick,
        "CONTINUE",
        "Nothing yet",
        if (game == null) "Play a game to see it here" else "${game.systemId.uppercase()} · ${game.playedLine}",
        fraction = if (game == null) null else FAKE_FRACTION,
        resume = true,
    )

@Composable
private fun RandomWidget(game: Game?, size: WidgetSize, modifier: Modifier, onClick: () -> Unit) =
    CoverCard(
        game,
        size,
        modifier,
        onClick,
        "RANDOM",
        "No game matches",
        if (game == null) "Change the widget settings" else "${game.systemId.uppercase()} · Y picks another",
    )

@Composable
private fun RaWidget(game: Game?, summary: AchievementSummary?, size: WidgetSize, modifier: Modifier, onClick: () -> Unit) {
    val title =
        if (summary == null) {
            "Warden Slayer"
        } else {
            summary.title.ifBlank { if (summary.connected) "Nothing unlocked yet" else "Not connected" }
        }
    val line =
        when {
            summary == null -> "${game?.title ?: "Ashen Meridian"} · 2 days ago"
            summary.title.isBlank() && !summary.connected -> "Add your keys in Settings > Accounts"
            summary.title.isBlank() -> "Match your games, then read progress"
            else -> "${summary.game} · ${summary.whenText}"
        }
    val fraction =
        when {
            summary == null -> FAKE_FRACTION
            summary.total == 0 -> 0f
            else -> summary.earned.toFloat() / summary.total
        }
    val ratio = if (summary == null) "18 / 42" else "${summary.earned} / ${summary.total}"
    val totals = if (summary == null) "18 / 42 · 310 points" else "$ratio · ${summary.points} points"
    val headline = if (size == WidgetSize.Small) ratio else title
    Panel(size, modifier, onClick, "RETROACHIEVEMENTS", headline, line, fraction, totals, TROPHY_PATH)
}

@Composable
private fun RecentWidget(games: List<Game>, size: WidgetSize, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.yggFocusable(onClick = onClick, cornerRadius = 14.dp).clip(CardShape)) {
        if (games.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.Center) {
                Kicker("RECENTLY PLAYED", 9)
                Line("Games you play show up here", 11, lines = 2)
            }
            return@Box
        }
        when (size) {
            WidgetSize.Small -> RoundCover(games.first(), Modifier.fillMaxSize())
            WidgetSize.Wide ->
                Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    games.forEach { RoundCover(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            WidgetSize.Tall ->
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    games.take(2).forEach { RoundCover(it, Modifier.weight(1f).fillMaxWidth()) }
                }
            WidgetSize.Big ->
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    games.chunked(2).take(2).forEach { row ->
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { RoundCover(it, Modifier.weight(1f).fillMaxHeight()) }
                        }
                    }
                }
        }
    }
}

@Composable
private fun RoundCover(game: Game, modifier: Modifier) = GameCover(game, modifier.clip(RoundedCornerShape(8.dp)), showTitle = false)

@Composable
private fun ClockWidget(
    nowMillis: Long,
    twentyFour: Boolean,
    showDate: Boolean,
    size: WidgetSize,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val at = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault())
    val time = at.format(DateTimeFormatter.ofPattern(if (twentyFour) "HH:mm" else "h:mm", Locale.getDefault()))
    val suffix = if (twentyFour) "" else at.format(DateTimeFormatter.ofPattern(" a", Locale.getDefault()))
    val wide = size == WidgetSize.Wide || size == WidgetSize.Big
    val date = at.format(DateTimeFormatter.ofPattern(if (wide) "EEEE d MMMM" else "EEE d MMM", Locale.getDefault()))
    val timeSize =
        when (size) {
            WidgetSize.Small, WidgetSize.Tall -> 24
            WidgetSize.Wide -> 36
            WidgetSize.Big -> 50
        }
    Card(modifier, onClick, look(size).pad) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.Bottom) {
                Head(time, timeSize)
                if (suffix.isNotEmpty() && size != WidgetSize.Small) {
                    Text(
                        suffix,
                        style = YggTheme.type.label.copy(fontSize = 12.sp),
                        color = YggTheme.colors.textMuted,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
            if (showDate) Line(date, if (size == WidgetSize.Small) 9 else 11)
        }
    }
}

@Composable
private fun BatteryWidget(data: WidgetData, showBar: Boolean, size: WidgetSize, modifier: Modifier, onClick: () -> Unit) {
    val pct = data.batteryPercent
    val bar = if (showBar && size != WidgetSize.Small) (if (pct < 0) 0f else pct / 100f) else null
    Panel(size, modifier, onClick, "BATTERY", if (pct < 0) "—" else "$pct%", if (data.charging) "Charging" else "On battery", bar)
}

@Composable
private fun PlaytimeWidget(data: WidgetData, period: String, size: WidgetSize, modifier: Modifier, onClick: () -> Unit) {
    val (minutes, kicker, caption) =
        when (period) {
            "This month" -> Triple(data.monthMinutes, "THIS MONTH", "played in the last 30 days")
            "All time" -> Triple(data.allMinutes, "ALL TIME", "played in total")
            else -> Triple(data.weekMinutes, "THIS WEEK", "played in the last 7 days")
        }
    val text =
        if (minutes >= MINUTES_PER_HOUR) {
            "${minutes / MINUTES_PER_HOUR}h ${"%02d".format(
                minutes % MINUTES_PER_HOUR,
            )}m"
        } else {
            "${minutes}m"
        }
    Panel(size, modifier, onClick, kicker, text, caption)
}

@Composable
private fun DeviceWidget(data: WidgetData, options: Map<String, String>, size: WidgetSize, modifier: Modifier, onClick: () -> Unit) {
    val stats = data.device
    val shown =
        buildList {
            if (options["cpu"] != "Hidden") add("CPU" to stats?.cpu.orEmpty())
            if (options["fan"] != "Hidden") add("Fan" to stats?.fan.orEmpty())
            if (options["storage"] != "Hidden") add("Storage" to stats?.free.orEmpty())
        }
    Card(modifier, onClick, look(size).pad) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Kicker("DEVICE", 9)
            when {
                stats == null -> Line("Reading…")
                shown.isEmpty() -> Line("Nothing selected", lines = 2)
                size == WidgetSize.Small -> {
                    Head(shown.first().second, 15)
                    Line(shown.first().first, 10)
                }
                size == WidgetSize.Wide ->
                    Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        shown.forEach { Stat(it.first, it.second) }
                    }
                else ->
                    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        shown.forEach {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Line(it.first, 11)
                                Head(it.second, 13)
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) =
    Column {
        Line(label, 10)
        Head(value, 14)
    }

@Composable
private fun NowPlayingWidget(data: WidgetData, size: WidgetSize, modifier: Modifier, onClick: () -> Unit) {
    val playing = data.nowPlaying
    val (headline, detail) =
        when {
            !data.nowPlayingAllowed -> "Needs notification access" to "Home > Y > Widget settings"
            playing == null -> "Nothing is playing" to null
            else -> playing.title to listOf(playing.artist, playing.app).filter { it.isNotBlank() }.joinToString(" · ")
        }
    if (size == WidgetSize.Small) {
        Card(modifier, onClick, look(size).pad) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Badge(NOTE_PATH, 38.dp)
            }
        }
    } else {
        Panel(size, modifier, onClick, "NOW PLAYING", headline, detail, icon = NOTE_PATH)
    }
}

@Composable
internal fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).background(YggTheme.colors.track, RoundedCornerShape(2.dp))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).background(YggTheme.colors.accent, RoundedCornerShape(2.dp)))
    }
}
