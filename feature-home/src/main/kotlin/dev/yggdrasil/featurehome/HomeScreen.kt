package dev.yggdrasil.featurehome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.BackdropKind
import dev.yggdrasil.core.design.LocalFocusRingHidden
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.themeBackdrop
import dev.yggdrasil.core.model.FocusedItem
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.Hotbar
import dev.yggdrasil.core.model.HotbarSlot
import dev.yggdrasil.core.model.Shortcuts
import dev.yggdrasil.core.model.WidgetCatalogue
import dev.yggdrasil.core.model.WidgetData
import kotlinx.coroutines.delay

data class HomeActions(
    val onOpenSystem: (String) -> Unit,
    val onOpenWidget: (HomeItem) -> Unit,
    /** A game, app, shortcut or folder placed on the grid. */
    val onOpenTile: (HomeItem) -> Unit = {},
    val onFocus: (FocusedItem, Int) -> Unit,
    val onHotbar: (HotbarSlot) -> Unit = {},
    /** A round button beside the hotbar was pressed: [SIDE_QUICK] or [SIDE_TOOLS]. */
    val onSide: (Int) -> Unit = {},
    /** Focus went back to the button after its popup closed, so the place held for it can be dropped. */
    val onSideReturned: () -> Unit = {},
    /** Hands the screen's LB/RB handler to the shell while Home is showing, and null when it leaves. */
    val setTabHandler: (((Int) -> Boolean)?) -> Unit = {},
)

/** What the top screen shows for a focused home item. */
fun focusOf(item: HomeItem): FocusedItem =
    when (item.kind) {
        HomeItemKind.System -> FocusedItem.System(item.ref)
        HomeItemKind.Game -> FocusedItem.Game(item.ref)
        HomeItemKind.App -> FocusedItem.App(item.ref)
        else -> FocusedItem.HomeWidget(item.id, item.ref)
    }

