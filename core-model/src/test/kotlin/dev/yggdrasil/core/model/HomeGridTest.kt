package dev.yggdrasil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGridTest {
    private val systems = listOf("all", "snes", "gba", "psp", "ps2")

    private fun at(items: List<HomeItem>, ref: String) = items.first { it.ref == ref }

    private fun cell(items: List<HomeItem>, c: Int, r: Int) = items.firstOrNull { it.covers(c, r) }?.ref

    private fun widget(ref: String, size: WidgetSize, col: Int, row: Int) =
        HomeItem(
            "widget:$ref:1",
            HomeItemKind.Widget,
            ref,
            size,
            col,
            row,
        )

    @Test
    fun defaultLayoutPutsContinueBigOnTheLeftAndTheRestBesideIt() {
        val items = HomeGrid.defaultLayout(systems)
        assertEquals(WidgetSize.Big, at(items, "continue").size)
        assertEquals("continue", cell(items, 1, 1))
        assertEquals("all", cell(items, 2, 0))
        assertEquals("snes", cell(items, 3, 0))
        assertEquals("ra", cell(items, 4, 0))
        assertEquals("ra", cell(items, 5, 0))
        assertEquals("gba", cell(items, 2, 1))
        assertEquals("psp", cell(items, 3, 1))
        assertEquals("ps2", cell(items, 4, 1))
    }

    @Test
    fun noItemsOverlapAndNoneCrossesAPageEdge() {
        val items = HomeGrid.defaultLayout(List(40) { "s$it" })
        val cells =
            items.flatMap {
                    i ->
                (i.col until i.col + i.size.cols).flatMap { c -> (i.row until i.row + i.size.rows).map { c to it } }
            }
        assertEquals(cells.size, cells.toSet().size)
        assertTrue(items.all { it.row + it.size.rows <= HomeGrid.ROWS })
        assertTrue(items.all { it.col % HomeGrid.COLS + it.size.cols <= HomeGrid.COLS })
        assertTrue(HomeGrid.pageCount(items) > 1)
    }

    @Test
    fun addTakesTheFirstFreeSpotAndAWideOneNeedsTwoColumns() {
        val base = HomeGrid.defaultLayout(listOf("all", "snes"))
        val withClock = HomeGrid.add(base, widget("clock", WidgetSize.Small, 0, 0))
        assertEquals(2, at(withClock, "clock").col)
        assertEquals(1, at(withClock, "clock").row)
        val wide = at(HomeGrid.add(withClock, widget("nowplaying", WidgetSize.Wide, 0, 0)), "nowplaying")
        assertEquals(3, wide.col)
        assertEquals(1, wide.row)
    }

    @Test
    fun aFullPageStartsANewOne() {
        var items = emptyList<HomeItem>()
        repeat(HomeGrid.COLS * HomeGrid.ROWS + 1) { items = HomeGrid.add(items, HomeGrid.systemItem("s$it", 0, 0)) }
        assertEquals(2, HomeGrid.pageCount(items))
        assertEquals(HomeGrid.COLS, items.last().col)
        assertEquals(0, items.last().row)
    }

    @Test
    fun moveTakesAFreeCellAndSwapsWithAnEqualNeighbour() {
        val items = HomeGrid.defaultLayout(systems)
        val swapped = HomeGrid.move(items, "system:snes", -1, 0)!!
        assertEquals("snes", cell(swapped, 2, 0))
        assertEquals("all", cell(swapped, 3, 0))
        assertNull(HomeGrid.move(items, "system:snes", 0, -1))
        assertNull(HomeGrid.move(items, "system:all", -1, 0))
    }

    @Test
    fun movingPastAPageEdgeStepsOntoTheNextPage() {
        val items = listOf(HomeGrid.systemItem("a", 5, 3), widget("ra", WidgetSize.Wide, 4, 0))
        assertEquals(6, HomeGrid.move(items, "system:a", 1, 0)!!.first { it.id == "system:a" }.col)
        assertEquals(6, HomeGrid.move(items, "widget:ra:1", 1, 0)!!.first { it.id == "widget:ra:1" }.col)
    }

    @Test
    fun removeLeavesTheGapWhereItWas() {
        val items = HomeGrid.defaultLayout(systems)
        val out = HomeGrid.remove(items, "widget:continue:1")
        assertEquals(items.size - 1, out.size)
        assertEquals(2, out.minOf { it.col })
        assertNull(cell(out, 0, 0))
        assertEquals(at(items, "snes"), at(out, "snes"))
    }

    @Test
    fun resizeNeedsRoomAndMovesUpWhenItWouldRunOffTheBottom() {
        val items = HomeGrid.defaultLayout(systems)
        assertNull(HomeGrid.resize(items, "widget:ra:1", WidgetSize.Big))
        val bigger = HomeGrid.resize(items + widget("clock", WidgetSize.Small, 5, 3), "widget:clock:1", WidgetSize.Tall)!!
        assertEquals(2, at(bigger, "clock").row)
        val wider = HomeGrid.resize(items + widget("clock", WidgetSize.Small, 5, 3), "widget:clock:1", WidgetSize.Wide)!!
        assertEquals(4, at(wider, "clock").col)
    }

    @Test
    fun focusMovesToTheItemInLineAndPrefersTheTopOne() {
        val items = HomeGrid.defaultLayout(systems)
        val cont = at(items, "continue")
        assertEquals("all", HomeGrid.neighbour(items, cont, HomeGrid.Dir.Right)?.ref)
        assertEquals("gba", HomeGrid.neighbour(items, at(items, "all"), HomeGrid.Dir.Down)?.ref)
        assertEquals("all", HomeGrid.neighbour(items, at(items, "gba"), HomeGrid.Dir.Up)?.ref)
        assertEquals("ps2", HomeGrid.neighbour(items, at(items, "ra"), HomeGrid.Dir.Down)?.ref)
        assertNull(HomeGrid.neighbour(items, cont, HomeGrid.Dir.Left))
        assertEquals("continue", HomeGrid.neighbour(items, at(items, "all"), HomeGrid.Dir.Left)?.ref)
    }

    @Test
    fun focusLeapsAGapAndCrossesToTheNextPage() {
        val items = listOf(HomeGrid.systemItem("a", 0, 0), HomeGrid.systemItem("b", 3, 0), HomeGrid.systemItem("c", 7, 1))
        assertEquals("b", HomeGrid.neighbour(items, at(items, "a"), HomeGrid.Dir.Right)?.ref)
        assertEquals("c", HomeGrid.neighbour(items, at(items, "b"), HomeGrid.Dir.Right)?.ref)
        assertNull(HomeGrid.neighbour(items, at(items, "b"), HomeGrid.Dir.Down))
    }

    @Test
    fun comingUpFromTheHotbarLandsOnTheLowestItemInThatColumn() {
        val items = HomeGrid.defaultLayout(systems)
        assertEquals("continue", HomeGrid.entryFromBelow(items, 0, 0)?.ref)
        assertEquals("psp", HomeGrid.entryFromBelow(items, 0, 3)?.ref)
        assertEquals("ra", HomeGrid.entryFromBelow(items, 0, 5)?.ref)
        assertNull(HomeGrid.entryFromBelow(items, 1, 2))
        assertEquals("continue", HomeGrid.firstOnPage(items, 0)?.ref)
    }

    @Test
    fun theHotbarSlotsLineUpWithTheColumns() {
        assertEquals(0, Hotbar.slotUnder(0, 6))
        assertEquals(1, Hotbar.slotUnder(2, 6))
        assertEquals(2, Hotbar.slotUnder(3, 6))
        assertEquals(4, Hotbar.slotUnder(5, 6))
        assertEquals(0, Hotbar.columnOver(0, 6))
        assertEquals(3, Hotbar.columnOver(2, 6))
        assertEquals(5, Hotbar.columnOver(4, 6))
        assertEquals(Hotbar.SIZE, Hotbar.default.size)
        assertTrue(Hotbar.default.all { Shortcuts.def(it.ref) != null })
        assertEquals(Hotbar.default, Hotbar.resolve(null))
    }

    @Test
    fun anOldTwoRowLayoutIsPackedIntoPagesWithItsWidgetsKept() {
        val old =
            listOf(
                widget("continue", WidgetSize.Tall, 0, 0),
                HomeGrid.systemItem("all", 1, 0),
                widget("ra", WidgetSize.Wide, 1, 1),
                HomeGrid.systemItem("snes", 2, 0),
                HomeGrid.systemItem("gba", 3, 0),
                widget("random", WidgetSize.Tall, 4, 0),
            )
        val out = HomeGrid.migrateV1(old)
        assertEquals(old.map { it.id }.toSet(), out.map { it.id }.toSet())
        assertEquals(WidgetSize.Big, at(out, "continue").size)
        assertEquals(WidgetSize.Big, at(out, "random").size)
        assertEquals(WidgetSize.Wide, at(out, "ra").size)
        val cells =
            out.flatMap {
                    i ->
                (i.col until i.col + i.size.cols).flatMap { c -> (i.row until i.row + i.size.rows).map { c to it } }
            }
        assertEquals(cells.size, cells.toSet().size)
        assertTrue(out.all { it.row + it.size.rows <= HomeGrid.ROWS && it.col % HomeGrid.COLS + it.size.cols <= HomeGrid.COLS })
    }

    @Test
    fun reconcileDropsGoneSystemsButKeepsWidgets() {
        val items = HomeGrid.defaultLayout(systems)
        val out = HomeGrid.reconcile(items, setOf("all", "snes"))
        assertTrue(out.none { it.ref == "ps2" })
        assertTrue(out.any { it.ref == "continue" })
        val mixed = items + HomeGrid.tileItem(HomeItemKind.Game, "g-1")
        assertTrue(HomeGrid.reconcile(mixed, setOf("all")).any { it.kind == HomeItemKind.Game })
    }

    @Test
    fun resolveUsesTheSavedLayoutThenTheOldOrderThenTheSystems() {
        val saved = HomeGrid.defaultLayout(listOf("a", "b"))
        assertEquals(saved.map { it.id }, HomeGrid.resolve(saved, listOf("x"), listOf("a", "b")).map { it.id })
        val fromOrder = HomeGrid.resolve(null, listOf("snes", "gba"), listOf("all", "snes", "gba"))
        assertTrue(fromOrder.none { it.ref == "all" })
        assertTrue(fromOrder.any { it.ref == "gba" })
        assertTrue(HomeGrid.resolve(null, null, listOf("all", "snes")).any { it.ref == "all" })
    }

    @Test
    fun everyWidgetCanTakeEveryFootprintAndNextSizeCyclesThroughThem() {
        assertTrue(WidgetCatalogue.builtIn.all { def -> WidgetSize.entries.all { it in def.sizes } })
        val items = HomeGrid.defaultLayout(systems)
        val seen = mutableSetOf<WidgetSize>()
        var item = at(items, "continue")
        repeat(WidgetSize.entries.size) {
            seen += item.size
            item = item.copy(size = HomeGrid.nextSize(item)!!)
        }
        assertEquals(WidgetSize.entries.toSet(), seen)
        assertNull(HomeGrid.nextSize(at(items, "all")))
    }

    @Test
    fun withOptionSetsOneValueOnOneItem() {
        val items = HomeGrid.defaultLayout(systems) + widget("clock", WidgetSize.Small, 9, 0)
        val out = HomeGrid.withOption(items, "widget:clock:1", "hours", "24 hour")
        assertEquals("24 hour", at(out, "clock").options["hours"])
        assertTrue(at(out, "continue").options.isEmpty())
    }

    @Test
    fun newWidgetIdsDoNotClash() {
        val items = HomeGrid.defaultLayout(systems)
        assertEquals("widget:ra:2", HomeGrid.newWidgetId(items, "ra"))
        assertEquals("widget:clock:1", HomeGrid.newWidgetId(items, "clock"))
        assertNotNull(WidgetCatalogue.def("clock"))
    }

    @Test
    fun everyCataloguedWidgetHasAFirstSizeAndUniqueRef() {
        assertEquals(WidgetCatalogue.builtIn.size, WidgetCatalogue.builtIn.map { it.ref }.toSet().size)
        assertTrue(WidgetCatalogue.builtIn.all { it.sizes.isNotEmpty() })
    }

    @Test
    fun addAtUsesTheChosenCellWhenFreeAndFallsBackToTheFirstFit() {
        val items = HomeGrid.defaultLayout(listOf("a", "b", "c"))
        val tile = HomeGrid.tileItem(HomeItemKind.App, "x.y")
        val at = HomeGrid.addAt(items, tile, 9, 3).last()
        assertEquals(9 to 3, at.col to at.row)
        val taken = HomeGrid.addAt(items, tile, 0, 0).last()
        assertTrue(taken.col != 0 || taken.row != 0)
    }

    @Test
    fun ghostsFillEveryFreeCellAndOnePageMore() {
        val items = HomeGrid.defaultLayout(listOf("a", "b", "c"))
        val ghosts = HomeGrid.ghosts(items)
        assertTrue(ghosts.all { it.kind == HomeItemKind.Empty })
        assertTrue(
            ghosts.none {
                    g ->
                items.any { it.col <= g.col && g.col < it.col + it.size.cols && it.row <= g.row && g.row < it.row + it.size.rows }
            },
        )
        assertEquals(
            HomeGrid.COLS * HomeGrid.ROWS * (HomeGrid.pageCount(items) + 1),
            ghosts.size + items.sumOf { it.size.cols * it.size.rows },
        )
    }

    @Test
    fun theHotbarIsFilledToFiveAndEditable() {
        val bar = Hotbar.resolve(listOf(HotbarSlot(HomeItemKind.App, "x")))
        assertEquals(Hotbar.SIZE, bar.size)
        assertEquals(Hotbar.empty, bar.last())
        assertEquals(HotbarSlot(HomeItemKind.Game, "g"), Hotbar.set(bar, 2, HotbarSlot(HomeItemKind.Game, "g"))[2])
        assertEquals(Hotbar.empty, Hotbar.clear(bar, 0)[0])
        val moved = Hotbar.move(bar, 0, 1)!!
        assertEquals(HotbarSlot(HomeItemKind.App, "x"), moved[1])
        assertEquals(null, Hotbar.move(bar, 0, -1))
    }

    private fun grid(n: Int) = (0 until n).fold(emptyList<HomeItem>()) { acc, i -> HomeGrid.add(acc, HomeGrid.systemItem("s$i", 0, 0)) }

    @Test
    fun reflowAtTheNormalZoomChangesNothing() {
        val items = grid(30)
        assertEquals(items, HomeGrid.reflow(items, HomeGrid.COLS, HomeGrid.ROWS))
    }

    @Test
    fun reflowKeepsOrderIdsAndFitsEveryZoomStep() {
        val base =
            HomeGrid.add(
                grid(40),
                HomeItem("widget:continue:1", HomeItemKind.Widget, WidgetCatalogue.CONTINUE, WidgetSize.Big, 0, 0),
            )
        HomeZoom.steps.forEach { (cols, rows) ->
            val out = HomeGrid.reflow(base, cols, rows)
            assertEquals(base.map { it.id }, out.map { it.id })
            assertTrue(out.all { it.row + it.size.rows <= rows && it.col % cols + it.size.cols <= cols })
            val cells =
                out.flatMap {
                        i ->
                    (0 until i.size.cols).flatMap { x -> (0 until i.size.rows).map { y -> (i.col + x) to (i.row + y) } }
                }
            assertEquals(cells.size, cells.toSet().size)
        }
    }

    @Test
    fun reflowClosesGapsAndPagesFollowTheColumns() {
        val items = grid(24).filterIndexed { i, _ -> i % 2 == 0 }
        val big = HomeGrid.reflow(items, 4, 3)
        assertEquals(12, big.size)
        assertEquals(1, HomeGrid.pageCount(big, 4))
        assertEquals(3, HomeGrid.pageCount(HomeGrid.reflow(grid(30), 4, 3), 4))
        assertEquals(1, HomeGrid.pageCount(HomeGrid.reflow(grid(30), 10, 7), 10))
    }

    @Test
    fun zoomStepsClampAndStartAtTheNormalGrid() {
        assertEquals(HomeGrid.COLS to HomeGrid.ROWS, HomeZoom.steps[HomeZoom.DEFAULT])
        assertEquals(0, HomeZoom.clamp(-3))
        assertEquals(HomeZoom.steps.lastIndex, HomeZoom.clamp(99))
    }

    @Test
    fun unflowAtTheNormalZoomKeepsTheLayoutExactly() {
        val items =
            HomeGrid.add(
                grid(5),
                HomeGrid.systemItem("far", 0, 0),
            ).map { if (it.id == "system:far") it.copy(col = 9, row = 3) else it }
        assertEquals(items, HomeGrid.unflow(items, HomeGrid.COLS, HomeGrid.ROWS))
    }

    @Test
    fun anEditAtAnotherZoomChangesTheOrderOfTheSavedLayout() {
        val base = grid(20)
        val zoomed = HomeGrid.reflow(base, 4, 3)
        // Move the first tile to the end of the reading order at 4 by 3.
        val last = zoomed.maxWith(compareBy({ HomeGrid.page(it, 4) }, { it.row }, { it.col }))
        val edited = zoomed.map { if (it.id == base.first().id) it.copy(col = last.col + 1, row = last.row) else it }
        val saved = HomeGrid.unflow(edited, 4, 3)
        assertEquals(base.map { it.id }, saved.map { it.id })
        val order = saved.sortedWith(compareBy({ HomeGrid.page(it) }, { it.row }, { it.col })).map { it.id }
        assertEquals(base.first().id, order.last())
        assertTrue(saved.all { it.row + it.size.rows <= HomeGrid.ROWS && it.col % HomeGrid.COLS + it.size.cols <= HomeGrid.COLS })
    }

    @Test
    fun movesAndAddsUseTheGridOfTheZoom() {
        val zoomed = HomeGrid.reflow(grid(11), 4, 3)
        assertEquals(1, HomeGrid.pageCount(zoomed, 4))
        val moved = HomeGrid.move(zoomed, zoomed.first().id, 1, 0, 4, 3)
        assertTrue(moved != null)
        val added = HomeGrid.add(zoomed, HomeGrid.systemItem("new", 0, 0), 4, 3)
        assertEquals(3 to 2, added.last().col to added.last().row)
        assertEquals(1, HomeGrid.ghosts(zoomed, 4, 3).count { it.col < 4 })
    }
}
