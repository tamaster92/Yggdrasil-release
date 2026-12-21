package dev.yggdrasil.core.data.scan

import dev.yggdrasil.core.model.GameSystem
import org.json.JSONObject

/** One platform file from `profiles/systems`: how to recognise its folder and files, and how it looks on the home grid. */
data class SystemDef(
    val id: String,
    val name: String,
    val maker: String,
    val year: Int,
    val extensions: Set<String>,
    val folderAliases: Set<String>,
    val defaultEmulator: String,
    val tileBg: Long,
    val tileFg: Long,
    val iconPath: String,
    /** ScreenScraper's number for this platform, 0 if unknown. */
    val screenscraperId: Int = 0,
    /**
     * Game files carry a 16-digit title id in [brackets] (Nintendo Switch): a file is listed only if it is a base game (id ends in 000),
     * and not when a `.nutshell` entry names the same id.
     */
    val titleIds: Boolean = false,
    /** Games use both screens (3DS, DS), so there is no free screen to show the in-game panel on. */
    val dualScreen: Boolean = false,
) {
    fun toSystem(gameCount: Int, hours: Int) = GameSystem(id, name, maker, year, gameCount, hours, tileBg, tileFg, iconPath)

    companion object {
        fun parse(json: String): SystemDef {
            val o = JSONObject(json)

            fun strings(key: String) = o.getJSONArray(key).let { a -> (0 until a.length()).map { a.getString(it).lowercase() }.toSet() }
            return SystemDef(
                id = o.getString("id"),
                name = o.getString("name"),
                maker = o.optString("maker"),
                year = o.optInt("year"),
                extensions = strings("extensions"),
                folderAliases = strings("folderAliases").map(::normalise).toSet() + normalise(o.getString("id")),
                defaultEmulator = o.optString("defaultEmulator"),
                tileBg = colour(o.getString("tileBg")),
                tileFg = colour(o.getString("tileFg")),
                iconPath = o.optString("iconPath"),
                screenscraperId = o.optInt("screenscraperId"),
                titleIds = o.optBoolean("titleIds"),
                dualScreen = o.optBoolean("dualScreen"),
            )
        }

        private fun colour(hex: String) = OPAQUE or hex.removePrefix("#").toLong(HEX_RADIX)

        private const val HEX_RADIX = 16
        private const val OPAQUE = 0xFF000000L

        /** Folder names compare without case, spaces or punctuation, so "Game Cube", "game-cube" and "GAMECUBE" all match. */
        fun normalise(name: String) = name.lowercase().filter { it.isLetterOrDigit() }
    }
}
