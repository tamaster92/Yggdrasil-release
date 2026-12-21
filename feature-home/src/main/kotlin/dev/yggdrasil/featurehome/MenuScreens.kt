package dev.yggdrasil.featurehome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.HintBar
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import kotlinx.coroutines.delay

/** The X-menu destinations, in the order of the XMenu mockup. */
val XMenuItems = listOf("Apps", "Achievements", "Settings", "Emulators", "Library", "Search", "Edit home", "Transfer")

/** Bottom screen of the X menu: a 2 x 4 grid. B returns. */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun XMenuScreen(initialIndex: Int, onOpen: (String) -> Unit, onFocus: (Int) -> Unit, modifier: Modifier = Modifier) {
    val requesters = remember { List(XMenuItems.size) { FocusRequester() } }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(windowFocused) {
        if (!windowFocused) return@LaunchedEffect
        delay(150L)
        inputMode.requestInputMode(InputMode.Keyboard)
        runCatching { requesters[initialIndex.coerceIn(0, requesters.lastIndex)].requestFocus() }
    }
    Column(modifier.fillMaxSize().background(YggTheme.colors.ground).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)) {
        Text("Menu", style = YggTheme.type.title, color = YggTheme.colors.accent)
        Column(Modifier.weight(1f).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            XMenuItems.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEachIndexed { col, label ->
                        val index = row * 2 + col
                        Box(
                            Modifier.weight(1f).fillMaxSize()
                                .focusRequester(requesters[index])
                                .onFocusChanged { if (it.isFocused) onFocus(index) }
                                .yggFocusable(onClick = { onOpen(label) }, cornerRadius = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, style = YggTheme.type.heading.copy(fontSize = 18.sp), color = YggTheme.colors.text)
                        }
                    }
                }
            }
        }
        HintBar(listOf(Hint("B", "Back"), Hint("A", "Open")))
    }
}

/** Stand-in for screens built in later M1 steps, so every route is reachable and B works. */
@Composable
fun PlaceholderScreen(title: String, note: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(YggTheme.colors.ground).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = YggTheme.type.title, color = YggTheme.colors.accent)
                Text(note, style = YggTheme.type.body, color = YggTheme.colors.textMuted)
                Box(Modifier.height(8.dp))
                Box(
                    Modifier.yggFocusable(onClick = onBack).padding(horizontal = 24.dp, vertical = 12.dp),
                ) { Text("Back", style = YggTheme.type.heading, color = YggTheme.colors.text) }
            }
        }
        HintBar(listOf(Hint("B", "Back")))
    }
}
