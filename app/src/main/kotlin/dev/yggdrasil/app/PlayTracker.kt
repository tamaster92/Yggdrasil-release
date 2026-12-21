package dev.yggdrasil.app

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.RealLibraryRepository
import dev.yggdrasil.core.data.playtime.ForegroundTime
import dev.yggdrasil.core.data.playtime.UsageEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Times a game from launch until it is over and records it as a session.
 *
 * The running session lives in SharedPreferences, so it survives the launcher being killed while a heavy emulator runs.
 * With usage access the time is how long the emulator was really in front, which also covers an emulator that closes by
 * itself or is left in the background. Without it the time runs from launch to the end, and a launcher that was dead in
 * between ends the session at its last heartbeat.
 */
@Singleton
class PlayTracker
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val real: RealLibraryRepository,
        private val ra: RaControl,
        private val achievements: LauncherAchievementsControl,
        private val scope: CoroutineScope,
    ) {
        private val prefs = context.getSharedPreferences("play_session", Context.MODE_PRIVATE)
        private val clock: () -> Long = System::currentTimeMillis
        private var heartbeat: Job? = null

        /** The emulator package of the game that is running, if any. */
        val activePackage: String? get() = prefs.getString(PKG, null)

        /** The id of the game that is running, if any. */
        val activeGame: String? get() = if (activePackage == null) null else prefs.getString(GAME, null)

        /** Minutes since the running game was started. */
        fun sessionMinutes(): Int = ((clock() - prefs.getLong(STARTED, clock())) / MILLIS / SECONDS_PER_MINUTE).toInt().coerceAtLeast(0)

        fun start(gameId: String, pkg: String) {
            end()
            val now = clock()
            prefs.edit().putString(GAME, gameId).putString(PKG, pkg).putLong(STARTED, now).putLong(SEEN, now).apply()
            // Continue should show this game straight away, not only once the emulator has closed.
            scope.launch { real.markPlayed(gameId) }
            beat()
        }

        /** Call when the launcher comes up: keeps timing a game that is still running. */
        fun resume() {
            if (activePackage != null && heartbeat == null) beat()
        }

        /** Ends the running session, if there is one, and records it unless it was only a moment. */
        fun end() {
            heartbeat?.cancel()
            heartbeat = null
            val game = prefs.getString(GAME, null) ?: return
            val pkg = prefs.getString(PKG, null) ?: return
            val started = prefs.getLong(STARTED, 0L)
            val seen = prefs.getLong(SEEN, started)
            prefs.edit().clear().apply()
            val now = clock()
            val usage = usageAllowed()
            val wall = (if (usage) now else minOf(now, seen + STALE_MS)) - started
            val inFront = if (usage) foreground(pkg, started, now) else null
            val seconds = (minOf(wall, inFront ?: wall).coerceAtLeast(0L) / MILLIS).toInt()
            Log.i(TAG, "Session of $game ended after $seconds s (usage access: $usage)")
            if (seconds >= MIN_SECONDS) {
                scope.launch {
                    real.recordSession(game, started, seconds)
                    ra.refreshGame(game, force = true, announce = true)
                    achievements.evaluate()
                }
            }
        }

        private fun beat() {
            heartbeat?.cancel()
            heartbeat =
                scope.launch {
                    while (isActive) {
                        delay(HEARTBEAT_MS)
                        prefs.edit().putLong(SEEN, clock()).apply()
                    }
                }
        }

        private fun foreground(pkg: String, from: Long, to: Long): Long? {
            val events = events(pkg, from - SLOP_MS, to)
            return if (events.isEmpty()) null else ForegroundTime.of(events, to).millis
        }

        private fun events(pkg: String, from: Long, to: Long): List<UsageEvent> =
            runCatching {
                val stats = context.getSystemService(UsageStatsManager::class.java).queryEvents(from, to)
                val e = UsageEvents.Event()
                val out = mutableListOf<UsageEvent>()
                while (stats.hasNextEvent()) {
                    stats.getNextEvent(e)
                    if (e.packageName != pkg) continue
                    when (e.eventType) {
                        UsageEvents.Event.ACTIVITY_RESUMED -> out.add(UsageEvent(e.timeStamp, true, e.className.orEmpty()))
                        UsageEvents.Event.ACTIVITY_PAUSED -> out.add(UsageEvent(e.timeStamp, false, e.className.orEmpty()))
                    }
                }
                out
            }.getOrDefault(emptyList())

        private fun usageAllowed(): Boolean {
            val ops = context.getSystemService(AppOpsManager::class.java)
            return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
                AppOpsManager.MODE_ALLOWED
        }

        private companion object {
            const val TAG = "ygg-play"
            const val GAME = "game"
            const val PKG = "pkg"
            const val STARTED = "started"
            const val SEEN = "seen"
            const val MILLIS = 1000L
            const val SECONDS_PER_MINUTE = 60L
            const val HEARTBEAT_MS = 30_000L
            const val STALE_MS = 35_000L
            const val SLOP_MS = 2_000L
            const val MIN_SECONDS = 20
        }
    }
