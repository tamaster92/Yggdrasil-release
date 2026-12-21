package dev.yggdrasil.featurelibrary

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.HealthIssue
import dev.yggdrasil.core.model.SetupFolders

/** Library: counts, then scan, tools and the health summary. */
@Suppress("LongParameterList")
@Composable
fun LibraryScreen(
    systems: Int,
    games: Int,
    health: List<HealthIssue>,
    onScan: () -> Unit,
    onTools: () -> Unit,
    onCollections: () -> Unit,
    onHealth: () -> Unit,
    onSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    val open = health.count { !it.fixed }
    YggPage("Library", listOf(Hint("B", "Back"), Hint("A", "Open")), modifier, "$systems systems · $games games", first) {
        YggList {
            item {
                YggRow(
                    "Scan now",
                    Modifier.focusRequester(first),
                    detail = "Look for new and changed games",
                    trailing = "Run",
                    onClick = onScan,
                )
            }
            item { YggRow("Collections", detail = "Favourites, Backlog, Co-op", onClick = onCollections) }
            item { YggRow("Library tools", detail = "Folders, import and export, scrape queue, fix unmatched", onClick = onTools) }
            item {
                YggRow(
                    "Setup wizard",
                    detail = "Permissions, game folders, emulators and accounts",
                    trailing = "Run again",
                    onClick = onSetup,
                )
            }
            item {
                YggRow(
                    "Health check",
                    detail = if (open == 0) "All clear" else "$open issues found",
                    trailing = if (open == 0) "Good" else "Review",
                    trailingColor = if (open == 0) YggTheme.colors.accent else YggTheme.colors.danger,
                    onClick = onHealth,
                )
            }
        }
    }
}

/** Health check: six issues, per-row fix, Fix all, Run again. */
@Composable
fun HealthScreen(
    issues: List<HealthIssue>,
    onFix: (String) -> Unit,
    onFixAll: () -> Unit,
    onRunAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    YggPage("Health check", listOf(Hint("B", "Back"), Hint("A", "Fix")), modifier, "${issues.count { !it.fixed }} issues", first) {
        YggList {
            item { YggRow("Fix all", Modifier.focusRequester(first), trailing = "Run", onClick = onFixAll) }
            for (i in issues) {
                item(key = i.id) {
                    YggRow(
                        i.title,
                        detail = i.detail,
                        trailing = if (i.fixed) "Fixed" else "Fix",
                        trailingColor = if (i.fixed) YggTheme.colors.accent else YggTheme.colors.textMuted,
                        onClick = { if (!i.fixed) onFix(i.id) },
                    )
                }
            }
            item { YggRow("Run again", trailing = "Check", onClick = onRunAgain) }
        }
    }
}

/** The real scrape queue, when there is one: what to show and what the row does. */
data class ScrapeUi(val detail: String, val running: Boolean, val progress: Float, val onToggle: () -> Unit)

/** The real game folders, when there are some: what was found and the switch for each. */
data class ToolsFolders(val state: SetupFolders, val onToggle: (String) -> Unit)

/**
 * Library tools: folder switches, the scrape queue and (in the sample data) unmatched files and an export row.
 * With [folders] and [scrape] given it shows the real folders and queue, and leaves out the sample-only rows.
 */
