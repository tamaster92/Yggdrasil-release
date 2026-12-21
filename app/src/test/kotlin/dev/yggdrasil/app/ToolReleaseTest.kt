package dev.yggdrasil.app

import dev.yggdrasil.core.data.emulator.ReleaseSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class ToolReleaseTest {
    @Test
    fun everyDownloadedToolKnowsWhereItsNewestVersionIs() {
        ToolCatalog.all.filter { it.url != null }.forEach { assertTrue(it.id, it.release != null) }
        ToolCatalog.all.filter { it.url == null }.forEach { assertNull(it.id, it.release) }
    }

    @Test
    fun theFilePatternMatchesTheFileThatIsPinned() {
        ToolCatalog.all.filter { it.release is ReleaseSource.GitHub }.forEach {
            val file = URLDecoder.decode(it.url.orEmpty().substringAfterLast('/'), "UTF-8")
            val pattern = (it.release as ReleaseSource.GitHub).asset
            assertTrue("${it.id}: $pattern does not match $file", Regex(pattern).matches(file))
        }
    }

    @Test
    fun aPreReleaseToolFollowsPreReleases() {
        assertTrue((ToolCatalog.all.first { it.id == "pocketpass" }.release as ReleaseSource.GitHub).pre)
        assertEquals(false, (ToolCatalog.all.first { it.id == "pulse" }.release as ReleaseSource.GitHub).pre)
    }

    @Test
    fun pokeDaisyIsReadFromItsDownloadPage() {
        val page = ToolCatalog.all.first { it.id == "pokedaisy" }.release as ReleaseSource.Page
        val html = """<a href="dl/v1.7.1/PokeDaisy-1.7.1.apk">x</a> <a href="dl/v1.6.0/PokeDaisy-1.6.0.apk">y</a>"""
        val latest = dev.yggdrasil.core.data.emulator.ReleaseParsers.page(html, page.pattern, page.base)
        assertEquals("1.7.1", latest?.tag)
        assertEquals("https://pokedaisy.com/dl/v1.7.1/PokeDaisy-1.7.1.apk", latest?.url)
    }
}
