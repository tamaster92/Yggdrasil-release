package dev.yggdrasil.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Where theme pictures live and how they are read. Pictures picked in the editor are kept, shrunk, in the app's own storage under a
 * name starting "app:"; a theme folder's pictures sit in its `images` folder. Nothing here throws: a missing or unreadable picture
 * is simply no picture.
 */
class ThemeImageFiles(private val context: Context) {
    private val appDir get() = File(context.filesDir, "theme-images")

    /** The file for a picture name from a theme ("app:" names live in app storage), or null when there is no such file. */
    fun fileFor(name: String, themeId: String): File? {
        if (name.isEmpty()) return null
        val file =
            if (name.startsWith(APP)) {
                File(appDir, name.removePrefix(APP).substringAfterLast('/'))
            } else {
                folderOf(themeId)?.let { File(File(it, "images"), name.substringAfterLast('/')) }
            }
        return file?.takeIf { it.isFile }
    }

    fun bytesOf(name: String, themeId: String): ByteArray? =
        fileFor(name, themeId)?.let { f -> runCatching { f.takeIf { it.length() <= MAX_BYTES }?.readBytes() }.getOrNull() }

    /** Shrinks the picture at [uri] to a JPEG that fits in a theme package and keeps it, returning its "app:" name. */
    fun import(uri: Uri, kind: String): String? {
        val raw =
            runCatching { context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MAX_SOURCE + 1) } }.getOrNull()
                ?.takeIf { it.isNotEmpty() && it.size <= MAX_SOURCE } ?: return null
        val jpeg = decode(raw, LONGEST_SIDE, LONGEST_SIDE)?.let { compress(it) } ?: return null
        val name = "$kind-${System.currentTimeMillis()}.jpg"
        val ok =
            runCatching {
                appDir.mkdirs()
                appDir.listFiles().orEmpty().filter { it.name.startsWith("$kind-") }.forEach { it.delete() }
                File(appDir, name).writeBytes(jpeg)
            }.isSuccess
        return if (ok) APP + name else null
    }

    /** The picture in [file], sized for a [width] by [height] screen and softened by [blur] (0 to 20), or null. */
    fun load(file: File, width: Int, height: Int, blur: Int): ImageBitmap? {
        val raw = runCatching { file.takeIf { it.length() <= MAX_SOURCE }?.readBytes() }.getOrNull() ?: return null
        val bitmap = decode(raw, width, height) ?: return null
        // Drawing a small copy back up smoothly is a cheap blur: the more blur, the smaller the copy.
        val factor = 1f + blur.coerceAtLeast(0) / 2f
        val w = maxOf(MIN_SIDE, (bitmap.width / factor).toInt())
        val h = maxOf(MIN_SIDE, (bitmap.height / factor).toInt())
        return (if (blur <= 0) bitmap else Bitmap.createScaledBitmap(bitmap, w, h, true)).asImageBitmap()
    }

    private fun decode(raw: ByteArray, width: Int, height: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= width && bounds.outHeight / (sample * 2) >= height) sample *= 2
        val full =
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                null
            } else {
                BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        val longest = maxOf(full?.width ?: 0, full?.height ?: 0)
        return if (full == null || longest <= LONGEST_SIDE) {
            full
        } else {
            val scale = LONGEST_SIDE.toFloat() / longest
            Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true)
        }
    }

    private fun compress(bitmap: Bitmap): ByteArray? {
        for (quality in QUALITIES) {
            val out = ByteArrayOutputStream()
            if (bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out) && out.size() <= MAX_BYTES) return out.toByteArray()
        }
        return null
    }

    companion object {
        /** The folder of the user theme with id [themeId] (its folder name in lower case), or null for a built-in theme. */
        fun folderOf(themeId: String): File? =
            ThemeFiles.userDir.listFiles().orEmpty().firstOrNull { it.isDirectory && it.name.lowercase() == themeId }

        const val APP = "app:"
        private const val MAX_BYTES = 2 * 1024 * 1024
        private const val MAX_SOURCE = 24 * 1024 * 1024
        private const val LONGEST_SIDE = 2048
        private const val MIN_SIDE = 8
        private val QUALITIES = intArrayOf(88, 75, 60, 45)
    }
}
