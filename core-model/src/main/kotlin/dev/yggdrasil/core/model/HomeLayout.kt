package dev.yggdrasil.core.model

import kotlin.math.abs

/** Footprint of a home item in grid cells. A page of the grid is [HomeGrid.COLS] columns by [HomeGrid.ROWS] rows. */
enum class WidgetSize(val cols: Int, val rows: Int, val label: String) {
    Small(1, 1, "1 x 1"),
    Tall(1, 2, "1 x 2"),
    Wide(2, 1, "2 x 1"),
    Big(2, 2, "2 x 2"),
}

/**
 * What a grid cell or hotbar slot holds. [HomeItem.ref] is the system id, widget type, game id, package, shortcut key or collection id.
 * [Empty] is never saved: Edit home draws one for each free cell, and an empty hotbar slot is one too.
 */
enum class HomeItemKind { System, Widget, Game, App, Shortcut, Folder, Empty }

/**
 * One thing on the home grid: a tile or a widget, with its footprint and top-left cell. [ref] is the system id or the
 * widget type; [options] holds that widget's settings (for example the clock's 24 hour switch).
 */
data class HomeItem(
    val id: String,
    val kind: HomeItemKind,
    val ref: String,
    val size: WidgetSize,
    val col: Int,
    val row: Int,
    val options: Map<String, String> = emptyMap(),
) {
    fun covers(c: Int, r: Int) = c in col until col + size.cols && r in row until row + size.rows
}

/** A widget the person can add. [sizes] are the footprints it can take, the first being the default. */
data class WidgetDef(
    val ref: String,
    val title: String,
    val detail: String,
    val sizes: List<WidgetSize>,
    val options: List<WidgetOption> = emptyList(),
)

/** A per-widget setting with a fixed list of values; the first value is the default. */
data class WidgetOption(val key: String, val title: String, val values: List<String>)

object WidgetCatalogue {
    const val CONTINUE = "continue"
    const val RA = "ra"
    const val RECENT = "recent"
    const val CLOCK = "clock"
    const val BATTERY = "battery"
    const val PLAYTIME = "playtime"
    const val DEVICE = "device"
    const val NOW_PLAYING = "nowplaying"
    const val RANDOM = "random"

    /** Every widget can take all four footprints; [first] is the one it is added at. */
    private fun sizes(first: WidgetSize): List<WidgetSize> = listOf(first) + WidgetSize.entries.filter { it != first }

    private val ALL_SIZES_BIG_FIRST = sizes(WidgetSize.Big)

    val builtIn: List<WidgetDef> =
        listOf(
            WidgetDef(CONTINUE, "Continue playing", "The game you played last, with Resume", ALL_SIZES_BIG_FIRST),
            WidgetDef(RA, "RetroAchievements", "Latest unlock and progress", sizes(WidgetSize.Wide)),
            WidgetDef(
                RECENT,
                "Recently played",
                "Your last few games",
                sizes(WidgetSize.Wide),
                listOf(WidgetOption("count", "Games shown", listOf("3 games", "2 games"))),
            ),
            WidgetDef(
                CLOCK,
                "Clock",
                "Time and date",
                sizes(WidgetSize.Small),
                listOf(
                    WidgetOption("hours", "Clock", listOf("12 hour", "24 hour")),
                    WidgetOption("date", "Date", listOf("Shown", "Hidden")),
                ),
            ),
            WidgetDef(
                BATTERY,
                "Battery",
                "Charge and charging state",
                sizes(WidgetSize.Small),
                listOf(WidgetOption("bar", "Charge bar", listOf("Shown", "Hidden"))),
            ),
            WidgetDef(
                PLAYTIME,
                "Playtime",
                "Time played this week, month or ever",
                sizes(WidgetSize.Wide),
                listOf(WidgetOption("period", "Period", listOf("This week", "This month", "All time"))),
            ),
            WidgetDef(
                DEVICE,
                "Device stats",
                "Temperature, fan and free storage",
                sizes(WidgetSize.Wide),
                listOf(
                    WidgetOption("cpu", "CPU temperature", listOf("Shown", "Hidden")),
                    WidgetOption("fan", "Fan speed", listOf("Shown", "Hidden")),
                    WidgetOption("storage", "Free storage", listOf("Shown", "Hidden")),
                ),
            ),
            WidgetDef(NOW_PLAYING, "Now playing", "The song or video playing in any app", sizes(WidgetSize.Wide)),
            WidgetDef(
                RANDOM,
                "Random game",
                "A surprise from your library. Y picks another",
                sizes(WidgetSize.Small),
                listOf(
                    WidgetOption("system", "System", listOf(RandomPick.ANY_SYSTEM)),
                    WidgetOption("played", "Games", listOf("Any game", RandomPick.UNPLAYED)),
                ),
            ),
        )

