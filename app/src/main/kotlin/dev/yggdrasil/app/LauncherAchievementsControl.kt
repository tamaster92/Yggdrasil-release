package dev.yggdrasil.app

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.achievements.LauncherAchievementDef
import dev.yggdrasil.core.data.achievements.LauncherAchievements
import dev.yggdrasil.core.data.achievements.LauncherStats
import dev.yggdrasil.core.data.db.LibraryDb
import dev.yggdrasil.core.model.LauncherAchievement
import dev.yggdrasil.core.model.SessionRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The achievements the launcher hands out itself. They are worked out from play sessions, the library and setup, all on this device. */
@Singleton
class LauncherAchievementsControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        db: LibraryDb,
        private val scope: CoroutineScope,
    ) {
        private val prefs = context.getSharedPreferences("launcher_achievements", Context.MODE_PRIVATE)
        private val games = db.games()
        private val scrapes = db.scrapes()
        private val defs: List<LauncherAchievementDef> =
            LauncherAchievements.parse(context.assets.open("achievements.json").bufferedReader().use { it.readText() })

        private val _list = MutableStateFlow<List<LauncherAchievement>>(emptyList())
        val list: StateFlow<List<LauncherAchievement>> = _list.asStateFlow()

        private val _unlocks = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 1)

        /** A line to show when something has just been unlocked: the title, or a count when several came at once. */
        val unlocks: SharedFlow<String> = _unlocks.asSharedFlow()

        init {
            evaluate()
        }

        /** Works out every achievement again from the data, saves new unlocks and announces them. Safe to call often. */
        fun evaluate() {
            scope.launch(Dispatchers.IO) {
                val stats =
                    LauncherStats(
                        sessions = games.allSessions().map { SessionRow(it.gameId, it.startedAt, it.seconds) },
                        libraryGames = games.ids().size,
                        scrapedGames = scrapes.readyCount(),
                        setupDone = context.getSharedPreferences("setup", Context.MODE_PRIVATE).getBoolean("done", false),
                    )
                val already = defs.filter { prefs.getLong(key(it.id), 0L) > 0 }.map { it.id }.toSet()
                val fresh = LauncherAchievements.newlyUnlocked(defs, stats, already)
                if (fresh.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    prefs.edit().apply { fresh.forEach { putLong(key(it.id), now) } }.apply()
                    _unlocks.emit(if (fresh.size == 1) fresh.first().title else "${fresh.size} achievements")
                }
                _list.value =
                    defs.map {
                        val p = LauncherAchievements.progress(it, stats)
                        LauncherAchievement(it.id, it.title, it.description, p.current, p.target, prefs.getLong(key(it.id), 0L))
                    }
            }
        }

        private fun key(id: String) = "u_$id"
    }
