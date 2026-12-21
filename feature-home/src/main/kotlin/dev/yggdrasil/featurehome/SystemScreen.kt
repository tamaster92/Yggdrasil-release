package dev.yggdrasil.featurehome

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.yggdrasil.core.design.GameCover
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.HintBar
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameFilter
import dev.yggdrasil.core.model.GameSystem
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sign

data class SystemActions(
    val onBack: () -> Unit,
    val onOpenGame: (String) -> Unit,
    val onFilter: (GameFilter) -> Unit,
    val onIndex: (Int) -> Unit,
)

/** Bottom screen of a system: filter chips and the cover-flow carousel. [games] is already filtered. */
@Composable
fun SystemScreen(
    system: GameSystem,
    games: List<Game>,
    filter: GameFilter,
    index: Int,
    actions: SystemActions,
    modifier: Modifier = Modifier,
) {
    val safeIndex = index.coerceIn(0, (games.size - 1).coerceAtLeast(0))
    val current = games.getOrNull(safeIndex)
    Column(modifier.fillMaxSize().background(YggTheme.colors.ground).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                system.name,
                Modifier.weight(1f),
                color = YggTheme.colors.text,
                style = YggTheme.type.heading.copy(fontSize = 16.sp),
            )
            Text(
                if (filter == GameFilter.All) "${system.gameCount} games" else "${games.size} shown",
                style = YggTheme.type.label.copy(fontSize = 12.sp),
                color = YggTheme.colors.textMuted,
            )
        }
        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GameFilter.entries.forEach { YggChip(it.label, it == filter, { actions.onFilter(it) }, focusable = false) }
        }
        if (current == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No games match this filter", style = YggTheme.type.body, color = YggTheme.colors.textMuted)
            }
        } else {
            CoverFlow(games, safeIndex, actions, Modifier.weight(1f))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(current.title, style = YggTheme.type.heading.copy(fontSize = 16.sp), color = YggTheme.colors.text)
                Text(
                    (if (current.played) "${current.playtimeLabel} played" else "Not played yet") + " · ${current.achievementsLine}",
                    style = YggTheme.type.label.copy(fontSize = 12.sp),
                    color = YggTheme.colors.textMuted,
                )
            }
        }
        HintBar(listOf(Hint("B", "Back"), Hint("LB RB", "Filter"), Hint("A", "Open"), Hint("Y", "Options")))
    }
}

/** 3D-ish carousel. Left and right glide the covers, A opens the centre cover, tapping a side cover brings it forward. */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal fun CoverFlow(games: List<Game>, index: Int, actions: SystemActions, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val density = LocalDensity.current.density
    val requester = remember { FocusRequester() }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val inputMode = LocalInputModeManager.current
    val sounds = dev.yggdrasil.core.design.LocalUiSounds.current
    LaunchedEffect(windowFocused) {
        if (!windowFocused) return@LaunchedEffect
        delay(FOCUS_DELAY_MS)
        inputMode.requestInputMode(InputMode.Keyboard)
        runCatching { requester.requestFocus() }
    }
    val position by animateFloatAsState(index.toFloat(), spring(dampingRatio = 0.8f, stiffness = 300f), label = "coverflow")
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionLeft ->
                            (index > 0).also {
                                if (it) {
                                    sounds.play(dev.yggdrasil.core.design.UiSound.Focus)
                                    actions.onIndex(index - 1)
                                }
                            }
                        Key.DirectionRight ->
                            (index < games.lastIndex).also {
                                if (it) {
                                    sounds.play(dev.yggdrasil.core.design.UiSound.Focus)
                                    actions.onIndex(index + 1)
                                }
                            }
                        Key.DirectionCenter, Key.Enter ->
                            true.also {
                                sounds.play(dev.yggdrasil.core.design.UiSound.Select)
                                actions.onOpenGame(games[index].id)
                            }
                        else -> false
                    }
                }
            }
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        // Fill the height the page gives the carousel (up to a cap so the fan still fits across), instead of a fixed small size.
        val k = (maxHeight.value * HEIGHT_FILL / COVER_H).coerceIn(1f, MAX_GROW)
        val first = floor(position).toInt() - VISIBLE
        for (i in first..(first + 2 * VISIBLE + 1)) {
            val game = games.getOrNull(i) ?: continue
            val d = i - position
            val a = abs(d).coerceAtMost(MAX_FAN)
            val s = sign(d)
            val near = (1f - abs(d)).coerceIn(0f, 1f)
            val x = k * SPREAD * (if (a < 1f) s * a * SIDE_START else s * (SIDE_START + (a - 1f) * SIDE_STEP))
            val ring = YggTheme.colors.accent.copy(alpha = near)
            GameCover(
                game,
                Modifier
                    .size(width = (COVER_W * k).dp, height = (COVER_H * k).dp)
                    .zIndex(20f - abs(d))
                    .offset(x = x.dp)
                    .graphicsLayer {
                        rotationY = -s * 58f * (1f - near)
                        cameraDistance = 12f * density
                        alpha = if (abs(d) > VISIBLE - 1) (VISIBLE - abs(d)).coerceIn(0f, 1f) else 1f
                        val dim = 1f - 0.12f * a
                        scaleX = dim
                        scaleY = dim
                    }
                    .border((if (focused) 3.dp else 2.dp) * near, ring, RoundedCornerShape(12.dp))
                    .clickable {
                        sounds.play(if (i == index) dev.yggdrasil.core.design.UiSound.Select else dev.yggdrasil.core.design.UiSound.Focus)
                        if (i == index) actions.onOpenGame(game.id) else actions.onIndex(i)
                    },
            )
        }
    }
}

private const val VISIBLE = 4
private const val COVER_W = 130f
private const val COVER_H = 184f
private const val HEIGHT_FILL = 0.94f
private const val MAX_GROW = 1.6f
private const val SPREAD = 0.7f
private const val MAX_FAN = 3f
private const val SIDE_START = 140f
private const val SIDE_STEP = 50f
private const val FOCUS_DELAY_MS = 250L
