package dev.yggdrasil.core.data.scrape

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder

/**
 * ScreenScraper (screenscraper.fr). Needs a developer pair issued by ScreenScraper plus the owner's own login. Looks a ROM up by
 * hash first and by file name when there is no hash.
 */
class ScreenScraperClient(
    private val http: HttpFetcher,
    private val accounts: () -> ScraperAccounts,
) {
    fun lookup(screenScraperSystemId: Int, fileName: String, hashes: RomHashes?, sizeBytes: Long): ScrapeOutcome {
        val a = accounts()
        if (!a.screenScraperReady) return ScrapeOutcome.BadLogin
        val params =
            buildList {
                add("systemeid" to screenScraperSystemId.toString())
                add("romtype" to "rom")
                add("romnom" to fileName)
                add("romtaille" to sizeBytes.toString())
                if (hashes != null) {
                    add("crc" to hashes.crc32)
                    add("md5" to hashes.md5)
                    add("sha1" to hashes.sha1)
                }
            }
        return outcome(http.get(url("jeuInfos.php", a, params), emptyMap()))
    }

    private fun outcome(reply: HttpReply): ScrapeOutcome {
        return when {
            reply.code == UrlConnectionFetcher.NO_REPLY -> ScrapeOutcome.Failed("offline")
            reply.code == HTTP_NOT_FOUND -> ScrapeOutcome.NotFound
            reply.code in QUOTA_CODES -> ScrapeOutcome.Quota
            reply.code == HTTP_UNAUTHORIZED || reply.code == HTTP_FORBIDDEN -> ScrapeOutcome.BadLogin
            reply.code != HTTP_OK -> ScrapeOutcome.Failed("HTTP ${reply.code}")
            else -> parse(reply.body)
        }
    }

    /** Looks a game up by its ScreenScraper id, for a match the owner picked by hand. */
    fun lookupById(providerGameId: String): ScrapeOutcome {
        val a = accounts()
        if (!a.screenScraperReady) return ScrapeOutcome.BadLogin
        return outcome(http.get(url("jeuInfos.php", a, listOf("gameid" to providerGameId)), emptyMap()))
    }

    /** Every cover, hero, logo, screenshot and video ScreenScraper has for a game, one entry per region. Null if the request failed. */
    fun artOptions(providerGameId: String): List<ArtOption>? {
        val a = accounts()
        if (!a.screenScraperReady) return null
        val reply = http.get(url("jeuInfos.php", a, listOf("gameid" to providerGameId)), emptyMap())
        return if (reply.code == HTTP_OK) parseArtOptions(reply.body) else null
    }

    /** The link to a game's manual, a PDF. The link carries the owner's login, so it is never logged or shown. */
    fun manual(providerGameId: String): ManualLookup {
        val a = accounts()
        if (!a.screenScraperReady) return ManualLookup.Retry
        val reply = http.get(url("jeuInfos.php", a, listOf("gameid" to providerGameId)), emptyMap())
        return when {
            reply.code == HTTP_NOT_FOUND -> ManualLookup.None
            reply.code != HTTP_OK -> ManualLookup.Retry
            else -> parseManual(reply.body)
        }
    }

    /**
     * Free-text search within one platform, or across every platform when [screenScraperSystemId] is 0. Returns up to [MAX_CANDIDATES]
     * possible matches, or null if the request failed.
     */
    fun search(screenScraperSystemId: Int, query: String): List<ScrapeCandidate>? {
        val a = accounts()
        if (!a.screenScraperReady) return null
        val params =
            listOfNotNull(("systemeid" to screenScraperSystemId.toString()).takeIf { screenScraperSystemId > 0 }, "recherche" to query)
        val reply = http.get(url("jeuRecherche.php", a, params), emptyMap())
        return when (reply.code) {
            HTTP_NOT_FOUND -> emptyList()
            HTTP_OK -> parseCandidates(reply.body)
            else -> null
        }
    }

    /** Every picture ScreenScraper has for each platform, keyed by its ScreenScraper number. Null if the request failed. */
    fun systemMedia(): Map<Int, List<SystemMedia>>? {
        val a = accounts()
        if (!a.screenScraperReady) return null
        val reply = http.get(url("systemesListe.php", a, emptyList()), emptyMap())
        return if (reply.code == HTTP_OK) parseSystemMedia(reply.body) else null
    }

    /** Checks the login. Returns a short description of the account, or null if it does not work. */
    fun testLogin(): String? {
        val a = accounts()
        if (!a.screenScraperReady) return null
        val reply = http.get(url("ssuserInfos.php", a, emptyList()), emptyMap())
        if (reply.code != HTTP_OK) return null
        return try {
            val user = JSONObject(reply.body).getJSONObject("response").getJSONObject("ssuser")
            val used = user.optString("requeststoday")
            val max = user.optString("maxrequestsperday")
            "Signed in as ${user.optString("id")} ($used of $max requests today)"
        } catch (_: JSONException) {
            null
        }
    }

    private fun url(endpoint: String, a: ScraperAccounts, extra: List<Pair<String, String>>): String {
        val all =
            listOf(
                "devid" to a.ssDevId,
                "devpassword" to a.ssDevPassword,
                "softname" to SOFTWARE_NAME,
                "output" to "json",
                "ssid" to a.ssUser,
                "sspassword" to a.ssPassword,
            ) + extra
        return BASE + endpoint + "?" + all.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
    }

    @Suppress("TooManyFunctions")
    companion object {
        private const val BASE = "https://api.screenscraper.fr/api2/"
        private const val SOFTWARE_NAME = "Yggdrasil"
        private const val HTTP_OK = 200
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        private val QUOTA_CODES = setOf(429, 430, 431)
        private val REGIONS = listOf("wor", "us", "eu", "ss", "jp")
        private const val YEAR_DIGITS = 4
        private const val MAX_CANDIDATES = 8
        private const val MAX_PER_KIND = 8
        private val ART_TYPES =
            listOf(
                "box-2D" to MediaKind.Cover,
                "fanart" to MediaKind.Hero,
                "wheel-hd" to MediaKind.Logo,
                "wheel" to MediaKind.Logo,
                "ss" to MediaKind.Screenshot,
                "video-normalized" to MediaKind.Video,
                "video" to MediaKind.Video,
            )

        private fun label(type: String, region: String): String {
            val where = "ScreenScraper " + region.uppercase().ifBlank { "WOR" }
            return when (type) {
                "video-normalized" -> "$where, normalised"
                "video" -> "$where, original"
                else -> where
            }
        }

        internal fun parseArtOptions(body: String): List<ArtOption>? =
            try {
                val medias = items(JSONObject(body).getJSONObject("response").getJSONObject("jeu").optJSONArray("medias"))
                ART_TYPES
                    .flatMap { (type, kind) ->
                        medias.filter { it.optString("type") == type && it.optString("url").isNotBlank() }
                            .map {
                                ArtOption(
                                    kind,
                                    it.optString("url"),
                                    label(type, it.optString("region")),
                                )
                            }
                    }
                    .distinctBy { it.url }
                    .groupBy { it.kind }
                    .values
                    .flatMap { it.take(MAX_PER_KIND) }
            } catch (_: JSONException) {
                null
            }

        internal fun parseSystemMedia(body: String): Map<Int, List<SystemMedia>>? =
            try {
                items(JSONObject(body).getJSONObject("response").optJSONArray("systemes"))
                    .filter { it.optInt("id") > 0 }
                    .associate { sys ->
                        sys.optInt("id") to
                            items(sys.optJSONArray("medias"))
                                .filter { it.optString("url").isNotBlank() }
                                .map { SystemMedia(it.optString("type"), it.optString("region"), it.optString("url")) }
                    }
            } catch (_: JSONException) {
                null
            }

        internal fun parseManual(body: String): ManualLookup =
            try {
                val medias = items(JSONObject(body).getJSONObject("response").getJSONObject("jeu").optJSONArray("medias"))
                val manuals =
                    medias.filter {
                        it.optString("type") == "manuel" && it.optString("url").isNotBlank() &&
                            it.optString("format").ifBlank { "pdf" }.equals("pdf", ignoreCase = true)
                    }
                val best =
                    REGIONS.firstNotNullOfOrNull { r -> manuals.firstOrNull { it.optString("region") == r } } ?: manuals.firstOrNull()
                if (best == null) ManualLookup.None else ManualLookup.Url(best.optString("url"))
            } catch (_: JSONException) {
                ManualLookup.Retry
            }

        internal fun parseCandidates(body: String): List<ScrapeCandidate>? =
            try {
                items(JSONObject(body).getJSONObject("response").optJSONArray("jeux"))
                    .filter { it.optString("id").isNotBlank() }
                    .map {
                        ScrapeCandidate(
                            it.optString("id"),
                            byRegion(it.optJSONArray("noms"), "region"),
                            year(byRegion(it.optJSONArray("dates"), "region")),
                            platform = it.optJSONObject("systeme")?.optString("text").orEmpty(),
                        )
                    }
                    .filter { it.title.isNotBlank() }
                    .take(MAX_CANDIDATES)
            } catch (_: JSONException) {
                null
            }

        internal fun parse(body: String): ScrapeOutcome =
            try {
                val jeu = JSONObject(body).getJSONObject("response").getJSONObject("jeu")
                val medias = jeu.optJSONArray("medias") ?: JSONArray()
                ScrapeOutcome.Found(
                    ScrapeMatch(
                        provider = "screenscraper",
                        providerGameId = jeu.optString("id"),
                        title = byRegion(jeu.optJSONArray("noms"), "region"),
                        year = year(byRegion(jeu.optJSONArray("dates"), "region")),
                        genre = genre(jeu.optJSONArray("genres")),
                        description = byLanguage(jeu.optJSONArray("synopsis")),
                        developer = jeu.optJSONObject("developpeur")?.optString("text").orEmpty(),
                        publisher = jeu.optJSONObject("editeur")?.optString("text").orEmpty(),
                        released = byRegion(jeu.optJSONArray("dates"), "region"),
                        media =
                            MediaLinks(
                                cover = media(medias, "box-2D"),
                                hero = media(medias, "fanart"),
                                logo = media(medias, "wheel-hd") ?: media(medias, "wheel"),
                                screenshot = media(medias, "ss"),
                                video = media(medias, "video-normalized") ?: media(medias, "video"),
                            ),
                    ),
                )
            } catch (_: JSONException) {
                ScrapeOutcome.Failed("unreadable reply")
            }

        private fun items(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }

        private fun byRegion(a: JSONArray?, key: String): String {
            val all = items(a)
            return REGIONS.firstNotNullOfOrNull { r -> all.firstOrNull { it.optString(key) == r } }?.optString("text")
                ?: all.firstOrNull()?.optString("text").orEmpty()
        }

        private fun byLanguage(a: JSONArray?): String = items(a).firstOrNull { it.optString("langue") == "en" }?.optString("text").orEmpty()

        private fun genre(a: JSONArray?): String =
            items(
                a,
            ).firstNotNullOfOrNull { byLanguage(it.optJSONArray("noms")).ifBlank { null } }.orEmpty()

        private fun year(date: String) = date.take(YEAR_DIGITS).toIntOrNull() ?: 0

        private fun media(a: JSONArray, type: String): String? {
            val all = items(a).filter { it.optString("type") == type }
            return REGIONS.firstNotNullOfOrNull { r -> all.firstOrNull { it.optString("region") == r } ?: null }?.optString("url")
                ?: all.firstOrNull()?.optString("url")
        }
    }
}