    /** Widgets defined by theme folders, set by the app each time the themes are loaded. */
    @Volatile
    var themeWidgets: List<WidgetDef> = emptyList()

    /** Everything the picker offers: the built-in widgets, then the ones themes define. */
    fun available(): List<WidgetDef> = builtIn + themeWidgets

    fun def(ref: String): WidgetDef? = builtIn.firstOrNull { it.ref == ref } ?: themeWidgets.firstOrNull { it.ref == ref }

    fun isThemeWidget(ref: String) = ref.startsWith(THEME_PREFIX)

    const val THEME_PREFIX = "tw."
}

/** The zoom steps of Home: columns and rows per page. The middle one is the grid Edit home edits. */
object HomeZoom {
    val steps = listOf(4 to 3, 5 to 3, 6 to 4, 8 to 5, 10 to 7)
    const val DEFAULT = 2

    fun clamp(step: Int) = step.coerceIn(0, steps.lastIndex)

    fun cols(step: Int) = steps[clamp(step)].first

    fun rows(step: Int) = steps[clamp(step)].second
}

/** Pure placement rules for the home grid: where items go, how they move and resize, and which item focus moves to. */
@Suppress("TooManyFunctions")
object HomeGrid {
    /** Rows in a page. */
    const val ROWS = 4

    /** Columns in a page. An item never crosses a page edge. */
    const val COLS = 6

    enum class Dir { Left, Right, Up, Down }

    fun systemId(system: String) = "system:$system"

    fun systemItem(system: String, col: Int, row: Int) = HomeItem(systemId(system), HomeItemKind.System, system, WidgetSize.Small, col, row)

    /** The id of a placed game, app, shortcut or folder. A system or widget has its own id forms. */
    fun itemId(kind: HomeItemKind, ref: String) = "${kind.name.lowercase()}:$ref"

    fun tileItem(kind: HomeItemKind, ref: String, size: WidgetSize = WidgetSize.Small) = HomeItem(itemId(kind, ref), kind, ref, size, 0, 0)

    fun page(item: HomeItem, cols: Int = COLS) = item.col / cols

    /** How many pages the items fill. A grid always has at least one. */
    fun pageCount(items: List<HomeItem>, cols: Int = COLS) = ((items.maxOfOrNull { it.col + it.size.cols - 1 } ?: 0) / cols) + 1

    /**
     * The same items in the same order, flowed into pages of [cols] by [rows]: reading order of the saved layout (page, row, column),
     * each into the first free spot, so gaps close up. Footprints stay in cells. The list keeps its order, so indexes still match.
     */
    fun reflow(items: List<HomeItem>, cols: Int, rows: Int): List<HomeItem> =
        if (cols == COLS && rows == ROWS) items else flow(items, COLS, cols, rows)

    /**
     * The saved layout after an edit made on a grid of [cols] by [rows]: the edited items in their reading order there, flowed back into
     * the normal 6 by 4. Gaps in the saved layout close up; a layout edited at the normal zoom is kept exactly.
     */
    fun unflow(items: List<HomeItem>, cols: Int, rows: Int): List<HomeItem> =
        if (cols == COLS && rows == ROWS) items else flow(items, cols, COLS, ROWS)

    private fun flow(items: List<HomeItem>, fromCols: Int, cols: Int, rows: Int): List<HomeItem> {
        val placed = mutableMapOf<String, HomeItem>()
        items.sortedWith(compareBy({ page(it, fromCols) }, { it.row }, { it.col })).forEach { item ->
            val (col, row) = flowSpot(placed.values.toList(), item.size, cols, rows)
            placed[item.id] = item.copy(col = col, row = row)
        }
        return items.map { placed.getValue(it.id) }
    }

