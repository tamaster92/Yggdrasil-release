package dev.yggdrasil.app

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import dev.yggdrasil.core.data.LibraryRepository
import dev.yggdrasil.core.model.AchievementSummary
import dev.yggdrasil.core.model.DeviceStats
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.RandomPick
import dev.yggdrasil.core.model.SessionRow
import dev.yggdrasil.core.model.ThemeWidget
import dev.yggdrasil.core.model.WidgetCatalogue
import dev.yggdrasil.core.model.WidgetData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val CLOCK_TICK_MS = 20_000L
private const val BATTERY_TICK_MS = 30_000L
private const val DEVICE_TICK_MS = 15_000L
private const val NOW_PLAYING_TICK_MS = 4_000L
private const val RECENT_COUNT = 3
private const val WEEK_DAYS = 7
private const val MONTH_DAYS = 30
private const val MILLIS_PER_DAY = 86_400_000L
private const val SECONDS_PER_MINUTE = 60
private const val PERCENT = 100
private const val GIGABYTE = 1_073_741_824.0

/** Reads for the built-in home widgets. Each call is cheap, but the device one may wait on Shizuku, so call it off the main thread. */
object WidgetReads {
    fun battery(context: Context): Pair<Int, Boolean> {
        val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1 to false
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, PERCENT).coerceAtLeast(1)
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        return (if (level < 0) -1 else level * PERCENT / scale) to (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

    fun device(device: DeviceControl): DeviceStats {
        val state = device.read()
        val free = runCatching { StatFs(Environment.getExternalStorageDirectory().path).availableBytes / GIGABYTE }.getOrNull()
        return DeviceStats(state.cpuTemp, state.fan, free?.let { "%.1f GB free".format(it) } ?: "Not readable")
    }

    fun minutesSince(sessions: List<SessionRow>, now: Long, days: Int): Int =
        sessions.filter { it.startedAt >= now - days * MILLIS_PER_DAY }.sumOf { it.seconds } / SECONDS_PER_MINUTE

    fun recent(games: List<Game>): List<Game> {
        val launched = games.filter { it.lastPlayedAtMs != null }.sortedByDescending { it.lastPlayedAtMs }
        return launched.ifEmpty { games.filter { it.lastPlayedDaysAgo != null }.sortedBy { it.lastPlayedDaysAgo } }.take(RECENT_COUNT)
    }
}

/** A poller that runs only while [on] is true, so a widget nobody placed costs nothing. */
@Composable
private fun <T> polled(initial: T, on: Boolean, every: Long, vararg keys: Any?, read: suspend () -> T): State<T> =
    produceState(initial, on, *keys) {
        if (!on) return@produceState
        while (true) {
            value = withContext(Dispatchers.IO) { read() }
            delay(every)
        }
    }

/** Everything the home widgets show, refreshed only for the widget types that are on the grid. */
@Composable
@Suppress("LongParameterList")
fun rememberWidgetData(
    context: Context,
    device: DeviceControl,
    library: LibraryRepository,
    refs: Set<String>,
    games: List<Game>,
    achievements: AchievementSummary?,
    items: List<HomeItem>,
    systems: List<GameSystem>,
    themeWidgets: Map<String, ThemeWidget> = emptyMap(),
): WidgetData {
    // A theme widget polls only the data it names, and only while it is on the grid.
    val need = refs + refs.flatMap { themeWidgets[it]?.needs.orEmpty() }
    val now by polled(System.currentTimeMillis(), WidgetCatalogue.CLOCK in need, CLOCK_TICK_MS) { System.currentTimeMillis() }
    val battery by polled(-1 to false, WidgetCatalogue.BATTERY in need, BATTERY_TICK_MS) { WidgetReads.battery(context) }
    val stats by polled<DeviceStats?>(null, WidgetCatalogue.DEVICE in need, DEVICE_TICK_MS) { WidgetReads.device(device) }
    val playing by polled(NowPlayingState(null, false), WidgetCatalogue.NOW_PLAYING in need, NOW_PLAYING_TICK_MS) {
        NowPlayingState(NowPlayingSource.current(context), NowPlayingSource.allowed(context))
    }
    val minutes by polled(Triple(0, 0, 0), WidgetCatalogue.PLAYTIME in need, BATTERY_TICK_MS, games.sumOf { it.playtimeMinutes }) {
        val sessions = library.sessions()
        val at = System.currentTimeMillis()
        Triple(
            WidgetReads.minutesSince(sessions, at, WEEK_DAYS),
            WidgetReads.minutesSince(sessions, at, MONTH_DAYS),
            games.sumOf {
                it.playtimeMinutes
            },
        )
    }
    val picks =
        items.filter { it.ref == WidgetCatalogue.RANDOM }.mapNotNull { item ->
            RandomPick.pick(games, systems, item.options, item.id, RandomRolls.seed, RandomRolls.rolls[item.id] ?: 0)?.let { item.id to it }
        }.toMap()
    return WidgetData(
        nowMillis = now,
        batteryPercent = battery.first,
        charging = battery.second,
        continueGame = library.continuePlaying(),
        recent = WidgetReads.recent(games),
        achievements = achievements,
        weekMinutes = minutes.first,
        monthMinutes = minutes.second,
        allMinutes = minutes.third,
        randomGames = picks,
        device = stats,
        nowPlaying = playing.current,
        nowPlayingAllowed = playing.allowed,
        themeWidgets = themeWidgets,
    )
}

/** What the Now playing widget reads: the current track and whether notification access has been given. */
data class NowPlayingState(val current: dev.yggdrasil.core.model.NowPlaying?, val allowed: Boolean)

/** Which random pick each Random game widget is on. The seed changes each time the launcher starts, so a new session shows new games. */
object RandomRolls {
    val seed: Long = System.nanoTime()
    val rolls = androidx.compose.runtime.mutableStateMapOf<String, Int>()
}
