package dev.yggdrasil.core.data.scrape

import dev.yggdrasil.core.data.scan.SystemDef
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * IGDB (igdb.com): descriptions, genres, release years and art, found by title. It uses a free Twitch developer app: the owner's client id
 * and secret are traded for a token that lasts about two months and is asked for again when it runs out.
 */
@Suppress("TooManyFunctions", "ReturnCount")
class IgdbClient(
    private val http: HttpFetcher,
    private val accounts: () -> ScraperAccounts,
    private val clock: () -> Long = System::currentTimeMillis,
) : MetaSource {
    override val id = "igdb"

    override fun ready(a: ScraperAccounts) = a.igdbReady

    private var token: String? = null
    private var tokenUntil = 0L

    private fun headers(): Map<String, String>? {
        val a = accounts()
        if (!a.igdbReady) return null
        if (token == null || clock() >= tokenUntil) {
            val reply =
                http.post(
                    "https://id.twitch.tv/oauth2/token?grant_type=client_credentials&client_id=${a.igdbId}&client_secret=${a.igdbSecret}",
                    emptyMap(),
                    "",
                )
            if (reply.code != HTTP_OK) return null
            try {
                val o = JSONObject(reply.body)
                token = o.optString("access_token").ifBlank { null }
                tokenUntil = clock() + (o.optLong("expires_in") - TOKEN_MARGIN_S) * MS
            } catch (_: JSONException) {
                return null
            }
        }
        return mapOf("Client-ID" to a.igdbId, "Authorization" to "Bearer $token", "Accept" to "application/json")
    }

    private fun games(body: String): JSONArray? = query("games", body)

    /** Runs an Apicalypse query on an endpoint. Null if it failed; a rejected token is dropped so the next try asks for a new one. */
    private fun query(endpoint: String, body: String): JSONArray? {
        val h = headers() ?: return null
        val reply = http.post("https://api.igdb.com/v4/$endpoint", h, body)
        if (reply.code == HTTP_UNAUTHORIZED) token = null
        if (reply.code != HTTP_OK) return null
        return try {
            JSONArray(reply.body)
        } catch (_: JSONException) {
            null
        }
    }

    private fun quote(s: String) = "\"" + s.replace("\\", " ").replace("\"", " ") + "\""

    override fun findGame(title: String, system: SystemDef?): ScrapeOutcome {
        val rows = games("search ${quote(title)}; fields $FIELDS; where version_parent = null; limit $FIND_LIMIT;")
        if (rows == null) return if (accounts().igdbReady) ScrapeOutcome.Failed("IGDB") else ScrapeOutcome.BadLogin
        val hit = (0 until rows.length()).map { rows.getJSONObject(it) }.firstOrNull { titlesAgree(title, it.optString("name")) }
        return hit?.let { ScrapeOutcome.Found(match(it)) } ?: ScrapeOutcome.NotFound
    }

    private fun match(o: JSONObject): ScrapeMatch {
        val genres = names(o.optJSONArray("genres"))
        return ScrapeMatch(
            provider = id,
            providerGameId = o.optLong("id").toString(),
            title = o.optString("name"),
            year = year(o.optLong("first_release_date")),
            genre = genres.firstOrNull().orEmpty(),
            description = o.optString("summary"),
            developer = companies(o.optJSONArray("involved_companies"), "developer"),
            publisher = companies(o.optJSONArray("involved_companies"), "publisher"),
            released = date(o.optLong("first_release_date")),
            media =
                MediaLinks(
                    cover = images(o.optJSONObject("cover")?.let { JSONArray().put(it) }, COVER).firstOrNull(),
                    hero = images(o.optJSONArray("artworks"), HERO).firstOrNull(),
                    screenshot = images(o.optJSONArray("screenshots"), HERO).firstOrNull(),
                ),
        )
    }

    /** The names of the companies in a game's involved list that hold the [role] ("developer" or "publisher"), joined by commas. */
    private fun companies(a: JSONArray?, role: String): String =
        (0 until (a?.length() ?: 0)).mapNotNull { a?.optJSONObject(it) }
            .filter { it.optBoolean(role) }
            .mapNotNull { it.optJSONObject("company")?.optString("name")?.ifBlank { null } }
            .distinct().joinToString(", ")

    private fun date(seconds: Long) =
        if (seconds > 0) java.time.Instant.ofEpochSecond(seconds).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString() else ""

    private fun names(a: JSONArray?): List<String> =
        (0 until (a?.length() ?: 0)).mapNotNull {
            a?.optJSONObject(it)?.optString("name")?.ifBlank { null }
        }

    private fun images(a: JSONArray?, size: String): List<String> =
        (0 until (a?.length() ?: 0)).mapNotNull { a?.optJSONObject(it)?.optString("image_id")?.ifBlank { null } }
            .map { "https://images.igdb.com/igdb/image/upload/$size/$it.jpg" }

    private fun digits(id: String) = id.filter { it.isDigit() }

    private fun year(seconds: Long) =
        if (seconds > 0) java.time.Instant.ofEpochSecond(seconds).atZone(java.time.ZoneOffset.UTC).year else 0

    override fun searchGames(query: String, system: SystemDef?): List<ScrapeCandidate>? {
        val rows =
            games("search ${quote(query)}; fields $LIST_FIELDS; where version_parent = null; limit $SEARCH_LIMIT;") ?: return null
        return (0 until rows.length()).map { rows.getJSONObject(it) }.filter { it.optString("name").isNotBlank() }.map {
            ScrapeCandidate(
                it.optLong("id").toString(),
                it.optString("name"),
                year(it.optLong("first_release_date")),
                id,
                names(it.optJSONArray("platforms")).take(2).joinToString(", "),
            )
        }
    }

    override fun artFor(providerGameId: String, anyShape: Boolean): List<ArtOption> {
        val row =
            games("fields $ART_FIELDS; where id = ${digits(providerGameId)};")
                ?.optJSONObject(0) ?: return emptyList()
        return images(row.optJSONObject("cover")?.let { JSONArray().put(it) }, COVER).map { ArtOption(MediaKind.Cover, it, "IGDB") } +
            images(row.optJSONArray("artworks"), HERO).map { ArtOption(MediaKind.Hero, it, "IGDB") } +
            images(row.optJSONArray("screenshots"), HERO).map { ArtOption(MediaKind.Screenshot, it, "IGDB") }
    }

    override fun matchGame(providerGameId: String, title: String): ScrapeOutcome {
        val row = games("fields $FIELDS; where id = ${digits(providerGameId)};")?.optJSONObject(0) ?: return ScrapeOutcome.NotFound
        return ScrapeOutcome.Found(match(row))
    }

    /**
     * The time to beat a game found by [title]. Null when IGDB could not be asked (no keys, offline), [TimeToBeat.NONE] when it was asked
     * and has no figures for the game.
     */
    fun timeToBeat(title: String): TimeToBeat? {
        val rows = games("search ${quote(title)}; fields name; where version_parent = null; limit $FIND_LIMIT;") ?: return null
        val hit =
            (0 until rows.length()).map { rows.getJSONObject(it) }.firstOrNull { titlesAgree(title, it.optString("name")) }
                ?: return TimeToBeat.NONE
        val times =
            query("game_time_to_beats", "fields hastily,normally,completely,count; where game_id = ${hit.optLong("id")}; limit 1;")
                ?: return null
        val t = times.optJSONObject(0) ?: return TimeToBeat.NONE
        return TimeToBeat(t.optInt("hastily"), t.optInt("normally"), t.optInt("completely"), t.optInt("count"))
    }

    /** True if the client id and secret are accepted. */
    fun testKey(): Boolean {
        token = null
        return headers() != null
    }

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_UNAUTHORIZED = 401
        const val FIND_LIMIT = 8
        const val SEARCH_LIMIT = 8
        const val TOKEN_MARGIN_S = 3600L
        const val MS = 1000L
        const val COVER = "t_cover_big_2x"
        const val HERO = "t_1080p"
        const val LIST_FIELDS = "name,first_release_date,platforms.name"
        const val ART_FIELDS = "cover.image_id,artworks.image_id,screenshots.image_id"
        const val FIELDS =
            "name,first_release_date,genres.name,summary,platforms.name,involved_companies.developer,involved_companies.publisher," +
                "involved_companies.company.name,$ART_FIELDS"
    }
}
