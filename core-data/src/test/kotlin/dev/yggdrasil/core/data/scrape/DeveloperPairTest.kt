package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperPairTest {
    @Test fun aBlankPairTakesTheBuiltInOne() {
        val a = ScraperAccounts(ssUser = "u", ssPassword = "p").withDeveloper("dev", "devpw")
        assertEquals("dev", a.ssDevId)
        assertEquals("devpw", a.ssDevPassword)
        assertTrue(a.screenScraperReady)
    }

    @Test fun aPairTheOwnerSavedStillWins() {
        val a = ScraperAccounts(ssDevId = "mine", ssDevPassword = "mypw").withDeveloper("dev", "devpw")
        assertEquals("mine", a.ssDevId)
        assertEquals("mypw", a.ssDevPassword)
    }

    @Test fun withoutAnyPairScreenScraperIsNotReady() {
        val a = ScraperAccounts(ssUser = "u", ssPassword = "p").withDeveloper("", "")
        assertFalse(a.screenScraperReady)
    }
}
