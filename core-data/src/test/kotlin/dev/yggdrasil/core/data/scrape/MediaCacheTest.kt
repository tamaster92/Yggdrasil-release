package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MediaCacheTest {
    private fun root() = File.createTempFile("media", "").apply { delete() }

    @Test
    fun fetchStoresTheFileAndReportsItAsExisting() {
        val cache = MediaCache(root()) { _, dest -> dest.writeText("img").let { true } }
        assertNull(cache.existing("g1", MediaKind.Cover))
        assertTrue(cache.fetch("g1", MediaKind.Cover, "http://x/a.png"))
        assertNotNull(cache.existing("g1", MediaKind.Cover))
        assertEquals(3L, cache.sizeBytes())
    }

    @Test
    fun aPictureFromStorageIsCopiedNotDownloaded() {
        val source = File.createTempFile("picked", ".png").apply { writeText("mine") }
        val cache = MediaCache(root()) { _, _ -> error("must not download") }
        assertTrue(cache.fetch("g1", MediaKind.Cover, LOCAL_PREFIX + source.path))
        assertEquals(4L, cache.sizeBytes())
        assertFalse(cache.fetch("g1", MediaKind.Hero, LOCAL_PREFIX + source.path + ".gone"))
        assertNull(cache.existing("g1", MediaKind.Hero))
    }

    @Test
    fun aFailedDownloadLeavesNothingBehind() {
        val cache = MediaCache(root()) { _, dest -> dest.writeText("half").let { false } }
        assertFalse(cache.fetch("g1", MediaKind.Hero, "http://x/a.png"))
        assertNull(cache.existing("g1", MediaKind.Hero))
        assertEquals(0L, cache.sizeBytes())
    }

    @Test
    fun foldersAndPlatformsKeepTheirArtApart() {
        val cache = MediaCache(root()) { _, _ -> true }
        assertTrue(cache.folderKey("a") != cache.systemKey("a"))
        assertTrue(cache.folderKey("a") != cache.folderKey("b"))
    }

    @Test
    fun clearRemovesEverything() {
        val cache = MediaCache(root()) { _, dest -> dest.writeText("12345").let { true } }
        cache.fetch("g1", MediaKind.Cover, "u")
        cache.fetch("g2", MediaKind.Logo, "u")
        assertEquals(10L, cache.clear())
        assertNull(cache.existing("g1", MediaKind.Cover))
    }

    @Test
    fun clearGameLeavesOtherGamesAlone() {
        val cache = MediaCache(root()) { _, dest -> dest.writeText("x").let { true } }
        cache.fetch("g1", MediaKind.Cover, "u")
        cache.fetch("g1", MediaKind.Video, "u")
        cache.fetch("g2", MediaKind.Cover, "u")
        cache.clearGame("g1")
        assertNull(cache.existing("g1", MediaKind.Video))
        assertNotNull(cache.existing("g2", MediaKind.Cover))
    }
}
