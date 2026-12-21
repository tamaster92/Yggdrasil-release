package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcesTest {
    private val keys = ScraperAccounts(igdbId = "id", igdbSecret = "secret", iidbKey = "iikey")

    @Test
    fun titlesAgreeIgnoresPunctuationAndEditionTags() {
        assertTrue(titlesAgree("Ratchet & Clank: Size Matters", "ratchet clank size matters"))
        assertTrue(titlesAgree("Zelda", "Zelda Collection".take(5)))
        assertTrue(titlesAgree("Final Fantasy VII", "Final Fantasy VII Remake".take(17)))
        assertFalse(titlesAgree("Mario", "Super Mario Galaxy 2"))
        assertFalse(titlesAgree("", "Anything"))
    }

    @Test
    fun theOrderKeepsEverySourceAndNewOnesGoLast() {
        val a = ScraperAccounts(order = listOf("igdb", "screenscraper"))
        assertEquals(listOf("igdb", "screenscraper", "iidb", "launchbox", "steamgriddb"), a.ordered())
        assertEquals(SOURCE_ORDER, ScraperAccounts().ordered())
    }

    @Test
    fun aSourceIsUsableOnlyWithItsKeysAndWhenNotSwitchedOff() {
        assertTrue(keys.usable("igdb"))
        assertTrue(keys.usable("iidb"))
        assertFalse(keys.usable("steamgriddb"))
        assertFalse(keys.copy(off = setOf("igdb")).usable("igdb"))
        assertFalse(keys.usable("launchbox"))
        assertTrue(keys.copy(launchBoxLoaded = true).usable("launchbox"))
        assertFalse(ScraperAccounts().anyReady)
    }

    @Test
    fun iidbFindsAGameAndItsArt() {
        val asked = mutableListOf<String>()
        val http =
            HttpFetcher { url, headers ->
                asked += url
                assertEquals("iikey", headers["X-API-Key"])
                when {
                    url.contains("search/parents") ->
                        HttpReply(
                            200,
                            """{"results":[{"parent_id":42,"name":"Ape Escape 3","primary_platform":"PS2","initial_release_year":2005}]}""",
                        )
                    url.contains("assets/parents/42") ->
                        HttpReply(
                            200,
                            """{"artwork":{"boxart":[{"id":1,"type":"boxart","url":"http://a/box.png"}],""" +
                                """"logo":[{"id":2,"type":"logo","url":"http://a/logo.png"}]}}""",
                        )
                    else -> HttpReply(404, "")
                }
            }
        val found = IidbClient(http) { keys }.findGame("Ape Escape 3", null) as ScrapeOutcome.Found
        assertEquals("iidb", found.match.provider)
        assertEquals("42", found.match.providerGameId)
        assertEquals(2005, found.match.year)
        assertEquals("http://a/box.png", found.match.media.cover)
        assertEquals("http://a/logo.png", found.match.media.logo)
        assertNull(found.match.media.hero)
        assertTrue(asked.any { it.contains("q=Ape%20Escape%203") })
    }

    @Test
    fun iidbDoesNotMatchAnUnrelatedTitle() {
        val http = HttpFetcher { _, _ -> HttpReply(200, """{"results":[{"parent_id":1,"name":"Completely Different"}]}""") }
        assertEquals(ScrapeOutcome.NotFound, IidbClient(http) { keys }.findGame("Ape Escape 3", null))
    }

    @Test
    fun iidbSearchListsPlatformsAndOptionsAreSortedIntoKinds() {
        val http =
            HttpFetcher { url, _ ->
                if (url.contains("search/parents")) {
                    HttpReply(200, """{"results":[{"parent_id":7,"name":"Zelda","primary_platform":"SNES","initial_release_year":1991}]}""")
                } else {
                    HttpReply(200, """{"artwork":{"hero":[{"url":"http://a/h.png"}],"boxart":[{"url":"http://a/b.png"}]}}""")
                }
            }
        val client = IidbClient(http) { keys }
        val hit = client.searchGames("zelda", null)!!.single()
        assertEquals("iidb", hit.source)
        assertEquals("SNES", hit.platform)
        assertEquals(1991, hit.year)
        assertEquals(setOf(MediaKind.Hero, MediaKind.Cover), client.artFor("7").map { it.kind }.toSet())
    }

    private fun def(id: String) =
        dev.yggdrasil.core.data.scan.SystemDef(id, id, "", 0, emptySet(), emptySet(), "", 0, 0, "")

    @Test
    fun iidbPlatformArtListsLogosHeroesAndIconsMostLikedFirst() {
        val asked = mutableListOf<String>()
        val http =
            HttpFetcher { url, _ ->
                asked += url
                when {
                    url.contains(
                        "resolve/platforms",
                    ) -> HttpReply(200, """{"match":{"status":"matched","platform":{"id":155,"name":"NES"}}}""")
                    url.contains("asset_type=platform_logo") ->
                        HttpReply(
                            200,
                            """{"items":[{"url":"http://a/l1.png","like_count":1,"resolution":"2100x455","tags":["white"]},""" +
                                """{"url":"http://a/l2.png","like_count":9,"resolution":"1933x718","tags":["dark_mode"]}]}""",
                        )
                    url.contains("asset_type=platform_hero") -> HttpReply(200, """{"items":[{"url":"http://a/h.png","like_count":0}]}""")
                    else -> HttpReply(200, """{"items":[]}""")
                }
            }
        val client = IidbClient(http) { keys }
        val options = client.platformArt(def("nes"))!!
        assertEquals(listOf("http://a/l2.png", "http://a/l1.png"), options.filter { it.kind == MediaKind.Logo }.map { it.url })
        assertEquals("iiDB · 1933x718 · dark", options.first().label)
        assertEquals(listOf("http://a/h.png"), options.filter { it.kind == MediaKind.Hero }.map { it.url })
        assertTrue(asked.any { it.contains("console_id=nes") })
        client.platformArt(def("nes"))
        assertEquals(4, asked.size)
    }

    @Test
    fun iidbPlatformArtIsEmptyWhenIidbDoesNotKnowThePlatform() {
        val http = HttpFetcher { _, _ -> HttpReply(200, """{"match":{"status":"not_found"}}""") }
        assertEquals(emptyList<ArtOption>(), IidbClient(http) { keys }.platformArt(def("x")))
    }

    @Test
    fun iidbWithoutAKeyIsABadLogin() {
        val http = HttpFetcher { _, _ -> HttpReply(200, "{}") }
        assertEquals(ScrapeOutcome.BadLogin, IidbClient(http) { ScraperAccounts() }.findGame("x", null))
    }

    private class IgdbFake : HttpFetcher {
        var tokenCalls = 0
        val bodies = mutableListOf<String>()

        override fun get(url: String, headers: Map<String, String>) = HttpReply(404, "")

        override fun post(url: String, headers: Map<String, String>, body: String): HttpReply {
            if (url.startsWith("https://id.twitch.tv/oauth2/token")) {
                tokenCalls++
                return HttpReply(200, """{"access_token":"tok","expires_in":5000000}""")
            }
            assertEquals("Bearer tok", headers["Authorization"])
            assertEquals("id", headers["Client-ID"])
            bodies += body
            return HttpReply(
                200,
                """[{"id":9,"name":"Halo","first_release_date":1005868800,"summary":"Alone.","genres":[{"name":"Shooter"}],""" +
                    """"involved_companies":[{"developer":true,"publisher":false,"company":{"name":"Bungie"}},""" +
                    """{"developer":false,"publisher":true,"company":{"name":"Microsoft"}},""" +
                    """{"developer":true,"publisher":true,"company":{"name":"Bungie"}}],""" +
                    """"platforms":[{"name":"Xbox"},{"name":"PC"}],"cover":{"image_id":"co1"},"artworks":[{"image_id":"ar1"}],""" +
                    """"screenshots":[{"image_id":"sc1"}]}]""",
            )
        }
    }

    @Test
    fun igdbTradesTheKeysForATokenOnceAndFindsAGame() {
        val http = IgdbFake()
        val client = IgdbClient(http, { keys })
        val found = client.findGame("Halo", null) as ScrapeOutcome.Found
        client.findGame("Halo", null)
        assertEquals(1, http.tokenCalls)
        assertEquals("igdb", found.match.provider)
        assertEquals("9", found.match.providerGameId)
        assertEquals(2001, found.match.year)
        assertEquals("Shooter", found.match.genre)
        assertEquals("Alone.", found.match.description)
        assertEquals("Bungie", found.match.developer)
        assertEquals("Microsoft, Bungie", found.match.publisher)
        assertEquals("2001-11-16", found.match.released)
        assertEquals("https://images.igdb.com/igdb/image/upload/t_cover_big_2x/co1.jpg", found.match.media.cover)
        assertEquals("https://images.igdb.com/igdb/image/upload/t_1080p/ar1.jpg", found.match.media.hero)
        assertTrue(http.bodies.first().startsWith("search \"Halo\";"))
    }

    @Test
    fun igdbTitlesWithQuotesCannotBreakTheQuery() {
        val http = IgdbFake()
        IgdbClient(http, { keys }).findGame("Say \"Hi\"", null)
        assertTrue(http.bodies.first().startsWith("search \"Say  Hi \";"))
    }

    @Test
    fun igdbSearchShowsPlatformsAndArtOptionsComeInKinds() {
        val http = IgdbFake()
        val client = IgdbClient(http, { keys })
        assertEquals("Xbox, PC", client.searchGames("halo", null)!!.single().platform)
        assertEquals(setOf(MediaKind.Cover, MediaKind.Hero, MediaKind.Screenshot), client.artFor("9").map { it.kind }.toSet())
    }

    @Test
    fun igdbWithoutKeysIsABadLogin() {
        val http = IgdbFake()
        assertEquals(ScrapeOutcome.BadLogin, IgdbClient(http, { ScraperAccounts() }).findGame("x", null))
        assertEquals(0, http.tokenCalls)
    }
}
