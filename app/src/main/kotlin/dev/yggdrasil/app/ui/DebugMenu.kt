package dev.yggdrasil.app.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yggdrasil.app.DebugFlags
import dev.yggdrasil.app.ShizukuStatus
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme

/** Debug menu: jump to any screen, force launch errors. Opened with Start. */
@Composable
fun DebugMenu(c: HostContext, modifier: Modifier = Modifier) {
    val first = remember { FocusRequester() }
    val errors = listOf(null, "notinstalled", "bios", "file")
    val labels = listOf("None", "Not installed", "BIOS missing", "File missing")
    val current = errors.indexOf(c.launchError).coerceAtLeast(0)
    YggPage("Debug", listOf(Hint("B", "Back"), Hint("A", "Go / Change")), modifier, "Test build only", first) {
        YggList {
            item {
                YggRow(
                    "Force launch error",
                    Modifier.focusRequester(first),
                    trailing = labels[current],
                    trailingColor = YggTheme.colors.accent,
                    onClick = { c.store.setLaunchError(errors[(current + 1) % errors.size]) },
                )
            }
            item { toggle("Empty states", c.flags.emptyStates) { c.store.updateFlags { f -> f.copy(emptyStates = !f.emptyStates) } } }
            item {
                val sizes = listOf(40, 400, 2500)
                val now = c.games.size.takeIf { it in sizes } ?: 400
                YggRow("Library size", trailing = "$now games", trailingColor = YggTheme.colors.accent, onClick = {
                    c.library.setSize(sizes[(sizes.indexOf(now) + 1) % sizes.size])
                })
            }
            item {
                val fake by c.store.control.useFake.collectAsStateWithLifecycle()
                toggle("Use fake library", fake) { c.store.control.setUseFake(!fake) }
            }
            item {
                val watching by c.themeStore.watching.collectAsStateWithLifecycle()
                val reloads by c.themeStore.reloads.collectAsStateWithLifecycle()
                YggRow(
                    "Reload themes when files change",
                    detail = "Edit a theme or widget file and Home updates. Reloaded $reloads times.",
                    trailing = if (watching) "On" else "Off",
                    trailingColor = if (watching) YggTheme.colors.accent else YggTheme.colors.textMuted,
                    onClick = { c.themeStore.setWatching(!watching) },
                )
            }
            item {
                val shizuku by c.store.launcher.shizuku.status.collectAsStateWithLifecycle()
                YggRow(
                    "Shizuku (lets Quit close games)",
                    trailing =
                        when (shizuku) {
                            ShizukuStatus.Ready -> "Ready"
                            ShizukuStatus.NeedsPermission -> "Allow"
                            ShizukuStatus.NotRunning -> "Not running"
                        },
                    trailingColor = if (shizuku == ShizukuStatus.Ready) YggTheme.colors.accent else YggTheme.colors.danger,
                    onClick = { c.store.launcher.shizuku.requestPermission() },
                )
            }
            item {
                YggRow("Load sample RetroAchievements data", trailing = "Load", onClick = {
                    c.store.ra.loadSample()
                    c.store.toast("Sample achievements added to the first two games")
                })
                YggRow("Remove sample RetroAchievements data", trailing = "Remove", onClick = {
                    c.store.ra.clearSample()
                    c.store.toast("Sample achievements removed")
                })
                YggRow("Scraper accounts", trailing = "Open", onClick = { c.store.go(dev.yggdrasil.core.model.Route("scrapers")) })
            }
            item {
                val granted by c.store.control.allFilesGranted.collectAsStateWithLifecycle()
                YggRow(
                    "Access to all files",
                    trailing = if (granted) "Granted" else "Allow",
                    trailingColor = if (granted) YggTheme.colors.accent else YggTheme.colors.danger,
                    onClick = { if (!granted) c.probeActions.onAllFilesPermission() },
                )
            }
            item {
                YggRow(
                    "Scan ROMs now",
                    detail = c.store.control.romRoot().path,
                    trailing = "Scan",
                    onClick = { c.store.scanLibrary() },
                )
            }
            item { toggle("Offline", c.flags.offline) { c.store.updateFlags { f -> f.copy(offline = !f.offline) } } }
            item {
                toggle(
                    "Health issues present",
                    c.contentState.health.any {
                        !it.fixed
                    },
                ) { c.content.setHealthPresent(!c.contentState.health.any { !it.fixed }) }
            }
            item {
                YggRow("Play boot animation", detail = "Both screens, any button skips it", trailing = "Play", onClick = {
                    c.store.boot.replay(android.os.SystemClock.elapsedRealtime())
                })
            }
            item {
                YggRow("Export feedback notes", detail = "${c.store.feedbackStore.count()} notes", trailing = "Export", onClick = {
                    c.store.toast(if (c.store.feedbackStore.export()) "Copied to Downloads" else "No notes yet")
                })
            }
            item {
                YggRow("Reset all fake state", trailing = "Reset", trailingColor = YggTheme.colors.danger, onClick = {
                    c.content.resetAll()
                    c.library.setSize(400)
                    c.store.updateFlags { DebugFlags() }
                    c.store.setLaunchError(null)
                    c.themeStore.set(dev.yggdrasil.core.model.ThemeSettings())
                    c.themeStore.setWatching(false)
                    c.store.toast("Everything reset")
                })
            }
            items(Jumps) { (label, path) -> YggRow("Go to $label", onClick = { c.store.go(dev.yggdrasil.core.model.Route(path)) }) }
        }
    }
}

@Composable
private fun toggle(title: String, on: Boolean, onClick: () -> Unit) =
    YggRow(
        title,
        trailing = if (on) "On" else "Off",
        trailingColor = if (on) YggTheme.colors.accent else YggTheme.colors.textMuted,
        onClick = onClick,
    )

private val Jumps =
    listOf(
        "Launch a game" to "launch/g-ashen-meridian",
        "Playtime" to "playtime",
        "First run (setup wizard)" to "setup",
        "Theme editor" to "theme",
        "Companion" to "companion/g-tidebreaker",
        "Overlay" to "overlay/g-ashen-meridian",
        "Emulator profile" to "emulators/nethersx2/profile",
        "Health check" to "library/health",
        "Library tools" to "library/tools",
        "Collections" to "library/collections",
        "Search" to "search",
        "Edit home" to "edithome",
        "Transfer" to "transfer",
        "Hardware probes (M0)" to "debug",
    )
