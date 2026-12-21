package dev.yggdrasil.core.data.ra

import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * The hash RetroAchievements matches a game on, worked out the way RetroAchievements does it for each console. Only the
 * formats that can be read as they are are handled: cartridge files and plain ISO images. Compressed discs (RVZ, CHD) and the
 * consoles without a rule here give null, and the caller falls back to the title.
 */
object RaHasher {
    private const val MAX_CARTRIDGE = 16 * 1024 * 1024
    private const val COPIER_HEADER = 512
    private const val KILOBYTE = 1024

    /** The lowercase MD5 for [file] on [systemId], or null when this system or file cannot be hashed. */
    fun hash(
        systemId: String,
        file: File,
    ): String? =
        when (systemId) {
            "snes" -> snes(file)
            "psp" -> psp(file)
            "ps2" -> ps2(file)
            else -> null
        }

    /** A SNES ROM's MD5, leaving out the 512-byte header some dumps carry. */
    private fun snes(file: File): String? {
        if (!file.isFile || file.length() > MAX_CARTRIDGE) return null
        val data =
            try {
                file.readBytes()
            } catch (_: IOException) {
                return null
            }
        val skip = if (data.size % KILOBYTE == COPIER_HEADER) COPIER_HEADER else 0
        return md5(data.copyOfRange(skip, data.size))
    }

    /** A PSP disc's MD5: PARAM.SFO followed by EBOOT.BIN. */
    private fun psp(file: File): String? =
        Iso9660.open(file)?.use { iso ->
            val sfo = iso.read("PSP_GAME/PARAM.SFO")
            val boot = iso.read("PSP_GAME/SYSDIR/EBOOT.BIN")
            if (sfo == null || boot == null) null else md5(sfo, boot)
        }

    /** A PS2 disc's MD5: the boot file's name from SYSTEM.CNF followed by that file's contents. */
    private fun ps2(file: File): String? =
        Iso9660.open(file)?.use { iso ->
            val config = iso.read("SYSTEM.CNF")?.toString(Charsets.ISO_8859_1)
            val boot =
                config?.lineSequence()?.firstOrNull { it.trimStart().startsWith("BOOT2", ignoreCase = true) }
                    ?.substringAfter('=')?.trim()
            val path = boot?.substringAfter(':')?.replace('\\', '/')?.substringBefore(';')?.trim('/', ' ')
            val exe = path?.let { iso.read(it) }
            if (path == null || exe == null) null else md5(path.substringAfterLast('/').toByteArray(), exe)
        }

    private fun md5(vararg parts: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5")
        parts.forEach { digest.update(it) }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
