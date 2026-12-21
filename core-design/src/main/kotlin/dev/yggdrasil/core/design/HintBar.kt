package dev.yggdrasil.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One control hint, for example button "X" with label "Menu". */
data class Hint(val button: String, val label: String)

/** True when A and B are swapped (Settings > Controls > Invert A and B), so the hint bar shows the button that now does the job. */
val LocalButtonsSwapped = compositionLocalOf { false }

/** The one hint bar used by every screen. Each screen passes the actions it currently supports. */
@Composable
fun HintBar(hints: List<Hint>, modifier: Modifier = Modifier) {
    val swapped = LocalButtonsSwapped.current
    Row(
        modifier.fillMaxWidth().height(28.dp).padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hints.forEach { hint ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val button = if (swapped) hint.button.replace("A", "\u0000").replace("B", "A").replace("\u0000", "B") else hint.button
                val shape = if (button.length > 1) RoundedCornerShape(10.dp) else CircleShape
                Box(
                    Modifier.defaultMinSize(
                        minWidth = 20.dp,
                        minHeight = 20.dp,
                    ).background(YggTheme.colors.surfaceHigh, shape).padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(button, style = YggTheme.type.label.copy(fontSize = 11.sp), color = YggTheme.colors.text)
                }
                Text(hint.label, style = YggTheme.type.label.copy(fontSize = 12.sp), color = YggTheme.colors.textMuted)
            }
        }
    }
}

/** A filter chip. Gold when selected. */
@Composable
fun YggChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, focusable: Boolean = true) {
    val bg = if (selected) YggTheme.colors.accent else YggTheme.colors.surfaceHigh
    val fg = if (selected) YggTheme.colors.surface else YggTheme.colors.textSoft
    Box(
        (
            if (focusable) {
                modifier.yggFocusable(onClick = onClick, background = bg, cornerRadius = 18.dp)
            } else {
                modifier.background(bg, RoundedCornerShape(18.dp)).pointerInput(Unit) { detectTapGestures { onClick() } }
            }
        ).padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = YggTheme.type.label, color = fg)
    }
}
