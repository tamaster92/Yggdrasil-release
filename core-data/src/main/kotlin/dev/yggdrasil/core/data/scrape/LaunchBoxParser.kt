package dev.yggdrasil.core.data.scrape

import java.io.Reader

/** One game row from the LaunchBox database. */
data class LbGame(
    val id: Long,
    val name: String,
    val platform: String,
    val year: Int,
    val overview: String,
    val genres: String,
    val developer: String,
    val publisher: String,
)

/** What the importer is given while it reads the file. */
interface LaunchBoxSink {
    fun game(game: LbGame)

    fun alternateName(gameId: Long, name: String)

    fun image(gameId: Long, kind: Int, file: String, region: String)
}

/** The picture kinds kept from the LaunchBox image list, as small numbers to store. */
object LbImageKind {
    const val BOX_FRONT = 1
    const val BOX_FRONT_RECONSTRUCTED = 2
    const val BACKGROUND = 3
    const val LOGO = 4
    const val SCREENSHOT = 5
    const val BANNER = 6

    private val byName =
        mapOf(
            "Box - Front" to BOX_FRONT,
            "Box - Front - Reconstructed" to BOX_FRONT_RECONSTRUCTED,
            "Fanart - Background" to BACKGROUND,
            "Clear Logo" to LOGO,
            "Screenshot - Gameplay" to SCREENSHOT,
            "Banner" to BANNER,
        )

    fun of(type: String): Int = byName[type] ?: 0
}

/**
 * Reads LaunchBox's Metadata.xml (about 500 MB) one element at a time without loading it. The file is flat: Game, GameAlternateName and
 * GameImage elements under the root, each with simple text children. Only games on a wanted platform are kept, and only the names and
 * pictures that belong to them.
 */
object LaunchBoxParser {
    fun parse(reader: Reader, sink: LaunchBoxSink, wantPlatform: (String) -> Boolean) {
        val walk = Walk(sink, wantPlatform)
        val input = reader.buffered(BUFFER)
        var c = input.read()
        while (c >= 0) {
            if (c == '<'.code) {
                val tag = StringBuilder()
                c = input.read()
                while (c >= 0 && c != '>'.code) {
                    tag.append(c.toChar())
                    c = input.read()
                }
                walk.tag(tag.toString())
            } else {
                walk.text(c.toChar())
            }
            c = input.read()
        }
    }

    /** Where the reader is in the file: how deep, which element, and what has been collected for it so far. */
    private class Walk(private val sink: LaunchBoxSink, private val wantPlatform: (String) -> Boolean) {
        private val kept = HashSet<Long>()
        private val fields = HashMap<String, String>()
        private val text = StringBuilder()
        private var top = ""
        private var child = ""
        private var depth = 0

        fun text(c: Char) {
            if (depth == CHILD) text.append(c)
        }

        fun tag(t: String) {
            when {
                t.startsWith("?") || t.startsWith("!") || t.endsWith("/") -> Unit
                t.startsWith("/") -> end()
                else -> start(t.substringBefore(' '))
            }
        }

        private fun start(name: String) {
            depth++
            if (depth == TOP) {
                top = name
                fields.clear()
            } else if (depth == CHILD) {
                child = name
                text.setLength(0)
            }
        }

        private fun end() {
            if (depth == CHILD) fields[child] = decode(text.toString())
            if (depth == TOP) dispatch(top, fields, kept, sink, wantPlatform)
            depth--
        }
    }

    private fun dispatch(
        top: String,
        f: Map<String, String>,
        kept: MutableSet<Long>,
        sink: LaunchBoxSink,
        wantPlatform: (String) -> Boolean,
    ) {
        val id = f["DatabaseID"]?.trim()?.toLongOrNull() ?: return
        when (top) {
            "Game" -> {
                val platform = f["Platform"].orEmpty()
                if (!wantPlatform(platform)) return
                kept += id
                val year = f["ReleaseYear"]?.trim()?.toIntOrNull() ?: f["ReleaseDate"]?.take(YEAR_CHARS)?.toIntOrNull() ?: 0
                sink.game(
                    LbGame(
                        id,
                        f["Name"].orEmpty(),
                        platform,
                        year,
                        f["Overview"].orEmpty().trim(),
                        f["Genres"].orEmpty(),
                        f["Developer"].orEmpty(),
                        f["Publisher"].orEmpty(),
                    ),
                )
            }
            "GameAlternateName" -> if (id in kept) f["AlternateName"]?.takeIf { it.isNotBlank() }?.let { sink.alternateName(id, it) }
            "GameImage" -> {
                val kind = LbImageKind.of(f["Type"].orEmpty())
                val file = f["FileName"].orEmpty()
                if (id in kept && kind != 0 && file.isNotBlank()) sink.image(id, kind, file, f["Region"].orEmpty())
            }
        }
    }

    private fun decode(s: String): String {
        if (!s.contains('&')) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val end = if (s[i] == '&') s.indexOf(';', i) else -1
            val entity = if (end > i) s.substring(i + 1, end) else null
            val value = entity?.let { entityValue(it) }
            if (value != null) {
                out.append(value)
                i = end + 1
            } else {
                out.append(s[i])
                i++
            }
        }
        return out.toString()
    }

    private fun entityValue(name: String): String? =
        when {
            name == "amp" -> "&"
            name == "lt" -> "<"
            name == "gt" -> ">"
            name == "quot" -> "\""
            name == "apos" -> "'"
            name.startsWith("#x") -> name.drop(2).toIntOrNull(HEX)?.let { String(Character.toChars(it)) }
            name.startsWith("#") -> name.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
            else -> null
        }

    private const val BUFFER = 1 shl 16
    private const val TOP = 2
    private const val CHILD = 3
    private const val YEAR_CHARS = 4
    private const val HEX = 16
}
