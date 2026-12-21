package dev.yggdrasil.featureshowcase

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.ArtImage
import dev.yggdrasil.core.design.GameCover
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.themeBackdrop
import dev.yggdrasil.core.design.yggTileLook
import dev.yggdrasil.core.model.CoverPalette
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.TransferState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the top screen shows. Derived from the bottom screen's focused item. */
sealed interface TopContent {
    data class SystemHero(val system: GameSystem, val covers: List<Game>) : TopContent

    data class GameHero(val game: Game, val systemName: String, val progress: String? = null) : TopContent

    data class Message(val title: String, val subtitle: String, val iconPackage: String? = null) : TopContent

    /** The theme editor is open: a small home screen drawn from the tokens being edited. */
    data class ThemePreview(val themeName: String) : TopContent

    data class Transfer(val state: TransferState) : TopContent

    /** The overlay is open: the game's art dimmed under a Paused title. */
    data class Paused(val game: Game, val systemName: String, val sessionMinutes: Int) : TopContent
}

private const val LOGO_BOX_WITH_VIDEO = 440f
private const val LOGO_BOX_WIDE = 560f
private const val DESIGN_WIDTH = 960f

/** Top screen: showcase of the focused thing, scaled from the 960 wide mockup to any width. */
@Composable
fun TopScreen(content: TopContent, modifier: Modifier = Modifier, showClock: Boolean = true, onNeedVideo: (Game) -> Unit = {}) {
    BoxWithConstraints(
        modifier.fillMaxSize().background(dev.yggdrasil.core.design.YggTheme.colors.backdrop)
            .themeBackdrop(dev.yggdrasil.core.design.BackdropKind.Top),
    ) {
        val u = maxWidth.value / DESIGN_WIDTH

        fun dp(v: Float): Dp = (v * u).dp

        fun sp(v: Float): TextUnit = (v * u).sp
        when (content) {
            is TopContent.SystemHero -> SystemHero(content, ::dp, ::sp)
            is TopContent.GameHero -> GameHero(content, ::dp, ::sp, onNeedVideo)
            is TopContent.Message -> Message(content, ::dp, ::sp)
            is TopContent.ThemePreview -> ThemePreview(content, ::dp, ::sp)
            is TopContent.Transfer -> TransferTop(content.state, ::dp, ::sp)
            is TopContent.Paused -> {
                GameHero(TopContent.GameHero(content.game, content.systemName), ::dp, ::sp, {})
                PausedLayer(content, ::dp, ::sp)
            }
        }
        StatusStrip(Modifier.padding(top = dp(28f), start = dp(40f), end = dp(40f)), showClock, ::dp, ::sp)
    }
}

