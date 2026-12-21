package dev.yggdrasil.core.data.achievements

import dev.yggdrasil.core.model.SessionRow
import org.json.JSONArray
import org.json.JSONException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One achievement the launcher itself hands out, as written in `profiles/achievements.json`. */
data class LauncherAchievementDef(val id: String, val title: String, val description: String, val rule: String, val target: Int)

/** What the rules look at. */
data class LauncherStats(
    val sessions: List<SessionRow>,
    val libraryGames: Int,
    val scrapedGames: Int,
    val setupDone: Boolean,
    val zone: ZoneId = ZoneId.systemDefault(),
)

/** How far along one achievement is. */
data class LauncherProgress(val current: Int, val target: Int) {
    val unlocked get() = current >= target
}

object LauncherAchievements {
    private const val SECONDS_PER_HOUR = 3600
    private const val NIGHT_END_HOUR = 4
    private const val PERCENT = 100

    /** Reads the definitions, skipping any that are incomplete. Returns an empty list when the file is not valid JSON. */
    fun parse(json: String): List<LauncherAchievementDef> =
        try {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                LauncherAchievementDef(
                    o.optString("id"),
                    o.optString("title"),
                    o.optString("description"),
                    o.optString("rule"),
                    o.optInt("target"),
                )
                    .takeIf { it.id.isNotBlank() && it.title.isNotBlank() && it.rule.isNotBlank() && it.target > 0 }
            }
        } catch (_: JSONException) {
            emptyList()
        }

    /** The current value for a rule; an unknown rule never progresses. */
    fun progress(def: LauncherAchievementDef, stats: LauncherStats): LauncherProgress =
        LauncherProgress(
            when (def.rule) {
                "launches" -> stats.sessions.size
                "games_played" -> stats.sessions.map { it.gameId }.distinct().size
                "hours_played" -> stats.sessions.sumOf { it.seconds } / SECONDS_PER_HOUR
                "streak_days" -> longestStreak(stats)
                "night_session" -> stats.sessions.count { hourOf(it.startedAt, stats.zone) < NIGHT_END_HOUR }
                "library_size" -> stats.libraryGames
                "setup_done" -> if (stats.setupDone) 1 else 0
                "scraped_percent" -> if (stats.libraryGames == 0) 0 else stats.scrapedGames * PERCENT / stats.libraryGames
                else -> 0
            }.coerceAtMost(def.target),
            def.target,
        )

    /** The achievements that are met now and were not before. */
    fun newlyUnlocked(
        defs: List<LauncherAchievementDef>,
        stats: LauncherStats,
        already: Set<String>,
    ): List<LauncherAchievementDef> = defs.filter { it.id !in already && progress(it, stats).unlocked }

    private fun hourOf(
        millis: Long,
        zone: ZoneId,
    ) = Instant.ofEpochMilli(millis).atZone(zone).hour

    private fun longestStreak(stats: LauncherStats): Int {
        val days = stats.sessions.map { LocalDate.ofInstant(Instant.ofEpochMilli(it.startedAt), stats.zone) }.distinct().sorted()
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        for (day in days) {
            run = if (previous != null && previous.plusDays(1) == day) run + 1 else 1
            best = maxOf(best, run)
            previous = day
        }
        return best
    }
}
