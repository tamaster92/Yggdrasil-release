package dev.yggdrasil.core.model

/** Colours (ARGB longs) used to paint a generated cover and the hero sky behind a game. */
data class CoverPalette(
    val cover1: Long,
    val cover2: Long,
    val sky1: Long,
    val sky2: Long,
    val sky3: Long,
    val sun: Long,
    val shape: Int,
)

data class GameSystem(
    val id: String,
    val name: String,
    val maker: String,
    val year: Int,
    val gameCount: Int,
    val hours: Int,
    val tileBg: Long,
    val tileFg: Long,
    /** SVG path data on a 64x64 viewport. */
    val iconPath: String,
    /** A downloaded picture of the platform for its tile, null until the art scrape has fetched one. */
    val coverPath: String? = null,
    /** A downloaded wide picture of the platform for the system page and top screen. */
    val heroPath: String? = null,
    /** A downloaded logo of the platform, shown instead of its name on the top screen. */
    val logoPath: String? = null,
) {
    val isAllGames: Boolean get() = id == ALL_ID

    companion object {
        const val ALL_ID = "all"
    }
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

data class Game(
    val id: String,
    val title: String,
    val systemId: String,
    val genre: String,
    val year: Int,
    val tagline: String,
    val description: String,
    val rating: Float,
    val playtimeMinutes: Int,
    val lastPlayedDaysAgo: Int?,
    val favourite: Boolean,
    val hidden: Boolean,
    val trophiesUnlocked: Int,
    val trophiesTotal: Int,
    val palette: CoverPalette,
    /** Where the game file lives; empty for fake games. */
    val path: String = "",
    /** When it was last launched, in epoch milliseconds. Null for fake games and games never launched. */
    val lastPlayedAtMs: Long? = null,
    /** Downloaded art as local file paths; null where nothing has been scraped yet. */
    val coverPath: String? = null,
    val heroPath: String? = null,
    val logoPath: String? = null,
    val screenshotPath: String? = null,
    val videoPath: String? = null,
    val developer: String = "",
    val publisher: String = "",
    /** The release date as "2016-06-03", "2016-06" or "2016"; empty when no source knew it. */
    val released: String = "",
) {
    /** The release date for a line of text: "3 Jun 2016", "Jun 2016" or "2016", falling back to the year, or empty. */
    val releasedLabel: String
        get() {
            val p = released.split('-')
            val year = p.getOrNull(0)?.toIntOrNull() ?: return if (this.year > 0) this.year.toString() else ""
            val month = p.getOrNull(1)?.toIntOrNull()?.let { MONTHS.getOrNull(it - 1) } ?: return year.toString()
            val day = p.getOrNull(2)?.toIntOrNull()
            return listOfNotNull(day?.toString(), month, year.toString()).joinToString(" ")
        }

    /** The package of an Android game, or null for a game that is a file. */
    val androidPackage: String? get() = AndroidGames.packageOf(path)

    val played: Boolean get() = playtimeMinutes > 0
    val trophyLabel: String get() = if (trophiesTotal == 0) "None" else "$trophiesUnlocked / $trophiesTotal"

    /** Every achievement earned, and there is at least one. */
    val mastered: Boolean get() = trophiesTotal > 0 && trophiesUnlocked == trophiesTotal
    val playtimeLabel: String get() = Format.playtime(playtimeMinutes)

    /** "Achievements: 3 / 6" style count for a line of text, or "No achievements" when the game has none. */
    val achievementsLine: String get() = if (trophiesTotal == 0) "No achievements" else "$trophiesUnlocked / $trophiesTotal achievements"

    /**
     * The line under a game's title on the top screen: achievements earned out of the total and the time to beat, either or both, or null
     * when there is neither. [timeLine] is IGDB's "Rushed 8h · Normal 12h · Complete 20h", of which the normal time is shown.
     */
    fun progressLine(timeLine: String?): String? {
        val times = timeLine?.split(" · ").orEmpty()
        val pick = times.firstOrNull { it.startsWith("Normal ") } ?: times.firstOrNull()
        val time =
            pick?.let { entry ->
                val hours = entry.substringAfterLast(' ')
                if (entry.startsWith("Normal ")) "$hours to beat" else "$hours ${entry.substringBeforeLast(' ').lowercase()}"
            }
        return listOfNotNull(if (trophiesTotal > 0) achievementsLine else null, time).joinToString(" · ").ifEmpty { null }
    }

    /** Time played for a game that was launched: a first session under a minute reads "Just started", never blank. */
    val playedLine: String get() = if (played) "$playtimeLabel played" else "Just started"
}

/** Android apps the owner marked as games sit in the library as rows whose path is `app:<package>` instead of a file. */
object AndroidGames {
    const val SYSTEM_ID = "android"
    private const val PREFIX = "app:"

    fun path(packageName: String) = PREFIX + packageName

    fun isAppPath(path: String) = path.startsWith(PREFIX)

    fun packageOf(path: String): String? = if (isAppPath(path)) path.removePrefix(PREFIX) else null

    /** Same formula as the file scanner, so an id stays stable if the app is marked again later. */
    fun id(packageName: String) = "g-%08x".format("$SYSTEM_ID/${path(packageName)}".hashCode())
}

object Format {
    fun playtime(
        minutes: Int,
    ): String = if (minutes <= 0) "" else "${minutes / MINUTES_PER_HOUR}h ${"%02d".format(minutes % MINUTES_PER_HOUR)}m"

    /** A time played, such as "12m" or "3h 05m". Under a minute reads "<1m"; nothing at all reads "0m". */
    fun duration(seconds: Int): String {
        val minutes = seconds / SECONDS_PER_MINUTE
        return when {
            seconds <= 0 -> "0m"
            minutes < 1 -> "<1m"
            minutes < MINUTES_PER_HOUR -> "${minutes}m"
            else -> "${minutes / MINUTES_PER_HOUR}h ${"%02d".format(minutes % MINUTES_PER_HOUR)}m"
        }
    }

    private const val MINUTES_PER_HOUR = 60
    private const val SECONDS_PER_MINUTE = 60
}

/** Settings > Library > Default sort: the order of the game lists. Games with no date or no plays come last. */
object GameSort {
    fun apply(games: List<Game>, mode: String): List<Game> =
        when (mode) {
            "Last played" ->
                games.sortedWith(
                    compareByDescending<Game> { it.lastPlayedAtMs ?: Long.MIN_VALUE }.thenBy { it.title.lowercase() },
                )
            "Release date" -> games.sortedWith(compareByDescending<Game> { releaseKey(it) }.thenBy { it.title.lowercase() })
            "Most played" -> games.sortedWith(compareByDescending<Game> { it.playtimeMinutes }.thenBy { it.title.lowercase() })
            else -> games.sortedBy { it.title.lowercase() }
        }

    private fun releaseKey(game: Game): String = game.released.ifEmpty { if (game.year > 0) "%04d".format(game.year) else "" }
}

enum class GameFilter(val label: String) {
    All("All"),
    Favourites("Favourites"),
    AToZ("A to Z"),
    Genre("Genre"),
    Unplayed("Unplayed"),
    ;

    fun apply(games: List<Game>): List<Game> =
        when (this) {
            All -> games
            Favourites -> games.filter { it.favourite }
            AToZ -> games.sortedBy { it.title }
            Genre -> games.sortedWith(compareBy({ it.genre }, { it.title }))
            Unplayed -> games.filter { !it.played }
        }
}
