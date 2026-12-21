package dev.yggdrasil.core.data.scrape

/** Everything the owner types or imports for the scrapers. Stored on the device only, never committed. */
data class ScraperAccounts(
    val ssDevId: String = "",
    val ssDevPassword: String = "",
    val ssUser: String = "",
    val ssPassword: String = "",
    val sgdbKey: String = "",
    val igdbId: String = "",
    val igdbSecret: String = "",
    val iidbKey: String = "",
    /** The order the sources are asked in: the first to find a game gives its details, the later ones fill in what is missing. */
    val order: List<String> = SOURCE_ORDER,
    /** Sources the owner has switched off. */
    val off: Set<String> = emptySet(),
    /** True once the LaunchBox database has been downloaded. */
    val launchBoxLoaded: Boolean = false,
    /** The HowLongToBeat API the time to beat is asked from. */
    val hltbUrl: String = HLTB_DEFAULT_URL,
) {
    /** Fills a blank developer pair from the one built into the app. A pair the owner saved still wins. */
    fun withDeveloper(id: String, password: String): ScraperAccounts =
        copy(ssDevId = ssDevId.ifBlank { id }, ssDevPassword = ssDevPassword.ifBlank { password })

    /** HowLongToBeat times are on unless the owner switched them off. */
    val hltbOn get() = "hltb" !in off

    /** ScreenScraper needs the developer pair and the owner's own login. */
    val screenScraperReady get() = ssDevId.isNotBlank() && ssDevPassword.isNotBlank() && ssUser.isNotBlank() && ssPassword.isNotBlank()
    val steamGridReady get() = sgdbKey.isNotBlank()
    val igdbReady get() = igdbId.isNotBlank() && igdbSecret.isNotBlank()
    val iidbReady get() = iidbKey.isNotBlank()

    /** True when a source has what it needs and has not been switched off. */
    fun usable(source: String): Boolean =
        source !in off &&
            when (source) {
                "screenscraper" -> screenScraperReady
                "steamgriddb" -> steamGridReady
                "igdb" -> igdbReady
                "iidb" -> iidbReady
                "launchbox" -> launchBoxLoaded
                else -> false
            }

    /** [order] with any source it lacks added at the end, so a new source always has a place. */
    fun ordered(): List<String> = order.filter { it in SOURCE_ORDER }.distinct().let { it + SOURCE_ORDER.filter { s -> s !in it } }

    /** True if at least one source can be asked. */
    val anyReady get() = SOURCE_ORDER.any { usable(it) }
}

/** The public copy of the community HowLongToBeat API; the owner can point the app at another one. */
const val HLTB_DEFAULT_URL = "https://hltbapi.codepotatoes.de"

/** The sources in the order they are asked unless the owner moves them. */
val SOURCE_ORDER = listOf("screenscraper", "iidb", "launchbox", "igdb", "steamgriddb")

/** What each source is called on screen. */
val SOURCE_NAMES =
    mapOf(
        "screenscraper" to "ScreenScraper",
        "iidb" to "iiDB",
        "launchbox" to "LaunchBox",
        "igdb" to "IGDB",
        "steamgriddb" to "SteamGridDB",
    )

/** The hashes ScreenScraper matches a ROM on. */
data class RomHashes(val crc32: String, val md5: String, val sha1: String, val sizeBytes: Long)

/** Media links found for a game. The ScreenScraper links carry the owner's login, so never log or show them. */
data class MediaLinks(
    val cover: String? = null,
    val hero: String? = null,
    val logo: String? = null,
    val screenshot: String? = null,
    val video: String? = null,
)

/** What a provider knows about one game. */
data class ScrapeMatch(
    val provider: String,
    val providerGameId: String,
    val title: String,
    val year: Int = 0,
    val genre: String = "",
    val description: String = "",
    val media: MediaLinks = MediaLinks(),
    val developer: String = "",
    val publisher: String = "",
    /** The release date as "2016-06-03", "2016-06" or "2016", whichever the source knows. */
    val released: String = "",
)

/** How a lookup ended. [Quota] and [Failed] are worth retrying later; [NotFound] and [BadLogin] are not. */
sealed interface ScrapeOutcome {
    data class Found(val match: ScrapeMatch) : ScrapeOutcome

    data object NotFound : ScrapeOutcome

    data object BadLogin : ScrapeOutcome

    data object Quota : ScrapeOutcome

    data class Failed(val reason: String) : ScrapeOutcome
}

/** One possible match offered when the owner corrects a game by hand. */
data class ScrapeCandidate(
    val providerGameId: String,
    val title: String,
    val year: Int,
    /** "screenscraper" or "steamgriddb": which service the match comes from, and so how it is applied. */
    val source: String = "screenscraper",
    /** The platform a ScreenScraper result is for, when the search was not limited to one. */
    val platform: String = "",
)

/** One alternative the owner can pick for a game's art. The url may carry a login, so it is never logged or shown as text. */
data class ArtOption(val kind: MediaKind, val url: String, val label: String)

/** Every alternative found for a game, and the url currently in use for each kind. */
data class ArtChoices(val options: List<ArtOption>, val current: Map<MediaKind, String>)

/** What ScreenScraper said when asked for a game's manual. */
sealed interface ManualLookup {
    data class Url(val url: String) : ManualLookup

    /** The game has no manual there. Worth remembering. */
    data object None : ManualLookup

    /** The request failed, so try again later. */
    data object Retry : ManualLookup
}

/** One picture ScreenScraper has for a platform. The url carries the owner's login, so never log or show it. */
data class SystemMedia(val type: String, val region: String, val url: String)

/** What a platform art run did: how many platforms it looked at, how many got a new picture, and which media types were on offer. */
data class SystemArtReport(val wanted: Int, val fetched: Int, val failed: Boolean, val typesSeen: Map<String, List<String>> = emptyMap())

/**
 * How long a game takes, in seconds, from IGDB or, when [hltb] is set, from HowLongToBeat (where the three figures are the main story,
 * main story with extras and completionist). A value of 0 means the source has no figure for it.
 */
data class TimeToBeat(val rushed: Int, val normal: Int, val complete: Int, val votes: Int, val hltb: Boolean = false) {
    /** A line such as "Rushed 8h · Normal 12h · Complete 20h", or null when there is nothing to show. */
    fun label(): String? =
        listOf((if (hltb) "Main" else "Rushed") to rushed, "Normal" to normal, "Complete" to complete)
            .filter { it.second > 0 }
            .joinToString(" · ") { "${it.first} ${hours(it.second)}" }
            .ifEmpty { null }

    companion object {
        /** IGDB was asked and has no times for the game. */
        val NONE = TimeToBeat(0, 0, 0, 0)

        private const val HOUR = 3600
        private const val MINUTE = 60
        private const val TENS = 10

        fun hours(seconds: Int): String =
            when {
                seconds < HOUR -> "${seconds / MINUTE}m"
                seconds / HOUR >= TENS -> "${Math.round(seconds / HOUR.toDouble())}h"
                else -> String.format(java.util.Locale.ROOT, "%.1fh", seconds / HOUR.toDouble())
            }
    }
}
