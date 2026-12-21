package dev.yggdrasil.featuretrophies

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggProgress
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.GameTrophies

private val FakeLauncher =
    listOf(
        "First launch" to true,
        "Ten games played" to true,
        "Night owl" to false,
        "Collector: 100 games" to false,
        "Theme maker" to false,
    )

/** Trophies: per-game progress (RetroAchievements) or launcher achievements. A opens a game's list. */
@Composable
fun TrophiesScreen(
    games: List<GameTrophies>,
    gameTitle: (String) -> String,
    tab: Int,
    onTab: (Int) -> Unit,
    onOpen: (GameTrophies) -> Unit,
    onPlaytime: () -> Unit,
    onFocus: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onProfile: (() -> Unit)? = null,
    launcher: List<dev.yggdrasil.core.model.LauncherAchievement>? = null,
    emptyHint: String = "",
) {
    val first = remember { FocusRequester() }
    YggPage("Achievements", listOf(Hint("B", "Back"), Hint("LB RB", "Switch"), Hint("A", "Open")), modifier, firstFocus = first) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YggChip("RetroAchievements", tab == 0, { onTab(0) }, Modifier.focusRequester(first))
            YggChip("Yggdrasil", tab == 1, { onTab(1) })
        }
        YggList {
            item { YggRow("Playtime stats", detail = "Week, month, year, all time", onClick = onPlaytime) }
            if (onProfile != null) item { YggRow("Profile", detail = "Points, mastered games and totals", onClick = onProfile) }
            if (tab == 0 && games.isEmpty() && emptyHint.isNotBlank()) item { YggRow("No achievements yet", detail = emptyHint) }
            if (tab == 0) {
                items(games, key = { it.gameId }) { g ->
                    Column {
                        YggRow(
                            gameTitle(g.gameId),
                            detail = "${g.unlocked} / ${g.trophies.size} · ${g.trophies.filter { it.unlocked }.sumOf { it.points }} points",
                            onFocus = { onFocus(g.gameId) },
                            onClick = { onOpen(g) },
                        )
                        YggProgress(
                            g.unlocked.toFloat() / g.trophies.size.coerceAtLeast(1),
                            Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                        )
                    }
                }
            } else {
                if (launcher == null) {
                    items(FakeLauncher) { (title, done) ->
                        YggRow(
                            title,
                            trailing = if (done) "Unlocked" else "Locked",
                            trailingColor = if (done) YggTheme.colors.accent else YggTheme.colors.textMuted,
                        )
                    }
                } else {
                    val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                    items(launcher, key = { it.id }) { a ->
                        YggRow(
                            a.title,
                            detail = if (a.unlocked) a.description else "${a.description} · ${a.current} / ${a.target}",
                            trailing = if (a.unlocked) date.format(java.util.Date(a.unlockedAt)) else "Locked",
                            trailingColor = if (a.unlocked) YggTheme.colors.accent else YggTheme.colors.textMuted,
                        )
                    }
                }
            }
        }
    }
}

/** One game's trophy list. */
@Composable
fun TrophyListScreen(title: String, game: GameTrophies, modifier: Modifier = Modifier) {
    val first = remember { FocusRequester() }
    YggPage(title, listOf(Hint("B", "Back")), modifier, "${game.unlocked} of ${game.trophies.size} unlocked", first) {
        YggList {
            items(game.trophies, key = { it.id }) { t ->
                YggRow(
                    t.title,
                    if (t.id == game.trophies.first().id) Modifier.focusRequester(first) else Modifier,
                    detail = if (t.description.isBlank()) "${t.points} points" else "${t.description} · ${t.points} points",
                    trailing = if (t.unlocked) t.dateText else "Locked",
                    trailingColor = if (t.unlocked) YggTheme.colors.accent else YggTheme.colors.textMuted,
                    onClick = {},
                )
            }
        }
    }
}

/** The person's totals across every game with achievements. */
data class TrophyProfile(
    val user: String,
    val games: Int,
    val mastered: Int,
    val earned: Int,
    val total: Int,
    val points: Int,
    val launcherUnlocked: Int = 0,
    val launcherTotal: Int = 0,
)

@Composable
fun TrophyProfileScreen(profile: TrophyProfile, modifier: Modifier = Modifier) {
    val first = remember { FocusRequester() }
    YggPage("Profile", listOf(Hint("B", "Back")), modifier, profile.user.ifBlank { "RetroAchievements" }, first) {
        YggList {
            item { YggRow("Points earned", Modifier.focusRequester(first), trailing = "${profile.points}") }
            item { YggRow("Achievements earned", trailing = "${profile.earned} of ${profile.total}") }
            item { YggRow("Games with achievements", trailing = "${profile.games}") }
            item { YggRow("Mastered games", detail = "Every achievement earned", trailing = "${profile.mastered}") }
            if (profile.launcherTotal > 0) {
                item { YggRow("Launcher achievements", trailing = "${profile.launcherUnlocked} of ${profile.launcherTotal}") }
            }
        }
    }
}
