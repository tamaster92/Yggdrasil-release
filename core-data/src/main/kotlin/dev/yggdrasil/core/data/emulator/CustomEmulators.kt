package dev.yggdrasil.core.data.emulator

import dev.yggdrasil.core.model.CoreInfo
import dev.yggdrasil.core.model.DraftKind
import dev.yggdrasil.core.model.EmulatorDraft
import dev.yggdrasil.core.model.PassStyle
import org.json.JSONArray
import org.json.JSONObject

/** An emulator the owner added: an app that opens the game, or a RetroArch core. Saved as a JSON file. */
data class CustomEmulator(
    val id: String,
    val kind: DraftKind,
    val name: String,
    val packageName: String,
    val coreFile: String,
    val systems: Set<String>,
    val style: PassStyle,
)

/** Reading, writing and turning the owner's own emulators into launch profiles. */
object CustomEmulators {
    const val ID_PREFIX = "custom-"
    private const val RETROARCH = "retroarch"
    private const val CORE_DIR = "/data/user/0/com.retroarch.aarch64/cores/"

    fun isCustom(id: String) = id.startsWith(ID_PREFIX)

    /** The next free id, one past the highest number in use. */
    fun nextId(existing: List<CustomEmulator>): String =
        ID_PREFIX + ((existing.mapNotNull { it.id.removePrefix(ID_PREFIX).toIntOrNull() }.maxOrNull() ?: 0) + 1)

    /** A finished form as an emulator with [id]. */
    fun from(draft: EmulatorDraft, id: String) =
        CustomEmulator(
            id,
            draft.kind,
            draft.shownName,
            if (draft.kind == DraftKind.App) draft.packageName else "",
            if (draft.kind == DraftKind.Core) draft.coreFile.trim() else "",
            draft.systems,
            draft.style,
        )

    fun encode(list: List<CustomEmulator>): String =
        JSONArray().also { arr ->
            list.forEach {
                arr.put(
                    JSONObject()
                        .put("id", it.id).put("kind", it.kind.name).put("name", it.name).put("package", it.packageName)
                        .put("core", it.coreFile).put("systems", JSONArray(it.systems.toList())).put("style", it.style.name),
                )
            }
        }.toString()

    /** The saved emulators; entries that cannot be read are skipped, so a damaged file never stops the launcher. */
    fun decode(json: String): List<CustomEmulator> =
        runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                runCatching {
                    val o = arr.getJSONObject(i)
                    val systems = o.getJSONArray("systems").let { s -> (0 until s.length()).map { s.getString(it) }.toSet() }
                    CustomEmulator(
                        o.getString("id"),
                        DraftKind.valueOf(o.getString("kind")),
                        o.getString("name"),
                        o.optString("package"),
                        o.optString("core"),
                        systems,
                        PassStyle.valueOf(o.optString("style", PassStyle.Content.name)),
                    )
                }.getOrNull()
            }
        }.getOrDefault(emptyList())

    /**
     * The launch profile for [c]. An app is opened with the game as a link in the chosen style (no activity named: Android picks the
     * one that handles it). A core is the RetroArch profile with this core for the chosen systems; null if RetroArch has no profile.
     */
    fun toProfile(c: CustomEmulator, all: List<EmulatorProfile>): EmulatorProfile? =
        when (c.kind) {
            DraftKind.App ->
                EmulatorProfile(
                    id = c.id,
                    name = c.name,
                    packageName = c.packageName,
                    systems = c.systems,
                    verified = true,
                    activity = "",
                    action = "android.intent.action.VIEW",
                    data =
                        when (c.style) {
                            PassStyle.Content -> DataMode.Content
                            PassStyle.File -> DataMode.File
                            PassStyle.Path -> DataMode.Path
                        },
                    extras = emptyMap(),
                    cores = emptyMap(),
                )
            DraftKind.Core ->
                all.firstOrNull { it.id == RETROARCH }?.copy(
                    id = c.id,
                    name = c.name,
                    systems = c.systems,
                    cores = c.systems.associateWith { CORE_DIR + c.coreFile },
                    group = null,
                    sourceUrl = null,
                    sourceMb = 0,
                    playStore = false,
                )
        }

    /** The built-in core list (`profiles/cores.json`): title, usual file name and the systems each core plays. */
    fun parseCores(json: String): List<CoreInfo> =
        runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val s = o.getJSONArray("systems")
                CoreInfo(o.getString("title"), o.getString("file"), (0 until s.length()).map { s.getString(it) }.toSet())
            }
        }.getOrDefault(emptyList())
}
