package dev.yggdrasil.core.data.emulator

import java.io.File

/**
 * How the game file reaches the emulator: as a `file://` URI, a granted `content://` URI, a plain path, a document link inside the
 * system's ROM folder (Tree), a link built from the profile's `uri` template (Link), or only as an extra.
 */
enum class DataMode { None, File, Content, Path, Tree, Link, Clip }

/** Everything needed to start an emulator, with placeholders already filled in. Android specifics stay in the app module. */
data class LaunchSpec(
    val packageName: String,
    val activity: String,
    val action: String?,
    val data: DataMode,
    val gamePath: String,
    val extras: Map<String, String>,
    /** The link to open for [DataMode.Link], with placeholders filled in. */
    val link: String? = null,
)

/** One emulator, read from a YAML file in `profiles/emulators`. All emulator behaviour lives in these files, never in code. */
data class EmulatorProfile(
    val id: String,
    val name: String,
    val packageName: String,
    val systems: Set<String>,
    val verified: Boolean,
    val activity: String,
    val action: String?,
    val data: DataMode,
    val extras: Map<String, String>,
    val cores: Map<String, String>,
    /** Official release file for the setup wizard to download, if the profile has one. */
    val sourceUrl: String? = null,
    val sourceMb: Int = 0,
    /** Where the newest version is read from, for updates and for a fresh install; null when the profile has none. */
    val release: ReleaseSource? = null,
    /** True when the emulator comes from the Play Store: setup opens its store page instead of downloading a file. */
    val playStore: Boolean = false,
    /** File extensions this emulator opens, lower case. Empty means every extension its systems list. */
    val extensions: Set<String> = emptySet(),
    /** The `uri` template of a Link launch: `{gameid}` is the number in the game file, `{source}` comes from [sources]. */
    val uri: String? = null,
    /** Per file extension, the value `{source}` takes (GameNative wants the store for each game file). */
    val sources: Map<String, String> = emptyMap(),
    /** For one alternative core of an emulator: the id of the emulator it belongs to. Null for the emulator itself. */
    val group: String? = null,
) {
    fun supports(systemId: String) = systemId in systems

    /** True if this emulator opens a game file with [extension] (any file when it names none, or when the extension is not known). */
    fun accepts(extension: String?) = extensions.isEmpty() || extension.isNullOrEmpty() || extension.lowercase() in extensions

    /** True if the launch needs the game's title id, read from a shortcut file instead of the game file itself. */
    val usesTitleId get() = extras.values.any { "{titleid}" in it }

    /** True if the launch needs the game id kept as a number inside the game file (a `.steam` file written by a frontend sync). */
    val readsGameId get() = uri?.contains("{gameid}") == true

    /** Builds the launch for [gamePath], or null if the profile needs a core that [systemId] has none of. */
    fun buildLaunch(systemId: String, gamePath: String): LaunchSpec? {
        val core = cores[systemId]
        val titleId = if (usesTitleId) titleId(File(gamePath)) else ""
        val link = if (readsGameId) linkFor(gamePath) else uri
        val missingCore = extras.values.any { "{core}" in it } && core == null
        val missingLink = readsGameId && link == null
        if (missingCore || missingLink || titleId == null) return null
        val filled =
            extras.mapValues { (_, v) ->
                v.replace(
                    "{path}",
                    gamePath,
                ).replace("{fileuri}", fileUri(gamePath)).replace("{titleid}", titleId).replace("{core}", core.orEmpty())
            }
        return LaunchSpec(packageName, activity, action, data, gamePath, filled, link)
    }

    /** The `uri` template filled from the number in the game file and the store its extension stands for, or null if either is missing. */
    private fun linkFor(gamePath: String): String? {
        val file = File(gamePath)
        val id = gameId(file)
        val source = sources[file.extension.lowercase()]
        return if (id == null || (sources.isNotEmpty() && source == null)) {
            null
        } else {
            uri?.replace(
                "{gameid}",
                id,
            )?.replace("{source}", source.orEmpty())
        }
    }

    companion object {
        private val TITLE_ID = Regex("\\b[A-Z]{4}\\d{5}\\b", RegexOption.IGNORE_CASE)

        /** The PS Vita title id in a shortcut file such as `[vita_game_id] PCSA00011` (also on the next line, any case), or null. */
        fun titleId(file: File): String? =
            runCatching { file.takeIf { it.length() in 1..MAX_SHORTCUT_BYTES }?.readText() }.getOrNull()?.let {
                TITLE_ID.find(
                    it,
                )?.value?.uppercase()
            }

        /** The game id a frontend sync wrote into a game file: a positive whole number that fits an Int, or null. */
        fun gameId(file: File): String? =
            runCatching { file.takeIf { it.length() in 1..MAX_SHORTCUT_BYTES }?.readText()?.trim() }.getOrNull()
                ?.takeIf { it.toIntOrNull()?.let { n -> n > 0 } == true }

        private const val MAX_SHORTCUT_BYTES = 4096L

        /** A `file:///` link for [path] with spaces and other odd characters percent-encoded. */
        fun fileUri(path: String): String = "file://" + java.net.URI(null, null, path, null).rawPath

        /**
         * The emulator in [yaml] followed by one extra profile for each alternative core it lists: a `system.name: path` line under
         * `cores`, named by a `name: Title` line under `coreNames`. Each alternative is its own choice in Change emulator, keeps the
         * id `<emulator id>-<name>` and names the emulator it belongs to in [group], so the Emulators screen can show one entry.
         */
        @Suppress("UNCHECKED_CAST")
        fun parseAll(yaml: String): List<EmulatorProfile> {
            val base = parse(yaml)
            val m = MiniYaml.parse(yaml)
            val names = (m["coreNames"] as? Map<String, Any>).orEmpty()
            val extra = (m["cores"] as? Map<String, Any>).orEmpty().filterKeys { '.' in it }
            val variants = extra.entries.groupBy({ it.key.substringAfter('.') }, { it.key.substringBefore('.') to it.value.toString() })
            return listOf(base) +
                variants.map { (suffix, pairs) ->
                    base.copy(
                        id = "${base.id}-$suffix",
                        name = "${base.name} \u00b7 ${names[suffix] ?: suffix}",
                        systems = pairs.map { it.first }.toSet(),
                        cores = pairs.toMap(),
                        group = base.id,
                    )
                }
        }

        @Suppress("UNCHECKED_CAST")
        fun parse(yaml: String): EmulatorProfile {
            val m = MiniYaml.parse(yaml)
            val launch = m["launch"] as? Map<String, Any> ?: error("profile has no launch section")
            return EmulatorProfile(
                id = m.text("id"),
                name = m.text("name"),
                packageName = m.text("package"),
                systems = (m["systems"] as? List<String>).orEmpty().toSet(),
                verified = (m["verified"] as? String) != "false",
                activity = launch.text("activity"),
                action = launch["action"] as? String,
                data =
                    when (launch["data"] as? String) {
                        "file" -> DataMode.File
                        "content" -> DataMode.Content
                        "path" -> DataMode.Path
                        "tree" -> DataMode.Tree
                        "link" -> DataMode.Link
                        "clip" -> DataMode.Clip
                        else -> DataMode.None
                    },
                extras = (m["extras"] as? Map<String, Any>).orEmpty().mapValues { it.value.toString() },
                cores = (m["cores"] as? Map<String, Any>).orEmpty().filterKeys { '.' !in it }.mapValues { it.value.toString() },
                sourceUrl = (m["source"] as? Map<String, Any>)?.get("url") as? String,
                sourceMb = ((m["source"] as? Map<String, Any>)?.get("sizeMb") as? String)?.toIntOrNull() ?: 0,
                release = (m["source"] as? Map<String, Any>)?.let { ReleaseSource.fromYaml(it) },
                playStore = (m["source"] as? Map<String, Any>)?.get("store") == "play",
                extensions = (m["extensions"] as? List<String>).orEmpty().map { it.lowercase() }.toSet(),
                uri = launch["uri"] as? String,
                sources = (m["sources"] as? Map<String, Any>).orEmpty().mapKeys { it.key.lowercase() }.mapValues { it.value.toString() },
            )
        }

        private fun Map<String, Any>.text(key: String) = this[key] as? String ?: error("profile is missing '$key'")
    }
}
