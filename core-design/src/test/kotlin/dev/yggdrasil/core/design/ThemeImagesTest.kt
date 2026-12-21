package dev.yggdrasil.core.design

import dev.yggdrasil.core.model.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeImagesTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00)

    private fun ok(json: String) = ThemeParser.parse("mine", json) as ThemeParse.Ok

    @Test
    fun imagesBlockParsesAndRoundTrips() {
        val def = ok("""{"images":{"home":"home.jpg","top":"top.png","dim":55,"blur":8}}""").def
        assertEquals(ThemeImages("home.jpg", "top.png", 55, 8), def.images)
        assertEquals(def.images, ok(ThemeWriter.toJson(def)).def.images)
    }

    @Test
    fun badImageNamesAreIgnoredWithANote() {
        val parsed = ok("""{"images":{"home":"../secret.jpg","top":"x.gif","dim":500}}""")
        assertFalse(parsed.def.images.any)
        assertEquals(ThemeImages.DEFAULT_DIM, parsed.def.images.dim)
        assertTrue(parsed.notes.size >= 3)
    }

    @Test
    fun editorChoicesOverrideTheTheme() {
        val resolved = ThemeResolver.resolve(ThemeSettings(homeImage = "app:home-1.jpg", topImage = "none", imageDim = 70, imageBlur = 99))
        assertEquals("app:home-1.jpg", resolved.images.home)
        assertEquals("", resolved.images.top)
        assertEquals(70, resolved.images.dim)
        assertEquals(ThemeImages.MAX_BLUR, resolved.images.blur)
    }

    @Test
    fun picturesTravelInThePackage() {
        val pkg = ThemePackage("{}", images = listOf("home.jpg" to jpeg, "top.png" to png))
        val read = ThemePackager.read(ThemePackager.pack(pkg)) as PackageRead.Ok
        assertEquals(listOf("home.jpg", "top.png"), read.pkg.images.map { it.first })
        assertTrue(read.pkg.images[0].second.contentEquals(jpeg))
    }

    @Test
    fun packageRefusesAPictureThatIsNotOne() {
        val bytes = ThemePackager.pack(ThemePackage("{}", images = listOf("home.jpg" to jpeg)))
        // Swap the picture's bytes for text by packing a hand-made zip.
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("theme.json"))
            zip.write("{}".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(java.util.zip.ZipEntry("images/home.jpg"))
            zip.write("not a picture".toByteArray())
            zip.closeEntry()
        }
        assertTrue(bytes.isNotEmpty())
        assertTrue(ThemePackager.read(out.toByteArray()) is PackageRead.Bad)
    }

    @Test
    fun packageRefusesTooManyOrOversizedPictures() {
        fun zipOf(vararg names: String, size: Int = 10): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(out).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry("theme.json"))
                zip.write("{}".toByteArray())
                zip.closeEntry()
                names.forEach {
                    zip.putNextEntry(java.util.zip.ZipEntry("images/$it"))
                    zip.write(jpeg + ByteArray(size))
                    zip.closeEntry()
                }
            }
            return out.toByteArray()
        }
        assertTrue(ThemePackager.read(zipOf("a.jpg", "b.jpg", "c.jpg", "d.jpg")) is PackageRead.Bad)
        assertTrue(ThemePackager.read(zipOf("a.jpg", size = ThemePackager.MAX_IMAGE_BYTES + 1)) is PackageRead.Bad)
        assertTrue(ThemePackager.read(zipOf("a.gif")) is PackageRead.Bad)
        assertTrue(ThemePackager.read(zipOf("a.jpg", "b.png")) is PackageRead.Ok)
    }
}
