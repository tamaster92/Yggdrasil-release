package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ScrapeTest {
    @Test
    fun hashesMatchKnownValues() {
        val file = File.createTempFile("rom", ".bin").apply { writeText("abc") }
        val h = RomHasher.hash(file)!!
        assertEquals("352441c2", h.crc32)
        assertEquals("900150983cd24fb0d6963f7d28e17f72", h.md5)
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", h.sha1)
        assertEquals(3L, h.sizeBytes)
        file.delete()
    }

    @Test
    fun largeFilesAreSkipped() {
        val file = File.createTempFile("rom", ".bin").apply { writeText("abcdef") }
        assertNull(RomHasher.hash(file, limitBytes = 3))
        file.delete()
    }

    private val full = ScraperAccounts("dev", "devpw", "me", "pw", "key")
    private val sample =
        """{"response":{"jeu":{"id":"1234","noms":[{"region":"jp","text":"Japanese"},{"region":"us","text":"Sample Quest"}],
        "synopsis":[{"langue":"fr","text":"Bonjour"},{"langue":"en","text":"A sample story."}],
        "dates":[{"region":"us","text":"1996-03-01"}],
        "developpeur":{"id":"1","text":"Sample Studio"},"editeur":{"id":"2","text":"Sample Publishing"},
        "genres":[{"noms":[{"langue":"en","text":"Platform"}]}],
        "medias":[{"type":"box-2D","region":"jp","url":"http://x/box-jp.png"},{"type":"box-2D","region":"us","url":"http://x/box-us.png"},
        {"type":"ss","region":"us","url":"http://x/ss.png"},{"type":"wheel","region":"us","url":"http://x/wheel.png"},
        {"type":"video","region":"us","url":"http://x/v.mp4"}]}}}"""

    @Test
    fun screenScraperReplyIsParsed() {
        val found = ScreenScraperClient.parse(sample) as ScrapeOutcome.Found
        val m = found.match
        assertEquals("Sample Quest", m.title)
        assertEquals(1996, m.year)
        assertEquals("Platform", m.genre)
        assertEquals("A sample story.", m.description)
        assertEquals("Sample Studio", m.developer)
        assertEquals("Sample Publishing", m.publisher)
        assertEquals("1996-03-01", m.released)
        assertEquals("http://x/box-us.png", m.media.cover)
        assertEquals("http://x/wheel.png", m.media.logo)
        assertEquals("http://x/v.mp4", m.media.video)
        assertNull(m.media.hero)
    }

    @Test
    fun screenScraperStatusCodesMapToOutcomes() {
        fun outcome(code: Int) = ScreenScraperClient({ _, _ -> HttpReply(code, "") }, { full }).lookup(4, "a.sfc", null, 1)
        assertEquals(ScrapeOutcome.NotFound, outcome(404))
        assertEquals(ScrapeOutcome.Quota, outcome(430))
        assertEquals(ScrapeOutcome.BadLogin, outcome(403))
        assertTrue(outcome(UrlConnectionFetcher.NO_REPLY) is ScrapeOutcome.Failed)
    }

    @Test
    fun screenScraperAsksWithHashesAndNeedsAllLogins() {
        var asked = ""
        val client =
            ScreenScraperClient({ url, _ ->
                asked = url
                HttpReply(404, "")
            }, { full })
        client.lookup(4, "My Game.sfc", RomHashes("0000abcd", "m", "s", 9), 9)
        assertTrue(asked.contains("systemeid=4") && asked.contains("crc=0000abcd") && asked.contains("romnom=My+Game.sfc"))
        assertEquals(
            ScrapeOutcome.BadLogin,
            ScreenScraperClient({ _, _ -> HttpReply(200, "") }, { ScraperAccounts() }).lookup(4, "a", null, 1),
        )
    }

    @Test
    fun steamGridFindsHeroAndLogo() {
        val http =
            HttpFetcher { url, headers ->
                assertEquals("Bearer key", headers["Authorization"])
                when {
                    url.contains("search/autocomplete") -> HttpReply(200, """{"data":[{"id":7,"name":"Sample Quest"}]}""")
                    url.contains("heroes/game/7") -> HttpReply(200, """{"data":[{"url":"http://g/hero.png"}]}""")
                    url.contains("logos/game/7") -> HttpReply(200, """{"data":[{"url":"http://g/logo.png"}]}""")
                    else -> HttpReply(200, """{"data":[]}""")
                }
            }
        val found = SteamGridDbClient(http) { full }.find("Sample Quest") as ScrapeOutcome.Found
        assertEquals("http://g/hero.png", found.match.media.hero)
        assertEquals("http://g/logo.png", found.match.media.logo)
        assertNull(found.match.media.cover)
    }

    @Test
    fun steamGridSearchListsTitlesWithTheirYearAndSource() {
        val http =
            HttpFetcher { _, _ ->
                HttpReply(200, """{"data":[{"id":7,"name":"Zelda","release_date":1045872000},{"id":8,"name":""}]}""")
            }
        val found = SteamGridDbClient(http) { full }.search("zelda")?.single()
        assertEquals("7", found?.providerGameId)
        assertEquals("steamgriddb", found?.source)
        assertEquals(2003, found?.year)
    }

    @Test
    fun steamGridOptionsByIdAskForCoversHeroesAndLogos() {
        val asked = mutableListOf<String>()
        val http =
            HttpFetcher { url, _ ->
                asked += url
                HttpReply(200, """{"data":[{"url":"http://g/x.png"}]}""")
            }
        val options = SteamGridDbClient(http) { full }.optionsFor("7")
        assertEquals(setOf(MediaKind.Cover, MediaKind.Hero, MediaKind.Logo), options.map { it.kind }.toSet())
        assertTrue(asked.all { it.contains("/game/7") })
    }

    @Test
    fun searchRepliesBecomeCandidatesAndSkipEmptyEntries() {
        val body =
            """{"response":{"jeux":[{},""" +
                """{"id":"123","noms":[{"region":"us","text":"ActRaiser"}],"dates":[{"region":"us","text":"1991-11-01"}]},""" +
                """{"id":"456","noms":[{"region":"wor","text":"ActRaiser 2"}],"dates":[]}]}}"""
        val found = ScreenScraperClient.parseCandidates(body)
        assertEquals(listOf("123", "456"), found?.map { it.providerGameId })
        assertEquals(1991, found?.first()?.year)
        assertEquals(0, found?.last()?.year)
    }

    @Test
    fun searchRepliesCarryThePlatformAndComeFromScreenScraper() {
        val body =
            """{"response":{"jeux":[{"id":"9","noms":[{"region":"us","text":"Amethyst"}],"dates":[],""" +
                """"systeme":{"id":"12","text":"Game Boy Color"}}]}}"""
        val found = ScreenScraperClient.parseCandidates(body)?.single()
        assertEquals("Game Boy Color", found?.platform)
        assertEquals("screenscraper", found?.source)
    }

    @Test
    fun unreadableSearchReplyIsNull() {
        assertNull(ScreenScraperClient.parseCandidates("not json"))
    }

    @Test
    fun artOptionsListEveryRegionPerKindWithoutDuplicates() {
        val body =
            """{"response":{"jeu":{"medias":[""" +
                """{"type":"box-2D","region":"us","url":"http://x/us.png"},{"type":"box-2D","region":"eu","url":"http://x/eu.png"},""" +
                """{"type":"box-2D","region":"jp","url":"http://x/eu.png"},{"type":"fanart","region":"wor","url":"http://x/h.png"},""" +
                """{"type":"video-normalized","region":"wor","url":"http://x/v1.mp4"},""" +
                """{"type":"video","region":"wor","url":"http://x/v2.mp4"}]}}}"""
        val options = ScreenScraperClient.parseArtOptions(body).orEmpty()
        assertEquals(listOf("ScreenScraper US", "ScreenScraper EU"), options.filter { it.kind == MediaKind.Cover }.map { it.label })
        assertEquals(1, options.count { it.kind == MediaKind.Hero })
        assertEquals(2, options.count { it.kind == MediaKind.Video })
    }

    @Test
    fun manualPrefersTheWorldAndUsRegionsAndOnlyPdfs() {
        val body =
            """{"response":{"jeu":{"medias":[""" +
                """{"type":"manuel","region":"jp","format":"pdf","url":"http://x/jp.pdf"},""" +
                """{"type":"manuel","region":"us","format":"pdf","url":"http://x/us.pdf"},""" +
                """{"type":"manuel","region":"wor","format":"jpg","url":"http://x/w.jpg"},""" +
                """{"type":"box-2D","region":"us","url":"http://x/box.png"}]}}}"""
        assertEquals(ManualLookup.Url("http://x/us.pdf"), ScreenScraperClient.parseManual(body))
    }

    @Test
    fun noManualAndUnreadableRepliesAreTold() {
        assertEquals(
            ManualLookup.None,
            ScreenScraperClient.parseManual("""{"response":{"jeu":{"medias":[{"type":"ss","url":"http://x/s.png"}]}}}"""),
        )
        assertEquals(ManualLookup.Retry, ScreenScraperClient.parseManual("not json"))
    }
}
