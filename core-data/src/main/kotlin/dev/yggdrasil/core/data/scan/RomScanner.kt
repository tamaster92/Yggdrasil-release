package dev.yggdrasil.core.data.scan

import java.io.File

data class ScannedGame(
    val id: String,
    val systemId: String,
    val title: String,
    val path: String,
    val sizeBytes: Long,
    val modified: Long,
)

data class ScanReport(
    val games: List<ScannedGame>,
    /** Folders under the root that matched no system. */
    val unmatchedFolders: List<String>,
    /** Files under a matched folder with an extension the system does not use. */
    val skippedFiles: Int,
)

/** Walks a ROM root: each top-level folder is matched to a system by name, then its files are kept by extension. */
class RomScanner(private val defs: List<SystemDef>) {
    /** With [onlySystem] set, only that system's folders are read and nothing else is reported. */
    fun scan(root: File, onFolder: (String) -> Unit = {}, onlySystem: String? = null): ScanReport {
        val games = mutableListOf<ScannedGame>()
        val unmatched = mutableListOf<String>()
        var skipped = 0
        val folders = root.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }.orEmpty().sortedBy { it.name.lowercase() }
        for (folder in folders.filter { onlySystem == null || match(it.name)?.id == onlySystem }) {
            val def = match(folder.name)
            onFolder(folder.name)
            if (def == null) {
                unmatched += folder.name
                continue
            }
            val files = folder.walkTopDown().maxDepth(MAX_DEPTH).filter { it.isFile && !it.name.startsWith(".") }.toList()
            val kept = keptFiles(def, files)
            kept.forEach { games += scanned(def, folder, it) }
            skipped += files.size - kept.size
        }
        return ScanReport(games, unmatched, skipped)
    }

    private fun scanned(def: SystemDef, folder: File, file: File) =
        ScannedGame(
            gameId(def.id, folder, file),
            def.id,
            cleanTitle(file.nameWithoutExtension),
            file.path,
            file.length(),
            file.lastModified(),
        )

    /** The games among [files]: [def]'s extensions, less a playlist's discs and, for a title-id system, updates and add-ons. */
    private fun keptFiles(def: SystemDef, files: List<File>): List<File> {
        val discs = if ("m3u" in def.extensions) playlistDiscs(files) else emptySet()
        val entries = files.filter { it.extension.equals("nutshell", true) }
        val entryIds = if (def.titleIds) entries.mapNotNull { titleId(it.name) }.toSet() else emptySet()
        return files.filter {
            it.canonicalPath !in discs && it.extension.lowercase() in def.extensions && (!def.titleIds || listed(it, entryIds))
        }
    }

    /** The files named by the .m3u playlists among [files], so a multi-disc game shows once, as its playlist. */
    private fun playlistDiscs(files: List<File>): Set<String> =
        files
            .filter { it.extension.equals("m3u", ignoreCase = true) }
            .flatMap { list ->
                runCatching { list.readLines() }.getOrDefault(emptyList())
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .mapNotNull { runCatching { File(list.parentFile, it).canonicalPath }.getOrNull() }
            }.toSet()

    /**
     * For a title-id system: false for an update or add-on (id not ending in 000, or no id and a name that says so), and for a game a
     * `.nutshell` entry in [entryIds] already stands for. A `.nutshell` entry itself is always listed.
     */
    private fun listed(file: File, entryIds: Set<String>): Boolean {
        if (file.extension.equals("nutshell", true)) return true
        val id = titleId(file.name)
        return if (id != null) id.endsWith("000") && id !in entryIds else !ADD_ON.containsMatchIn(file.nameWithoutExtension)
    }

    fun match(folderName: String): SystemDef? {
        val key = SystemDef.normalise(folderName)
        return defs.firstOrNull { key in it.folderAliases }
    }

    companion object {
        private const val MAX_DEPTH = 3
        private val TITLE_ID = Regex("""\[([0-9A-Fa-f]{16})]""")
        private val ADD_ON = Regex("""\b(update|dlc|patch)\b""", RegexOption.IGNORE_CASE)

        /** The last 16-digit hex id in [brackets] in a file name, upper case, or null. */
        fun titleId(name: String): String? = TITLE_ID.findAll(name).lastOrNull()?.groupValues?.get(1)?.uppercase()

        /** Stable across rescans: the system plus the path below its folder, so favourites and playtime stay attached. */
        fun gameId(systemId: String, folder: File, file: File): String {
            val relative = file.relativeTo(folder).path.replace('\\', '/').lowercase()
            return "g-%08x".format(("$systemId/$relative").hashCode())
        }

        /** "Fire Emblem_ Path of Radiance (USA) [!]" becomes "Fire Emblem: Path of Radiance". */
        fun cleanTitle(raw: String): String {
            val noTags = raw.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "")
            val colon = noTags.replace(Regex("""_\s"""), ": ").replace('_', ' ')
            return colon.replace(Regex("""\s+"""), " ").trim().ifEmpty { raw.trim() }
        }
    }
}
