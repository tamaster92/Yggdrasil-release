package dev.yggdrasil.core.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseSourceTest {
    private val json =
        """
        [
          {"tag_name":"v3.1-rc","draft":false,"prerelease":true,"published_at":"2026-12-20T10:00:00Z",
           "assets":[{"name":"app-3.1-rc.apk","size":3145728,"browser_download_url":"https://x/rc.apk"}]},
          {"tag_name":"v3.0.4","draft":false,"prerelease":false,"published_at":"2026-12-10T12:00:00+01:00",
           "assets":[{"name":"notes.txt","size":10,"browser_download_url":"https://x/n.txt"},
                     {"name":"app-3.0.4-arm64.apk","size":75497472,"browser_download_url":"https://x/a.apk"}]},
          {"tag_name":"v3.0.3","draft":false,"prerelease":false,"published_at":"2026-11-10T12:00:00Z",
           "assets":[{"name":"app-3.0.3-arm64.apk","size":1,"browser_download_url":"https://x/old.apk"}]}
        ]
        """.trimIndent()

    @Test
    fun picksTheNewestStableReleaseWithAMatchingFile() {
        val latest = ReleaseParsers.releases(json, "app-.*-arm64\\.apk", pre = false)
        assertEquals("v3.0.4", latest?.tag)
        assertEquals("https://x/a.apk", latest?.url)
        assertEquals(72, latest?.sizeMb)
        assertEquals(1_796_900_400_000L, latest?.publishedMs)
    }

    @Test
    fun preReleasesCountOnlyWhenAllowed() {
        assertEquals("v3.1-rc", ReleaseParsers.releases(json, "app-.*\\.apk", pre = true)?.tag)
    }

    @Test
    fun skipsReleasesWithoutAMatchingFileAndDrafts() {
        assertNull(ReleaseParsers.releases(json, "nothing\\.apk", pre = true))
        val file = """{"name":"a.apk","size":1,"browser_download_url":"u"}"""
        val draft = """[{"tag_name":"v9","draft":true,"prerelease":false,"assets":[$file]}]"""
        assertNull(ReleaseParsers.releases(draft, ".*\\.apk", pre = true))
    }

    @Test
    fun tagOnlyNeedsNoFile() {
        val latest = ReleaseParsers.parse(ReleaseSource.GitHubTag("a/b"), json)
        assertEquals("v3.0.4", latest?.tag)
        assertNull(latest?.url)
    }

    @Test
    fun unreadableAnswersGiveNothing() {
        assertNull(ReleaseParsers.releases("<html>", ".*", pre = false))
        assertNull(ReleaseParsers.releases("[]", ".*", pre = false))
    }

    @Test
    fun retroArchTakesTheHighestVersionFolder() {
        val html = """<a href="/stable/1.9.0/">1.9.0</a><a href="/stable/1.22.2/">x</a><a href="/stable/1.10.3/">x</a>"""
        val latest = ReleaseParsers.retroArch(html, "RetroArch_aarch64.apk")
        assertEquals("1.22.2", latest?.tag)
        assertEquals("https://buildbot.libretro.com/stable/1.22.2/android/RetroArch_aarch64.apk", latest?.url)
        assertNull(ReleaseParsers.retroArch("nothing", "x.apk"))
    }

    @Test
    fun readsASourceFromAProfileSection() {
        val gh = ReleaseSource.fromYaml(mapOf("github" to "o/r", "asset" to "a.*\\.apk", "pre" to "true"))
        assertEquals(ReleaseSource.GitHub("o/r", "a.*\\.apk", true), gh)
        val fj = ReleaseSource.fromYaml(mapOf("forgejo" to "git.example.dev/o/r"))
        assertEquals(ReleaseSource.Forgejo("git.example.dev", "o/r", ".*\\.apk", false), fj)
        assertNotNull(ReleaseSource.fromYaml(mapOf("buildbot" to "RetroArch_aarch64.apk")))
        assertEquals(ReleaseSource.GitHubTag("o/r"), ReleaseSource.fromYaml(mapOf("tag" to "o/r")))
        assertNull(ReleaseSource.fromYaml(mapOf("url" to "https://x")))
    }

    @Test
    fun listAddressesFollowEachHost() {
        assertEquals("https://api.github.com/repos/o/r/releases?per_page=10", ReleaseSource.GitHub("o/r", "x").listUrl)
        assertEquals("https://git.e.dev/api/v1/repos/o/r/releases?limit=10", ReleaseSource.Forgejo("git.e.dev", "o/r", "x").listUrl)
    }
}
