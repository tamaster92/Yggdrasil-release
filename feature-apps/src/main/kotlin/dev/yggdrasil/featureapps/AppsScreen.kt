package dev.yggdrasil.featureapps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.AppIcon
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.rememberFocus
import dev.yggdrasil.core.design.rememberYggGridState
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.AppInfo

/**
 * Apps: a grid of installed apps. System apps are hidden until the chip is switched on. With [marked] set it becomes the Android
 * games picker: a tick shows on every marked app and A marks or unmarks the one in focus. [onChooseGames] adds the chip that opens it.
 */
@Composable
fun AppsScreen(
    apps: List<AppInfo>,
    showSystem: Boolean,
    onToggleSystem: () -> Unit,
    onOpen: (AppInfo) -> Unit,
    onFocus: (AppInfo?) -> Unit,
    modifier: Modifier = Modifier,
    showHidden: Boolean = false,
    onToggleHidden: () -> Unit = {},
    marked: Set<String>? = null,
    onChooseGames: (() -> Unit)? = null,
    /** The page title while [marked] is set, which says what the marks are for. */
    pickTitle: String = "Choose Android games",
) {
    val shown = apps.filter { (showSystem || !it.system) && (showHidden || !it.hidden) }
    val first = remember { FocusRequester() }
    val picking = marked != null
    val title = if (picking) pickTitle else "Apps"
    val hints = listOf(Hint("B", "Back"), Hint("A", if (picking) "Mark" else "Open"), Hint("Y", "Options"))
    val subtitle = if (picking) "${marked?.size ?: 0} marked" else "${shown.size} apps"
    YggPage(title, hints, modifier, subtitle, first) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YggChip(
                if (showSystem) "System apps shown" else "Show system apps",
                showSystem,
                onToggleSystem,
                Modifier.focusRequester(first).onFocusChanged { if (it.isFocused) onFocus(null) },
            )
            if (onChooseGames != null && !picking) {
                YggChip(
                    "Choose Android games",
                    false,
                    onChooseGames,
                    Modifier.onFocusChanged { if (it.isFocused) onFocus(null) },
                )
            }
            if (showHidden || apps.any { it.hidden }) {
                YggChip(
                    if (showHidden) "Hidden apps shown" else "Show hidden apps",
                    showHidden,
                    onToggleHidden,
                    Modifier.onFocusChanged { if (it.isFocused) onFocus(null) },
                )
            }
        }
        LazyVerticalGrid(
            GridCells.Fixed(4),
            state = rememberYggGridState(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(shown, key = { it.id }) { app ->
                Column(
                    Modifier.fillMaxWidth().rememberFocus(app.id.hashCode()).onFocusChanged {
                        if (it.isFocused) onFocus(app)
                    }.yggFocusable(onClick = { onOpen(app) }, cornerRadius = 14.dp).padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        AppIcon(app.id, Modifier.size(52.dp).aspectRatio(1f).clip(RoundedCornerShape(14.dp))) {
                            Box(
                                Modifier.size(
                                    52.dp,
                                ).aspectRatio(1f).background(Color.hsv(app.hue, 0.45f, 0.55f), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) { Text(app.name.take(1), style = YggTheme.type.title.copy(fontSize = 26.sp), color = YggTheme.colors.text) }
                        }
                        if (marked != null && app.id in marked) {
                            Box(
                                Modifier.size(20.dp).background(YggTheme.colors.accent, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) { Text("✓", style = YggTheme.type.label.copy(fontSize = 13.sp), color = YggTheme.colors.ground) }
                        }
                    }
                    Text(app.name, style = YggTheme.type.label.copy(fontSize = 12.sp), color = YggTheme.colors.text, maxLines = 1)
                    Text("${app.sizeMb} MB", style = YggTheme.type.label.copy(fontSize = 10.sp), color = YggTheme.colors.textMuted)
                }
            }
        }
    }
}
