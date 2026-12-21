package dev.yggdrasil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LicenseCatalogTest {
    /** Libraries used only to build or test, which are not inside the app. */
    private val notShipped =
        setOf(
            "junit",
            "robolectric",
            "org-json",
            "kotlinx-coroutines-test",
            "androidx-compose-ui-test-junit4",
            "androidx-compose-ui-test-manifest",
            "androidx-compose-ui-tooling",
            "androidx-room-compiler",
            "hilt-compiler",
        )

    private fun catalogLibraries(): List<Pair<String, String>> {
        val toml = File("../gradle/libs.versions.toml").readLines()
        val line = Regex("""^([a-z0-9-]+)\s*=\s*\{\s*module\s*=\s*"([^"]+)"""")
        return toml.mapNotNull { line.find(it)?.let { m -> m.groupValues[1] to m.groupValues[2] } }
    }

    @Test
    fun everyShippedLibraryHasAnEntry() {
        val libraries = catalogLibraries().filter { it.first !in notShipped }
        assertTrue("the version catalog was not read", libraries.size > 10)
        val uncovered =
            libraries.filter { (_, module) ->
                LicenseCatalog.entries.none { e -> e.covers.any { module.startsWith(it) } }
            }
        assertEquals("Add a licence entry for: $uncovered", emptyList<Pair<String, String>>(), uncovered)
    }

    @Test
    fun everyEntryHasItsTextAndAUniqueId() {
        val dir = File("../core-design/src/main/assets/licenses")
        LicenseCatalog.entries.forEach { assertTrue("missing ${it.asset}", File(dir, it.asset).isFile) }
        assertEquals(LicenseCatalog.entries.size, LicenseCatalog.entries.map { it.id }.toSet().size)
    }

    @Test
    fun theGplTextMatchesTheLicenceFileAtTheRoot() {
        val root = File("../LICENSE").readText().replace("\r\n", "\n")
        val bundled = File("../core-design/src/main/assets/licenses/GPL-3.0.txt").readText().replace("\r\n", "\n")
        assertEquals(root, bundled)
    }

    @Test
    fun thePrivacyTextMatchesTheFileAtTheRoot() {
        val root = File("../PRIVACY.md").readText().replace("\r\n", "\n")
        val bundled = File("../core-design/src/main/assets/licenses/PRIVACY.txt").readText().replace("\r\n", "\n")
        assertEquals(root, bundled)
    }
}
