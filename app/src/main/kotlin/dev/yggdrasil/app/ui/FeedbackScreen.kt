package dev.yggdrasil.app.ui

import android.os.Build
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.yggdrasil.app.BuildConfig
import dev.yggdrasil.app.FeedbackResult
import dev.yggdrasil.core.data.feedback.FeedbackDevice
import dev.yggdrasil.core.data.feedback.FeedbackGame
import dev.yggdrasil.core.data.feedback.FeedbackReport
import dev.yggdrasil.core.data.feedback.FeedbackType
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggButton
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTextField
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.FocusedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings > About > Send feedback: a type, a note, and a list of what may be attached. The preview is the report itself, so what
 * is shown is exactly what goes out.
 */
@Composable
fun FeedbackScreen(c: HostContext, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    var type by remember { mutableStateOf(FeedbackType.Bug) }
    var note by remember { mutableStateOf(c.store.takeFeedbackDraft()) }
    var withDevice by remember { mutableStateOf(true) }
    var withScreen by remember { mutableStateOf(true) }
    var withGame by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val sender = c.store.feedbackSender
    val focus = c.shell.focus
    val game = (focus as? FocusedItem.Game)?.let { f -> c.games.firstOrNull { it.id == f.id } }
    val gameInfo =
        game?.let {
            val platform = c.library.systems.firstOrNull { s -> s.id == it.systemId }?.name ?: it.systemId
            FeedbackGame(platform, c.store.launcher.emulatorName(it.systemId, it.path.substringAfterLast('.', "")))
        }
    val report =
        FeedbackReport(
            type,
            note,
            device =
                if (withDevice) {
                    FeedbackDevice(
                        BuildConfig.VERSION_NAME,
                        Build.MODEL,
                        Build.VERSION.RELEASE,
                        c.store.screenCount(),
                    )
                } else {
                    null
                },
            screen = if (withScreen) c.store.feedbackOrigin() else null,
            game = if (withGame) gameInfo else null,
        )
    val ready = note.isNotBlank() && !sending
    YggPage(
        "Send feedback",
        listOf(Hint("B", "Back"), Hint("A", "Select")),
        modifier,
        note = "Goes to the Yggdrasil developer as a GitHub issue. Nothing else is sent: no logins, no file paths, no game list.",
        firstFocus = first,
    ) {
        YggList {
            item {
                YggRow(
                    "Kind",
                    Modifier.focusRequester(first),
                    detail = "Press A to change",
                    trailing = type.label,
                    trailingColor = YggTheme.colors.accent,
                    onClick = { type = FeedbackType.entries[(type.ordinal + 1) % FeedbackType.entries.size] },
                )
            }
            item {
                YggTextField(
                    note,
                    { note = it },
                    "What happened, or what would you like?",
                    Modifier.background(YggTheme.colors.surface, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
                    maxLength = FeedbackReport.MAX_NOTE,
                    imeAction = EditorInfo.IME_ACTION_DONE,
                )
            }
            item { Attach("App and device", "Version, device model, Android, screens", withDevice) { withDevice = !withDevice } }
            item { Attach("Where I was", c.store.feedbackOrigin(), withScreen) { withScreen = !withScreen } }
            if (gameInfo != null) {
                item {
                    Attach(
                        "The game in front",
                        "${gameInfo.platform} on ${gameInfo.emulator}, never its title",
                        withGame,
                    ) { withGame = !withGame }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    YggButton(
                        if (sending) "Sending…" else "Send",
                        {
                            if (ready && sender.hasRelay()) {
                                sending = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) { sender.send(report) }
                                    sending = false
                                    when (result) {
                                        FeedbackResult.Sent -> {
                                            c.store.toast("Sent. Thank you")
                                            c.store.dispatch(dev.yggdrasil.core.model.ShellEvent.Back)
                                        }
                                        is FeedbackResult.Failed -> c.store.toast(result.message + ". You can still use Share instead")
                                        FeedbackResult.NoRelay -> Unit
                                    }
                                }
                            } else if (ready) {
                                c.store.toast("This build cannot send. Use Share instead")
                            } else if (!sending) {
                                c.store.toast("Write a note first")
                            }
                        },
                    )
                    YggButton(
                        "Share instead",
                        { if (ready) c.store.shareFeedback(report) else c.store.toast("Write a note first") },
                        primary = false,
                    )
                }
            }
            item {
                Text(
                    report.markdown().ifBlank { "Your note shows here" },
                    style = YggTheme.type.label,
                    color = YggTheme.colors.textMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun Attach(title: String, detail: String, on: Boolean, onToggle: () -> Unit) {
    YggRow(
        title,
        detail = detail,
        trailing = if (on) "Included" else "Left out",
        trailingColor = if (on) YggTheme.colors.accent else YggTheme.colors.textMuted,
        onClick = onToggle,
    )
}
