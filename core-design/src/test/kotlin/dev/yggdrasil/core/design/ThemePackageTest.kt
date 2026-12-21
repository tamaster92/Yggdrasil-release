package dev.yggdrasil.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ThemePackageTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            files.forEach { (name, data) ->
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun ok(bytes: ByteArray) = ThemePackager.read(bytes) as PackageRead.Ok

    private fun reason(bytes: ByteArray) = (ThemePackager.read(bytes) as PackageRead.Bad).reason

    @Test
    fun aPackageRoundTripsItsThemeWidgetsPreviewAndNames() {
        val pack =
            ThemePackage(
                """{"name":"Neon"}""",
                listOf("clock" to """{"name":"Clock"}""", "card" to """{"name":"Card"}"""),
                png,
                "Neon",
                "Sam",
            )
        val read = ok(ThemePackager.pack(pack))
        assertEquals(false, read.legacy)
        assertEquals("""{"name":"Neon"}""", read.pkg.themeJson)
        assertEquals(listOf("card", "clock"), read.pkg.widgets.map { it.first })
        assertEquals("""{"name":"Clock"}""", read.pkg.widgets.first { it.first == "clock" }.second)
        assertEquals(png.toList(), read.pkg.preview!!.toList())
        assertEquals("Neon" to "Sam", read.pkg.name to read.pkg.author)
    }

    @Test
    fun anOldJsonOnlyFileStillImportsAndIsMarkedLegacy() {
        val read = ok("""  {"name":"Old"}""".toByteArray())
        assertEquals(true, read.legacy)
        assertEquals("""  {"name":"Old"}""", read.pkg.themeJson)
        assertTrue(read.pkg.widgets.isEmpty())
    }

    @Test
    fun filesThatAreNotThemesAreRefusedWithAReason() {
        assertTrue(reason(ByteArray(0)).contains("empty"))
        assertTrue(reason("hello".toByteArray()).contains("not a Yggdrasil theme"))
        assertTrue(reason(ByteArray(ThemePackager.MAX_PACKAGE_BYTES + 1)).contains("too big"))
        assertTrue(reason(zip("manifest.json" to "{}".toByteArray())).contains("no theme.json"))
    }

    @Test
    fun aPathThatEscapesOrAnUnexpectedFileRefusesTheWholePackage() {
        val theme = "theme.json" to "{}".toByteArray()
        assertTrue(reason(zip(theme, "../evil.json" to "{}".toByteArray())).contains("may not have"))
        assertTrue(reason(zip(theme, "widgets/../../evil.json" to "{}".toByteArray())).contains("may not have"))
        assertTrue(reason(zip(theme, "/etc/passwd" to "x".toByteArray())).contains("may not have"))
        assertTrue(reason(zip(theme, "payload.dex" to "x".toByteArray())).contains("may not have"))
        assertTrue(reason(zip(theme, "widgets/sub/deep.json" to "{}".toByteArray())).contains("may not have"))
    }

    @Test
    fun aFilePastItsLimitOrTooManyWidgetsRefusesThePackage() {
        val huge = ByteArray(300 * 1024) { 'a'.code.toByte() }
        assertTrue(reason(zip("theme.json" to huge)).contains("too big"))
        val many = (1..ThemePackager.MAX_WIDGETS + 1).map { "widgets/w$it.json" to "{}".toByteArray() }
        assertTrue(reason(zip("theme.json" to "{}".toByteArray(), *many.toTypedArray())).contains("more than"))
    }

    @Test
    fun aNewerFormatOrABrokenManifestIsRefused() {
        val theme = "theme.json" to "{}".toByteArray()
        assertTrue(reason(zip(theme, "manifest.json" to """{"format":99}""".toByteArray())).contains("newer Yggdrasil"))
        assertTrue(reason(zip(theme, "manifest.json" to "not json".toByteArray())).contains("manifest.json"))
        assertTrue(ThemePackager.read(zip(theme, "manifest.json" to """{"format":1}""".toByteArray())) is PackageRead.Ok)
    }

    @Test
    fun aPreviewThatIsNotAPngIsDroppedAndAWidgetNameIsMadeSafeOnPacking() {
        val read = ok(zip("theme.json" to "{}".toByteArray(), "preview.png" to "not a picture".toByteArray()))
        assertNull(read.pkg.preview)
        val packed = ok(ThemePackager.pack(ThemePackage("{}", listOf("a/b..\\c" to "{}"), png)))
        assertEquals(1, packed.pkg.widgets.size)
        assertTrue(packed.pkg.widgets.first().first.none { it == '/' || it == '\\' })
        assertNotNull(packed.pkg.preview)
    }
}
