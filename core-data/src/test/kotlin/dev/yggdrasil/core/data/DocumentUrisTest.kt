package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.emulator.DocumentUris
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentUrisTest {
    private val nds = setOf("nds", "ds", "nintendods")

    @Test
    fun aGameInASubfolderIsADocumentInsideTheSystemFolderTree() {
        val link = DocumentUris.treeDocument("/storage/emulated/0/Roms/Nds/Ace Attorney_ Edgeworth/Ace Attorney (USA).nds", nds)
        assertEquals(
            "content://com.android.externalstorage.documents/tree/primary%3ARoms%2FNds/document/" +
                "primary%3ARoms%2FNds%2FAce%20Attorney_%20Edgeworth%2FAce%20Attorney%20%28USA%29.nds",
            link,
        )
    }

    @Test
    fun aGameDirectlyInTheSystemFolderWorksAndTheCaseOfTheFolderIsKept() {
        assertEquals(
            "content://com.android.externalstorage.documents/tree/primary%3AROMs%2FNDS/document/primary%3AROMs%2FNDS%2FGame.nds",
            DocumentUris.treeDocument("/sdcard/ROMs/NDS/Game.nds", nds),
        )
    }

    @Test
    fun aRemovableCardUsesItsVolumeId() {
        assertEquals(
            "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3Agames%2Fnds/document/1A2B-3C4D%3Agames%2Fnds%2FG.nds",
            DocumentUris.treeDocument("/storage/1A2B-3C4D/games/nds/G.nds", nds),
        )
    }

    @Test
    fun noSystemFolderOrNoSharedStorageMeansNoLink() {
        assertNull(DocumentUris.treeDocument("/storage/emulated/0/Games/Game.nds", nds))
        assertNull(DocumentUris.treeDocument("/data/local/Nds/Game.nds", nds))
    }

    @Test
    fun usesTheNameTheDiskGivesTheFoldersDownToTheSystemsOwn() {
        val onDisk = mapOf("/sdcard" to "Roms", "/sdcard/Roms" to "switch")
        val link =
            DocumentUris.treeDocument("/sdcard/ROMs/switch/Kirby/Kirby.nsp", setOf("switch")) { parent, name ->
                if (name.equals(onDisk[parent], ignoreCase = true)) onDisk.getValue(parent) else name
            }
        assertEquals(
            "content://com.android.externalstorage.documents/tree/primary%3ARoms%2Fswitch/" +
                "document/primary%3ARoms%2Fswitch%2FKirby%2FKirby.nsp",
            link,
        )
    }

    @Test
    fun findsTheOnDiskNameIgnoringCaseAndKeepsAnExactMatch() {
        val dir = java.nio.file.Files.createTempDirectory("docuris").toFile()
        java.io.File(dir, "Roms").mkdirs()
        assertEquals("Roms", DocumentUris.onDisk(dir.path, "ROMs"))
        assertEquals("Roms", DocumentUris.onDisk(dir.path, "Roms"))
        assertEquals("Other", DocumentUris.onDisk(dir.path, "Other"))
        assertEquals("X", DocumentUris.onDisk(dir.path + "/missing", "X"))
        dir.deleteRecursively()
    }
}
