package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HttpErrorTest {
    private val url = "http://127.0.0.1:1/api?devpassword=SECRET1&sspassword=SECRET2"

    @Test fun aFailedGetKeepsNoErrorTextThatCouldQuoteTheAddress() {
        val reply = UrlConnectionFetcher().get(url, emptyMap())
        assertEquals(UrlConnectionFetcher.NO_REPLY, reply.code)
        assertEquals("", reply.body)
    }

    @Test fun aFailedPostKeepsNoErrorTextEither() {
        val reply = UrlConnectionFetcher().post(url, emptyMap(), "x")
        assertEquals(UrlConnectionFetcher.NO_REPLY, reply.code)
        assertFalse(reply.body.contains("SECRET"))
    }
}
