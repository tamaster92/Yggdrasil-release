package dev.yggdrasil.featurehome

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.AppIcon
import dev.yggdrasil.core.design.LocalScreenKey
import dev.yggdrasil.core.design.StrokeIcon
import dev.yggdrasil.core.design.YggLevelRow
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import kotlinx.coroutines.delay

/** Which side of the screen a popup opened from the hotbar's side buttons covers. */
enum class PopupSide { Left, Right }

/**
 * The dimmed backdrop and a panel over one half of the screen. Like [PopupFrame] it stops above the hotbar, which stays visible, and
 * tapping outside closes it.
 */
@Composable
fun SidePopupFrame(side: PopupSide, onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val left = side == PopupSide.Left
    Box(modifier.fillMaxSize().background(Color(0xCC050506)).pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Box(
            Modifier
                .align(if (left) Alignment.CenterStart else Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(PANEL_WIDTH)
                .padding(
                    start = if (left) 16.dp else 6.dp,
                    end = if (left) 6.dp else 16.dp,
                    top = 12.dp,
                    bottom = POPUP_BOTTOM,
                )
                .clip(RoundedCornerShape(20.dp))
                .background(YggTheme.colors.popup)
                .pointerInput(Unit) { detectTapGestures { } },
        ) { content() }
    }
}

private const val PANEL_WIDTH = 0.5f
private const val FIRST_FOCUS_MS = 120L

/** The three levels the quick settings popup shows, in percent. [topBlocked] means the system setting cannot be written yet. */
data class QuickLevels(val top: Int, val bottom: Int, val volume: Int, val topBlocked: Boolean)

/**
 * Whether Wi-Fi and Bluetooth are on. [canSwitch] says whether this app may switch them (through Shizuku); when it may not, the rows
 * open Android's own panel instead.
 */
data class QuickRadios(val wifi: Boolean, val bluetooth: Boolean, val canSwitch: Boolean)

/** Sliders and shortcuts: what you reach for most without leaving Home. Left and Right change a level in steps of ten percent. */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Suppress("LongParameterList")
fun QuickSettingsPanel(
    levels: QuickLevels,
    radios: QuickRadios,
    onTop: (Int) -> Unit,
    onBottom: (Int) -> Unit,
    onVolume: (Int) -> Unit,
    onSwap: () -> Unit,
    onWifi: () -> Unit,
    onBluetooth: () -> Unit,
    modifier: Modifier = Modifier,
    /** The row to focus, which the host keeps so the popup lands on the same row after it moves to the other screen. */
    initialRow: Int = 0,
    onRow: (Int) -> Unit = {},
) {
    val rows = remember { List(QUICK_ROWS) { FocusRequester() } }
    // After Swap the popup is drawn in a window that is not focused yet, so the focus waits for the window.
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(windowFocused) {
        if (!windowFocused) return@LaunchedEffect
        delay(FIRST_FOCUS_MS)
        // Right after Swap the window is in touch mode, where a row cannot take focus or show its ring.
        inputMode.requestInputMode(InputMode.Keyboard)
        runCatching { rows[initialRow.coerceIn(0, QUICK_ROWS - 1)].requestFocus() }
    }
    // The popup keeps its own row (see [initialRow]) instead of the shared list memory.
    CompositionLocalProvider(LocalScreenKey provides "") {
        Column(modifier.fillMaxSize()) {
            PanelTitle("Quick settings")
            YggList(Modifier.weight(1f)) {
                item {
                    YggLevelRow(
                        "Top brightness",
                        levels.top,
                        onTop,
                        Modifier.focusRequester(rows[0]),
                        detail = if (levels.topBlocked) "Needs Change system settings (Setup, Permissions)" else null,
                        showHint = false,
                        onFocus = { onRow(0) },
                    )
                }
                item {
                    YggLevelRow(
                        "Bottom brightness",
                        levels.bottom,
                        onBottom,
                        Modifier.focusRequester(rows[1]),
                        showHint = false,
                        onFocus = { onRow(1) },
                    )
                }
                item {
                    YggLevelRow(
                        "Volume",
                        levels.volume,
                        onVolume,
                        Modifier.focusRequester(rows[2]),
                        showHint = false,
                        onFocus = { onRow(2) },
                    )
                }
                item {
                    YggRow(
                        "Swap screens",
                        Modifier.focusRequester(rows[3]),
                        trailing = "Swap",
                        onFocus = { onRow(3) },
                        onClick = onSwap,
                    )
                }
                item { RadioRow("Wi-Fi", radios.wifi, radios.canSwitch, onWifi, Modifier.focusRequester(rows[4]), { onRow(4) }) }
                item {
                    RadioRow(
                        "Bluetooth",
                        radios.bluetooth,
                        radios.canSwitch,
                        onBluetooth,
                        Modifier.focusRequester(rows[5]),
                        { onRow(5) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RadioRow(title: String, on: Boolean, canSwitch: Boolean, onClick: () -> Unit, modifier: Modifier, onFocus: () -> Unit) {
    YggRow(
        title,
        modifier,
        detail = if (canSwitch) null else "Needs Shizuku to switch here: opens Android's panel",
        trailing =
            if (!canSwitch) {
                "Open"
            } else if (on) {
                "On"
            } else {
                "Off"
            },
        trailingColor = if (canSwitch && on) YggTheme.colors.accent else YggTheme.colors.textMuted,
        onFocus = onFocus,
        onClick = onClick,
    )
}

private const val QUICK_ROWS = 6

/** An app in the Tools popup. */
data class ToolApp(val pkg: String, val name: String, val update: Boolean = false)

/**
 * The Tools popup: the apps you put there, in a grid, with a plus tile at the end that adds more. [onFocus] reports the focused app,
 * or null on the plus tile, so the top screen can show it.
 */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun ToolsPanel(
    apps: List<ToolApp>,
    onOpen: (ToolApp) -> Unit,
    onAdd: () -> Unit,
    onFocus: (ToolApp?) -> Unit,
    modifier: Modifier = Modifier,
    /** The tile to focus, kept by the host so the popup lands on the same tile after it moves to the other screen. */
    initialTile: Int = 0,
    onTile: (Int) -> Unit = {},
) {
    val tiles: List<ToolApp?> = apps + null
    val requesters = remember(tiles.size) { List(tiles.size) { FocusRequester() } }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(windowFocused) {
        if (!windowFocused) return@LaunchedEffect
        delay(FIRST_FOCUS_MS)
        inputMode.requestInputMode(InputMode.Keyboard)
        runCatching { requesters[initialTile.coerceIn(0, requesters.size - 1)].requestFocus() }
    }
    Column(modifier.fillMaxSize()) {
        PanelTitle(
            "Tools",
            if (apps.isEmpty()) {
                "Press the plus to add apps"
            } else {
                val count = if (apps.size == 1) "1 app" else "${apps.size} apps"
                val updates = apps.count { it.update }
                if (updates > 0) "$count \u00b7 $updates to update" else count
            },
        )
        LazyVerticalGrid(
            GridCells.Fixed(TOOL_COLUMNS),
            Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(tiles.size, key = { tiles[it]?.pkg ?: "add" }) { index ->
                val app = tiles[index]
                ToolTile(
                    app,
                    Modifier.focusRequester(requesters[index]),
                    onClick = { if (app == null) onAdd() else onOpen(app) },
                    onFocus = {
                        onTile(index)
                        onFocus(app)
                    },
                )
            }
        }
    }
}

private const val TOOL_COLUMNS = 3

@Composable
private fun ToolTile(app: ToolApp?, modifier: Modifier, onClick: () -> Unit, onFocus: () -> Unit) {
    Box(
        modifier.aspectRatio(1f).onFocusChanged { if (it.isFocused) onFocus() }.yggFocusable(onClick = onClick, cornerRadius = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (app == null) {
                StrokeIcon(HomeIcons.PLUS, 24f, YggTheme.colors.textMuted, Modifier.size(34.dp))
            } else {
                Box(contentAlignment = Alignment.TopEnd) {
                    AppIcon(app.pkg, Modifier.size(40.dp)) {}
                    if (app.update) Box(Modifier.size(10.dp).background(YggTheme.colors.accent, CircleShape))
                }
            }
            Text(
                app?.name ?: "Add app",
                Modifier.padding(horizontal = 6.dp),
                color = if (app == null) YggTheme.colors.textMuted else YggTheme.colors.text,
                style = YggTheme.type.label.copy(fontSize = 11.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PanelTitle(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 2.dp)) {
        Text(title, color = YggTheme.colors.text, style = YggTheme.type.heading.copy(fontSize = 16.sp))
        if (subtitle != null) Text(subtitle, color = YggTheme.colors.textMuted, style = YggTheme.type.label.copy(fontSize = 12.sp))
    }
}
