package dev.yggdrasil.featurehome

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.GameCover
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.HintBar
import dev.yggdrasil.core.design.LocalFocusMemory
import dev.yggdrasil.core.design.RefocusAfterPopup
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.Format
import dev.yggdrasil.core.model.Game
import kotlinx.coroutines.delay

val GameTabs = listOf("Overview", "Achievements", "Playtime", "Details")

/** Seconds played on each of the last seven days, oldest first, with a one-letter name for each day. */
data class WeekPlay(val labels: List<String>, val seconds: List<Int>)

private val NoWeek = WeekPlay(listOf("M", "T", "W", "T", "F", "S", "S"), List(7) { 0 })

data class GameActions(
    val onBack: () -> Unit,
    val onPlay: () -> Unit,
    val onFavourite: () -> Unit,
    val onTab: (Int) -> Unit,
    val onFocusSlot: (Int) -> Unit = {},
)

/** Bottom screen of the game page: cover, Resume, emulator line and five tabs (LB and RB switch). */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun GameScreen(
    game: Game,
    tab: Int,
    actions: GameActions,
    modifier: Modifier = Modifier,
    focusSlot: Int = 0,
    week: WeekPlay = NoWeek,
    trophyLines: List<String>? = null,
    /** The time-to-beat line, shown under Details when there is one. */
    timeToBeat: String? = null,
    /** The platform's name, shown under Details. */
    systemName: String = "",
    /** Inside the platform popup: no page background or hint bar, a smaller cover, and a line that names where B goes. */
    backLabel: String? = null,
    /** How far the right stick is pushed (-1 up, 1 down); the Overview text scrolls with it. */
    stickY: () -> Float = { 0f },
) {
    val inPopup = backLabel != null
    val coverW = if (inPopup) POPUP_COVER_W else COVER_W
    val coverH = if (inPopup) POPUP_COVER_H else COVER_H
    // Slot 0 is Play, 1 the star, 2 and up the tabs. The slot is remembered so a screen swap keeps the cursor where it was.
    val requesters = remember { List(2 + GameTabs.size) { FocusRequester() } }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(windowFocused) {
        if (!windowFocused) return@LaunchedEffect
        delay(FOCUS_DELAY_MS)
        inputMode.requestInputMode(InputMode.Keyboard)
        runCatching { requesters[focusSlot.coerceIn(0, requesters.lastIndex)].requestFocus() }
    }

    RefocusAfterPopup { requesters[focusSlot.coerceIn(0, requesters.lastIndex)] }
    val memory = LocalFocusMemory.current

    fun slot(i: Int) =
        Modifier.focusRequester(requesters[i]).onFocusChanged { if (it.isFocused && memory?.isQuiet() != true) actions.onFocusSlot(i) }
    val frame =
        if (inPopup) {
            modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp)
        } else {
            modifier.fillMaxSize().background(YggTheme.colors.ground).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)
        }
    Column(frame) {
        if (backLabel != null) {
            Text(
                "◀ $backLabel",
                Modifier.padding(bottom = 6.dp).pointerInput(Unit) { detectTapGestures { actions.onBack() } },
                style = YggTheme.type.label.copy(fontSize = 12.sp),
                color = YggTheme.colors.textMuted,
            )
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GameCover(game, Modifier.size(width = coverW, height = coverH))
            Column(Modifier.weight(1f).height(coverH), verticalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(game.title, style = YggTheme.type.heading.copy(fontSize = 18.sp), color = YggTheme.colors.text, maxLines = 2)
                    Text(
                        listOf(
                            game.genre,
                            game.year.takeIf {
                                it > 0
                            }?.toString().orEmpty(),
                        ).filter { it.isNotEmpty() }.joinToString(
                            " · ",
                        ),
                        style = YggTheme.type.label,
                        color = YggTheme.colors.textMuted,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(PLAY_GAP), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.weight(1f).height(44.dp).then(slot(0))
                            .yggFocusable(onClick = actions.onPlay, background = YggTheme.colors.accent, cornerRadius = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Play",
                            style = YggTheme.type.heading.copy(fontSize = 14.sp),
                            color = YggTheme.colors.surface,
                        )
                    }
                    Box(
                        Modifier.size(44.dp).then(slot(1)).yggFocusable(onClick = actions.onFavourite, cornerRadius = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (game.favourite) "★" else "☆",
                            color = YggTheme.colors.accent,
                            style = YggTheme.type.heading.copy(fontSize = 20.sp),
                        )
                    }
                }
            }
        }
        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GameTabs.forEachIndexed { i, name -> YggChip(name, i == tab, { actions.onTab(i) }, slot(2 + i)) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { TabBody(game, tab, week, trophyLines, timeToBeat, systemName, stickY) }
        if (!inPopup) HintBar(listOf(Hint("B", "Back"), Hint("LB RB", "Tabs"), Hint("A", "Play"), Hint("Y", "Options")))
    }
}

