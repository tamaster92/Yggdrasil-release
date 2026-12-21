package dev.yggdrasil.app

import android.content.Context
import android.net.Uri
import dev.yggdrasil.core.design.ThemeSounds
import dev.yggdrasil.core.model.ThemeSettings
import java.io.File

/**
 * Where theme sounds live and how they are found. A sound picked in the editor is kept in the app's own storage under a name starting
 * "app:"; a theme folder's sounds sit in its `sounds` folder as `focus.wav`, `music.ogg` and so on. Nothing here throws.
 */
class ThemeSoundFiles(private val context: Context) {
    private val appDir get() = File(context.filesDir, "theme-sounds")

    /** The file that supplies [name] (an interface sound's name or "music") now, or null to use the built-in sound. */
    fun fileFor(name: String, themeId: String, settings: ThemeSettings): File? {
        val chosen = settings.sounds[name]
        if (chosen != null && chosen.startsWith(ThemeImageFiles.APP)) {
            File(appDir, chosen.removePrefix(ThemeImageFiles.APP).substringAfterLast('/')).takeIf { it.isFile }?.let { return it }
        }
        return themeFile(name, themeId)
    }

    /** The file the theme's own folder holds for [name], ignoring the editor's choices. */
    fun themeFile(name: String, themeId: String): File? {
        val dir = ThemeImageFiles.folderOf(themeId)?.let { File(it, "sounds") } ?: return null
        return dir.listFiles().orEmpty().firstOrNull { it.isFile && ThemeSounds.baseOf(it.name) == name && ThemeSounds.valid(it.name) }
    }

    /** The names of the sounds the theme's own folder supplies. */
    fun themeSupplies(themeId: String): Set<String> = ThemeSounds.names.filter { themeFile(it, themeId) != null }.toSet()

    /** Keeps the audio at [uri] as the replacement for [name], returning its "app:" name or a message starting "!" saying why not. */
    fun import(uri: Uri, name: String): String {
        val limit = if (name == ThemeSounds.MUSIC) ThemeSounds.MAX_MUSIC_BYTES else ThemeSounds.MAX_SOUND_BYTES
        val bytes =
            runCatching { context.contentResolver.openInputStream(uri)?.use { it.readNBytes(limit + 1) } }.getOrNull()
                ?: return "!Could not read that file"
        val type = ThemeSounds.typeOf(bytes)
        val allowed = if (name == ThemeSounds.MUSIC) setOf("ogg", "mp3") else setOf("wav", "ogg")
        val problem =
            when {
                bytes.size > limit -> "That file is too big (limit ${limit / KB} KB)"
                type == null || type !in allowed -> "Use a ${allowed.joinToString(" or ") { it.uppercase() }} file"
                else -> null
            }
        if (problem != null) return "!$problem"
        val file = "$name-${System.currentTimeMillis()}.$type"
        val ok =
            runCatching {
                appDir.mkdirs()
                appDir.listFiles().orEmpty().filter { it.name.startsWith("$name-") }.forEach { it.delete() }
                File(appDir, file).writeBytes(bytes)
            }.isSuccess
        return if (ok) ThemeImageFiles.APP + file else "!Could not keep that file"
    }

    fun bytesOf(file: File): ByteArray? =
        runCatching { file.takeIf { it.length() <= ThemeSounds.MAX_MUSIC_BYTES }?.readBytes() }.getOrNull()

    private companion object {
        const val KB = 1024
    }
}
