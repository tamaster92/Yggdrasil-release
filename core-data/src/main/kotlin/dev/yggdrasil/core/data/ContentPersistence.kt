package dev.yggdrasil.core.data

import android.content.Context
import dev.yggdrasil.core.model.Collection
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.HotbarSlot
import dev.yggdrasil.core.model.WidgetSize
import org.json.JSONArray
import org.json.JSONObject

/** What survives a restart: settings, home layout, favourites and collections. Everything else is rebuilt from the fake data. */
data class SavedContent(
    val settings: Map<String, String> = emptyMap(),
    val homeOrder: List<String>? = null,
    val homeLayout: List<HomeItem>? = null,
    val hotbar: List<HotbarSlot>? = null,
    val platformPrefs: Map<String, Int>? = null,
    val homeZoom: Int? = null,
    val collections: List<Collection>? = null,
    val favourites: Set<String>? = null,
    val showSystemApps: Boolean? = null,
    val toolApps: List<String>? = null,
)

interface ContentPersistence {
    fun load(): SavedContent

    fun save(saved: SavedContent)

    fun clear()
}

/** Stores [SavedContent] as one JSON string in SharedPreferences. */
class PrefsContentPersistence(context: Context) : ContentPersistence {
    private val prefs = context.getSharedPreferences("content", Context.MODE_PRIVATE)

    override fun load(): SavedContent =
        runCatching {
            val json = JSONObject(prefs.getString(KEY, null) ?: return SavedContent())
            SavedContent(
                settings = json.optJSONObject("settings")?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } }.orEmpty(),
                homeOrder = json.optJSONArray("homeOrder")?.strings(),
                homeLayout = json.optJSONArray("homeLayout")?.let(::readLayout)?.let { current(json, it) },
                hotbar =
                    json.optJSONArray("hotbar")?.let { a ->
                        (0 until a.length()).mapNotNull { i ->
                            runCatching {
                                a.getJSONObject(
                                    i,
                                ).let { HotbarSlot(HomeItemKind.valueOf(it.getString("kind")), it.getString("ref")) }
                            }.getOrNull()
                        }
                    },
                homeZoom = if (json.has("homeZoom")) json.optInt("homeZoom") else null,
                platformPrefs = json.optJSONObject("platformPrefs")?.let { o -> o.keys().asSequence().associateWith { o.getInt(it) } },
                collections =
                    json.optJSONArray("collections")?.let { a ->
                        (0 until a.length()).map {
                            val o = a.getJSONObject(it)
                            Collection(o.getString("id"), o.getString("name"), o.getJSONArray("games").strings(), o.getString("sort"))
                        }
                    },
                favourites = json.optJSONArray("favourites")?.strings()?.toSet(),
                showSystemApps = if (json.has("showSystemApps")) json.getBoolean("showSystemApps") else null,
                toolApps = json.optJSONArray("toolApps")?.strings(),
            )
        }.getOrDefault(SavedContent())

    override fun save(saved: SavedContent) {
        val json =
            JSONObject().apply {
                put("settings", JSONObject(saved.settings))
                saved.homeOrder?.let { put("homeOrder", JSONArray(it)) }
                saved.homeLayout?.let {
                    put("homeLayout", writeLayout(it))
                    put("layoutVersion", LAYOUT_VERSION)
                }
                saved.platformPrefs?.let { prefs -> put("platformPrefs", JSONObject(prefs)) }
                saved.homeZoom?.let { put("homeZoom", it) }
                saved.hotbar?.let {
                        slots ->
                    put("hotbar", JSONArray(slots.map { JSONObject().put("kind", it.kind.name).put("ref", it.ref) }))
                }
                saved.collections?.let { list ->
                    put(
                        "collections",
                        JSONArray(
                            list.map {
                                JSONObject().put("id", it.id).put("name", it.name).put("sort", it.sort).put("games", JSONArray(it.gameIds))
                            },
                        ),
                    )
                }
                saved.favourites?.let { put("favourites", JSONArray(it.toList())) }
                saved.showSystemApps?.let { put("showSystemApps", it) }
                saved.toolApps?.let { put("toolApps", JSONArray(it)) }
            }
        prefs.edit().putString(KEY, json.toString()).apply()
    }

    override fun clear() = prefs.edit().clear().apply()

    /**
     * A layout saved before the page grid (no version) is packed into pages, and the old one is kept under its own key so it can be
     * recovered if the new Home is not wanted.
     */
    private fun current(json: JSONObject, layout: List<HomeItem>): List<HomeItem> {
        if (json.optInt("layoutVersion", 1) >= LAYOUT_VERSION) return layout
        if (!prefs.contains(BACKUP_KEY)) prefs.edit().putString(BACKUP_KEY, json.optJSONArray("homeLayout")?.toString().orEmpty()).apply()
        return HomeGrid.migrateV1(layout)
    }

    private fun JSONArray.strings() = (0 until length()).map { getString(it) }

    private fun readLayout(a: JSONArray): List<HomeItem> =
        (0 until a.length()).mapNotNull { i ->
            runCatching {
                val o = a.getJSONObject(i)
                val opts = o.optJSONObject("options")
                HomeItem(
                    o.getString("id"),
                    HomeItemKind.valueOf(o.getString("kind")),
                    o.getString("ref"),
                    WidgetSize.valueOf(o.getString("size")),
                    o.getInt("col"),
                    o.getInt("row"),
                    opts?.let { x -> x.keys().asSequence().associateWith { x.getString(it) } }.orEmpty(),
                )
            }.getOrNull()
        }

    private fun writeLayout(items: List<HomeItem>) =
        JSONArray(
            items.map {
                JSONObject().put("id", it.id).put("kind", it.kind.name).put("ref", it.ref).put("size", it.size.name)
                    .put("col", it.col).put("row", it.row).put("options", JSONObject(it.options))
            },
        )

    private companion object {
        const val KEY = "saved"
        const val BACKUP_KEY = "homeLayoutV1Backup"
        const val LAYOUT_VERSION = 2
    }
}