private val COVER_W = 120.dp
private val COVER_H = 170.dp
private val POPUP_COVER_W = 92.dp
private val POPUP_COVER_H = 130.dp

@Composable
private fun TabBody(
    game: Game,
    tab: Int,
    week: WeekPlay,
    trophyLines: List<String>?,
    timeToBeat: String?,
    systemName: String,
    stickY: () -> Float,
) {
    when (tab) {
        0 -> ScrollingText(game.description.ifBlank { "No description yet." }, stickY)

        1 ->
            Lines(
                trophyLines ?: listOf(
                    "${game.trophyLabel} unlocked",
                    "Warden Slayer · 15 pts",
                    "First Pilgrimage · 10 pts",
                    "More on the Achievements screen",
                ),
            )
        2 -> PlaytimeTab(game, week)
        else ->
            Lines(
                listOfNotNull(
                    systemName.ifBlank { null }?.let { "Platform: $it" },
                    game.genre.ifBlank { null }?.let { "Genre: $it" },
                    game.developer.ifBlank { null }?.let { "Developer: $it" },
                    game.publisher.ifBlank { null }?.let { "Publisher: $it" },
                    game.releasedLabel.ifBlank { null }?.let { "Released: $it" },
                    timeToBeat?.let { "Time to beat: $it" },
                    if (game.rating > 0f) "Rating: ${"%.1f".format(game.rating)} / 5" else null,
                ),
            )
    }
}

/** Playtime tab: the total, then the last seven days as bars. */
@Composable
private fun PlaytimeTab(game: Game, week: WeekPlay) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(game.playedLine, style = YggTheme.type.body.copy(fontSize = 14.sp), color = YggTheme.colors.textSoft)
        Text("Last 7 days · ${Format.duration(week.seconds.sum())}", style = YggTheme.type.label, color = YggTheme.colors.textMuted)
        Row(
            Modifier.fillMaxWidth().height(90.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            val most = (week.seconds.maxOrNull() ?: 0).coerceAtLeast(1)
            week.seconds.forEachIndexed { i, v ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().height((if (v > 0) (v * 70f / most).coerceAtLeast(2f) else 0f).dp)
                            .background(YggTheme.colors.accent, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                    )
                    Text(
                        week.labels.getOrElse(i) { "" },
                        style = YggTheme.type.label.copy(fontSize = 11.sp),
                        color = YggTheme.colors.textMuted,
                    )
                }
            }
        }
    }
}

/** Text that scrolls while the right stick is held up or down, faster the further it is pushed. */
@Composable
private fun ScrollingText(text: String, stickY: () -> Float) {
    val scroll = rememberScrollState()
    LaunchedEffect(text) {
        var last = 0L
        while (true) {
            delay(SCROLL_TICK_MS)
            val now = System.nanoTime()
            val y = stickY()
            if (kotlin.math.abs(y) > SCROLL_DEADZONE && last != 0L) {
                scroll.scrollBy(y * SCROLL_PX_PER_SECOND * (now - last) / NANOS_PER_SECOND)
            }
            last = now
        }
    }
    Column(Modifier.fillMaxHeight().verticalScroll(scroll)) {
        Text(text, style = YggTheme.type.body.copy(fontSize = 14.sp), color = YggTheme.colors.textSoft)
    }
}

private const val SCROLL_TICK_MS = 16L
private const val SCROLL_DEADZONE = 0.2f
private const val SCROLL_PX_PER_SECOND = 900f
private const val NANOS_PER_SECOND = 1_000_000_000f

@Composable
private fun Lines(lines: List<String>) {
    Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { Text(it, style = YggTheme.type.body.copy(fontSize = 14.sp), color = YggTheme.colors.textSoft) }
    }
}

private const val FOCUS_DELAY_MS = 250L

/** Wider than the focus grow of the Play button, so a focused Play never slides under the star. */
private val PLAY_GAP = 16.dp