@Composable
private fun Sky(palette: CoverPalette, tint: Long? = null) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(tint ?: palette.sky1), Color(palette.sky2), Color(palette.sky3).copy(alpha = 0.9f))))
        drawCircle(Color(palette.sun).copy(alpha = 0.9f), size.height * 0.17f, Offset(size.width * 0.79f, size.height * 0.37f))
        val far =
            Path().apply {
                moveTo(0f, size.height * 0.70f)
                lineTo(size.width * 0.15f, size.height * 0.50f)
                lineTo(size.width * 0.27f, size.height * 0.67f)
                lineTo(size.width * 0.44f, size.height * 0.43f)
                lineTo(size.width * 0.58f, size.height * 0.65f)
                lineTo(size.width * 0.73f, size.height * 0.54f)
                lineTo(size.width * 0.88f, size.height * 0.70f)
                lineTo(size.width, size.height * 0.59f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
        drawPath(far, Color(0xFF0F0A1C).copy(alpha = 0.7f))
        drawRect(Brush.horizontalGradient(listOf(Color(0xD9050506), Color(0x33050506), Color.Transparent)))
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.SystemHero(
    content: TopContent.SystemHero,
    dp: (Float) -> Dp,
    sp: (Float) -> TextUnit,
) {
    val s = content.system
    val fallback = CoverPalette(0xFF14101F, 0xFF2A1B3D, 0xFF14101F, 0xFF2A1B3D, 0xFF5A2E4A, 0xFFC9A064, 0)
    val sky = content.covers.firstOrNull()?.palette ?: fallback
    Sky(sky, tint = s.tileBg)
    (s.heroPath ?: s.coverPath)?.let {
        ArtImage(it, Modifier.fillMaxSize(), if (s.heroPath != null) ContentScale.Crop else ContentScale.Fit)
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(Color(0xE6050506), Color(0x66050506), Color.Transparent)),
            ),
        )
        Box(Modifier.fillMaxSize().background(Color(0x40050506)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xB3050506), Color.Transparent), endY = 260f)))
    }
    Column(
        Modifier.align(Alignment.BottomStart).padding(start = dp(40f), bottom = dp(56f)),
        verticalArrangement = Arrangement.spacedBy(dp(10f)),
    ) {
        if (s.maker.isNotEmpty()) {
            Text(
                if (s.year > 0) "${s.maker.uppercase()} · ${s.year}" else s.maker.uppercase(),
                style = YggTheme.type.label.copy(fontSize = sp(12f), letterSpacing = sp(1.7f)),
                color = YggTheme.colors.accent,
            )
        }
        val logo = s.logoPath
        if (logo != null) {
            // A fixed box left of the cover fan: a wide logo is scaled down to fit it, a narrow one is scaled up to the height.
            ArtImage(logo, Modifier.size(width = dp(440f), height = dp(140f)), ContentScale.Fit, Alignment.CenterStart)
        } else {
            Text(s.name.uppercase(), style = YggTheme.type.display.copy(fontSize = sp(96f), lineHeight = sp(90f)), color = Color.White)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dp(22f))) {
            Text("${s.gameCount} games", style = YggTheme.type.body.copy(fontSize = sp(14f)), color = YggTheme.colors.textSoft)
            Text("${s.hours}h played", style = YggTheme.type.body.copy(fontSize = sp(14f)), color = YggTheme.colors.textSoft)
        }
    }
    Fan(content.covers.take(3), dp)
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Fan(covers: List<Game>, dp: (Float) -> Dp) {
    val angles = listOf(-8f, 0f, 8f)
    val xs = listOf(-290f, -150f, -40f)
    covers.forEachIndexed { i, game ->
        GameCover(
            game,
            Modifier.align(Alignment.BottomEnd).offset(x = dp(xs[i]), y = dp(-(60f + if (i == 1) 0f else 10f))).rotate(angles[i])
                .size(width = dp(if (i == 1) 130f else 120f), height = dp(if (i == 1) 184f else 170f)),
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.GameHero(
    content: TopContent.GameHero,
    dp: (Float) -> Dp,
    sp: (Float) -> TextUnit,
    onNeedVideo: (Game) -> Unit,
) {
    val g = content.game
    Sky(g.palette)
    androidx.compose.runtime.LaunchedEffect(g.id, g.videoPath) {
        if (g.videoPath == null && g.heroPath != null) onNeedVideo(g)
    }
    (g.heroPath ?: g.screenshotPath)?.let {
        ArtImage(it, Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(Color(0xE6050506), Color(0x66050506), Color.Transparent)),
            ),
        )
        // Pale art would swallow the clock and the wordmark, so darken the whole picture a little and the top edge more.
        Box(Modifier.fillMaxSize().background(Color(0x40050506)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xB3050506), Color.Transparent), endY = 260f)))
    }
    // The preview slot: the video if there is one, otherwise the scraped screenshot in the same place.
    val slot = Modifier.align(Alignment.BottomEnd).padding(end = dp(40f), bottom = dp(56f)).size(width = dp(400f), height = dp(225f))
    val still = g.screenshotPath
    // A video that cannot be decoded is dropped for as long as this game stays on screen, and its screenshot takes the slot.
    var failed by remember(g.id, g.videoPath) { mutableStateOf(false) }
    val video = g.videoPath.takeUnless { failed }
    if (video != null) {
        VideoPreview(video, dp(14f), slot) { failed = true }
    } else if (still != null) {
        ArtImage(still, slot.clip(androidx.compose.foundation.shape.RoundedCornerShape(dp(14f))))
    }
    val hasPreview = video != null || still != null
    Column(
        Modifier.align(Alignment.BottomStart).padding(start = dp(40f), bottom = dp(56f), end = dp(40f)),
        verticalArrangement = Arrangement.spacedBy(dp(10f)),
    ) {
        Text(
            listOf(g.genre.uppercase(), content.systemName.uppercase(), g.year.takeIf { it > 0 }?.toString().orEmpty())
                .filter { it.isNotEmpty() }.joinToString(" · "),
            style = YggTheme.type.label.copy(fontSize = sp(12f), letterSpacing = sp(1.7f)),
            color = YggTheme.colors.accent,
        )
        val logo = g.logoPath
        if (logo != null) {
            // Scaled to fit a box: narrower when a preview sits on the right.
            val width = if (hasPreview) LOGO_BOX_WITH_VIDEO else LOGO_BOX_WIDE
            ArtImage(logo, Modifier.size(width = dp(width), height = dp(130f)), ContentScale.Fit, Alignment.CenterStart)
        } else {
            val size = titleSize(g.title.length)
            Text(
                g.title.uppercase(),
                style = YggTheme.type.display.copy(fontSize = sp(size), lineHeight = sp(size * TITLE_LINE_RATIO)),
                color = Color.White,
                maxLines = TITLE_MAX_LINES,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Text(g.tagline, style = YggTheme.type.body.copy(fontSize = sp(16f)), color = YggTheme.colors.textSoft)
        Row(horizontalArrangement = Arrangement.spacedBy(dp(22f))) {
            Text(
                if (g.played) "${g.playtimeLabel} played" else "Not played yet",
                style = YggTheme.type.body.copy(fontSize = sp(14f)),
                color = YggTheme.colors.textSoft,
            )
            if (g.rating > 0f) {
                Text("%.1f / 5".format(g.rating), style = YggTheme.type.body.copy(fontSize = sp(14f)), color = YggTheme.colors.textSoft)
            }
        }
        content.progress?.let {
            Text(
                it.uppercase(),
                style = YggTheme.type.label.copy(fontSize = sp(12f), letterSpacing = sp(1.7f)),
                color = YggTheme.colors.accent,
            )
        }
    }
}

@Composable
private fun Message(content: TopContent.Message, dp: (Float) -> Dp, sp: (Float) -> TextUnit) {
    Box(Modifier.fillMaxSize().background(YggTheme.colors.ground), contentAlignment = Alignment.CenterStart) {
        Column(Modifier.padding(start = dp(40f)), verticalArrangement = Arrangement.spacedBy(dp(8f))) {
            content.iconPackage?.let {
                dev.yggdrasil.core.design.AppIcon(it, Modifier.size(dp(120f)).clip(RoundedCornerShape(dp(26f)))) {}
            }
            Text(
                content.title.uppercase(),
                style = YggTheme.type.display.copy(fontSize = sp(80f), lineHeight = sp(76f)),
                color = YggTheme.colors.accent,
            )
            Text(content.subtitle, style = YggTheme.type.body.copy(fontSize = sp(16f)), color = YggTheme.colors.textMuted)
        }
    }
}

/** The top screen while the theme editor is open: title, tiles, and a Continue card, all drawn from the live theme. */
@Composable
private fun ThemePreview(content: TopContent.ThemePreview, dp: (Float) -> Dp, sp: (Float) -> TextUnit) {
    val colors = YggTheme.colors
    val shapes = YggTheme.shapes
    val corner = RoundedCornerShape(dp(shapes.cornerRadius.value))
    Column(
        Modifier.fillMaxSize().background(colors.ground).padding(start = dp(40f), end = dp(40f), top = dp(64f)),
        verticalArrangement = Arrangement.spacedBy(dp(18f)),
    ) {
        Text(
            content.themeName.uppercase(),
            style = YggTheme.type.display.copy(fontSize = sp(64f), lineHeight = sp(60f)),
            color = colors.accent,
        )
        Text("5 systems · 198 games", style = YggTheme.type.body.copy(fontSize = sp(16f)), color = colors.textMuted)
        // Drawn with the same look as real tiles, so the focus style, shadow, outline and gap follow the editor live.
        Row(horizontalArrangement = Arrangement.spacedBy(dp(14f * shapes.tileGap))) {
            repeat(4) { i ->
                Box(Modifier.size(width = dp(150f), height = dp(104f)).yggTileLook(focused = i == 0, background = colors.tile))
            }
        }
        Row(
            Modifier.fillMaxWidth().yggTileLook(focused = false, background = colors.surface).padding(dp(18f)),
            horizontalArrangement = Arrangement.spacedBy(dp(18f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(dp(84f)).background(colors.surfaceHigh, corner))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(8f))) {
                Text("CONTINUE", style = YggTheme.type.label.copy(fontSize = sp(12f)), color = colors.accent)
                Text("Chrono Trigger", style = YggTheme.type.heading.copy(fontSize = sp(22f)), color = colors.text)
                Box(Modifier.fillMaxWidth().height(dp(6f)).background(colors.track, RoundedCornerShape(dp(3f)))) {
                    Box(Modifier.fillMaxWidth(0.4f).height(dp(6f)).background(colors.accent, RoundedCornerShape(dp(3f))))
                }
            }
            Box(
                Modifier.background(
                    colors.accent,
                    RoundedCornerShape(dp(shapes.cornerRadius.value)),
                ).padding(horizontal = dp(22f), vertical = dp(10f)),
            ) {
                Text("Resume", style = YggTheme.type.label.copy(fontSize = sp(15f)), color = colors.ground)
            }
        }
    }
}

