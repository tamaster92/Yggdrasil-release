package dev.yggdrasil.featuresearch

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTextField
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.Game

/** Search: on-screen keyboard and the top matches on the bottom screen; the first match is shown large on top. */
@Composable
fun SearchScreen(
    query: String,
    results: List<Game>,
    onQuery: (String) -> Unit,
    onOpen: (Game) -> Unit,
    onFocusResult: (Game) -> Unit,
    modifier: Modifier = Modifier,
) {
    // With the handheld keyboard up only one row fits above it, so show one rather than a row cut in half.
    val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    YggPage("Search", listOf(Hint("B", "Back"), Hint("A", "Open")), modifier) {
        YggTextField(query, onQuery, "Type a title…")
        Text("${results.size} matches", style = YggTheme.type.label, color = YggTheme.colors.textMuted)
        results.take(if (keyboardUp) 1 else MAX_SHOWN).forEach { g ->
            YggRow(g.title, onFocus = { onFocusResult(g) }, onClick = { onOpen(g) })
        }
    }
}

private const val MAX_SHOWN = 2
