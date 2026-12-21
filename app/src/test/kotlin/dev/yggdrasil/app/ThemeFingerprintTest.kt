package dev.yggdrasil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ThemeFingerprintTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun file(path: String, text: String): File = File(folder.root, path).also { it.parentFile?.mkdirs() }.apply { writeText(text) }

    @Test
    fun anUnchangedFolderGivesTheSameFingerprint() {
        file("neon/theme.json", "{}")
        file("neon/widgets/card.json", "{}")
        assertEquals(ThemeFiles.fingerprint(folder.root), ThemeFiles.fingerprint(folder.root))
    }

    @Test
    fun editingAddingRemovingAndRenamingAllChangeIt() {
        val theme = file("neon/theme.json", "{}")
        val before = ThemeFiles.fingerprint(folder.root)

        theme.writeText("{\"name\":\"Neon\"}")
        val edited = ThemeFiles.fingerprint(folder.root)
        assertNotEquals(before, edited)

        val widget = file("neon/widgets/card.json", "{}")
        val added = ThemeFiles.fingerprint(folder.root)
        assertNotEquals(edited, added)

        widget.renameTo(File(widget.parentFile, "card2.json"))
        val renamed = ThemeFiles.fingerprint(folder.root)
        assertNotEquals(added, renamed)

        File(folder.root, "neon/widgets/card2.json").delete()
        assertNotEquals(renamed, ThemeFiles.fingerprint(folder.root))
    }

    @Test
    fun aMissingFolderIsJustEmpty() {
        assertEquals("", ThemeFiles.fingerprint(File(folder.root, "nope")))
    }
}
