package dev.yggdrasil.featureedithome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.HintBar
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.FocusedItem
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.Hotbar
import dev.yggdrasil.core.model.HotbarSlot
import dev.yggdrasil.core.model.WidgetData
import dev.yggdrasil.core.model.WidgetDef
import dev.yggdrasil.featurehome.HomeGridView
import dev.yggdrasil.featurehome.HotbarView
import dev.yggdrasil.featurehome.focusOf
import dev.yggdrasil.featurehome.rememberItemRequesters
import kotlinx.coroutines.delay

private fun dirOf(key: Key): HomeGrid.Dir? =
    when (key) {
        Key.DirectionLeft -> HomeGrid.Dir.Left
        Key.DirectionRight -> HomeGrid.Dir.Right
        Key.DirectionUp -> HomeGrid.Dir.Up
        Key.DirectionDown -> HomeGrid.Dir.Down
        else -> null
    }

/**
 * Edit home: the real home grid at real size, with a '+' in every free cell. A picks the focused item up, the arrows move it one cell
 * (it swaps with an item of the same size), A drops it; A on a '+' opens the Add sheet for that cell. Down reaches the hotbar, where A
 * opens the Add sheet for that slot. Y opens the options. Every change is saved at once.
 */
@Composable
@Suppress("LongParameterList")
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun EditHomeScreen(
    items: List<HomeItem>,
    systems: List<GameSystem>,
    data: WidgetData,
    hotbar: List<HotbarSlot>,
    onMove: (id: String, dir: HomeGrid.Dir) -> Unit,
    onFocus: (FocusedItem) -> Unit,
    onAdd: () -> Unit,
    onAddAt: (col: Int, row: Int) -> Unit,
    onSlot: (Int) -> Unit,
    modifier: Modifier = Modifier,
    gameOf: (String) -> Game? = { null },
    folderName: (String) -> String = { it },
    folderCover: (String) -> String? = { null },
    /** Hands the screen's LB/RB handler to the shell while Edit home is showing, and null when it leaves. */
    setTabHandler: (((Int) -> Boolean)?) -> Unit = {},
    /** The page to show first, and a note of the page whenever it changes, so coming back from the Add sheet lands where you were. */
    initialPage: Int = 0,
    onPage: (Int) -> Unit = {},
    /** Columns and rows of a page at the zoom Home is at. [items] are already flowed into them. */
    cols: Int = HomeGrid.COLS,
    rows: Int = HomeGrid.ROWS,
    /** Which cell focus was last on (an index into the items and the '+' cells) and a note of it, so the options menu hands it back. */
    initialFocus: Int = -1,
    onFocusIndex: (Int) -> Unit = {},
    /** False while the options menu is over the screen. When it turns true again focus goes back to the tile it was on. */
    interactive: Boolean = true,
) {
    val all = remember(items, cols, rows) { items + HomeGrid.ghosts(items, cols, rows) }
    val requesters = rememberItemRequesters(all)
    val slotRequesters = remember(hotbar.size) { List(hotbar.size) { FocusRequester() } }
    val add = remember { FocusRequester() }
    var grabbed by remember { mutableStateOf<String?>(null) }
    // The tile focus was last on, so coming back from the options menu lands on it and not on the first cell.
    val focusedId = remember { mutableStateOf(all.getOrNull(initialFocus)?.id) }
    // Focus drifts to the first cell as the options menu closes; that is not where the person was, so the tile is pinned as it opens.
    val pinned = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(interactive) { if (!interactive) pinned.value = focusedId.value }
    val placedOnce = remember { mutableStateOf(false) }
    val byId = remember(systems) { systems.associateBy { it.id } }
    val page = remember { androidx.compose.runtime.mutableIntStateOf(initialPage) }
    LaunchedEffect(page.intValue) { onPage(page.intValue) }
    val hints =
        if (grabbed == null) {
            listOf(Hint("B", "Back"), Hint("A", "Pick up / Add"), Hint("Y", "Options"))
        } else {
            listOf(Hint("B", "Back"), Hint("A", "Drop"), Hint("←→↑↓", "Move"))
        }
    val latest = androidx.compose.runtime.rememberUpdatedState(Pair(all, requesters))
    androidx.compose.runtime.DisposableEffect(Unit) {
        setTabHandler { delta ->
            val (cells, ids) = latest.value
            val target = (page.intValue + delta).coerceIn(0, HomeGrid.pageCount(cells, cols) - 1)
            if (target != page.intValue) {
                page.intValue = target
                HomeGrid.firstOnPage(cells, target, cols)?.let { runCatching { ids[it.id]?.requestFocus() } }
            }
            true
        }
        onDispose { setTabHandler(null) }
    }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(windowFocused, interactive) {
        if (!windowFocused || !interactive) return@LaunchedEffect
        if (!placedOnce.value) delay(FOCUS_DELAY_MS)
        placedOnce.value = true
        inputMode.requestInputMode(InputMode.Keyboard)
        val back = (pinned.value ?: focusedId.value)?.let { requesters[it] }
        pinned.value = null
        val first = (HomeGrid.firstOnPage(all, initialPage, cols) ?: items.firstOrNull())?.let { requesters[it.id] }
        runCatching { (back ?: first)?.requestFocus() }
    }
    // The grid needs the full height of the screen, so the header is as slim as Home's and holds the Add button.
    Column(modifier.fillMaxSize().background(YggTheme.colors.ground).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Edit home", Modifier.weight(1f), color = YggTheme.colors.accent, style = YggTheme.type.heading.copy(fontSize = 16.sp))
            Box(
                Modifier.focusRequester(
                    add,
                ).focusProperties { down = items.firstOrNull()?.let { requesters[it.id] } ?: FocusRequester.Default }
                    .height(30.dp).yggFocusable(onClick = onAdd, cornerRadius = 15.dp).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Add to home", style = YggTheme.type.label.copy(fontSize = 13.sp), color = YggTheme.colors.text) }
        }
        HomeGridView(
            all,
            byId,
            data,
            requesters,
            page,
            onFocus = { item, _ ->
                focusedId.value = item.id
                onFocusIndex(all.indexOfFirst { it.id == item.id })
                onFocus(focusOf(item))
            },
            onActivate = {
                if (it.kind == HomeItemKind.Empty) onAddAt(it.col, it.row) else grabbed = if (grabbed == it.id) null else it.id
            },
            modifier = Modifier.weight(1f),
            grabbedId = grabbed,
            exit = { item, dir ->
                when (dir) {
                    HomeGrid.Dir.Up -> add
                    HomeGrid.Dir.Down ->
                        slotRequesters.getOrNull(Hotbar.slotUnder(item.col % cols + (item.size.cols - 1) / 2, cols))
                    else -> null
                }
            },
            gameOf = gameOf,
            folderName = folderName,
            folderCover = folderCover,
            cols = cols,
            rows = rows,
            restoreTo = { focusedId.value?.let { requesters[it] } },
            itemModifier = { item ->
                Modifier.onPreviewKeyEvent { e ->
                    val dir = dirOf(e.key)
                    if (grabbed == item.id && dir != null) {
                        if (e.type == KeyEventType.KeyDown) onMove(item.id, dir)
                        true
                    } else {
                        false
                    }
                }
            },
        )
        HotbarView(
            hotbar,
            slotRequesters,
            byId,
            gameOf,
            upFrom = { slot ->
                HomeGrid.entryFromBelow(all, page.intValue, Hotbar.columnOver(slot, cols), cols)?.let { requesters[it.id] }
            },
            onFocus = {},
            onActivate = {},
            onActivateAt = onSlot,
            onFocusAt = { onFocus(FocusedItem.HomeWidget("hotbar:$it", "slot")) },
            editing = true,
            modifier = Modifier.padding(top = 4.dp),
        )
        HintBar(hints)
    }
}

