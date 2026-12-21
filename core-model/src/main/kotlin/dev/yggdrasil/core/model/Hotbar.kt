package dev.yggdrasil.core.model

/** One of the quick slots under the home grid. [kind] and [ref] mean the same as on a [HomeItem]. */
data class HotbarSlot(val kind: HomeItemKind, val ref: String)

/** A fixed jump the home grid and the hotbar can offer, such as Library or Resume. [route] is empty for the ones that are not a screen. */
data class ShortcutDef(val key: String, val label: String, val route: String = "")

object Shortcuts {
    const val RESUME = "resume"
    const val FAVOURITES = "favourites"

    val all: List<ShortcutDef> =
        listOf(
            ShortcutDef(RESUME, "Resume"),
            ShortcutDef("library", "Library", "library"),
            ShortcutDef(FAVOURITES, "Favourites"),
            ShortcutDef("apps", "Apps", "apps"),
            ShortcutDef("settings", "Settings", "settings"),
            ShortcutDef("search", "Search", "search"),
            ShortcutDef("achievements", "Achievements", "trophies"),
            ShortcutDef("emulators", "Emulators", "emulators"),
            ShortcutDef("transfer", "Transfer", "transfer"),
        )

    fun def(key: String) = all.firstOrNull { it.key == key }
}

/** The hotbar: [SIZE] slots under the grid, always visible. Until the person changes it the slots are [default]. */
object Hotbar {
    const val SIZE = 5

    val default: List<HotbarSlot> =
        listOf(Shortcuts.RESUME, "library", Shortcuts.FAVOURITES, "settings", "search").map { HotbarSlot(HomeItemKind.Shortcut, it) }

    val empty = HotbarSlot(HomeItemKind.Empty, "")

    /** Always [SIZE] slots: a saved bar with fewer is filled out with empty ones. */
    fun resolve(saved: List<HotbarSlot>?): List<HotbarSlot> = (saved ?: default).take(SIZE).let { it + List(SIZE - it.size) { empty } }

    fun set(slots: List<HotbarSlot>, index: Int, slot: HotbarSlot): List<HotbarSlot> =
        resolve(slots).toMutableList().also { if (index in it.indices) it[index] = slot }

    fun clear(slots: List<HotbarSlot>, index: Int): List<HotbarSlot> = set(slots, index, empty)

    /** Swaps a slot with its neighbour; null at either end. */
    fun move(slots: List<HotbarSlot>, index: Int, delta: Int): List<HotbarSlot>? {
        val bar = resolve(slots).toMutableList()
        val to = index + delta
        if (index !in bar.indices || to !in bar.indices) return null
        bar[index] = bar[to].also { bar[to] = bar[index] }
        return bar
    }

    /** The slot under a grid column, so Down from the bottom row lands under it. [col] is the column within the page. */
    fun slotUnder(col: Int, columns: Int): Int = (col.coerceIn(0, columns - 1) * SIZE / columns).coerceIn(0, SIZE - 1)

    /** The grid column above a slot, so Up from the hotbar lands over it. */
    fun columnOver(slot: Int, columns: Int): Int = ((slot * 2 + 1) * columns / (SIZE * 2)).coerceIn(0, columns - 1)
}
