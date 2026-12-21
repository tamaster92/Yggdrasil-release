package dev.yggdrasil.core.data.emulator

import dev.yggdrasil.core.data.scan.SystemDef
import java.net.URLEncoder

/**
 * Builds the Storage Access Framework link that emulators with their own ROM library (WatermelonDS) match games against: a document
 * inside a tree, where the tree is the system's ROM folder the owner added in the emulator. Returns null when the path is not on
 * shared storage or no folder on it is named for the system.
 */
object DocumentUris {
    private const val AUTHORITY = "com.android.externalstorage.documents"
    private const val VOLUME = 2
    private const val RELATIVE = 3
    private val EMULATED = Regex("^(/(?:storage/emulated/0|sdcard|storage/self/primary))/(.+)$")
    private val REMOVABLE = Regex("^(/storage/([A-Za-z0-9]{4}-[A-Za-z0-9]{4}))/(.+)$")

    /**
     * [diskName] gives the name a folder has on disk, given its parent folder's path and the name as Yggdrasil holds it. Android matches
     * document links to the emulator's saved folder access letter for letter, and the disk can spell a folder (Roms) differently from the
     * ROM root the owner typed (ROMs), so the folders down to the system's are looked up by [onDisk]. The default keeps names as given.
     */
    fun treeDocument(
        gamePath: String,
        folderAliases: Set<String>,
        diskName: (parent: String, name: String) -> String = { _, name -> name },
    ): String? {
        val (base, volume, relative) =
            EMULATED.find(gamePath)?.let { Triple(it.groupValues[1], "primary", it.groupValues[2]) }
                ?: REMOVABLE.find(gamePath)?.let { Triple(it.groupValues[1], it.groupValues[VOLUME], it.groupValues[RELATIVE]) }
                ?: return null
        val parts = relative.split('/')
        val folder = parts.dropLast(1).indexOfFirst { SystemDef.normalise(it) in folderAliases }
        if (folder < 0) return null
        var dir = base
        val named = parts.take(folder + 1).map { name -> diskName(dir, name).also { dir = "$dir/$it" } }
        val tree = named.joinToString("/")
        val document = (named + parts.drop(folder + 1)).joinToString("/")
        return "content://$AUTHORITY/tree/${encode("$volume:$tree")}/document/${encode("$volume:$document")}"
    }

    /** The name of the entry of [parent] that matches [name] ignoring case, preferring an exact match; [name] if none is found. */
    fun onDisk(parent: String, name: String): String {
        val names = java.io.File(parent).list() ?: return name
        return if (name in names) name else names.firstOrNull { it.equals(name, ignoreCase = true) } ?: name
    }

    private fun encode(id: String) = URLEncoder.encode(id, "UTF-8").replace("+", "%20")
}