private const val FOCUS_DELAY_MS = 250L

/** Settings of one widget: each option cycles through its values; Now playing also shows the notification access it needs. */
@Composable
fun WidgetSettingsScreen(
    title: String,
    def: WidgetDef,
    values: Map<String, String>,
    onChange: (key: String, value: String) -> Unit,
    notificationAccess: Boolean?,
    onGrantAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    YggPage(title, listOf(Hint("B", "Back"), Hint("A", "Change")), modifier, firstFocus = first) {
        YggList {
            items(def.options.size) { i ->
                val option = def.options[i]
                val now = values[option.key] ?: option.values.first()
                YggRow(
                    option.title,
                    if (i == 0) Modifier.focusRequester(first) else Modifier,
                    trailing = now,
                    trailingColor = YggTheme.colors.accent,
                    onClick = { onChange(option.key, option.values[(option.values.indexOf(now) + 1) % option.values.size]) },
                )
            }
            if (notificationAccess != null) {
                item {
                    YggRow(
                        "Notification access",
                        if (def.options.isEmpty()) Modifier.focusRequester(first) else Modifier,
                        detail = "Lets Now playing read what is playing in any app",
                        trailing = if (notificationAccess) "Allowed" else "Allow",
                        trailingColor = if (notificationAccess) YggTheme.colors.accent else YggTheme.colors.textMuted,
                        onClick = onGrantAccess,
                    )
                }
            }
            if (def.options.isEmpty() && notificationAccess == null) {
                item { YggRow("No settings", Modifier.focusRequester(first).padding(0.dp), detail = "${def.title} has nothing to change") }
            }
        }
    }
}