@Composable
fun LibraryToolsScreen(
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier,
    scrape: ScrapeUi? = null,
    folders: ToolsFolders? = null,
) {
    val first = remember { FocusRequester() }
    val sampleFolders = remember { androidx.compose.runtime.mutableStateListOf(true, true, false) }
    var running by remember { androidx.compose.runtime.mutableStateOf(false) }
    var progress by remember { androidx.compose.runtime.mutableFloatStateOf(0.35f) }
    val unmatched = remember { androidx.compose.runtime.mutableStateListOf("saturn_disc2.bin", "unknown_rom.zip", "game (copy).iso") }
    androidx.compose.runtime.LaunchedEffect(running) {
        while (running && progress < 1f) {
            kotlinx.coroutines.delay(TICK_MS)
            progress = (progress + STEP).coerceAtMost(1f)
            if (progress >= 1f) {
                running = false
                onToast("Scrape finished")
            }
        }
    }
    YggPage("Library tools", listOf(Hint("B", "Back"), Hint("A", "Toggle / Run")), modifier, firstFocus = first) {
        YggList {
            if (folders != null) {
                val rows = folders.state.rows
                if (rows.isEmpty()) {
                    item {
                        YggRow(
                            if (folders.state.searching) "Looking for game folders" else "No game folders found",
                            Modifier.focusRequester(first),
                            detail = "Put games in a folder named after the system, such as Roms/snes",
                        )
                    }
                }
                items(rows.size) { i ->
                    val row = rows[i]
                    YggRow(
                        row.path,
                        if (i == 0) Modifier.focusRequester(first) else Modifier,
                        detail = "${row.volume}: ${row.games} games in ${row.systems} systems",
                        trailing = if (row.included) "Scanning" else "Off",
                        trailingColor = if (row.included) YggTheme.colors.accent else YggTheme.colors.textMuted,
                        onClick = { folders.onToggle(row.path) },
                    )
                }
            } else {
                val names = listOf("/storage/sd/Roms", "/storage/emulated/0/Games", "/storage/sd/Old")
                items(names.size) { i ->
                    YggRow(
                        names[i],
                        if (i == 0) Modifier.focusRequester(first) else Modifier,
                        trailing = if (sampleFolders[i]) "Scanning" else "Off",
                        trailingColor = if (sampleFolders[i]) YggTheme.colors.accent else YggTheme.colors.textMuted,
                        onClick = { sampleFolders[i] = !sampleFolders[i] },
                    )
                }
            }
            item {
                YggRow(
                    "Scrape queue",
                    detail = scrape?.detail ?: "${(progress * 100).toInt()}% of 14 systems",
                    trailing = if (scrape?.running ?: running) "Pause" else "Start",
                    onClick = { if (scrape != null) scrape.onToggle() else running = !running },
                )
            }
            item { dev.yggdrasil.core.design.YggProgress(scrape?.progress ?: progress, Modifier.padding(horizontal = 14.dp)) }
            if (scrape == null) {
                item {
                    YggRow("Export library", detail = "Copy the library file to Downloads", trailing = "Export", onClick = {
                        onToast("Exported to Downloads")
                    })
                }
                items(unmatched.toList()) { f ->
                    YggRow("Fix: $f", detail = "Suggested: Saturn Drift", trailing = "Accept", onClick = {
                        unmatched.remove(f)
                    })
                }
            }
        }
    }
}

private const val TICK_MS = 400L
private const val STEP = 0.04f

/** Collections: Favourites, Backlog, Co-op. */
@Composable
fun CollectionsScreen(items: List<Pair<String, String>>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val first = remember { FocusRequester() }
    YggPage("Collections", listOf(Hint("B", "Back"), Hint("A", "Open")), modifier, firstFocus = first) {
        YggList {
            items(items.size) { i ->
                YggRow(
                    items[i].second,
                    if (i == 0) Modifier.focusRequester(first) else Modifier,
                    onClick = { onOpen(items[i].first) },
                )
            }
        }
    }
}

/** One collection's games in order. Y opens the in-a-collection options. */
@Composable
fun CollectionScreen(
    name: String,
    sort: String,
    games: List<Pair<String, String>>,
    onOpen: (String) -> Unit,
    onFocus: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    YggPage(name, listOf(Hint("B", "Back"), Hint("A", "Open"), Hint("Y", "Options")), modifier, "${games.size} games · $sort", first) {
        YggList {
            items(games.size, key = { games[it].first }) { i ->
                YggRow(
                    "${i + 1}. ${games[i].second}",
                    if (i == 0) Modifier.focusRequester(first) else Modifier,
                    onFocus = { onFocus(games[i].first) },
                    onClick = { onOpen(games[i].first) },
                )
            }
        }
    }
}
