package dev.yggdrasil.core.data.ra

import dev.yggdrasil.core.data.scrape.HttpFetcher
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder

/** The part of RetroAchievements' web API that matching needs. The key goes in the address, so nothing here logs one. */
class RaClient(private val http: HttpFetcher, private val account: () -> RaAccount) : RaGameLists, RaProgressSource {
    /** The signed-in person's profile, or null when the login does not work or there was no answer. */
    fun testLogin(): RaProfile? {
        val user = account().user
        val reply = http.get(url("API_GetUserProfile", "u" to user), emptyMap())
        return if (reply.code in OK) parseProfile(reply.body) else null
    }

    /** Every game with achievements on a console, with its ROM hashes, or null when the call failed. */
    override fun gameList(consoleId: Int): List<RaGameEntry>? {
        val reply = http.get(url("API_GetGameList", "i" to "$consoleId", "h" to "1", "f" to "1"), emptyMap())
        return if (reply.code in OK) parseGameList(reply.body) else null
    }

    /** The person's progress in one game, or null when the call failed or the reply was not understood. */
    override fun progress(raGameId: Int): RaProgress? {
        val reply = http.get(url("API_GetGameInfoAndUserProgress", "g" to "$raGameId", "u" to account().user, "a" to "1"), emptyMap())
        return if (reply.code in OK) parseProgress(reply.body) else null
    }

    private fun url(
        endpoint: String,
        vararg extra: Pair<String, String>,
    ): String {
        val a = account()
        val params = listOf("z" to a.user, "y" to a.key) + extra
        return "$BASE$endpoint.php?" + params.joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, "UTF-8")}" }
    }

    companion object {
        private const val BASE = "https://retroachievements.org/API/"
        private val OK = 200..299

        fun parseProfile(body: String): RaProfile? =
            try {
                val o = JSONObject(body)
                o.optString("User").takeIf { it.isNotBlank() }?.let { RaProfile(it, o.optInt("TotalPoints")) }
            } catch (_: JSONException) {
                null
            }

        /** Reads dates like "2023-05-17 21:04:33" as UTC milliseconds, or 0 when there is none. */
        fun parseDate(text: String): Long =
            try {
                if (text.isBlank() || text == "null") {
                    0L
                } else {
                    java.time.LocalDateTime.parse(
                        text.trim().replace(' ', 'T'),
                    ).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
                }
            } catch (_: java.time.format.DateTimeParseException) {
                0L
            }

        fun parseProgress(body: String): RaProgress? =
            try {
                val o = JSONObject(body)
                val id = o.optInt("ID")
                val list = o.optJSONObject("Achievements")
                if (id <= 0 || list == null) {
                    null
                } else {
                    val items =
                        list.keys().asSequence().mapNotNull { list.optJSONObject(it) }.map { a ->
                            val hard = parseDate(a.optString("DateEarnedHardcore"))
                            val soft = parseDate(a.optString("DateEarned"))
                            RaAchievement(
                                id = a.optInt("ID"),
                                title = a.optString("Title"),
                                description = a.optString("Description"),
                                points = a.optInt("Points"),
                                badge = a.optString("BadgeName"),
                                earnedAt = maxOf(hard, soft),
                                hardcore = hard > 0,
                            ) to a.optInt("DisplayOrder")
                        }.sortedBy { it.second }.map { it.first }.toList()
                    RaProgress(id, o.optString("Title"), items)
                }
            } catch (_: JSONException) {
                null
            }

        fun parseGameList(body: String): List<RaGameEntry>? =
            try {
                val array = JSONArray(body)
                (0 until array.length()).mapNotNull { i ->
                    val o = array.optJSONObject(i) ?: return@mapNotNull null
                    val hashes = o.optJSONArray("Hashes")
                    RaGameEntry(
                        id = o.optInt("ID"),
                        title = o.optString("Title"),
                        hashes = if (hashes == null) emptyList() else (0 until hashes.length()).map { hashes.optString(it) },
                    ).takeIf { it.id > 0 && it.title.isNotBlank() }
                }
            } catch (_: JSONException) {
                null
            }
    }
}
