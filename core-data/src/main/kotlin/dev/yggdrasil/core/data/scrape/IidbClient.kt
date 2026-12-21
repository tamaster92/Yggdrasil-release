package dev.yggdrasil.core.data.scrape

import dev.yggdrasil.core.data.scan.SystemDef
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder

/** iiDB (iisu.network): artwork, year and developer, found by title. Needs the owner's own key from their iiSU account. */
@Suppress("ReturnCount", "TooManyFunctions")
class IidbClient(
    private val http: HttpFetcher,
    private val accounts: () -> ScraperAccounts,
) : PlatformArtSource {
    override val id = "iidb"

    override fun ready(a: ScraperAccounts) = a.iidbReady

    private fun headers() = mapOf("X-API-Key" to accounts().iidbKey, "Accept" to "application/json")

    private data class Parent(val id: String, val name: String, val platform: String, val year: Int)

    private fun parents(query: String, limit: Int): List<Parent>? {
        if (!accounts().iidbReady) return null
        val reply = http.get(BASE + "search/parents?limit=$limit&q=" + URLEncoder.encode(query, "UTF-8").replace("+", "%20"), headers())
        if (reply.code != HTTP_OK) return null
        return try {
            val rows = JSONObject(reply.body).optJSONArray("results") ?: return emptyList()
            (0 until rows.length()).map { rows.getJSONObject(it) }.filter { it.optString("name").isNotBlank() }.map {
                Parent(
                    it.optLong("parent_id").toString(),
                    it.optString("name"),
                    it.optString("primary_platform").takeIf { p -> p != "null" }.orEmpty(),
                    it.optInt("initial_release_year"),
                )
            }
        } catch (_: JSONException) {
            null
        }
    }

    override fun findGame(title: String, system: SystemDef?): ScrapeOutcome {
        val list = parents(title, FIND_LIMIT) ?: return if (accounts().iidbReady) ScrapeOutcome.Failed("iiDB") else ScrapeOutcome.BadLogin
        val hit = list.firstOrNull { titlesAgree(title, it.name) } ?: return ScrapeOutcome.NotFound
        return found(hit)
    }

    private fun found(p: Parent): ScrapeOutcome {
        val art = slots(p.id, "boxart,iisu_boxart,hero,background,banner,logo,screenshot", 1)

        fun first(vararg names: String) = names.firstNotNullOfOrNull { art[it]?.firstOrNull() }
        return ScrapeOutcome.Found(
            ScrapeMatch(
                provider = id,
                providerGameId = p.id,
                title = p.name,
                year = p.year,
                media =
                    MediaLinks(
                        cover = first("boxart", "iisu_boxart"),
                        hero = first("hero", "background", "banner"),
                        logo = first("logo"),
                        screenshot = first("screenshot"),
                    ),
            ),
        )
    }

    /** The artwork links for one game, by slot name. Empty if the request failed. */
    private fun slots(parentId: String, slots: String, perSlot: Int): Map<String, List<String>> {
        val reply = http.get(BASE + "assets/parents/$parentId?slots=$slots&candidates_per_slot=$perSlot", headers())
        if (reply.code != HTTP_OK) return emptyMap()
        return try {
            val art = JSONObject(reply.body).optJSONObject("artwork") ?: return emptyMap()
            art.keys().asSequence().associateWith { slot ->
                val items = art.optJSONArray(slot)
                (0 until (items?.length() ?: 0)).mapNotNull { items?.getJSONObject(it)?.optString("url")?.ifBlank { null } }
            }
        } catch (_: JSONException) {
            emptyMap()
        }
    }

    override fun searchGames(query: String, system: SystemDef?): List<ScrapeCandidate>? =
        parents(query, SEARCH_LIMIT)?.map { ScrapeCandidate(it.id, it.name, it.year, id, it.platform) }

    override fun artFor(providerGameId: String, anyShape: Boolean): List<ArtOption> {
        val art = slots(providerGameId, "boxart,iisu_boxart,icon,hero,background,banner,logo,screenshot", MAX_PER_SLOT)
        val kinds =
            mapOf(
                "boxart" to MediaKind.Cover,
                "iisu_boxart" to MediaKind.Cover,
                "icon" to MediaKind.Cover,
                "hero" to MediaKind.Hero,
                "background" to MediaKind.Hero,
                "banner" to MediaKind.Hero,
                "logo" to MediaKind.Logo,
                "screenshot" to MediaKind.Screenshot,
            )
        return art.flatMap { (slot, urls) -> urls.map { ArtOption(kinds[slot] ?: MediaKind.Screenshot, it, "iiDB") } }
    }

    override fun matchGame(providerGameId: String, title: String): ScrapeOutcome = found(Parent(providerGameId, title, "", 0))

    private val platformCache = HashMap<String, List<ArtOption>>()

    override fun platformArt(def: SystemDef): List<ArtOption>? {
        platformCache[def.id]?.let { return it }
        if (!accounts().iidbReady) return null
        val platform = resolvePlatform(def) ?: return null
        val options =
            if (platform == 0L) {
                emptyList()
            } else {
                PLATFORM_SLOTS.flatMap { (type, kind) -> platformGallery(platform, type, kind) ?: return null }
            }
        platformCache[def.id] = options
        return options
    }

    /** iiDB's number for a platform: 0 if it has none, null if it could not be asked. */
    private fun resolvePlatform(def: SystemDef): Long? {
        val console = CONSOLE_IDS[def.id] ?: def.id
        val reply = http.get(BASE + "resolve/platforms?console_id=" + URLEncoder.encode(console, "UTF-8"), headers())
        if (reply.code != HTTP_OK) return null
        return try {
            val match = JSONObject(reply.body).optJSONObject("match")
            if (match?.optString("status") == "matched") match.optJSONObject("platform")?.optLong("id") ?: 0L else 0L
        } catch (_: JSONException) {
            null
        }
    }

    private fun platformGallery(platform: Long, type: String, kind: MediaKind): List<ArtOption>? {
        val reply = http.get(BASE + "assets/platforms/$platform/gallery?asset_type=$type&limit=$GALLERY_LIMIT", headers())
        if (reply.code != HTTP_OK) return null
        return try {
            val items = JSONObject(reply.body).optJSONArray("items") ?: return emptyList()
            (0 until items.length()).map { items.getJSONObject(it) }.filter { it.optString("url").isNotBlank() }
                .sortedByDescending { it.optInt("like_count") }.take(MAX_PLATFORM_OPTIONS)
                .map { ArtOption(kind, it.optString("url"), galleryLabel(it)) }
        } catch (_: JSONException) {
            null
        }
    }

    private fun galleryLabel(item: JSONObject): String {
        val tags = item.optJSONArray("tags")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
        return listOfNotNull(
            "iiDB",
            item.optString("resolution").takeIf { it.isNotBlank() && it != "null" },
            if ("dark_mode" in tags) "dark" else null,
            if ("white" in tags) "white" else null,
        ).joinToString(" · ")
    }

    /** True if the key is accepted. */
    fun testKey(): Boolean = accounts().iidbReady && http.get(BASE + "me/access", headers()).code == HTTP_OK

    private companion object {
        const val BASE = "https://iidb-api.iisu.network/api/v1/"
        const val HTTP_OK = 200
        const val FIND_LIMIT = 5
        const val SEARCH_LIMIT = 8
        const val MAX_PER_SLOT = 6
        const val GALLERY_LIMIT = 50
        const val MAX_PLATFORM_OPTIONS = 12

        /** The picture types of an iiDB platform gallery, and which Yggdrasil picture each one is. */
        val PLATFORM_SLOTS =
            listOf("platform_logo" to MediaKind.Logo, "platform_hero" to MediaKind.Hero, "platform_icon" to MediaKind.Cover)

        /** Platforms whose iiDB console name differs from Yggdrasil's platform id. */
        val CONSOLE_IDS = mapOf("vita" to "psvita", "x360" to "xbox360")
    }
}