    /** The first spot for [size], reading order page by page, that none of [taken] covers. Every zoom step is at least as big as a 2x2. */
    private fun flowSpot(taken: List<HomeItem>, size: WidgetSize, cols: Int, rows: Int): Pair<Int, Int> =
        generateSequence(0) { it + 1 }.flatMap { page ->
            (0..rows - size.rows).asSequence().flatMap { r -> (0..cols - size.cols).asSequence().map { c -> page * cols + c to r } }
        }.first { (x, r) -> taken.none { overlaps(it, x, r, size) } }

    /** The layout a fresh install gets: Continue big on the left, two tiles and the RetroAchievements widget beside it, then the rest. */
    fun defaultLayout(systems: List<String>): List<HomeItem> {
        var items = listOf(HomeItem("widget:continue:1", HomeItemKind.Widget, WidgetCatalogue.CONTINUE, WidgetSize.Big, 0, 0))
        if (systems.size >= 2) {
            items = add(items, systemItem(systems[0], 0, 0))
            items = add(items, systemItem(systems[1], 0, 0))
            items = add(items, HomeItem("widget:ra:1", HomeItemKind.Widget, WidgetCatalogue.RA, WidgetSize.Wide, 0, 0))
        }
        val rest = if (systems.size >= 2) systems.drop(2) else systems
        rest.forEach { items = add(items, systemItem(it, 0, 0)) }
        return items
    }

    @Suppress("LongParameterList")
    private fun free(
        items: List<HomeItem>,
        col: Int,
        row: Int,
        size: WidgetSize,
        ignoreId: String?,
        cols: Int = COLS,
        rows: Int = ROWS,
    ): Boolean {
        val inside = col >= 0 && row >= 0 && row + size.rows <= rows
        if (!inside || col % cols + size.cols > cols) return false
        return items.none { other -> other.id != ignoreId && overlaps(other, col, row, size) }
    }

    private fun overlaps(other: HomeItem, col: Int, row: Int, size: WidgetSize): Boolean {
        val across = other.col < col + size.cols && col < other.col + other.size.cols
        val down = other.row < row + size.rows && row < other.row + other.size.rows
        return across && down
    }

    /** The first free spot reading left to right, top to bottom, page by page. A new page is started when the last one is full. */
    fun firstFit(items: List<HomeItem>, size: WidgetSize, cols: Int = COLS, rows: Int = ROWS): Pair<Int, Int> {
        val pages = pageCount(items, cols)
        val spots =
            (0..pages).asSequence().flatMap {
                    p ->
                (0 until rows).asSequence().flatMap { r -> (0 until cols).asSequence().map { c -> p * cols + c to r } }
            }
        return spots.firstOrNull { (c, r) -> free(items, c, r, size, null, cols, rows) } ?: (pages * cols to 0)
    }

    fun add(items: List<HomeItem>, item: HomeItem, cols: Int = COLS, rows: Int = ROWS): List<HomeItem> {
        val (c, r) = firstFit(items, item.size, cols, rows)
        return items + item.copy(col = c, row = r)
    }

    /** Puts [item] with its top-left at ([col], [row]) when that spot is free, else in the first free spot. */
    fun addAt(items: List<HomeItem>, item: HomeItem, col: Int, row: Int, cols: Int = COLS, rows: Int = ROWS): List<HomeItem> =
        if (free(items, col, row, item.size, null, cols, rows)) items + item.copy(col = col, row = row) else add(items, item, cols, rows)

    /** One empty 1x1 cell for each free spot on every page, plus one page past the last, for Edit home to draw a plus in. */
    fun ghosts(items: List<HomeItem>, cols: Int = COLS, rows: Int = ROWS): List<HomeItem> =
        (0..pageCount(items, cols)).flatMap { p ->
            (0 until rows).flatMap { r ->
                (0 until cols).mapNotNull { c ->
                    val col = p * cols + c
                    if (free(
                            items,
                            col,
                            r,
                            WidgetSize.Small,
                            null,
                            cols,
                            rows,
                        )
                    ) {
                        HomeItem("empty:$col:$r", HomeItemKind.Empty, "", WidgetSize.Small, col, r)
                    } else {
                        null
                    }
                }
            }
        }

    /** A new widget id that is not used yet, such as `widget:clock:2`. */
    fun newWidgetId(items: List<HomeItem>, ref: String): String {
        var n = 1
        while (items.any { it.id == "widget:$ref:$n" }) n++
        return "widget:$ref:$n"
    }