/** A dark layer over the game's art with the Paused title and how long this session has run. */
@Composable
private fun PausedLayer(content: TopContent.Paused, dp: (Float) -> Dp, sp: (Float) -> TextUnit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC050506)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dp(8f))) {
            Text("PAUSED", style = YggTheme.type.display.copy(fontSize = sp(96f), lineHeight = sp(92f)), color = YggTheme.colors.accent)
            Text(content.game.title, style = YggTheme.type.body.copy(fontSize = sp(20f)), color = YggTheme.colors.text)
            Text(
                "This session " + if (content.sessionMinutes < 1) "under a minute" else "${content.sessionMinutes} min",
                style = YggTheme.type.body.copy(fontSize = sp(16f)),
                color = YggTheme.colors.textMuted,
            )
        }
    }
}

/** Top screen while Transfer is open: the address and PIN large enough to read from across a desk, then what has arrived. */
@Composable
private fun TransferTop(state: TransferState, dp: (Float) -> Dp, sp: (Float) -> TextUnit) {
    Column(
        Modifier.fillMaxSize().background(YggTheme.colors.ground).padding(start = dp(40f), end = dp(40f), top = dp(96f), bottom = dp(40f)),
        verticalArrangement = Arrangement.spacedBy(dp(10f)),
    ) {
        Text("TRANSFER", style = YggTheme.type.display.copy(fontSize = sp(80f), lineHeight = sp(76f)), color = YggTheme.colors.accent)
        if (!state.running) {
            Text(
                state.message.ifEmpty { "Starting…" },
                style = YggTheme.type.body.copy(fontSize = sp(18f)),
                color = YggTheme.colors.textMuted,
            )
            return
        }
        Text(state.url, style = YggTheme.type.heading.copy(fontSize = sp(34f)), color = YggTheme.colors.text)
        Text(
            "PIN  ${state.pin}",
            style = YggTheme.type.heading.copy(fontSize = sp(34f), letterSpacing = sp(4f)),
            color = YggTheme.colors.accent,
        )
        state.files.take(TRANSFER_ROWS).forEach { f ->
            val shown =
                if (f.status == "done") {
                    "Done"
                } else if (f.status == "failed") {
                    f.note.ifEmpty { "Failed" }
                } else {
                    "${if (f.total > 0) f.received * 100 / f.total else 0}%"
                }
            Text("${f.name} · $shown", style = YggTheme.type.body.copy(fontSize = sp(16f)), color = YggTheme.colors.textSoft)
        }
    }
}

