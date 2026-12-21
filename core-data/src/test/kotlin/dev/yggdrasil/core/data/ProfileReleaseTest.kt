package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.emulator.ReleaseSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URLDecoder

/** The shipped profiles say where each emulator's newest version comes from, so updates and fresh installs get it. */
class ProfileReleaseTest {
    private val profileDir = File("../profiles/emulators")

    private fun profiles() =
        profileDir.listFiles { f -> f.extension == "yaml" }.orEmpty().sortedBy { it.name }
            .flatMap { EmulatorProfile.parseAll(it.readText()) }

    @Test
    fun everyGitHubHostedDownloadNamesItsRepositoryAndAFilePattern() {
        val hosted = profiles().filter { it.sourceUrl?.startsWith("https://github.com/") == true }
        assertTrue(hosted.size > 25)
        hosted.forEach { p ->
            val release = p.release
            assertTrue("${p.id} has no release source", release is ReleaseSource.GitHub)
            val repo = Regex("^https://github\\.com/([^/]+/[^/]+)/").find(p.sourceUrl.orEmpty())!!.groupValues[1]
            assertEquals(p.id, repo, (release as ReleaseSource.GitHub).repo)
        }
    }

    @Test
    fun theFilePatternMatchesTheFileThatIsPinned() {
        profiles().filter { it.release is ReleaseSource.GitHub || it.release is ReleaseSource.Forgejo }.forEach { p ->
            val file = URLDecoder.decode(p.sourceUrl.orEmpty().substringAfterLast('/'), "UTF-8")
            val pattern =
                when (val r = p.release) {
                    is ReleaseSource.GitHub -> r.asset
                    is ReleaseSource.Forgejo -> r.asset
                    else -> error("unreachable")
                }
            assertTrue("${p.id}: $pattern does not match $file", Regex(pattern).matches(file))
        }
    }

    @Test
    fun theOtherHostsAreSetUp() {
        val byId = profiles().associateBy { it.id }
        assertEquals(ReleaseSource.RetroArch("RetroArch_aarch64.apk"), byId.getValue("retroarch").release)
        assertTrue(byId.getValue("eden").release is ReleaseSource.Forgejo)
        assertTrue(byId.getValue("banana-native").release.let { it is ReleaseSource.Forgejo && it.pre })
        assertEquals(ReleaseSource.GitHubTag("hrydgard/ppsspp"), byId.getValue("ppsspp").release)
    }

    @Test
    fun aPlayStoreOnlyEmulatorHasNoDownloadOrSource() {
        listOf("dolphin", "duckstation", "m64plus-fz", "m64plus-fz-pro", "yabasanshiro2").forEach {
            val p = profiles().first { p -> p.id == it }
            assertNotNull(it, p.packageName)
            assertEquals(it, null, p.release)
            assertTrue(it, p.playStore)
        }
    }
}
