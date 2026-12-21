package dev.yggdrasil.core.data.update

import dev.yggdrasil.core.data.scrape.HttpFetcher
import dev.yggdrasil.core.data.scrape.HttpReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckTest {
    private class Fake(val code: Int, val body: String = "") : HttpFetcher {
        var headers: Map<String, String> = emptyMap()

        override fun get(url: String, headers: Map<String, String>): HttpReply {
            this.headers = headers
            return HttpReply(code, body)
        }
    }

    private val release = """{"tag_name":"v0.13.0","name":"Yggdrasil 0.13.0","body":"New things","html_url":"https://example.test/r"}"""

    @Test fun versionsParseWithOrWithoutTheV() {
        assertEquals(listOf(0, 12, 1), Versions.parse("v0.12.1"))
        assertEquals(listOf(1, 2), Versions.parse("1.2-beta"))
        assertNull(Versions.parse("nightly"))
    }

    @Test fun higherVersionsAreNewerAndMissingPartsCountAsZero() {
        assertTrue(Versions.isNewer("v0.13.0", "0.12.9"))
        assertTrue(Versions.isNewer("v1.0", "0.99.99"))
        assertFalse(Versions.isNewer("v0.12.0", "0.12.0"))
        assertFalse(Versions.isNewer("v0.12", "0.12.0"))
        assertFalse(Versions.isNewer("v0.11.9", "0.12.0"))
        assertFalse(Versions.isNewer("nightly", "0.12.0"))
    }

    @Test fun aNewerReleaseIsAvailable() {
        val r = UpdateChecker(Fake(200, release), "o/r") { "" }.check("0.12.0")
        assertEquals(UpdateResult.Available(Release("v0.13.0", "Yggdrasil 0.13.0", "New things", "https://example.test/r")), r)
    }

    @Test fun theSameReleaseIsUpToDate() {
        assertEquals(UpdateResult.UpToDate, UpdateChecker(Fake(200, release), "o/r") { "" }.check("0.13.0"))
    }

    @Test fun aPrivateRepoWithoutATokenSaysSoAndASavedTokenIsSent() {
        val none = UpdateChecker(Fake(404), "o/r") { "" }.check("0.12.0") as UpdateResult.Failed
        assertTrue(none.message.contains("token"))
        val fake = Fake(200, release)
        UpdateChecker(fake, "o/r") { "  secret " }.check("0.12.0")
        assertEquals("Bearer secret", fake.headers["Authorization"])
        val without = Fake(200, release)
        UpdateChecker(without, "o/r") { "" }.check("0.12.0")
        assertFalse(without.headers.containsKey("Authorization"))
    }

    @Test fun failuresAreReadable() {
        assertEquals(UpdateResult.Failed("GitHub rejected the token"), UpdateChecker(Fake(401), "o/r") { "x" }.check("0.12.0"))
        assertEquals(UpdateResult.Failed("Could not reach GitHub"), UpdateChecker(Fake(0), "o/r") { "" }.check("0.12.0"))
        assertTrue(UpdateChecker(Fake(200, "not json"), "o/r") { "" }.check("0.12.0") is UpdateResult.Failed)
    }
}
