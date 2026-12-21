package dev.yggdrasil.featurehome

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.FocusMemory
import dev.yggdrasil.core.design.GameCover
import dev.yggdrasil.core.design.LocalFocusMemory
import dev.yggdrasil.core.design.RefocusAfterPopup
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameFilter
import dev.yggdrasil.core.model.PopupView
import kotlinx.coroutines.delay

/** What the platform popup can do. The handlers are handed to the shell while the list is showing, so LB, RB and Start reach it. */
data class PopupActions(
    val onClose: () -> Unit,
    val onOpenGame: (String) -> Unit,
    val onView: (PopupView) -> Unit,
    val onFilter: (GameFilter) -> Unit,
    val onIndex: (Int) -> Unit,
    val setTabHandler: (((Int) -> Boolean)?) -> Unit = {},
    val setStartHandler: ((() -> Boolean)?) -> Unit = {},
)

/** The dimmed backdrop and the panel a popup lives in. The panel stops above the hotbar, which stays visible. Tapping outside closes it. */
@Composable
fun PopupFrame(onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().background(Color(0xCC050506)).pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = POPUP_BOTTOM)
                .clip(RoundedCornerShape(20.dp))
                .background(YggTheme.colors.popup)
                .pointerInput(Unit) { detectTapGestures { } },
        ) { content() }
    }
}

internal val POPUP_BOTTOM = 92.dp

/** A platform's or folder's games in the popup: view chips and filter on top, then the grid, carousel or list. [games] is filtered. */
@Composable
fun PlatformPopup(
    title: String,
    total: Int,
    games: List<Game>,
    view: PopupView,
    filter: GameFilter,
    index: Int,
    actions: PopupActions,
    modifier: Modifier = Modifier,
) {
    val safeIndex = index.coerceIn(0, (games.size - 1).coerceAtLeast(0))
    val current = rememberUpdatedState(Pair(view, filter))
    DisposableEffect(Unit) {
        actions.setTabHandler { delta ->
            val n = PopupView.entries.size
            actions.onView(PopupView.entries[(current.value.first.ordinal + delta + n) % n])
            true
        }
        actions.setStartHandler {
            actions.onFilter(GameFilter.entries[(current.value.second.ordinal + 1) % GameFilter.entries.size])
            true
        }
        onDispose {
            actions.setTabHandler(null)
            actions.setStartHandler(null)
        }
    }
    Column(modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = YggTheme.colors.text, style = YggTheme.type.heading.copy(fontSize = 16.sp))
            Text(
                if (filter == GameFilter.All) "$total games" else "${games.size} shown",
                style = YggTheme.type.label.copy(fontSize = 12.sp),
                color = YggTheme.colors.textMuted,
            )
        }
        Row(
            Modifier.padding(top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PopupView.entries.forEach { YggChip(it.label, it == view, { actions.onView(it) }, focusable = false) }
            Box(Modifier.weight(1f))
            YggChip("Filter: ${filter.label}", false, {
                actions.onFilter(GameFilter.entries[(filter.ordinal + 1) % GameFilter.entries.size])
            }, focusable = false)
        }
        if (games.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No games match this filter", style = YggTheme.type.body, color = YggTheme.colors.textMuted)
            }
        } else {
            val body = Modifier.weight(1f).fillMaxWidth()
            when (view) {
                PopupView.Grid -> GridBody(games, safeIndex, actions, body)
                PopupView.List -> ListBody(games, safeIndex, actions, body)
                PopupView.Carousel -> CarouselBody(games, safeIndex, actions, body)
            }
        }
    }
}

private fun quiet(memory: FocusMemory?): Boolean = memory?.isQuiet() == true

/** Puts focus on the remembered game once the list has scrolled to it, and only the first time the view shows. */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun rememberStartFocus(index: Int, scroll: suspend (Int) -> Unit): FocusRequester {
    val requester = remember { FocusRequester() }
    // Whenever the window gets focus back (after a pop-up or another app), the cursor goes to where it is now, not where it started.
    val latest by rememberUpdatedState(index)
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(windowFocused) {
        if (!windowFocused) return@LaunchedEffect
        scroll(latest)
        delay(FOCUS_DELAY_MS)
        inputMode.requestInputMode(InputMode.Keyboard)
        runCatching { requester.requestFocus() }
    }
    return requester
}

@Composable
private fun GridBody(games: List<Game>, index: Int, actions: PopupActions, modifier: Modifier) {
    val memory = LocalFocusMemory.current
    val state: LazyGridState = rememberLazyGridState(initialFirstVisibleItemIndex = index)
    val requester = rememberStartFocus(index) { state.scrollToItem(it) }
    RefocusAfterPopup { requester }
    LazyVerticalGrid(
        GridCells.Adaptive(GRID_MIN),
        modifier,
        state,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(games, key = { _, g -> g.id }) { i, game ->
            GameCover(
                game,
                Modifier
                    .aspectRatio(COVER_RATIO)
                    .then(if (i == index) Modifier.focusRequester(requester) else Modifier)
                    .onFocusChanged { if (it.isFocused && !quiet(memory)) actions.onIndex(i) }
                    .yggFocusable(onClick = { actions.onOpenGame(game.id) }, cornerRadius = 12.dp)
                    .clip(RoundedCornerShape(12.dp)),
                showTitle = false,
            )
        }
    }
}

@Composable
private fun ListBody(games: List<Game>, index: Int, actions: PopupActions, modifier: Modifier) {
    val memory = LocalFocusMemory.current
    val state: LazyListState = rememberLazyListState(initialFirstVisibleItemIndex = index)
    val requester = rememberStartFocus(index) { state.scrollToItem(it) }
    RefocusAfterPopup { requester }
    LazyColumn(modifier, state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(games, key = { _, g -> g.id }) { i, game ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(ROW_HEIGHT)
                    .then(if (i == index) Modifier.focusRequester(requester) else Modifier)
                    .onFocusChanged { if (it.isFocused && !quiet(memory)) actions.onIndex(i) }
                    .yggFocusable(onClick = { actions.onOpenGame(game.id) }, cornerRadius = 12.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameCover(game, Modifier.size(width = 36.dp, height = 50.dp).clip(RoundedCornerShape(6.dp)), showTitle = false)
                Text(
                    game.title,
                    Modifier.weight(1f),
                    color = YggTheme.colors.text,
                    style = YggTheme.type.heading.copy(fontSize = 15.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (game.played) game.playtimeLabel else "—",
                    style = YggTheme.type.label.copy(fontSize = 12.sp),
                    color = YggTheme.colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun CarouselBody(games: List<Game>, index: Int, actions: PopupActions, modifier: Modifier) {
    val current = games[index]
    Column(modifier) {
        CoverFlow(
            games,
            index,
            SystemActions(onBack = actions.onClose, onOpenGame = actions.onOpenGame, onFilter = {}, onIndex = actions.onIndex),
            Modifier.weight(1f),
        )
        Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                current.title,
                style = YggTheme.type.heading.copy(fontSize = 16.sp),
                color = YggTheme.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                (if (current.played) "${current.playtimeLabel} played" else "Not played yet") + " · ${current.achievementsLine}",
                style = YggTheme.type.label.copy(fontSize = 12.sp),
                color = YggTheme.colors.textMuted,
            )
        }
    }
}

private val GRID_MIN = 96.dp
private val ROW_HEIGHT = 62.dp
private const val COVER_RATIO = 0.7f
private const val FOCUS_DELAY_MS = 250L
