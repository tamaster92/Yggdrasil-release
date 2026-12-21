package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeToBeatTest {
    private val keys = ScraperAccounts(igdbId = "id", igdbSecret = "secret")

    @Test
    fun theLabelListsOnlyTheFiguresThatExist() {
        assertEquals("Rushed 8.0h · Normal 12h · Complete 25h", TimeToBeat(28800, 43200, 90000, 5).label())
        assertEquals("Normal 45m", TimeToBeat(0, 2700, 0, 1).label())
        assertNull(TimeToBeat.NONE.label())
    }

    private class Fake(private val times: String) : HttpFetcher {
        val posted = mutableListOf<String>()

        override fun get(url: String, headers: Map<String, String>) = HttpReply(404, "")

        override fun post(url: String, headers: Map<String, String>, body: String): HttpReply {
            posted += url.substringAfter("v4/", "token") + ": " + body
            return when {
                url.startsWith("https://id.twitch.tv") -> HttpReply(200, """{"access_token":"t","expires_in":5000000}""")
                url.endsWith("/games") -> HttpReply(200, """[{"id":77,"name":"Halo"}]""")
                url.endsWith("/game_time_to_beats") -> HttpReply(200, times)
                else -> HttpReply(404, "")
            }
        }
    }

    @Test
    fun igdbTimeToBeatFindsTheGameThenItsTimes() {
        val http = Fake("""[{"game_id":77,"hastily":28800,"normally":43200,"completely":90000,"count":9}]""")
        val t = IgdbClient(http, { keys }).timeToBeat("Halo")
        assertEquals(TimeToBeat(28800, 43200, 90000, 9), t)
        assertEquals("game_time_to_beats: fields hastily,normally,completely,count; where game_id = 77; limit 1;", http.posted.last())
    }

    @Test
    fun aGameWithoutTimesAnswersNoneAndWithoutKeysAnswersNull() {
        assertEquals(TimeToBeat.NONE, IgdbClient(Fake("[]"), { keys }).timeToBeat("Halo"))
        assertNull(IgdbClient(Fake("[]"), { ScraperAccounts() }).timeToBeat("Halo"))
    }
}
