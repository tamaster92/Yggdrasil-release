package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HltbClientTest {
    private val body =
        """[{"id":1,"hltbId":3556,"title":"Fire Emblem: Awakening","mainStory":30.65,"mainStoryWithExtras":48.38,"completionist":108.79},
            |{"id":2,"hltbId":9,"title":"Fire Emblem Fates","mainStory":null,"mainStoryWithExtras":50.0,"completionist":null}]
        """.trimMargin()

    private fun client(reply: HttpReply, asked: MutableList<Pair<String, String>> = mutableListOf()) =
        HltbClient(
            object : HttpFetcher {
                override fun get(url: String, headers: Map<String, String>) = HttpReply(404, "")

                override fun post(url: String, headers: Map<String, String>, body: String): HttpReply {
                    asked += url to body
                    return reply
                }
            },
        ) { "https://hltb.example/" }

    @Test
    fun theBestAgreeingEntryGivesItsThreeTimesInSeconds() {
        val asked = mutableListOf<Pair<String, String>>()
        val t = client(HttpReply(200, body), asked).timeToBeat("Fire Emblem Awakening")!!
        assertEquals(110340, t.rushed)
        assertEquals(174168, t.normal)
        assertEquals(391644, t.complete)
        assertTrue(t.hltb)
        assertEquals("Main 31h · Normal 48h · Complete 109h", t.label())
        assertEquals("https://hltb.example/hltb/search", asked.single().first)
        assertTrue(asked.single().second.contains("\"searchTerm\":\"Fire Emblem Awakening\""))
    }

    @Test
    fun punctuationInATitleIsLeftOutOfTheSearch() {
        val asked = mutableListOf<Pair<String, String>>()
        client(HttpReply(200, body), asked).timeToBeat("Fire Emblem - Awakening")
        assertTrue(asked.single().second.contains("\"searchTerm\":\"Fire Emblem Awakening\""))
    }

    @Test
    fun aMissingFigureIsLeftOutOfTheLine() {
        val t = client(HttpReply(200, body)).timeToBeat("Fire Emblem Fates")!!
        assertEquals("Normal 50h", t.label())
    }

    @Test
    fun noMatchingTitleOrA404MeansNoEntry() {
        assertEquals(HltbClient.NO_ENTRY, client(HttpReply(200, body)).timeToBeat("Something Else Entirely"))
        assertEquals(HltbClient.NO_ENTRY, client(HttpReply(404, "")).timeToBeat("Anything"))
        assertNull(HltbClient.NO_ENTRY.label())
    }

    @Test
    fun aFailedRequestIsNullSoItCanBeAskedAgain() {
        assertNull(client(HttpReply(500, "")).timeToBeat("Anything"))
        assertNull(client(HttpReply(-1, "")).timeToBeat("Anything"))
        assertNull(client(HttpReply(200, "not json")).timeToBeat("Anything"))
    }
}
