package dev.yggdrasil.core.model

/** Which game the Random game widget shows. The same seed, widget and roll always give the same game. */
object RandomPick {
    const val ANY_SYSTEM = "Any system"
    const val UNPLAYED = "Unplayed only"
    private const val HASH_MIX = 31

    fun pick(
        games: List<Game>,
        systems: List<GameSystem>,
        options: Map<String, String>,
        widgetId: String,
        seed: Long,
        roll: Int,
    ): Game? {
        val systemId = options["system"]?.takeIf { it != ANY_SYSTEM }?.let { name -> systems.firstOrNull { it.name == name }?.id }
        val unplayedOnly = options["played"] == UNPLAYED
        val pool =
            games
                .filter { !it.hidden && (systemId == null || it.systemId == systemId) && (!unplayedOnly || it.isUnplayed()) }
                .sortedBy { it.id }
        if (pool.isEmpty()) return null
        val mixed = (seed * HASH_MIX + widgetId.hashCode()) * HASH_MIX + roll
        return pool[Math.floorMod(mixed.hashCode(), pool.size)]
    }

    private fun Game.isUnplayed() = playtimeMinutes == 0 && lastPlayedAtMs == null && lastPlayedDaysAgo == null
}