private const val TRANSFER_ROWS = 6

/** YGGDRASIL wordmark with the real clock and battery level. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.StatusStrip(
    modifier: Modifier,
    showClock: Boolean,
    dp: (Float) -> Dp,
    sp: (Float) -> TextUnit,
) {
    val context = LocalContext.current
    val clock: State<String> =
        produceState("") {
            val format = SimpleDateFormat("HH:mm", Locale.getDefault())
            while (true) {
                value = format.format(Date())
                delay(CLOCK_TICK_MS)
            }
        }
    val power: State<Power> =
        produceState(Power(-1, false)) {
            while (true) {
                value = power(context)
                delay(BATTERY_TICK_MS)
            }
        }
    val wifi: State<Int> =
        produceState(WIFI_OFF) {
            while (true) {
                value = wifiLevel(context)
                delay(WIFI_TICK_MS)
            }
        }
    Row(modifier.align(Alignment.TopStart).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "YGGDRASIL",
            Modifier.weight(1f),
            color = YggTheme.colors.accent,
            style = YggTheme.type.title.copy(fontSize = sp(26f), letterSpacing = sp(1.5f)),
        )
        if (showClock) Text(clock.value, style = YggTheme.type.label.copy(fontSize = sp(13f)), color = YggTheme.colors.text)
        WifiIcon(wifi.value, Modifier.padding(start = dp(14f)).size(dp(20f), dp(15f)))
        if (power.value.percent >= 0) {
            BatteryIcon(power.value, Modifier.padding(start = dp(12f)).size(dp(26f), dp(13f)))
            Text(
                "${power.value.percent}%",
                Modifier.padding(start = dp(6f)),
                style = YggTheme.type.label.copy(fontSize = sp(13f)),
                color = YggTheme.colors.text,
            )
        }
    }
}

/** A battery drawn as an outline that fills with the charge: red when nearly empty, accent while charging, and a bolt on the charger. */
@Composable
private fun BatteryIcon(power: Power, modifier: Modifier) {
    val ink = YggTheme.colors.text
    val fill =
        when {
            power.charging -> YggTheme.colors.accent
            power.percent <= LOW_BATTERY -> YggTheme.colors.danger
            else -> ink
        }
    Canvas(modifier) {
        val nub = size.width * NUB_RATIO
        val body = size.width - nub
        val line = size.height * LINE_RATIO
        val corner = androidx.compose.ui.geometry.CornerRadius(size.height * CORNER_RATIO)
        drawRoundRect(
            ink,
            Offset(line / 2, line / 2),
            androidx.compose.ui.geometry.Size(body - line, size.height - line),
            corner,
            Stroke(line),
        )
        drawRoundRect(ink, Offset(body, size.height * NUB_INSET), androidx.compose.ui.geometry.Size(nub, size.height * NUB_HEIGHT), corner)
        val inner = line * 2
        val width = (body - inner * 2) * power.percent.coerceIn(0, PERCENT) / PERCENT
        if (width > 0f) {
            drawRoundRect(
                fill,
                Offset(inner, inner),
                androidx.compose.ui.geometry.Size(width, size.height - inner * 2),
                androidx.compose.ui.geometry.CornerRadius(size.height * CORNER_RATIO / 2),
            )
        }
        if (power.charging) {
            val cx = body / 2
            val bolt =
                Path().apply {
                    moveTo(cx + size.width * BOLT_X, size.height * BOLT_TOP)
                    lineTo(cx - size.width * BOLT_X, size.height * BOLT_MID)
                    lineTo(cx, size.height * BOLT_MID)
                    lineTo(cx - size.width * BOLT_X, size.height * BOLT_BOTTOM)
                    lineTo(cx + size.width * BOLT_X, size.height * BOLT_LOWER)
                    lineTo(cx, size.height * BOLT_LOWER)
                    close()
                }
            drawPath(bolt, Color(BOLT_COLOR))
        }
    }
}

