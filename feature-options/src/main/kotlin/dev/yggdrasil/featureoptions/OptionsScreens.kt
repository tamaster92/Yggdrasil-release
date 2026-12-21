package dev.yggdrasil.featureoptions

import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggButton
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTextField
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.OptionsMenu
import kotlinx.coroutines.delay

/** The Options menu: a panel over the bottom screen. The caller handles B. */
@Composable
fun OptionsOverlay(menu: OptionsMenu, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val first = remember { FocusRequester() }
    LaunchedEffect(menu) {
        delay(FOCUS_DELAY_MS)
        runCatching { first.requestFocus() }
    }
    Box(modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth(0.8f).fillMaxHeight(0.92f).background(YggTheme.colors.popup, RoundedCornerShape(20.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(menu.context.uppercase(), style = YggTheme.type.label, color = YggTheme.colors.accent)
            Text(menu.title, style = YggTheme.type.heading.copy(fontSize = 18.sp), color = YggTheme.colors.text, maxLines = 1)
            YggList(Modifier.weight(1f)) {
                itemsIndexed(menu.items) { i, item ->
                    YggRow(
                        item.label,
                        if (i == 0) Modifier.focusRequester(first) else Modifier,
                        trailingColor = if (item.danger) YggTheme.colors.danger else YggTheme.colors.textMuted,
                        trailing = if (item.danger) "!" else null,
                        onClick = { onPick(i) },
                    )
                }
            }
        }
    }
}

/** Pick one or several from a list: Choose art, Change emulator, Add to collection, Match an app. */
@Composable
fun ChoiceFlowScreen(
    title: String,
    note: String,
    options: List<String>,
    selected: Set<String>,
    multi: Boolean,
    onToggle: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    YggPage(title, listOf(Hint("B", "Back"), Hint("A", "Choose")), modifier, note, first) {
        YggList(Modifier.weight(1f)) {
            items(options) { o ->
                YggRow(
                    o,
                    if (o == options.first()) Modifier.focusRequester(first) else Modifier,
                    trailing = if (o in selected) (if (multi) "In" else "Selected") else null,
                    trailingColor = YggTheme.colors.accent,
                    onClick = { onToggle(o) },
                )
            }
        }
        YggButton("Done", onDone)
    }
}

/** One row of Edit details: its name, what it shows now, and the grey hint shown while it is empty. */
data class DetailField(val label: String, val value: String, val hint: String)

private const val SHOWN_CHARS = 36

/**
 * Edit details: a row per field of the game's Details tab. A opens one on the handheld's keyboard, Save keeps what was typed.
 * [problem] says what is wrong with a typed value, or null; [setBack] lets B close the field being typed in before it leaves the screen.
 */
@Suppress("LongParameterList")
@Composable
fun EditDetailsScreen(
    title: String,
    fields: List<DetailField>,
    problem: (label: String, value: String) -> String?,
    onSave: (List<String>) -> Unit,
    onReset: () -> Unit,
    onProblem: (String) -> Unit,
    setBack: ((() -> Boolean)?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val values = remember { fields.map { it.value }.toMutableStateList() }
    var editing by remember { mutableStateOf<Int?>(null) }
    DisposableEffect(editing) {
        setBack(
            if (editing != null) {
                (
                    {
                        editing = null
                        true
                    }
                )
            } else {
                null
            },
        )
        onDispose { setBack(null) }
    }
    val open = editing
    if (open != null) {
        YggPage("Edit details", listOf(Hint("B", "Back"), Hint("A", "Done")), modifier, fields[open].label) {
            YggTextField(
                values[open],
                { values[open] = it },
                fields[open].hint,
                imeAction = EditorInfo.IME_ACTION_DONE,
                onDone = { editing = null },
            )
            YggRow("Done", onClick = { editing = null })
        }
        return
    }
    val first = remember { FocusRequester() }
    YggPage("Edit details", listOf(Hint("B", "Back"), Hint("A", "Edit")), modifier, title, first) {
        YggList(Modifier.weight(1f)) {
            itemsIndexed(fields) { n, f ->
                val shown = values[n].trim()
                YggRow(
                    f.label,
                    if (n == 0) Modifier.focusRequester(first) else Modifier,
                    trailing = if (shown.isEmpty()) "Empty" else shown.take(SHOWN_CHARS) + if (shown.length > SHOWN_CHARS) "…" else "",
                    trailingColor = YggTheme.colors.accent,
                    onClick = { editing = n },
                )
            }
            item { YggRow("Reset to scraped", detail = "Drops everything typed for this game", onClick = onReset) }
        }
        YggButton("Save", {
            val bad = fields.indices.firstNotNullOfOrNull { problem(fields[it].label, values[it].trim()) }
            if (bad != null) onProblem(bad) else onSave(values.toList())
        })
    }
}

/** Reorder a collection: sort chips, then pick a row with A and move it with up and down. */
@Composable
fun ReorderScreen(
    name: String,
    titles: List<String>,
    sort: String,
    sorts: List<String>,
    onSort: (String) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = remember { FocusRequester() }
    var grabbed by remember { mutableStateOf<Int?>(null) }
    YggPage("Reorder $name", listOf(Hint("B", "Back"), Hint("A", "Pick up / drop"), Hint("↑↓", "Move")), modifier, "Sort: $sort", first) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sorts.forEachIndexed { i, s -> YggChip(s, s == sort, { onSort(s) }, if (i == 0) Modifier.focusRequester(first) else Modifier) }
        }
        YggList(Modifier.weight(1f)) {
            items(titles.size, key = { titles[it] }) { i ->
                val isGrabbed = grabbed == i
                YggRow(
                    "${i + 1}. ${titles[i]}",
                    trailing = if (isGrabbed) "Moving" else null,
                    trailingColor = YggTheme.colors.accent,
                    onClick = { grabbed = if (isGrabbed) null else i },
                    modifier =
                        Modifier.reorderKeys(isGrabbed, i, titles.size) { to ->
                            onMove(i, to)
                            grabbed = to
                        },
                )
            }
        }
    }
}

private const val FOCUS_DELAY_MS = 250L
