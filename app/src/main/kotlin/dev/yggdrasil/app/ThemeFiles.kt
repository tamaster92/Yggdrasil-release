package dev.yggdrasil.app

import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import dev.yggdrasil.core.design.ThemeCatalogue
import dev.yggdrasil.core.design.ThemeLoader
import dev.yggdrasil.core.design.ThemePackage
import dev.yggdrasil.core.design.ThemePackager
import java.io.File

/** Where themes come from: the three built into the app, and any folders in `Yggdrasil/themes` on shared storage. */
@Suppress("TooManyFunctions")
object ThemeFiles {
    private const val MAX_FILE_BYTES = 256 * 1024L
    private const val MAX_WIDGETS = 20
    private const val MAX_PREVIEW = 512 * 1024L
    private const val FINGERPRINT_DEPTH = 3

    private const val README =
        "Put one folder per theme here, each holding a theme.json.\n" +
            "Folders starting with _ are skipped.\n\n" +
            "{\n" +
            "  \"name\": \"My theme\",\n" +
            "  \"author\": \"Me\",\n" +
            "  \"colors\": { \"accent\": \"#FF00AA\", \"ground\": \"#0B0C10\" },\n" +
            "  \"shape\": { \"cornerRadius\": 14, \"focusRingWidth\": 3 },\n" +
            "  \"motion\": { \"focusMillis\": 200, \"heroCrossfadeMillis\": 300, \"focusScale\": 1.08 }\n" +
            "}\n\n" +
            "Colours are #RRGGBB or #AARRGGBB: ground, surface, surfaceRaised, surfaceHigh,\n" +
            "text, textMuted, textSoft, accent, danger, track.\n" +
            "Anything left out uses the Yggdrasil default. A theme whose text cannot be read against its background is skipped.\n"

    private const val WIDGETS_HELP =
        "Widgets in a theme: put .json files in <theme folder>/widgets/. See _example/widgets/clock-card.json to copy.\n\n" +
            "{ \"name\": \"My card\", \"detail\": \"What it shows\", \"sizes\": [\"2x1\", \"2x2\"],\n" +
            "  \"root\": { \"type\": \"column\", \"padding\": 12, \"gap\": 4, \"background\": \"surface\", \"children\": [ ... ] } }\n\n" +
            "Items: row and column (children, gap, padding, align, justify, background, weight),\n" +
            "text (text with {data}, style, size, color,\n" +
            "maxLines), icon (name, size, color), progress (value, max, color, height), spacer (size, weight).\n" +
            "Colours: accent text textMuted textSoft danger ground surface surfaceRaised surfaceHigh track, or #RRGGBB.\n" +
            "Styles: display title heading body label. Icons: trophy note clock battery star bolt heart controller.\n" +
            "Data: time time12 date longdate battery battery.percent battery.state last.title last.system last.playtime\n" +
            "recent.1.title recent.2.title recent.3.title ra.earned ra.total ra.points ra.percent ra.title ra.game ra.progress\n" +
            "playtime.week playtime.month playtime.all playtime.week.minutes playtime.month.minutes playtime.all.minutes\n" +
            "device.cpu device.fan device.free nowplaying.title nowplaying.artist nowplaying.app\n" +
            "A progress value is a number or one of: battery.percent ra.earned ra.total ra.points ra.percent playtime.*.minutes.\n" +
            "Widgets hold no code. Mistakes are noted under Settings > Themes > Edit theme > Colours,\n" +
            "and the widget still loads where it can.\n"

    private const val EXAMPLE_THEME = "{ \"name\": \"Example\", \"author\": \"Yggdrasil\" }\n"
    private const val EXAMPLE_WIDGET =
        "{\n  \"name\": \"Clock card\",\n  \"detail\": \"Time, date and battery\",\n  \"sizes\": [\"2x1\", \"2x2\"],\n" +
            "  \"root\": {\n    \"type\": \"column\", \"padding\": 14, \"gap\": 4,\n" +
            "    \"justify\": \"center\", \"background\": \"surface\",\n" +
            "    \"children\": [\n" +
            "      { \"type\": \"text\", \"text\": \"{time}\", \"style\": \"display\", \"size\": 44, \"color\": \"accent\" },\n" +
            "      { \"type\": \"text\", \"text\": \"{longdate}\", \"style\": \"label\", \"color\": \"textMuted\" },\n" +
            "      { \"type\": \"row\", \"gap\": 8, \"align\": \"center\", \"children\": [\n" +
            "        { \"type\": \"icon\", \"name\": \"battery\", \"size\": 20 },\n" +
            "        { \"type\": \"progress\", \"value\": \"battery.percent\", \"weight\": 1 },\n" +
            "        { \"type\": \"text\", \"text\": \"{battery}\", \"style\": \"label\" }\n" +
            "      ] }\n    ]\n  }\n}\n"

