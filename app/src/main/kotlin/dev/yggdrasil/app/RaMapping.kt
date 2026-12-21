package dev.yggdrasil.app

import dev.yggdrasil.core.data.ra.RaProgress
import dev.yggdrasil.core.model.AchievementSummary
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameTrophies
import dev.yggdrasil.core.model.Setting
import dev.yggdrasil.core.model.SettingKind
import dev.yggdrasil.core.model.SettingsCategory
import dev.yggdrasil.core.model.Trophy
import java.text.DateFormat
import java.util.Date

/** Turns the cached RetroAchievements progress into what the trophy screens show. */
object RaMapping {
    private const val MILLIS_PER_DAY = 86_400_000L
    private const val DAYS_IN_WEEK = 7

    /** Earned achievements first, newest first, then the locked ones in RetroAchievements' order. */
    fun trophies(gameId: String, p: RaProgress): GameTrophies {
        val earned = p.achievements.filter { it.earnedAt > 0 }.sortedByDescending { it.earnedAt }
        val locked = p.achievements.filter { it.earnedAt == 0L }
        val date = DateFormat.getDateInstance(DateFormat.MEDIUM)
        return GameTrophies(
            gameId,
            (earned + locked).map {
                Trophy(
                    it.id.toString(),
                    it.title,
                    it.points,
                    it.earnedAt > 0,
                    if (it.earnedAt > 0) date.format(Date(it.earnedAt)) + (if (it.hardcore) " · Hardcore" else "") else null,
                    it.description,
                )
            },
        )
    }

    /** Only games that have at least one achievement, in the order of their titles. */
    fun all(progress: Map<String, RaProgress>, titleOf: (String) -> String): List<GameTrophies> =
        progress.filterValues { it.total > 0 }.map { (id, p) -> trophies(id, p) }.sortedBy { titleOf(it.gameId).lowercase() }

    /** The Home widget: the newest unlock across all games and the totals, or null when there is nothing yet. */
    fun summary(
        progress: Map<String, RaProgress>,
        games: List<Game>,
        connected: Boolean,
        now: Long,
    ): AchievementSummary {
        val newest = progress.entries.mapNotNull { (id, p) -> p.latest?.let { Triple(id, p, it) } }.maxByOrNull { it.third.earnedAt }
        val title = { id: String -> games.firstOrNull { it.id == id }?.title ?: "" }
        return AchievementSummary(
            connected = connected,
            title = newest?.third?.title.orEmpty(),
            game = newest?.let { title(it.first) }.orEmpty(),
            whenText = newest?.let { ago(now - it.third.earnedAt) }.orEmpty(),
            earned = progress.values.sumOf { it.earned },
            total = progress.values.sumOf { it.total },
            points = progress.values.sumOf { it.earnedPoints },
        )
    }

    /**
     * The Accounts settings page in real mode: only rows that do something. The toast and hardcore switches keep the
     * value the person saved.
     */
    fun realAccountSettings(settings: List<SettingsCategory>, raReady: Boolean): List<SettingsCategory> =
        settings.map { category ->
            if (category.id != "accounts") {
                category
            } else {
                val toasts = category.rows.firstOrNull { it.id == "a4" } ?: Setting("a4", "", SettingKind.Toggle, "on")
                val hardcore = category.rows.firstOrNull { it.id == "a2" } ?: Setting("a2", "", SettingKind.Toggle, "off")
                category.copy(
                    summary = "RetroAchievements and scraper keys",
                    rows =
                        listOf(
                            Setting("a1", "RetroAchievements keys (${if (raReady) "set" else "missing"})", SettingKind.Action),
                            Setting("a3", "Scraper accounts", SettingKind.Action),
                            toasts.copy(title = "Show achievement toasts"),
                            hardcore.copy(title = "Count hardcore unlocks only"),
                            Setting("a5", "Sign out of RetroAchievements", SettingKind.Action),
                        ),
                )
            }
        }

    /** The three lines the game page shows under Trophies. */
    fun lines(t: GameTrophies?): List<String> {
        if (t == null || t.trophies.isEmpty()) {
            return listOf(
                "No achievements for this game",
                "Add your RetroAchievements keys in Settings > Accounts, then match your games",
            )
        }
        val points = t.trophies.filter { it.unlocked }.sumOf { it.points }
        val next = t.trophies.filter { !it.unlocked }.take(2)
        val last = t.trophies.firstOrNull { it.unlocked }
        return buildList {
            add("${t.unlocked} / ${t.trophies.size} unlocked · $points points")
            if (last != null) add("Latest: ${last.title} · ${last.points} pts")
            next.forEach { add("Next: ${it.title} · ${it.points} pts") }
            add("More on the Achievements screen")
        }
    }

    fun ago(millis: Long): String {
        val days = (millis / MILLIS_PER_DAY).toInt()
        return when {
            days <= 0 -> "today"
            days == 1 -> "yesterday"
            days < DAYS_IN_WEEK -> "$days days ago"
            else -> "${days / DAYS_IN_WEEK} weeks ago"
        }
    }
}
