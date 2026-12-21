package dev.yggdrasil.featureplaytime

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.Format
import dev.yggdrasil.core.model.PlaytimeRange

private val RangeNames = listOf("Week", "Month", "Year", "All time")
private const val BAR_AREA_DP = 70f

/** Playtime: range chips, a bar chart (A on a bar shows its value), then by system or by game. */
@Composable
fun PlaytimeScreen(ranges: List<PlaytimeRange>, modifier: Modifier = Modifier) {
    val first = remember { FocusRequester() }
    var range by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(-1) }
    var byGameMode by remember { mutableIntStateOf(0) }
    val current = ranges.getOrNull(range)
    YggPage("Playtime", listOf(Hint("B", "Back"), Hint("A", "Select")), modifier, firstFocus = first) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RangeNames.forEachIndexed { i, name ->
                YggChip(name, i == range, {
                    range = i
                    selected = -1
                }, if (i == 0) Modifier.focusRequester(first) else Modifier)
            }
        }
        if (current == null) {
            Text("Loading…", style = YggTheme.type.body, color = YggTheme.colors.textMuted)
            return@YggPage
        }
        val bars = current.barSeconds
        val most = (bars.maxOrNull() ?: 0).coerceAtLeast(1)
        Text(
            if (selected in bars.indices) {
                "${current.barLabels[selected]}: ${Format.duration(bars[selected])}"
            } else {
                "Total ${Format.duration(current.totalSeconds)}"
            },
            style = YggTheme.type.heading,
            color = YggTheme.colors.accent,
        )
        Row(
            Modifier.fillMaxWidth().height(110.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEachIndexed { i, v ->
                Column(
                    Modifier.weight(1f).yggFocusable(onClick = { selected = i }, cornerRadius = 8.dp).padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.fillMaxWidth().height((if (v > 0) (BAR_AREA_DP * v / most).coerceAtLeast(2f) else 0f).dp)
                            .background(if (i == selected) YggTheme.colors.text else YggTheme.colors.accent, RoundedCornerShape(5.dp)),
                    )
                    Text(current.barLabels[i], style = YggTheme.type.label.copy(fontSize = 11.sp), color = YggTheme.colors.textMuted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YggChip("By system", byGameMode == 0, { byGameMode = 0 })
            YggChip("By game", byGameMode == 1, { byGameMode = 1 })
        }
        val rows = if (byGameMode == 0) current.bySystem else current.byGame
        if (rows.isEmpty()) {
            Text("No play time in this period yet.", style = YggTheme.type.body, color = YggTheme.colors.textMuted)
        } else {
            YggList(Modifier.weight(1f)) {
                items(rows) { (name, seconds) -> YggRow(name, trailing = Format.duration(seconds)) }
            }
        }
    }
}
