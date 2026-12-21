package dev.yggdrasil.core.data.ra

/** A game's progress before and after a read, so new unlocks can be announced. */
data class RaUnlockEvent(val gameTitle: String, val before: RaProgress, val after: RaProgress)

object RaUnlocks {
    /** The progress as the person wants to count it: with [hardcoreOnly], softcore unlocks count as still locked. */
    fun view(
        p: RaProgress,
        hardcoreOnly: Boolean,
    ): RaProgress =
        if (!hardcoreOnly) {
            p
        } else {
            p.copy(
                achievements = p.achievements.map { if (it.earnedAt > 0 && !it.hardcore) it.copy(earnedAt = 0) else it },
            )
        }

    /** A line announcing what was newly earned between two reads, or null when nothing new counts. */
    fun message(
        event: RaUnlockEvent,
        hardcoreOnly: Boolean,
    ): String? {
        val before = view(event.before, hardcoreOnly)
        val after = view(event.after, hardcoreOnly)
        val had = before.achievements.filter { it.earnedAt > 0 }.map { it.id }.toSet()
        val fresh = after.achievements.filter { it.earnedAt > 0 && it.id !in had }
        val points = fresh.sumOf { it.points }
        return when {
            fresh.isEmpty() -> null
            after.mastered && !before.mastered -> "RetroAchievements: mastered ${event.gameTitle} (+$points pts)"
            fresh.size == 1 -> "RetroAchievements: ${fresh.first().title} (+$points pts)"
            else -> "RetroAchievements: ${fresh.size} new in ${event.gameTitle} (+$points pts)"
        }
    }
}
