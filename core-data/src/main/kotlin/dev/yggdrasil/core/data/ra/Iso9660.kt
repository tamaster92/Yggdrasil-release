package dev.yggdrasil.core.data.ra

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** A small reader for the ISO 9660 file system on PSP and PS2 disc images, with 2048-byte sectors. */
class Iso9660 private constructor(
    private val file: RandomAccessFile,
    private val rootLba: Int,
    private val rootSize: Int,
) : Closeable {
    private class Entry(val lba: Int, val size: Int, val isDir: Boolean)

    /** The bytes of the file at [path] ("PSP_GAME/PARAM.SFO", any letter case), or null when it is missing or too big. */
    fun read(path: String): ByteArray? {
        var lba = rootLba
        var size = rootSize
        val parts = path.split('/').filter { it.isNotEmpty() }
        for ((i, part) in parts.withIndex()) {
            val entry = find(lba, size, part)
            if (entry == null || entry.isDir != (i < parts.lastIndex)) return null
            lba = entry.lba
            size = entry.size
        }
        return if (size in 0..MAX_FILE) bytes(lba, size) else null
    }

    private fun find(
        lba: Int,
        size: Int,
        name: String,
    ): Entry? {
        val dir = bytes(lba, size) ?: return null
        var pos = 0
        while (pos + MIN_RECORD < dir.size) {
            val length = dir[pos].toInt() and BYTE
            if (length == 0) {
                pos = (pos / SECTOR + 1) * SECTOR
                continue
            }
            val nameLength = dir[pos + NAME_LENGTH].toInt() and BYTE
            val id = String(dir, pos + NAME, nameLength, Charsets.ISO_8859_1).substringBefore(';')
            if (id.equals(name, ignoreCase = true)) {
                return Entry(le32(dir, pos + EXTENT), le32(dir, pos + DATA_LENGTH), (dir[pos + FLAGS].toInt() and DIRECTORY_FLAG) != 0)
            }
            pos += length
        }
        return null
    }

    private fun bytes(
        lba: Int,
        size: Int,
    ): ByteArray? =
        try {
            val start = lba.toLong() * SECTOR
            if (lba < 0 || size < 0 || start + size > file.length()) {
                null
            } else {
                ByteArray(size).also {
                    file.seek(start)
                    file.readFully(it)
                }
            }
        } catch (_: IOException) {
            null
        }

    override fun close() = file.close()

    companion object {
        const val SECTOR = 2048
        private const val MAX_FILE = 64 * 1024 * 1024
        private const val DESCRIPTOR_LBA = 16
        private const val MAGIC_AT = 1
        private const val BYTE_1 = 1
        private const val BYTE_2 = 2
        private const val BYTE_3 = 3
        private const val ROOT_RECORD = 156
        private const val MIN_RECORD = 33
        private const val EXTENT = 2
        private const val DATA_LENGTH = 10
        private const val FLAGS = 25
        private const val NAME_LENGTH = 32
        private const val NAME = 33
        private const val DIRECTORY_FLAG = 2
        private const val BYTE = 0xFF
        private const val SHIFT_8 = 8
        private const val SHIFT_16 = 16
        private const val SHIFT_24 = 24
        private val MAGIC = "CD001".toByteArray()

        private fun le32(
            b: ByteArray,
            at: Int,
        ) = (b[at].toInt() and BYTE) or
            ((b[at + BYTE_1].toInt() and BYTE) shl SHIFT_8) or
            ((b[at + BYTE_2].toInt() and BYTE) shl SHIFT_16) or
            ((b[at + BYTE_3].toInt() and BYTE) shl SHIFT_24)

        /** Opens a disc image, or returns null when it is not an ISO 9660 image with 2048-byte sectors. */
        fun open(image: File): Iso9660? {
            val raf =
                try {
                    RandomAccessFile(image, "r")
                } catch (_: IOException) {
                    return null
                }
            val opened =
                try {
                    val descriptor = ByteArray(SECTOR)
                    raf.seek(DESCRIPTOR_LBA.toLong() * SECTOR)
                    raf.readFully(descriptor)
                    if (MAGIC.indices.all { descriptor[MAGIC_AT + it] == MAGIC[it] }) {
                        Iso9660(raf, le32(descriptor, ROOT_RECORD + EXTENT), le32(descriptor, ROOT_RECORD + DATA_LENGTH))
                    } else {
                        null
                    }
                } catch (_: IOException) {
                    null
                }
            if (opened == null) raf.close()
            return opened
        }
    }
}
