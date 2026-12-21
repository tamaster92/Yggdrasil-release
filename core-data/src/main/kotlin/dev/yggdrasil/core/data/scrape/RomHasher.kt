package dev.yggdrasil.core.data.scrape

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.CRC32

/** Reads a ROM once and returns the CRC32, MD5 and SHA1 that ScreenScraper matches on. */
object RomHasher {
    /** Disc images above this size are matched by name instead: hashing a 4 GB image would take minutes of battery. */
    const val DEFAULT_LIMIT_BYTES = 256L * 1024 * 1024

    private const val BUFFER = 64 * 1024
    private const val HEX_WIDTH = 8

    /** Returns null for a file that is too large, missing or unreadable. */
    fun hash(file: File, limitBytes: Long = DEFAULT_LIMIT_BYTES): RomHashes? {
        if (!file.isFile || file.length() > limitBytes) return null
        val crc = CRC32()
        val md5 = MessageDigest.getInstance("MD5")
        val sha1 = MessageDigest.getInstance("SHA-1")
        return try {
            file.inputStream().use { feed(it, crc, md5, sha1) }
            RomHashes(crc.value.toString(HEX_RADIX).padStart(HEX_WIDTH, '0'), hex(md5.digest()), hex(sha1.digest()), file.length())
        } catch (_: IOException) {
            null
        }
    }

    private const val HEX_RADIX = 16

    private fun feed(input: InputStream, crc: CRC32, md5: MessageDigest, sha1: MessageDigest) {
        val buffer = ByteArray(BUFFER)
        var n = input.read(buffer)
        while (n >= 0) {
            crc.update(buffer, 0, n)
            md5.update(buffer, 0, n)
            sha1.update(buffer, 0, n)
            n = input.read(buffer)
        }
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
}