    /**
     * Moves one cell. Free cells are taken; a single item of the same footprint exactly there swaps places; otherwise null. An item
     * that would cross a page edge steps onto the start of the next page instead.
     */
    fun move(items: List<HomeItem>, id: String, dCol: Int, dRow: Int, cols: Int = COLS, rows: Int = ROWS): List<HomeItem>? {
        val item = items.firstOrNull { it.id == id } ?: return null
        var c = item.col + dCol
        val r = item.row + dRow
        if (dCol > 0 && c >= 0 && c % cols + item.size.cols > cols) c = (c / cols + 1) * cols
        if (free(items, c, r, item.size, id, cols, rows)) return items.map { if (it.id == id) it.copy(col = c, row = r) else it }
        val other = items.filter { it.id != id && it.covers(c, r) }.singleOrNull()
        val sameShape = other != null && other.size == item.size && other.col == c && other.row == r
        return if (other == null || !sameShape) null else swap(items, item, other)
    }

    private fun swap(items: List<HomeItem>, a: HomeItem, b: HomeItem) =
        items.map {
            when (it.id) {
                a.id -> it.copy(col = b.col, row = b.row)
                b.id -> it.copy(col = a.col, row = a.row)
                else -> it
            }
        }

    /** Takes the new footprint at the same spot, or higher up, or further left in the page, or null when it does not fit there. */
    fun resize(items: List<HomeItem>, id: String, size: WidgetSize, cols: Int = COLS, rows: Int = ROWS): List<HomeItem>? {
        val item = items.firstOrNull { it.id == id } ?: return null
        val pageStart = page(item, cols) * cols
        val col = if (item.col % cols + size.cols > cols) pageStart + cols - size.cols else item.col
        val row = if (item.row + size.rows > rows) rows - size.rows else item.row
        val spot =
            listOf(col to item.row, col to row, col to 0, pageStart + cols - size.cols to row).distinct()
                .firstOrNull { (c, r) -> free(items, c, r, size, id, cols, rows) } ?: return null
        return items.map { if (it.id == id) it.copy(size = size, col = spot.first, row = spot.second) else it }
    }

    /** Takes an item off the grid. The others stay where they are, so the space it leaves is free to fill. */
    fun remove(items: List<HomeItem>, id: String): List<HomeItem> = items.filter { it.id != id }

    /**
     * The layout to show: the saved one, or the default built from the old tile order or the systems, without any gone systems.
     */
    fun resolve(saved: List<HomeItem>?, order: List<String>?, systems: List<String>): List<HomeItem> {
        val base = saved ?: defaultLayout(order?.filter { it in systems } ?: systems)
        return reconcile(base, systems.toSet())
    }

    /**
     * Turns a layout saved before pages (two rows that scroll sideways) into one for the page grid. Items keep their order and
     * footprint and are packed into the first free spots; the tall Continue and Random widgets become big ones.
     */
    fun migrateV1(old: List<HomeItem>): List<HomeItem> {
        var out = emptyList<HomeItem>()
        old.sortedWith(compareBy({ it.col }, { it.row })).forEach {
            val grown = it.kind == HomeItemKind.Widget && it.size == WidgetSize.Tall && it.ref in BIG_ON_MIGRATION
            out = add(out, if (grown) it.copy(size = WidgetSize.Big) else it)
        }
        return out
    }

    private val BIG_ON_MIGRATION = setOf(WidgetCatalogue.CONTINUE, WidgetCatalogue.RANDOM)

    /** The size a Resize press moves to, or null when the item has only one size. */
    fun nextSize(item: HomeItem): WidgetSize? {
        val sizes = WidgetCatalogue.def(item.ref)?.takeIf { item.kind == HomeItemKind.Widget }?.sizes ?: return null
        if (sizes.size < 2) return null
        return sizes[(sizes.indexOf(item.size) + 1) % sizes.size]
    }

    fun withOption(items: List<HomeItem>, id: String, key: String, value: String): List<HomeItem> =
        items.map { if (it.id == id) it.copy(options = it.options + (key to value)) else it }

    /** Drops system tiles whose system is gone, keeps everything else. */
    fun reconcile(items: List<HomeItem>, systemIds: Set<String>): List<HomeItem> =
        items.filter { it.kind != HomeItemKind.System || it.ref in systemIds }

