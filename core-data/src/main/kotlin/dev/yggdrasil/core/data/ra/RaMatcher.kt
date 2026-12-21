package dev.yggdrasil.core.data.ra

/** Matches a library game's title to RetroAchievements' list when the ROM could not be hashed. Exact after tidying, never fuzzy. */
object RaMatcher {
    private val tilde = Regex("~[^~]*~")
    private val brackets = Regex("\\([^)]*\\)|\\[[^]]*\\]")
    private val symbols = Regex("[^a-z0-9 ]")
    private val spaces = Regex("\\s+")

    /** Lowercase letters and digits only, with region tags, "~Hack~" tags, a leading or trailing "The" and punctuation removed. */
    fun normalize(title: String): String {
        val tidy =
            title.lowercase().replace(tilde, " ").replace(brackets, " ").replace("&", " and ").replace(symbols, " ")
                .replace(spaces, " ").trim()
        return tidy.removePrefix("the ").removeSuffix(" the").trim()
    }

    /** Index of normalized titles to games. A title written "A | B" is reachable by either name. */
    fun nameIndex(list: List<RaGameEntry>): Map<String, RaGameEntry> {
        val index = LinkedHashMap<String, RaGameEntry>()
        for (entry in list) {
            for (name in entry.title.split('|')) {
                val key = normalize(name)
                if (key.isNotEmpty()) index.putIfAbsent(key, entry)
            }
        }
        return index
    }

    /**
     * Games whose title holds every word of [query], best first: a title that starts with the first word comes before one that only
     * contains it, then shorter titles first. Empty for a blank query.
     */
    fun search(
        list: List<RaGameEntry>,
        query: String,
        limit: Int = SEARCH_LIMIT,
    ): List<RaGameEntry> {
        val words = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return list.mapNotNull { entry ->
            val names = entry.title.split('|').map { normalize(it) }
            val hit = names.firstOrNull { name -> words.all { it in name } }
            hit?.let { entry to if (it.startsWith(words.first())) 0 else 1 }
        }.sortedWith(compareBy({ it.second }, { it.first.title.length })).take(limit).map { it.first }
    }

    private const val SEARCH_LIMIT = 30

    fun byName(
        title: String,
        index: Map<String, RaGameEntry>,
    ): RaGameEntry? = index[normalize(title)]
}
