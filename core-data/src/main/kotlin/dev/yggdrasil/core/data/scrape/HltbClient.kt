package dev.yggdrasil.core.data.scrape

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * How long a game takes, from howlongtobeat.com, read through the community HowLongToBeat API (codeberg.org/Crashdummy/HowLongToBeatApi),
 * a small server that looks titles up there. It sends the game's title to that server and nothing else. The address is the owner's to
 * change, so a copy they host themselves works too.
 */
class HltbClient(
    private val http: HttpFetcher,
    private val baseUrl: () -> String,
) {
    /**
     * The times for a game, [TimeToBeat.NONE] if the service has no entry that matches, or null if it could not be asked. Entries that
     * are the same game under another edition are matched on the title, as everywhere else.
     */
    fun timeToBeat(title: String): TimeToBeat? {
        val reply =
            http.post(
                baseUrl().trimEnd('/') + "/hltb/search",
                mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
                JSONObject().put("searchTerm", searchTerm(title)).put("matchType", FUZZY).toString(),
            )
        if (reply.code == HTTP_NOT_FOUND) return NO_ENTRY
        if (reply.code != HTTP_OK) return null
        return try {
            parse(title, JSONArray(reply.body))
        } catch (_: JSONException) {
            null
        }
    }

    /** The title with punctuation as spaces: the service finds nothing for "Kirby - Planet Robobot" but finds "Kirby Planet Robobot". */
    private fun searchTerm(title: String): String =
        title.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(SPACES, " ")

    private fun parse(title: String, rows: JSONArray): TimeToBeat {
        val entries = (0 until rows.length()).map { rows.getJSONObject(it) }
        val hit = entries.firstOrNull { titlesAgree(title, it.optString("title")) } ?: return NO_ENTRY
        return TimeToBeat(
            seconds(hit, "mainStory"),
            seconds(hit, "mainStoryWithExtras"),
            seconds(hit, "completionist"),
            0,
            hltb = true,
        )
    }

    private fun seconds(o: JSONObject, key: String): Int =
        if (o.isNull(
                key,
            )
        ) {
            0
        } else {
            Math.round(o.optDouble(key, 0.0) * SECONDS_PER_HOUR).toInt()
        }

    companion object {
        /** HowLongToBeat was asked and has no entry for the game; marked so it is not asked again for a week. */
        val NO_ENTRY = TimeToBeat(0, 0, 0, 0, hltb = true)

        private const val HTTP_OK = 200
        private const val HTTP_NOT_FOUND = 404
        private const val FUZZY = 1
        private const val SECONDS_PER_HOUR = 3600
        private val SPACES = Regex(" +")
    }
}
