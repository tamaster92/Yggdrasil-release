package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.scan.RomRootFinder
import dev.yggdrasil.core.data.scan.RomScanner
import dev.yggdrasil.core.data.scan.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RomRootFinderTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun def(id: String, ext: String, alias: String) =
        SystemDef.parse(
            """{"id":"$id","name":"$id","maker":"x","year":2000,"extensions":$ext,"folderAliases":$alias,
            "defaultEmulator":"e","tileBg":"#112233","tileFg":"#445566","iconPath":"M0 0"}""",
        )

    private val finder =
        RomRootFinder(RomScanner(listOf(def("psp", "[\"iso\"]", "[]"), def("snes", "[\"sfc\"]", "[]"), def("ps2", "[\"iso\"]", "[]"))))

    private fun file(path: String) = File(tmp.root, path).also { it.parentFile?.mkdirs() }.also { it.writeText("x") }

    @Test
    fun findsARomRootWithSeveralSystemFolders() {
        file("Roms/Snes/a.sfc")
        file("Roms/Psp/b.iso")
        file("Roms/Ps2/c.iso")
        val found = finder.find(listOf(tmp.root))
        assertEquals(1, found.size)
        assertEquals(3, found[0].systems)
        assertEquals(3, found[0].games)
    }

    @Test
    fun aRootNamedRomsCountsEvenWithOneSystem() {
        file("roms/ps2/c.iso")
        assertEquals(1, finder.find(listOf(tmp.root)).size)
    }

    @Test
    fun anEmulatorsOwnDataFolderIsNotARomRoot() {
        file("PPSSPP/PSP/GAME/x.iso")
        file("Android/data/y/Snes/z.sfc")
        assertTrue(finder.find(listOf(tmp.root)).isEmpty())
    }

    @Test
    fun looksInsideEmulationContainers() {
        file("Emulation/ROMs/Snes/a.sfc")
        val found = finder.find(listOf(tmp.root))
        assertEquals(1, found.size)
        assertTrue(found[0].path.endsWith("ROMs"))
    }

    @Test
    fun biggestRootComesFirst() {
        file("Roms/Snes/a.sfc")
        file("roms2/Snes/a.sfc")
        file("roms2/Psp/b.iso")
        file("roms2/Ps2/c.iso")
        assertTrue(finder.find(listOf(tmp.root)).first().path.endsWith("roms2"))
    }
}
