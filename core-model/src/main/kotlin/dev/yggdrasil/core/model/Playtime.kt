package dev.yggdrasil.core.model

/** One stretch of play: which game, when it started (epoch ms) and how long, in seconds. */
data class SessionRow(val gameId: String, val startedAt: Long, val seconds: Int)

/** Playtime for one range chip (Week, Month, Year, All time): the bars, and the totals per system and per game. */
data class PlaytimeRange(
    val label: String,
    val barLabels: List<String>,
    val barSeconds: List<Int>,
    val bySystem: List<Pair<String, Int>>,
    val byGame: List<Pair<String, Int>>,
) {
    val totalSeconds: Int get() = barSeconds.sum()
}