/** The Wi-Fi fan: a dot and three arcs, lit by signal strength (0 = no connection, 4 = full). Off or not connected is drawn dim. */
@Composable
private fun WifiIcon(level: Int, modifier: Modifier) {
    val on = YggTheme.colors.text
    val off = YggTheme.colors.textMuted.copy(alpha = DIM_ALPHA)
    Canvas(modifier) {
        val stroke = size.height * WIFI_STROKE
        val dot = stroke * WIFI_DOT
        val centre = Offset(size.width / 2, size.height - dot)
        drawCircle(if (level >= 1) on else off, dot, centre)
        for (arc in 1..WIFI_ARCS) {
            val radius = (size.height - dot * 2) * arc / WIFI_ARCS
            drawArc(
                color = if (level > arc) on else off,
                startAngle = WIFI_START,
                sweepAngle = WIFI_SWEEP,
                useCenter = false,
                topLeft = Offset(centre.x - radius, centre.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        if (level == WIFI_OFF) {
            drawLine(off, Offset(size.width * SLASH_FROM, size.height * SLASH_FROM), Offset(size.width * SLASH_TO, size.height), stroke)
        }
    }
}

private data class Power(val percent: Int, val charging: Boolean)

private fun power(context: Context): Power {
    val intent: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val plugged = (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    return Power(if (level >= 0 && scale > 0) level * PERCENT / scale else -1, plugged)
}

/** Signal bars 1..4 while connected, 0 when Wi-Fi is on but not connected, WIFI_OFF when it is switched off. */
@Suppress("DEPRECATION")
private fun wifiLevel(context: Context): Int {
    val manager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    val info = manager?.takeIf { it.isWifiEnabled }?.connectionInfo
    return when {
        manager == null || !manager.isWifiEnabled -> WIFI_OFF
        // Apps without the location permission get the network id blanked (-1) even when connected, so only the signal tells.
        info == null || info.rssi <= NO_SIGNAL_DBM -> 0
        else -> manager.calculateSignalLevel(info.rssi).coerceIn(1, WIFI_ARCS + 1)
    }
}

private const val CLOCK_TICK_MS = 15_000L
private const val BATTERY_TICK_MS = 60_000L
private const val WIFI_TICK_MS = 10_000L
private const val WIFI_OFF = -1
private const val WIFI_ARCS = 3
private const val WIFI_START = -135f
private const val WIFI_SWEEP = 90f
private const val WIFI_STROKE = 0.14f
private const val WIFI_DOT = 0.9f
private const val SLASH_FROM = 0.1f
private const val SLASH_TO = 0.9f
private const val NO_SIGNAL_DBM = -126
private const val DIM_ALPHA = 0.45f
private const val LOW_BATTERY = 15
private const val NUB_RATIO = 0.1f
private const val NUB_INSET = 0.3f
private const val NUB_HEIGHT = 0.4f
private const val LINE_RATIO = 0.1f
private const val CORNER_RATIO = 0.2f
private const val BOLT_X = 0.04f
private const val BOLT_TOP = 0.15f
private const val BOLT_MID = 0.55f
private const val BOLT_BOTTOM = 0.85f
private const val BOLT_LOWER = 0.45f
private const val BOLT_COLOR = 0xFF0A0B0DL
private const val PERCENT = 100

private const val TITLE_LINE_RATIO = 0.95f
private const val TITLE_MAX_LINES = 3
private const val SHORT_TITLE = 18
private const val MEDIUM_TITLE = 32
private const val LONG_TITLE = 56
private const val SIZE_SHORT = 88f
private const val SIZE_MEDIUM = 64f
private const val SIZE_LONG = 48f
private const val SIZE_VERY_LONG = 36f

/** Shrinks the big title as it gets longer, so a long file name never grows over the header. */
private fun titleSize(length: Int): Float =
    when {
        length <= SHORT_TITLE -> SIZE_SHORT
        length <= MEDIUM_TITLE -> SIZE_MEDIUM
        length <= LONG_TITLE -> SIZE_LONG
        else -> SIZE_VERY_LONG
    }
