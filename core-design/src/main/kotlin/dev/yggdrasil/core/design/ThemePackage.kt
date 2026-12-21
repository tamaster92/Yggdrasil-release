package dev.yggdrasil.core.design

import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** What a `.yggtheme` file holds: the theme, its widgets and an optional preview picture. */
class ThemePackage(
    val themeJson: String,
    /** (file name without .json, contents) */
    val widgets: List<Pair<String, String>> = emptyList(),
    val preview: ByteArray? = null,
    val name: String = "",
    val author: String = "",
    /** (file name, picture bytes): up to [ThemePackager.MAX_IMAGES] PNG or JPEG files for the theme's images folder. */
    val images: List<Pair<String, ByteArray>> = emptyList(),
    /** (file name, audio bytes): interface sounds and one music track for the theme's sounds folder, see [ThemeSounds]. */
    val sounds: List<Pair<String, ByteArray>> = emptyList(),
)

sealed interface PackageRead {
    /** [legacy] is true for an old file that is only the theme's JSON, not a package. */
    class Ok(val pkg: ThemePackage, val legacy: Boolean) : PackageRead

    data class Bad(val reason: String) : PackageRead
}

/**
 * Reads and writes `.yggtheme` packages: a zip holding `manifest.json`, `theme.json`, `widgets/<name>.json`, an optional `preview.png`,
 * up to three pictures in `images` and the interface sounds and one music track in `sounds`.
 * A package is data only. Anything else in the zip, a path that is not one of those, or a file past its size limit, refuses the whole
 * package, so opening someone else's theme can never write outside its own folder or unpack something huge. It never throws.
 */
