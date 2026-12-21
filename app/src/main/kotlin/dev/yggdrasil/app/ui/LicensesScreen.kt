package dev.yggdrasil.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.yggdrasil.app.LicenseCatalog
import dev.yggdrasil.app.LicenseEntry
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.Route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Settings > About > Licences: Yggdrasil's own licence, then the fonts and libraries it ships with. */
@Composable
fun LicensesScreen(c: HostContext, modifier: Modifier = Modifier) {
    val first = remember { FocusRequester() }
    YggPage(
        "Licences",
        listOf(Hint("B", "Back"), Hint("A", "Read")),
        modifier,
        note = "Yggdrasil is free software. These are the licences of what it is made of.",
        firstFocus = first,
    ) {
        YggList {
            LicenseCatalog.groups.forEachIndexed { g, group ->
                item(key = "group-$group") {
                    Text(
                        group,
                        style = YggTheme.type.label,
                        color = YggTheme.colors.accent,
                        modifier = Modifier.padding(start = 14.dp, top = 6.dp),
                    )
                }
                LicenseCatalog.inGroup(group).forEachIndexed { i, entry ->
                    item(key = entry.id) {
                        YggRow(
                            entry.name,
                            if (g == 0 && i == 0) Modifier.focusRequester(first) else Modifier,
                            detail = entry.licence,
                            onClick = { c.store.go(Route("licenses/${entry.id}")) },
                        )
                    }
                }
            }
        }
    }
}

/** The full text of one licence, a paragraph at a time so Up and Down scroll it. */
@Composable
fun LicenseTextScreen(entry: LicenseEntry, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    val paragraphs by produceState(emptyList<String>(), entry.asset) {
        value =
            withContext(Dispatchers.IO) {
                runCatching { context.assets.open("licenses/${entry.asset}").bufferedReader().use { it.readText() } }
                    .getOrDefault("The licence text could not be read.")
                    .replace("\r\n", "\n")
                    .split(Regex("\n\\s*\n"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            }
    }
    YggPage(entry.name, listOf(Hint("B", "Back")), modifier, note = entry.licence, firstFocus = first) {
        YggList {
            paragraphs.forEachIndexed { i, text ->
                item(key = i) {
                    Text(
                        text,
                        style = YggTheme.type.label,
                        color = YggTheme.colors.text,
                        modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).yggFocusable().padding(12.dp),
                    )
                }
            }
        }
    }
}
