package dev.yggdrasil.core.data.scrape

import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder

/** SteamGridDB (steamgriddb.com): hero and logo art, found by title. Needs only the owner's API key. */
@Suppress("TooManyFunctions")
class SteamGridDbClient(
    private val http: HttpFetcher,
    private val accounts: () -> ScraperAccounts,
) : MetaSource {
    override val id = "steamgriddb"

    override fun ready(a: ScraperAccounts) = a.steamGridReady

    override fun findGame(title: String, system: dev.yggdrasil.core.data.scan.SystemDef?) = find(title)

    override fun searchGames(query: String, system: dev.yggdrasil.core.data.scan.SystemDef?) = search(query)

    override fun artFor(providerGameId: String, anyShape: Boolean) = optionsFor(providerGameId, anyShape)

    override fun matchGame(providerGameId: String, title: String) = matchById(providerGameId, title)

    fun find(title: String): ScrapeOutcome {
        val key = accounts().sgdbKey
        return if (key.isBlank()) ScrapeOutcome.BadLogin else lookup(title, mapOf("Authorization" to "Bearer $key"))
    }

    private fun lookup(title: String, headers: Map<String, String>): ScrapeOutcome {
        val search = http.get(BASE + "search/autocomplete/" + URLEncoder.encode(title, "UTF-8").replace("+", "%20"), headers)
        failure(search.code)?.let { return it }
        val game = firstData(search.body) ?: return ScrapeOutcome.NotFound
        return matchFor(game.optInt("id").toString(), game.optString("name"), headers)
    }

    private fun matchFor(id: String, name: String, headers: Map<String, String>) =
        ScrapeOutcome.Found(
            ScrapeMatch(
                provider = "steamgriddb",
                providerGameId = id,
                title = name,
                media =
                    MediaLinks(
                        cover = firstUrl("grids/game/$id", headers),
                        hero = firstUrl("heroes/game/$id", headers),
                        logo = firstUrl("logos/game/$id", headers),
                    ),
            ),
        )

    /** The titles SteamGridDB knows that fit a search, for a hand correction. Null if the request failed. */
    fun search(query: String): List<ScrapeCandidate>? {
        val key = accounts().sgdbKey
        if (key.isBlank()) return null
        val reply =
            http.get(
                BASE + "search/autocomplete/" + URLEncoder.encode(query, "UTF-8").replace("+", "%20"),
                mapOf("Authorization" to "Bearer $key"),
            )
        return when {
            reply.code != HTTP_OK -> null
            else ->
                try {
                    val data = JSONObject(reply.body).optJSONArray("data") ?: return emptyList()
                    (0 until minOf(data.length(), MAX_CANDIDATES)).map {
                        data.getJSONObject(
                            it,
                        )
                    }.filter { it.optString("name").isNotBlank() }.map {
                        ScrapeCandidate(
                            it.optInt("id").toString(),
                            it.optString("name"),
                            year(it.optLong("release_date")),
                            source = "steamgriddb",
                        )
                    }
                } catch (_: JSONException) {
                    null
                }
        }
    }

    /** The art for one title the owner picked from [search]. */
    fun matchById(id: String, name: String): ScrapeOutcome {
        val key = accounts().sgdbKey
        return if (key.isBlank()) ScrapeOutcome.BadLogin else matchFor(id, name, mapOf("Authorization" to "Bearer $key"))
    }

    private fun year(releaseSeconds: Long) =
        if (releaseSeconds > 0) {
            java.time.Instant.ofEpochSecond(
                releaseSeconds,
            ).atZone(java.time.ZoneOffset.UTC).year
        } else {
            0
        }

    /** Several covers, heroes and logos for a title, for the owner to choose from. Empty when nothing is found. */
    fun options(title: String): List<ArtOption> {
        val key = accounts().sgdbKey
        if (key.isBlank()) return emptyList()
        val headers = mapOf("Authorization" to "Bearer $key")
        val search = http.get(BASE + "search/autocomplete/" + URLEncoder.encode(title, "UTF-8").replace("+", "%20"), headers)
        val id = if (search.code == HTTP_OK) firstData(search.body)?.optInt("id") else null
        if (id == null) return emptyList()
        return optionsFor(id.toString(), false)
    }

    /**
     * The covers, heroes and logos SteamGridDB has for one of its games, by id. Empty if there is no key or none are found. Covers are the
     * portrait shapes a game tile uses unless [anyShape] is set, which takes every shape, such as the squares a platform tile wants.
     */
    fun optionsFor(id: String, anyShape: Boolean = false): List<ArtOption> {
        val key = accounts().sgdbKey
        if (key.isBlank()) return emptyList()
        val headers = mapOf("Authorization" to "Bearer $key")
        return listOf(
            Triple("grids/game/$id" + if (anyShape) "" else "?dimensions=600x900,342x482,660x930", MediaKind.Cover, "cover"),
            Triple("heroes/game/$id", MediaKind.Hero, "hero"),
            Triple("logos/game/$id", MediaKind.Logo, "logo"),
        ).flatMap { (path, kind, _) -> urls(path, headers).map { ArtOption(kind, it, "SteamGridDB") } }
    }

    private fun urls(path: String, headers: Map<String, String>): List<String> {
        val reply = http.get(BASE + path, headers)
        if (reply.code != HTTP_OK) return emptyList()
        return try {
            val data = JSONObject(reply.body).optJSONArray("data") ?: return emptyList()
            (0 until minOf(data.length(), MAX_PER_KIND)).mapNotNull { data.getJSONObject(it).optString("url").ifBlank { null } }
        } catch (_: JSONException) {
            emptyList()
        }
    }

    /** True if the key is accepted. */
    fun testKey(): Boolean {
        val key = accounts().sgdbKey
        return key.isNotBlank() && http.get(BASE + "search/autocomplete/test", mapOf("Authorization" to "Bearer $key")).code == HTTP_OK
    }

    private fun failure(code: Int): ScrapeOutcome? =
        when (code) {
            HTTP_OK -> null
            UrlConnectionFetcher.NO_REPLY -> ScrapeOutcome.Failed("offline")
            HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> ScrapeOutcome.BadLogin
            HTTP_TOO_MANY -> ScrapeOutcome.Quota
            else -> ScrapeOutcome.Failed("HTTP $code")
        }

    private fun firstUrl(path: String, headers: Map<String, String>): String? {
        val reply = http.get(BASE + path, headers)
        return if (reply.code == HTTP_OK) firstData(reply.body)?.optString("url")?.ifBlank { null } else null
    }

    private fun firstData(body: String): JSONObject? =
        try {
            JSONObject(body).optJSONArray("data")?.takeIf { it.length() > 0 }?.getJSONObject(0)
        } catch (_: JSONException) {
            null
        }

    private companion object {
        const val MAX_PER_KIND = 8
        const val MAX_CANDIDATES = 8
        const val BASE = "https://www.steamgriddb.com/api/v2/"
        const val HTTP_OK = 200
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403
        const val HTTP_TOO_MANY = 429
    }
}