@Suppress("TooManyFunctions")
object ThemePackager {
    const val FORMAT = 1
    const val MAX_PACKAGE_BYTES = 16 * 1024 * 1024
    const val MAX_WIDGETS = 20
    const val MAX_IMAGES = 3
    const val MAX_IMAGE_BYTES = 2 * 1024 * 1024
    private const val MAX_ENTRIES = 60
    private const val MAX_TEXT_BYTES = 256 * 1024
    private const val MAX_PREVIEW_BYTES = 512 * 1024
    private const val MAX_TOTAL_BYTES = 15 * 1024 * 1024
    private const val MAX_WIDGET_NAME = 60
    private const val BUFFER = 8192
    private const val THEME = "theme.json"
    private const val MANIFEST = "manifest.json"
    private const val PREVIEW = "preview.png"
    private const val WIDGETS = "widgets/"
    private const val IMAGES = "images/"
    private const val SOUNDS = "sounds/"
    private val widgetName = Regex("""[A-Za-z0-9._ -]{1,$MAX_WIDGET_NAME}""")
    private val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
    private val jpegMagic = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())

    fun pack(pkg: ThemePackage): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            val manifest = JSONObject().put("format", FORMAT).put("app", "yggdrasil").put("name", pkg.name).put("author", pkg.author)
            put(MANIFEST, manifest.toString(2).toByteArray())
            put(THEME, pkg.themeJson.toByteArray())
            pkg.widgets.take(MAX_WIDGETS).forEach { (name, text) -> put(WIDGETS + safeName(name) + ".json", text.toByteArray()) }
            pkg.preview?.takeIf { isPng(it) && it.size <= MAX_PREVIEW_BYTES }?.let { put(PREVIEW, it) }
            pkg.images.filter { (name, data) -> ThemeImages.valid(name) && isPicture(data) && data.size <= MAX_IMAGE_BYTES }
                .take(MAX_IMAGES).forEach { (name, data) -> put(IMAGES + name, data) }
            pkg.sounds.filter {
                    (name, data) ->
                ThemeSounds.valid(name) && ThemeSounds.matches(name, data) && data.size <= ThemeSounds.limitFor(name)
            }
                .distinctBy { it.first.lowercase() }.forEach { (name, data) -> put(SOUNDS + name.lowercase(), data) }
        }
        return out.toByteArray()
    }

    fun read(bytes: ByteArray): PackageRead =
        when {
            bytes.isEmpty() -> PackageRead.Bad("the file is empty")
            bytes.size > MAX_PACKAGE_BYTES -> PackageRead.Bad("the file is too big to be a theme")
            bytes[0] == 'P'.code.toByte() && bytes.size > 1 && bytes[1] == 'K'.code.toByte() -> readZip(bytes)
            bytes.decodeToString().trimStart().startsWith("{") -> PackageRead.Ok(ThemePackage(bytes.decodeToString()), legacy = true)
            else -> PackageRead.Bad("this is not a Yggdrasil theme file")
        }

    private class Refused(val reason: String) : Exception(reason)

    private fun refuse(reason: String): Nothing = throw Refused(reason)

    private fun readZip(bytes: ByteArray): PackageRead =
        try {
            assemble(unzip(bytes))
        } catch (e: Refused) {
            PackageRead.Bad(e.reason)
        } catch (e: java.io.IOException) {
            PackageRead.Bad("the zip could not be read (${e.message.orEmpty().take(MAX_WIDGET_NAME)})")
        }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val files = linkedMapOf<String, ByteArray>()
        var total = 0
        ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.filter { !it.isDirectory }.forEach { entry ->
                val name = entry.name
                val limit = limitFor(name) ?: refuse("it holds a file a theme may not have ($name)")
                if (name in files) refuse("it holds $name twice")
                if (files.size >= MAX_ENTRIES) refuse("it holds too many files")
                val data = readBounded(zip, limit) ?: refuse("$name is too big")
                total += data.size
                if (total > MAX_TOTAL_BYTES) refuse("it is too big once unpacked")
                files[name] = data
            }
        }
        return files
    }

    private fun assemble(files: Map<String, ByteArray>): PackageRead {
        val theme = files[THEME] ?: refuse("it has no theme.json")
        val manifest =
            files[MANIFEST]?.let { raw ->
                try {
                    JSONObject(raw.decodeToString())
                } catch (e: JSONException) {
                    refuse("manifest.json is not valid JSON (${e.message?.lineSequence()?.first().orEmpty()})")
                }
            }
        val format = manifest?.optInt("format", FORMAT) ?: FORMAT
        if (format > FORMAT) refuse("it was made by a newer Yggdrasil (theme format $format)")
        val widgets =
            files.filterKeys { it.startsWith(WIDGETS) }.entries.sortedBy { it.key }
                .map { (key, data) -> key.removePrefix(WIDGETS).removeSuffix(".json") to data.decodeToString() }
        if (widgets.size > MAX_WIDGETS) refuse("it holds more than $MAX_WIDGETS widgets")
        val preview = files[PREVIEW]?.takeIf { isPng(it) }
        val images =
            files.filterKeys { it.startsWith(IMAGES) }.entries.sortedBy { it.key }.map {
                    (key, data) ->
                key.removePrefix(IMAGES) to data
            }
        if (images.size > MAX_IMAGES) refuse("it holds more than $MAX_IMAGES pictures")
        images.firstOrNull { !isPicture(it.second) }?.let { refuse("${it.first} is not a PNG or JPEG picture") }
        val sounds =
            files.filterKeys { it.startsWith(SOUNDS) }.entries.sortedBy { it.key }.map {
                    (key, data) ->
                key.removePrefix(SOUNDS) to data
            }
        sounds.firstOrNull { !ThemeSounds.matches(it.first, it.second) }?.let { refuse("${it.first} is not the audio its name says") }
        val pkg =
            ThemePackage(
                theme.decodeToString(),
                widgets,
                preview,
                manifest?.optString("name").orEmpty().trim(),
                manifest?.optString("author").orEmpty().trim(),
                images,
                sounds,
            )
        return PackageRead.Ok(pkg, legacy = false)
    }

    private fun limitFor(name: String): Int? =
        when {
            name == THEME || name == MANIFEST -> MAX_TEXT_BYTES
            name == PREVIEW -> MAX_PREVIEW_BYTES
            name.startsWith(IMAGES) && ThemeImages.valid(name.removePrefix(IMAGES)) -> MAX_IMAGE_BYTES
            name.startsWith(SOUNDS) && ThemeSounds.valid(name.removePrefix(SOUNDS)) -> ThemeSounds.limitFor(name.removePrefix(SOUNDS))
            name.startsWith(WIDGETS) && name.endsWith(".json") && widgetName.matches(name.removePrefix(WIDGETS).removeSuffix(".json")) ->
                MAX_TEXT_BYTES
            else -> null
        }

    /** Reads up to [limit] bytes, or returns null as soon as the stream holds more. */
    private fun readBounded(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (out.size() + n > limit) return null
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun isPng(bytes: ByteArray): Boolean = bytes.size > pngMagic.size && pngMagic.indices.all { bytes[it] == pngMagic[it] }

    private fun isPicture(bytes: ByteArray): Boolean =
        isPng(bytes) || (bytes.size > jpegMagic.size && jpegMagic.indices.all { bytes[it] == jpegMagic[it] })

    private fun safeName(name: String): String = name.replace(Regex("[^A-Za-z0-9._ -]"), "-").take(MAX_WIDGET_NAME).ifEmpty { "widget" }
}
