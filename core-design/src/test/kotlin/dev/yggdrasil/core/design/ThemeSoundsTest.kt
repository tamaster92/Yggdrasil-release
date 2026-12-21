package dev.yggdrasil.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ThemeSoundsTest {
    private val wav = "RIFF".toByteArray() + byteArrayOf(0, 0, 0, 0) + "WAVEfmt ".toByteArray()
    private val ogg = "OggS".toByteArray() + ByteArray(8)
    private val mp3 = "ID3".toByteArray() + ByteArray(8)

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("theme.json"))
            zip.write("{}".toByteArray())
            zip.closeEntry()
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun namesAndTypesAreChecked() {
        assertTrue(ThemeSounds.valid("focus.wav"))
        assertTrue(ThemeSounds.valid("Select.OGG"))
        assertTrue(ThemeSounds.valid("music.mp3"))
        assertFalse(ThemeSounds.valid("music.wav"))
        assertFalse(ThemeSounds.valid("boom.wav"))
        assertFalse(ThemeSounds.valid("focus.mp3"))
        assertFalse(ThemeSounds.valid("../focus.wav"))
        assertEquals(13, ThemeSounds.names.size)
    }

    @Test
    fun audioTypeComesFromTheBytes() {
        assertEquals("wav", ThemeSounds.typeOf(wav))
        assertEquals("ogg", ThemeSounds.typeOf(ogg))
        assertEquals("mp3", ThemeSounds.typeOf(mp3))
        assertEquals("mp3", ThemeSounds.typeOf(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0, 0)))
        assertNull(ThemeSounds.typeOf("not audio at all".toByteArray()))
        assertTrue(ThemeSounds.matches("focus.wav", wav))
        assertFalse(ThemeSounds.matches("focus.wav", ogg))
    }

    @Test
    fun soundsTravelInThePackage() {
        val pkg = ThemePackage("{}", sounds = listOf("focus.wav" to wav, "music.ogg" to ogg))
        val read = ThemePackager.read(ThemePackager.pack(pkg)) as PackageRead.Ok
        assertEquals(listOf("focus.wav", "music.ogg"), read.pkg.sounds.map { it.first })
        assertTrue(read.pkg.sounds[0].second.contentEquals(wav))
    }

    @Test
    fun packRefusesSoundsThatAreNotWhatTheySay() {
        val pkg = ThemePackage("{}", sounds = listOf("focus.wav" to ogg, "back.wav" to wav, "boom.wav" to wav))
        val read = ThemePackager.read(ThemePackager.pack(pkg)) as PackageRead.Ok
        assertEquals(listOf("back.wav"), read.pkg.sounds.map { it.first })
    }

    @Test
    fun importRefusesBadOrOversizedSounds() {
        assertTrue(ThemePackager.read(zipOf("sounds/focus.wav" to ogg)) is PackageRead.Bad)
        assertTrue(ThemePackager.read(zipOf("sounds/boom.wav" to wav)) is PackageRead.Bad)
        assertTrue(ThemePackager.read(zipOf("sounds/focus.wav" to wav + ByteArray(ThemeSounds.MAX_SOUND_BYTES))) is PackageRead.Bad)
        assertTrue(ThemePackager.read(zipOf("sounds/music.ogg" to ogg + ByteArray(ThemeSounds.MAX_SOUND_BYTES))) is PackageRead.Ok)
        assertTrue(ThemePackager.read(zipOf("sounds/focus.wav" to wav, "sounds/music.ogg" to ogg)) is PackageRead.Ok)
    }
}
