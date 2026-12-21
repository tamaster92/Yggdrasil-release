package dev.yggdrasil.core.data.ra

/** The RetroAchievements username and web API key. Stored on the device only, never committed. */
data class RaAccount(val user: String = "", val key: String = "") {
    val ready get() = user.isNotBlank() && key.isNotBlank()
}

/** What the profile call says about the signed-in person. */
data class RaProfile(val user: String, val points: Int)

/** One game in RetroAchievements' list for a console, with the ROM hashes it accepts. */
data class RaGameEntry(val id: Int, val title: String, val hashes: List<String>)

/** RetroAchievements' console ids for the library's systems. */
object RaConsoles {
    private val ids =
        mapOf(
            "snes" to 3,
            "gamecube" to 16,
            "ps2" to 21,
            "dreamcast" to 40,
            "psp" to 41,
        )

    /** The RA console id for a library system, or null when RA is not offered for it yet. */
    fun idFor(systemId: String): Int? = ids[systemId]
}

/** One achievement in a game, with when the person earned it (0 when still locked). */
data class RaAchievement(
    val id: Int,
    val title: String,
    val description: String,
    val points: Int,
    val badge: String,
    val earnedAt: Long,
    val hardcore: Boolean,
)

/** What the person has done in one RetroAchievements game. */
data class RaProgress(
    val raGameId: Int,
    val title: String,
    val achievements: List<RaAchievement>,
    val fetchedAt: Long = 0,
) {
    val total get() = achievements.size
    val earned get() = achievements.count { it.earnedAt > 0 }
    val totalPoints get() = achievements.sumOf { it.points }
    val earnedPoints get() = achievements.filter { it.earnedAt > 0 }.sumOf { it.points }

    /** True when every achievement is earned (and there is at least one). */
    val mastered get() = total > 0 && earned == total

    /** The most recently earned achievement, if any. */
    val latest get() = achievements.filter { it.earnedAt > 0 }.maxByOrNull { it.earnedAt }
}
