package dev.yggdrasil.featurehome

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.yggdrasil.core.design.LocalFocusRingHidden
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.WidgetData

private val CellGap = 10.dp
private val DotsHeight = 18.dp
private val Bleed = 8.dp

/** One focus requester per item id, rebuilt only when the set of ids changes. */
@Composable
fun rememberItemRequesters(items: List<HomeItem>): Map<String, FocusRequester> =
    remember(items.map { it.id }) { items.associate { it.id to FocusRequester() } }

/**
 * The home grid: pages of [HomeGrid.COLS] by [HomeGrid.ROWS] square cells, sized to fill the space it is given. The page that holds
 * the focused item slides into view. Focus moves by [HomeGrid.neighbour]; where it finds nothing, [exit] may name somewhere else
 * (the hotbar below, the Add cell above). The Edit home screen draws the same grid, with [grabbedId] showing which item is moved.
 */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun HomeGridView(
    items: List<HomeItem>,
    systems: Map<String, GameSystem>,
    data: WidgetData,
    requesters: Map<String, FocusRequester>,
    page: MutableIntState,
    onFocus: (HomeItem, Int) -> Unit,
    onActivate: (HomeItem) -> Unit,
    modifier: Modifier = Modifier,
    grabbedId: String? = null,
    exit: (HomeItem, HomeGrid.Dir) -> FocusRequester? = { _, _ -> null },
    gameOf: (String) -> Game? = { null },
    itemModifier: (HomeItem) -> Modifier = { Modifier },
    folderName: (String) -> String = { it },
    folderCover: (String) -> String? = { null },
    /** Columns and rows of a page. Home passes the zoom's; Edit home always draws the normal 6 by 4. */
    cols: Int = HomeGrid.COLS,
    rows: Int = HomeGrid.ROWS,
    /** Where focus goes when it enters the grid with nothing remembered, so it never lands on the first cell on the way. */
    restoreTo: () -> FocusRequester? = { null },
) {
    val pages = HomeGrid.pageCount(items, cols)
    val gap = CellGap * YggTheme.shapes.tileGap
    BoxWithConstraints(modifier.focusRestorer { restoreTo() ?: FocusRequester.Default }) {
        val room = Bleed * 2
        val cell =
            minOf(
                (maxWidth - room - gap * (cols - 1)) / cols,
                (maxHeight - room - DotsHeight - gap * (rows - 1)) / rows,
            )
        val metrics = HomeMetrics(cell.coerceAtLeast(MIN_CELL.dp), gap)
        val step = metrics.step
        val pageWidth = step * cols - gap
        val pageHeight = step * rows - gap
        val slide by animateDpAsState(-(step * cols) * page.intValue, tween(SLIDE_MILLIS), label = "page")
        CompositionLocalProvider(LocalHomeMetrics provides metrics) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(pageWidth + room).height(pageHeight + room).clipToBounds()) {
                    // Unbounded and top-start, or the pages would be centred in the window and the first one pushed out of it.
                    Box(
                        Modifier.wrapContentSize(
                            Alignment.TopStart,
                            unbounded = true,
                        ).size(step * cols * pages, pageHeight).offset(Bleed + slide, Bleed),
                    ) {
                        items.forEachIndexed { index, item ->
                            key(item.id) {
                                GridItem(
                                    item,
                                    index,
                                    items,
                                    systems,
                                    data,
                                    requesters,
                                    page,
                                    onFocus,
                                    onActivate,
                                    grabbedId,
                                    exit,
                                    gameOf,
                                    itemModifier,
                                    folderName,
                                    folderCover,
                                    cols,
                                )
                            }
                        }
                    }
                }
                PageDots(pages, page.intValue)
            }
        }
    }
}

private const val MIN_CELL = 40
private const val SLIDE_MILLIS = 220

@Composable
@Suppress("LongParameterList")
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun GridItem(
    item: HomeItem,
    index: Int,
    items: List<HomeItem>,
    systems: Map<String, GameSystem>,
    data: WidgetData,
    requesters: Map<String, FocusRequester>,
    page: MutableIntState,
    onFocus: (HomeItem, Int) -> Unit,
    onActivate: (HomeItem) -> Unit,
    grabbedId: String?,
    exit: (HomeItem, HomeGrid.Dir) -> FocusRequester?,
    gameOf: (String) -> Game?,
    itemModifier: (HomeItem) -> Modifier,
    folderName: (String) -> String,
    folderCover: (String) -> String?,
    cols: Int,
) {
    val step = cellStep()
    // While focus has not landed yet (a popup is open, or has just closed) Android may focus the first cell on the way; the page
    // must not follow that, or Home slides left whenever a popup closes.
    val pageFollows = !LocalFocusRingHidden.current
    var focused by remember { mutableStateOf(false) }
    val dir = {
            d: HomeGrid.Dir ->
        HomeGrid.neighbour(items, item, d, cols)?.let { requesters[it.id] } ?: exit(item, d) ?: FocusRequester.Cancel
    }
    val placed =
        Modifier
            .offset(step * item.col, step * item.row)
            .zIndex(if (focused || grabbedId == item.id) 1f else 0f)
            .alpha(if (grabbedId != null && grabbedId != item.id) 0.55f else 1f)
            .focusRequester(requesters.getValue(item.id))
            .focusProperties {
                left = dir(HomeGrid.Dir.Left)
                right = dir(HomeGrid.Dir.Right)
                up = dir(HomeGrid.Dir.Up)
                down = dir(HomeGrid.Dir.Down)
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) {
                    if (pageFollows) page.intValue = HomeGrid.page(item, cols)
                    onFocus(item, index)
                }
            }
            .then(itemModifier(item))
    val boxed = if (grabbedId == item.id) placed.border(3.dp, YggTheme.colors.accent, RoundedCornerShape(16.dp)) else placed
    val activate = { onActivate(item) }
    when (item.kind) {
        HomeItemKind.System -> systems[item.ref]?.let { SystemTile(it, item, boxed, activate) }
        HomeItemKind.Widget -> HomeWidgetView(item, data, boxed, activate)
        else -> PlainTile(item, gameOf(item.ref), boxed, activate, folderName, folderCover)
    }
}

@Composable
private fun PageDots(pages: Int, current: Int) {
    Row(Modifier.height(DotsHeight), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (pages > 1) {
            repeat(pages) {
                val on = it == current
                Box(
                    Modifier.size(
                        if (on) 8.dp else 6.dp,
                    ).background(if (on) YggTheme.colors.accent else YggTheme.colors.track, CircleShape),
                )
            }
        }
    }
}