    /**
     * The item focus goes to when a direction is pressed on [item], or null when there is nothing that way. An item in line with
     * this one wins over a nearer one that is not; Up and Down stay on the page.
     */
    fun neighbour(items: List<HomeItem>, item: HomeItem, dir: Dir, cols: Int = COLS): HomeItem? {
        val others = items.filter { it.id != item.id }
        val horizontal = dir == Dir.Left || dir == Dir.Right
        val candidates =
            others.filter {
                when (dir) {
                    Dir.Right -> it.col >= item.col + item.size.cols
                    Dir.Left -> it.col + it.size.cols <= item.col
                    Dir.Down -> it.row >= item.row + item.size.rows && page(it, cols) == page(item, cols)
                    Dir.Up -> it.row + it.size.rows <= item.row && page(it, cols) == page(item, cols)
                }
            }
        return candidates.minWithOrNull(
            compareBy<HomeItem>(
                { !inLine(item, it, horizontal) },
                { gap(item, it, dir) },
                { across(item, it, horizontal) },
                { if (horizontal) it.row else it.col },
            ),
        )
    }

    /**
     * Where focus lands when it comes up from the hotbar into [page]: the item that reaches lowest in the column [col] (a column
     * of that page), or the nearest one sideways when that column is empty. Null when the page has no items.
     */
    fun entryFromBelow(items: List<HomeItem>, page: Int, col: Int, cols: Int = COLS): HomeItem? {
        val onPage = items.filter { page(it, cols) == page }
        val x = page * cols + col
        val inColumn = onPage.filter { it.col <= x && x < it.col + it.size.cols }
        return inColumn.maxByOrNull { it.row + it.size.rows }
            ?: onPage.minWithOrNull(compareBy({ abs(it.col + it.size.cols / 2f - x) }, { -(it.row + it.size.rows) }))
    }

    /** The first item of a page, reading left to right and top to bottom. Where focus goes when LB or RB changes the page. */
    fun firstOnPage(items: List<HomeItem>, page: Int, cols: Int = COLS): HomeItem? =
        items.filter { page(it, cols) == page }.minWithOrNull(compareBy({ it.row }, { it.col }))

    private fun inLine(a: HomeItem, b: HomeItem, horizontal: Boolean): Boolean =
        if (horizontal) {
            a.row < b.row + b.size.rows && b.row < a.row + a.size.rows
        } else {
            a.col < b.col + b.size.cols && b.col < a.col + a.size.cols
        }

    private fun gap(a: HomeItem, b: HomeItem, dir: Dir): Int =
        when (dir) {
            Dir.Right -> b.col - (a.col + a.size.cols)
            Dir.Left -> a.col - (b.col + b.size.cols)
            Dir.Down -> b.row - (a.row + a.size.rows)
            Dir.Up -> a.row - (b.row + b.size.rows)
        }

    private fun across(a: HomeItem, b: HomeItem, horizontal: Boolean): Int =
        if (horizontal) abs(a.row * 2 + a.size.rows - b.row * 2 - b.size.rows) else abs(a.col * 2 + a.size.cols - b.col * 2 - b.size.cols)
}

/** What the built-in widgets show. Built from data the app already holds; the screens only draw it. */
data class WidgetData(
    val nowMillis: Long = 0L,
    val batteryPercent: Int = -1,
    val charging: Boolean = false,
    val continueGame: Game? = null,
    val recent: List<Game> = emptyList(),
    val achievements: AchievementSummary? = null,
    val weekMinutes: Int = 0,
    val monthMinutes: Int = 0,
    val allMinutes: Int = 0,
    /** The pick for each Random game widget, by the widget's item id. */
    val randomGames: Map<String, Game> = emptyMap(),
    val device: DeviceStats? = null,
    val nowPlaying: NowPlaying? = null,
    /** False until the person has allowed notification access, which Now playing needs. */
    val nowPlayingAllowed: Boolean = false,
    /** The widgets themes define, by their item type, so the grid can draw them. */
    val themeWidgets: Map<String, ThemeWidget> = emptyMap(),
)

/** Ready-to-show text for the device stats widget, such as "47.3 °C", "0 rpm" and "39.1 GB free". */
data class DeviceStats(val cpu: String, val fan: String, val free: String)

data class NowPlaying(val title: String, val artist: String, val app: String, val playing: Boolean)