/** Bottom screen of home: the person's own grid of tiles and widgets, in pages, with the hotbar underneath. */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun HomeScreen(
    items: List<HomeItem>,
    systems: List<GameSystem>,
    data: WidgetData,
    hotbar: List<HotbarSlot>,
    initialIndex: Int,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    gameOf: (String) -> Game? = { null },
    folderName: (String) -> String = { it },
    folderCover: (String) -> String? = { null },
    /** False while a popup covers Home: it takes no focus or shoulder buttons and keeps its place. */
    interactive: Boolean = true,
    /** Columns and rows of a page at the current zoom. [items] are already flowed into them. */
    cols: Int = HomeGrid.COLS,
    rows: Int = HomeGrid.ROWS,
    /** The side button whose popup was just closed, [SIDE_QUICK] or [SIDE_TOOLS], or 0. Focus goes back to it instead of the grid. */
    sideReturn: Int = 0,
    /** True to put a dot on the Tools button, when an app in its popup has an update. */
    toolsBadge: Boolean = false,
) {
    val quickButton = remember { FocusRequester() }
    val toolsButton = remember { FocusRequester() }
    val sideBack = rememberUpdatedState(sideReturn)
    val gameCount = systems.filter { !it.isAllGames }
    val requesters = rememberItemRequesters(items)
    val slotRequesters = remember(hotbar.size) { List(hotbar.size) { FocusRequester() } }
    val page = remember { mutableIntStateOf(items.getOrNull(initialIndex)?.let { HomeGrid.page(it, cols) } ?: 0) }
    val pages = HomeGrid.pageCount(items, cols)
    val focusedId = remember { mutableStateOf<String?>(null) }
    // On a side button the top screen keeps showing the tile focused last, instead of the previous popup's content.
    val showLastTile: () -> Unit = { items.firstOrNull { it.id == focusedId.value }?.let { actions.onFocus(focusOf(it), NO_INDEX) } }
    LaunchedEffect(cols) {
        // Zoomed: the focused tile is now somewhere else. Show its page and focus it again.
        val id = focusedId.value ?: return@LaunchedEffect
        val item = items.firstOrNull { it.id == id } ?: return@LaunchedEffect
        page.intValue = HomeGrid.page(item, cols)
        delay(ZOOM_REFOCUS_MS)
        runCatching { requesters[id]?.requestFocus() }
    }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val inputMode = LocalInputModeManager.current
    // The first focus waits for the window to settle; coming back from a popup must not, or focus
    // lands on the first cell for a moment before it reaches the tile that was open.
    val placedOnce = remember { mutableStateOf(false) }
    // While a popup or menu is open, and until focus is put back, a tile that Android focuses on the way (the first one, as the popup
    // goes) shows no ring and is not reported, or it would flash and the top screen and the remembered tile would follow it.
    val landed = remember { mutableStateOf(true) }
    val targetId = rememberUpdatedState(items.getOrNull(initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))?.id)
    LaunchedEffect(interactive) { if (!interactive) landed.value = false }
    LaunchedEffect(windowFocused, interactive) {
        if (!windowFocused || !interactive) return@LaunchedEffect
        if (!placedOnce.value) delay(FOCUS_DELAY_MS)
        placedOnce.value = true
        inputMode.requestInputMode(InputMode.Keyboard)
        val side = sideBack.value
        if (side != 0 && runCatching { (if (side == SIDE_QUICK) quickButton else toolsButton).requestFocus() }.isSuccess) {
            actions.onSideReturned()
        } else {
            val targetItem = items.getOrNull(initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
            targetItem?.let { page.intValue = HomeGrid.page(it, cols) }
            val target = targetItem?.let { requesters[it.id] }
            if (runCatching { target?.requestFocus() }.isFailure) runCatching { requesters.values.firstOrNull()?.requestFocus() }
        }
        landed.value = true
    }
    val latest = rememberUpdatedState(Triple(items, requesters, pages))
    val colsNow = rememberUpdatedState(cols)
    DisposableEffect(interactive) {
        if (!interactive) return@DisposableEffect onDispose {}
        actions.setTabHandler { delta ->
            val (all, ids, count) = latest.value
            val target = (page.intValue + delta).coerceIn(0, count - 1)
            if (target != page.intValue) {
                page.intValue = target
                HomeGrid.firstOnPage(all, target, colsNow.value)?.let { runCatching { ids[it.id]?.requestFocus() } }
            }
            true
        }
        onDispose { actions.setTabHandler(null) }
    }
    val byId = remember(systems) { systems.associateBy { it.id } }
    Column(
        modifier.fillMaxSize().focusProperties { canFocus = interactive }.background(YggTheme.colors.ground)
            .themeBackdrop(BackdropKind.Home).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(YggTheme.colors.accent, CircleShape))
            Text(
                if (pages > 1) "Home · ${page.intValue + 1} of $pages" else "Home",
                Modifier.padding(start = 8.dp).weight(1f),
                color = YggTheme.colors.text,
                style = YggTheme.type.heading.copy(fontSize = 14.sp),
            )
            Text(
                "${gameCount.size} systems · ${gameCount.sumOf { it.gameCount }} games",
                style = YggTheme.type.label.copy(fontSize = 12.sp),
                color = YggTheme.colors.textMuted,
            )
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalFocusRingHidden provides !landed.value) {
            HomeGridView(
                items,
                byId,
                data,
                requesters,
                page,
                onFocus = { item, index ->
                    if (landed.value || item.id == targetId.value) {
                        focusedId.value = item.id
                        actions.onFocus(focusOf(item), index)
                    }
                },
                cols = cols,
                rows = rows,
                restoreTo = { items.getOrNull(initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))?.let { requesters[it.id] } },
                onActivate = { item ->
                    when (item.kind) {
                        HomeItemKind.System -> actions.onOpenSystem(item.ref)
                        HomeItemKind.Widget -> actions.onOpenWidget(item)
                        else -> actions.onOpenTile(item)
                    }
                },
                modifier = Modifier.weight(1f),
                exit = { item, dir ->
                    if (dir == HomeGrid.Dir.Down) {
                        slotRequesters.getOrNull(
                            Hotbar.slotUnder(item.col % cols + (item.size.cols - 1) / 2, cols),
                        )
                    } else {
                        null
                    }
                },
                gameOf = gameOf,
                folderName = folderName,
                folderCover = folderCover,
            )
        }
        HotbarView(
            hotbar,
            slotRequesters,
            byId,
            gameOf,
            upFrom = { slot ->
                HomeGrid.entryFromBelow(items, page.intValue, Hotbar.columnOver(slot, cols), cols)?.let { requesters[it.id] }
            },
            onFocus = { slot ->
                if (slot.kind == HomeItemKind.Shortcut && slot.ref == Shortcuts.RESUME) {
                    actions.onFocus(FocusedItem.HomeWidget("hotbar:resume", WidgetCatalogue.CONTINUE), NO_INDEX)
                }
            },
            onActivate = actions.onHotbar,
            modifier = Modifier.padding(top = 4.dp),
            leading = SideButton(HomeIcons.QUICK, quickButton, { actions.onSide(SIDE_QUICK) }, onFocus = showLastTile),
            trailing =
                SideButton(
                    HomeIcons.TOOLBOX,
                    toolsButton,
                    { actions.onSide(SIDE_TOOLS) },
                    onFocus = showLastTile,
                    badge = toolsBadge,
                ),
        )
    }
}

/** The two round buttons beside the hotbar: quick settings on the left, tools on the right. */
const val SIDE_QUICK = 1
const val SIDE_TOOLS = 2

/** Passed with a focus that must not be remembered as the grid position. */
const val NO_INDEX = -1
private const val FOCUS_DELAY_MS = 250L
private const val ZOOM_REFOCUS_MS = 60L
