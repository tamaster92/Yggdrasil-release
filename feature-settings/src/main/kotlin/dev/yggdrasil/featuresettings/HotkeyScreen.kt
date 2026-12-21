package dev.yggdrasil.featuresettings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme

/**
 * Settings > Controls > a hotkey: shows the combination, records a new one from the controller, or resets it. The overlay hotkey needs
 * the accessibility service ([showService]); the launcher shortcuts only work on Yggdrasil's own screens and do not.
 */
@Suppress("LongParameterList")
@Composable
fun HotkeyScreen(
    current: String,
    defaultLabel: String,
    listening: Boolean,
    held: String,
    message: String,
    serviceOn: Boolean,
    onRecord: () -> Unit,
    onReset: () -> Unit,
    onOpenAccessibility: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Overlay hotkey",
    opens: String = "Opens the overlay",
    detail: String = "While a game runs, hold these buttons together",
    showService: Boolean = true,
) {
    val first = remember { FocusRequester() }
    YggPage(title, listOf(Hint("B", "Back"), Hint("A", "Select")), modifier, firstFocus = first) {
        YggList {
            item { YggRow(opens, detail = detail, trailing = current) }
            item {
                YggRow(
                    if (listening) "Listening" else "Record a new combination",
                    Modifier.focusRequester(first),
                    detail =
                        when {
                            listening && held.isNotEmpty() -> "Holding: $held. Let go to save."
                            message.isNotEmpty() -> message
                            showService -> "Press A, then hold two or more buttons together and let go"
                            else -> "Press A, then hold the buttons together and let go"
                        },
                    trailing = if (listening) "Press the buttons" else "Record",
                    trailingColor = YggTheme.colors.accent,
                    // Stays clickable while listening, so the row keeps the focus when the listening ends.
                    onClick = { if (!listening) onRecord() },
                )
            }
            item { YggRow("Reset to $defaultLabel", trailing = "Reset", onClick = onReset) }
            if (showService) {
                item {
                    YggRow(
                        "Accessibility service",
                        detail = "Needed to see the buttons while a game is in front",
                        trailing = if (serviceOn) "On" else "Turn on",
                        trailingColor = if (serviceOn) YggTheme.colors.accent else YggTheme.colors.textMuted,
                        onClick = { if (!serviceOn) onOpenAccessibility() },
                    )
                }
            }
        }
    }
}
