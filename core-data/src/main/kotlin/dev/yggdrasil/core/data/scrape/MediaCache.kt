package dev.yggdrasil.core.data.scrape

import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException

/** Fetches one link into a file. Returns false if it could not. */
fun interface Downloader {
    fun download(url: String, dest: File): Boolean
}

enum class MediaKind(val fileName: String) {
    Cover("cover.img"),
    Hero("hero.img"),
    Logo("logo.img"),
    Screenshot("screenshot.img"),
    Video("video.mp4"),
    Manual("manual.pdf"),
}

/** Downloaded art on disk, one folder per game. Nothing here is bundled; it is all fetched for the owner's own library. */
@Suppress("TooManyFunctions")
class MediaCache(private val root: File, private val downloader: Downloader) {
    private val systemArtVersion = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Changes every time platform art finishes downloading, so screens showing it can redraw. */
    val systemArtChanges: kotlinx.coroutines.flow.StateFlow<Int> = systemArtVersion

    fun systemArtChanged() = systemArtVersion.update { it + 1 }

    /** The folder key a platform's art is kept under. */
    fun systemKey(systemId: String) = "platform-$systemId"

    /** The folder key a Home folder's art is kept under. */
    fun folderKey(folderId: String) = "folder-$folderId"

    fun file(gameId: String, kind: MediaKind) = File(File(root, gameId), kind.fileName)

    /** The file if it has been downloaded, otherwise null. */
    fun existing(gameId: String, kind: MediaKind): String? = file(gameId, kind).takeIf { it.isFile && it.length() > 0 }?.path

    /** The link a file was downloaded from, kept so Choose art can mark it as the current one. Null if unknown. */
    fun source(gameId: String, kind: MediaKind): String? =
        File(File(root, gameId), kind.fileName + ".src").takeIf { it.isFile }?.readText()?.ifBlank { null }

    fun setSource(gameId: String, kind: MediaKind, url: String) {
        val marker = File(File(root, gameId), kind.fileName + ".src")
        marker.parentFile?.mkdirs()
        marker.writeText(url)
    }

    /** Remembers that the provider has nothing of this kind for the game, so it is not asked again. */
    fun markMissing(gameId: String, kind: MediaKind) {
        val marker = missingMarker(gameId, kind)
        marker.parentFile?.mkdirs()
        marker.writeText("")
    }

    fun isMissing(gameId: String, kind: MediaKind) = missingMarker(gameId, kind).isFile

    private fun missingMarker(gameId: String, kind: MediaKind) = File(File(root, gameId), kind.fileName + ".none")

    fun fetch(gameId: String, kind: MediaKind, url: String): Boolean {
        val dest = file(gameId, kind)
        dest.parentFile?.mkdirs()
        val temp = File(dest.path + ".part")
        val ok = (if (url.startsWith(LOCAL_PREFIX)) copyLocal(url, temp) else downloader.download(url, temp)) && temp.length() > 0
        return if (ok && temp.renameTo(dest)) true else false.also { temp.delete() }
    }

    /** Copies a picture the owner picked from storage ("file:///path") instead of downloading it. False if it cannot be read. */
    private fun copyLocal(url: String, to: File): Boolean =
        try {
            File(url.removePrefix(LOCAL_PREFIX)).copyTo(to, overwrite = true)
            true
        } catch (_: java.io.IOException) {
            false
        }

    /** Removes one game's downloaded files, for example before a corrected match is downloaded. */
    fun clearGame(gameId: String) {
        File(root, gameId).deleteRecursively()
    }

    fun sizeBytes(): Long = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Deletes every downloaded file. Returns the bytes freed. */
    fun clear(): Long {
        val before = sizeBytes()
        try {
            root.deleteRecursively()
        } catch (_: IOException) {
            // A file that cannot be deleted is left for the next clear.
        }
        return before - sizeBytes()
    }
}

/** What a link starts with when the picture is a file the owner picked, not a web address. */
const val LOCAL_PREFIX = "file://"
