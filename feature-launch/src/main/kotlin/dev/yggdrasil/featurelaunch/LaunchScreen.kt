package dev.yggdrasil.featurelaunch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggButton
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggProgress
import dev.yggdrasil.core.design.YggTheme
import kotlinx.coroutines.delay

/** Why a launch can fail. Forced from the debug menu. */
enum class LaunchError(val key: String, val heading: String, val body: String, val action: String) {
    NotInstalled("notinstalled", "Emulator not installed", "NetherSX2 is needed for this game.", "Install NetherSX2"),
    BiosMissing("bios", "BIOS missing", "PS2 games need a BIOS file in the BIOS folder.", "Choose BIOS folder"),
    FileMissing("file", "Game file missing", "The file was moved or the card is out.", "Rescan library"),
    StartFailed("failed", "Could not start", "NetherSX2 did not accept the game.", "Try again"),
    ;

    companion object {
        fun from(key: String?) = entries.firstOrNull { it.key == key }
    }
}

/** Fake launch: progress for about two seconds, then a placeholder "game running" screen with the overlay hotkey hint. */
@Composable
fun LaunchScreen(
    gameTitle: String,
    emulator: String,
    error: LaunchError?,
    onFix: (LaunchError) -> Unit,
    onChooseEmulator: () -> Unit,
    onQuit: () -> Unit,
    onOverlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var progress by remember { mutableFloatStateOf(0f) }
    var running by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(error) {
        progress = 0f
        running = false
        if (error != null) return@LaunchedEffect
        while (progress < 1f) {
            delay(TICK_MS)
            progress += STEP
        }
        running = true
    }
    val hints = if (error != null || running) listOf(Hint("B", "Back"), Hint("A", "Select")) else listOf(Hint("B", "Cancel"))
    YggPage(
        if (error != null) {
            "Cannot launch"
        } else if (running) {
            "Running"
        } else {
            "Launching"
        },
        hints,
        modifier,
        gameTitle,
        if (error != null || running) first else null,
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when {
                error != null -> {
                    Text(error.heading, style = YggTheme.type.heading.copy(fontSize = 22.sp), color = YggTheme.colors.danger)
                    Text(error.body.replace("NetherSX2", emulator), style = YggTheme.type.body, color = YggTheme.colors.textMuted)
                    YggButton(error.action.replace("NetherSX2", emulator), { onFix(error) }, Modifier.focusRequester(first))
                    YggButton("Choose another emulator", onChooseEmulator, primary = false)
                }
                running -> {
                    Text("$gameTitle is running on $emulator", style = YggTheme.type.heading, color = YggTheme.colors.text)
                    Text(
                        "Open the overlay with your hotkey (Select + Y unless you changed it) or the button below.",
                        style = YggTheme.type.body,
                        color = YggTheme.colors.textMuted,
                    )
                    YggButton("Open overlay", onOverlay, Modifier.focusRequester(first))
                    YggButton("Quit game", onQuit, danger = true)
                }
                else -> {
                    Text("Starting $emulator…", style = YggTheme.type.heading, color = YggTheme.colors.text)
                    YggProgress(progress)
                }
            }
        }
    }
}

private const val TICK_MS = 100L
private const val STEP = 0.05f
