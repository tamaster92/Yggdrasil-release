package dev.yggdrasil.core.data.scrape

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class KeysFileTest {
    @get:Rule val folder = TemporaryFolder()

    private fun file(text: String): File = folder.newFile("scrapers.json").also { it.writeText(text) }

    @Test fun aJsonObjectIsReadable() {
        assertTrue(KeysFile.isReadable(file("""{"ssUser":"u"}""")))
    }

    @Test fun aMissingOrBrokenFileIsNotReadable() {
        assertFalse(KeysFile.isReadable(File(folder.root, "nothing.json")))
        assertFalse(KeysFile.isReadable(file("not json")))
    }

    @Test fun deleteRemovesTheFile() {
        val f = file("{}")
        assertTrue(KeysFile.delete(f))
        assertFalse(f.exists())
    }

    @Test fun deletingAMissingFileCountsAsDone() {
        assertTrue(KeysFile.delete(File(folder.root, "nothing.json")))
    }
}
