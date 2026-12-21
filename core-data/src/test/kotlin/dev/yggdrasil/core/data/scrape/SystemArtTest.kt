package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SystemArtTest {
    private fun media(type: String, region: String, url: String) = SystemMedia(type, region, url)

    private val offered =
        listOf(
            media("illustration", "wor", "u-illustration"),
            media("background", "us", "u-background-us"),
            media("background", "wor", "u-background-wor"),
            media("photo", "eu", "u-photo-eu"),
        )

    @Test
    fun theHeroPrefersABackgroundAndTheWorldRelease() {
        assertEquals("u-background-wor", SystemArt.pick(offered, MediaKind.Hero))
    }

    @Test
    fun theCoverIsTheConsolePhoto() {
        assertEquals("u-photo-eu", SystemArt.pick(offered, MediaKind.Cover))
    }

    @Test
    fun aMissingKindFallsBackToTheNextBestType() {
        assertEquals("u-illustration", SystemArt.pick(listOf(media("illustration", "wor", "u-illustration")), MediaKind.Hero))
    }

    @Test
    fun nothingUsefulGivesNull() {
        assertNull(SystemArt.pick(listOf(media("video", "wor", "u")), MediaKind.Cover))
    }

    @Test
    fun theListIsReadPerPlatformAndBlankLinksAreDropped() {
        val body =
            """{"response":{"systemes":[
            {"id":9,"medias":[{"type":"photo","region":"wor","url":"https://x/p"},{"type":"wheel","region":"wor","url":""}]},
            {"id":13,"medias":[]}]}}"""
        val parsed = ScreenScraperClient.parseSystemMedia(body)
        assertNotNull(parsed)
        assertEquals(listOf(SystemMedia("photo", "wor", "https://x/p")), parsed!![9])
        assertEquals(emptyList<SystemMedia>(), parsed[13])
    }

    @Test
    fun anUnreadableListIsNull() {
        assertNull(ScreenScraperClient.parseSystemMedia("not json"))
    }

    @Test
    fun optionsListEveryCoverAndHeroWithReadableLabels() {
        val all = SystemArt.options(offered)
        val covers = all.filter { it.kind == MediaKind.Cover }.map { it.label }
        val heroes = all.filter { it.kind == MediaKind.Hero }.map { it.label }
        assertEquals(listOf("Console photo · EU", "Illustration · WOR"), covers)
        assertEquals(listOf("Backdrop · WOR", "Backdrop · US", "Illustration · WOR"), heroes)
    }

    @Test
    fun optionsDropTypesThatAreNotPictures() {
        assertEquals(emptyList<ArtOption>(), SystemArt.options(listOf(media("video", "wor", "u"), media("introvideo", "wor", "u2"))))
    }

    @Test
    fun logosPreferTheHdWheelAndAreListedWithLabels() {
        val logos = listOf(media("wheel", "wor", "u-wheel"), media("wheel-hd", "us", "u-hd"), media("wheel-steel", "wor", "u-steel"))
        assertEquals("u-hd", SystemArt.pick(logos, MediaKind.Logo))
        assertEquals(
            listOf("Logo, HD · US", "Logo, steel · WOR", "Logo · WOR"),
            SystemArt.options(logos).filter { it.kind == MediaKind.Logo }.map { it.label },
        )
        assertNull(SystemArt.pick(listOf(media("photo", "wor", "u")), MediaKind.Logo))
    }
}