    val userDir: File get() = File(Environment.getExternalStorageDirectory(), "Yggdrasil/themes")

    private fun builtIns(context: Context): List<Pair<String, String?>> =
        (context.assets.list("themes") ?: emptyArray()).sorted().map { folder ->
            folder to runCatching { context.assets.open("themes/$folder/theme.json").bufferedReader().use { it.readText() } }.getOrNull()
        }

    private fun user(): List<Pair<String, String?>> {
        val dir = userDir
        runCatching {
            dir.mkdirs()
            File(dir, "README.txt").takeIf { !it.exists() }?.writeText(README)
            File(dir, "WIDGETS.txt").takeIf { !it.exists() }?.writeText(WIDGETS_HELP)
            val example = File(dir, "_example")
            if (!example.exists()) {
                File(example, "widgets").mkdirs()
                File(example, "theme.json").writeText(EXAMPLE_THEME)
                File(example, "widgets/clock-card.json").writeText(EXAMPLE_WIDGET)
            }
        }
        return dir.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith("_") }.sortedBy { it.name }.map { folder ->
            val file = File(folder, "theme.json")
            folder.name to runCatching { file.takeIf { it.isFile && it.length() <= MAX_FILE_BYTES }?.readText() }.getOrNull()
        }
    }

    private fun readAsset(context: Context, path: String): String = context.assets.open(path).bufferedReader().use { it.readText() }

    private fun readWidgets(files: List<Pair<String, () -> String?>>): List<Pair<String, String?>> =
        files.take(MAX_WIDGETS).map { (name, read) -> name to runCatching(read).getOrNull() }

    /** Every theme's widget files, by theme id: the .json files in each folder's `widgets` folder, built-in ones first. */
    fun widgetFiles(context: Context): Map<String, List<Pair<String, String?>>> {
        val found = linkedMapOf<String, List<Pair<String, String?>>>()
        (context.assets.list("themes") ?: emptyArray()).forEach { folder ->
            val names = (context.assets.list("themes/$folder/widgets") ?: emptyArray()).filter { it.endsWith(".json") }.sorted()
            if (names.isNotEmpty()) {
                found[folder.lowercase()] =
                    readWidgets(
                        names.map { n -> n.removeSuffix(".json") to { readAsset(context, "themes/$folder/widgets/$n") } },
                    )
            }
        }
        userDir.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith("_") }.forEach { folder ->
            val files = File(folder, "widgets").listFiles().orEmpty().filter { it.isFile && it.extension == "json" }.sortedBy { it.name }
            if (files.isNotEmpty()) {
                found[folder.name.lowercase()] =
                    readWidgets(files.map { f -> f.nameWithoutExtension to { f.takeIf { it.length() <= MAX_FILE_BYTES }?.readText() } })
            }
        }
        return found
    }

    /**
     * A short fingerprint of every file in the theme folders: path, size and modified time. It changes when a file is added,
     * removed, edited or renamed, and costs one directory walk, so the watcher can compare it every couple of seconds.
     */
    fun fingerprint(dir: File = userDir): String =
        dir.walkTopDown().maxDepth(FINGERPRINT_DEPTH).filter { it.isFile }.sortedBy { it.path }
            .joinToString("|") { "${it.relativeTo(dir).path}:${it.length()}:${it.lastModified()}" }

    private val downloads: File get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    /** Ids of the themes inside the app, which a saved or imported theme must not replace by accident. */
    fun builtInIds(context: Context): Set<String> = (context.assets.list("themes") ?: emptyArray()).toSet()

    /** Writes a theme folder, returning false when storage is not writable. */
    fun write(id: String, json: String): Boolean =
        runCatching {
            val dir = File(userDir, id)
            dir.mkdirs()
            File(dir, "theme.json").writeText(json)
        }.isSuccess

    /** Files a theme can be imported from: `.yggtheme` files in Downloads and in the themes folder itself. */
    fun importable(): List<File> =
        listOf(downloads, userDir).flatMap {
                dir ->
            dir.listFiles().orEmpty().filter { it.isFile && it.extension == "yggtheme" }
        }.sortedBy { it.name }

    fun export(id: String, bytes: ByteArray): File? =
        runCatching {
            downloads.mkdirs()
            File(downloads, "$id.yggtheme").also { it.writeBytes(bytes) }
        }.getOrNull()

    /** The widget files and preview picture of theme [id]'s folder, ready to go into a package beside [themeJson]. */
    fun packageOf(context: Context, id: String, themeJson: String, name: String, author: String): ThemePackage {
        val widgets = widgetFiles(context)[id].orEmpty().mapNotNull { (file, text) -> text?.let { file to it } }
        val preview = runCatching { File(File(userDir, id), "preview.png").takeIf { it.isFile && it.length() <= MAX_PREVIEW }?.readBytes() }
        return ThemePackage(themeJson, widgets, preview.getOrNull(), name, author)
    }

    /** Writes an imported package into its own theme folder, replacing that folder's widgets and preview picture. */
    fun writePackage(id: String, pkg: ThemePackage): Boolean =
        runCatching {
            val dir = File(userDir, id)
            dir.mkdirs()
            File(dir, "theme.json").writeText(pkg.themeJson)
            val widgets = File(dir, "widgets")
            widgets.listFiles().orEmpty().filter { it.isFile && it.extension == "json" }.forEach { it.delete() }
            if (pkg.widgets.isNotEmpty()) {
                widgets.mkdirs()
                pkg.widgets.forEach { (name, text) -> File(widgets, "$name.json").writeText(text) }
            }
            val preview = File(dir, "preview.png")
            preview.delete()
            pkg.preview?.let { preview.writeBytes(it) }
            writeImages(id, pkg.images)
            writeSounds(id, pkg.sounds)
        }.isSuccess

    /** Replaces the sounds in theme [id]'s sounds folder with [sounds]. */
    fun writeSounds(id: String, sounds: List<Pair<String, ByteArray>>): Boolean =
        runCatching {
            val dir = File(File(userDir, id), "sounds")
            dir.listFiles().orEmpty().filter { it.isFile }.forEach { it.delete() }
            if (sounds.isNotEmpty()) {
                dir.mkdirs()
                sounds.forEach { (name, bytes) -> File(dir, name).writeBytes(bytes) }
            }
        }.isSuccess

    /** Replaces the pictures in theme [id]'s images folder with [images]. */
    fun writeImages(id: String, images: List<Pair<String, ByteArray>>): Boolean =
        runCatching {
            val dir = File(File(userDir, id), "images")
            dir.listFiles().orEmpty().filter { it.isFile }.forEach { it.delete() }
            if (images.isNotEmpty()) {
                dir.mkdirs()
                images.forEach { (name, bytes) -> File(dir, name).writeBytes(bytes) }
            }
        }.isSuccess

    /** A temporary copy of the package that another app may read through the share sheet. */
    fun shareFile(context: Context, id: String, bytes: ByteArray): Uri? =
        runCatching {
            val dir = File(context.cacheDir, "themes")
            dir.mkdirs()
            val file = File(dir, "$id.yggtheme")
            file.writeBytes(bytes)
            FileProvider.getUriForFile(context, "${context.packageName}.roms", file)
        }.getOrNull()

    fun readBytes(file: File): ByteArray? =
        runCatching { file.takeIf { it.length() <= ThemePackager.MAX_PACKAGE_BYTES }?.readBytes() }.getOrNull()

    /** Copies every theme folder to a dated folder under Yggdrasil/Backups, returning how many were copied. */
    fun backup(stamp: String): Int =
        runCatching {
            val folders = userDir.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith("_") }
            val target = File(userDir.parentFile, "Backups/themes-$stamp")
            folders.forEach { it.copyRecursively(File(target, it.name), overwrite = true) }
            folders.size
        }.getOrDefault(-1)

    /** Just the built-in themes: fast enough to read at start-up, so the first frame already has its theme. */
    fun loadBuiltIns(context: Context): ThemeCatalogue = ThemeLoader.load(builtIns(context), emptyList(), widgetFiles(context))

    fun load(context: Context): ThemeCatalogue = ThemeLoader.load(builtIns(context), user(), widgetFiles(context))
}
