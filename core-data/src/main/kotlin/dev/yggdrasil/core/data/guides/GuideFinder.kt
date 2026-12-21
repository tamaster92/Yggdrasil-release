package dev.yggdrasil.core.data.guides

import java.io.File

enum class GuideKind { Pdf, Image, Text }

/** A guide the person put on the device: a PDF, a picture or a text note. */
data class GuideFile(val path: String, val title: String, val kind: GuideKind)

/**
 * Finds the guides for a game in the guides folder. Files for one game go in a folder named after it, or are named after it
 * (`Burnout Dominator - walkthrough.pdf`); anything in the `_all` folder shows for every game.
 */
object GuideFinder {
    const val ROOT = "/sdcard/Yggdrasil/guides"
    private const val SHARED = "_all"
    private const val DEPTH = 2
    private val pdf = setOf("pdf")
    private val image = setOf("png", "jpg", "jpeg", "webp")
    private val text = setOf("txt", "md")

    fun find(root: File, gameTitle: String): List<GuideFile> {
        if (!root.isDirectory) return emptyList()
        val key = key(gameTitle)
        if (key.isEmpty()) return emptyList()
        val entries = root.listFiles().orEmpty()
        val folders = entries.filter { it.isDirectory && (key(it.name) == key || it.name == SHARED) }
        val loose = entries.filter { it.isFile && key(it.nameWithoutExtension).startsWith(key) }
        return (folders.flatMap { files(it, DEPTH) } + loose).mapNotNull(::guide).sortedBy { it.title.lowercase() }
    }

    private fun files(dir: File, depth: Int): List<File> =
        dir.listFiles().orEmpty().flatMap { if (it.isDirectory && depth > 1) files(it, depth - 1) else listOf(it) }

    private fun guide(file: File): GuideFile? {
        val kind =
            when (file.extension.lowercase()) {
                in pdf -> GuideKind.Pdf
                in image -> GuideKind.Image
                in text -> GuideKind.Text
                else -> return null
            }
        return GuideFile(file.path, file.nameWithoutExtension, kind).takeIf { file.isFile && file.length() > 0 }
    }

    /** Lowercase letters and digits only, so "Burnout: Dominator" and "burnout dominator" match. */
    fun key(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }
}
