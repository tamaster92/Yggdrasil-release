package dev.yggdrasil.core.design

import android.content.Context
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

private const val FOCUS_DELAY_MS = 250L
private const val RESTORE_WAIT_MS = 400L
private const val FOCUS_STEP_MS = 60L
private const val ENTERING_MS = 1500L
private const val QUIET_MS = 500L

/**
 * Which row of a screen had focus, and how far its list was scrolled, so coming back to the screen from a deeper one lands on the same
 * row instead of flashing the first. Kept outside the navigation state so moving focus never redraws the screen. A screen is forgotten
 * when it is opened fresh.
 */
class FocusMemory {
    private val values = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val entered = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Goes up when a pop-up (Options, a question, the feedback box) closes, so the screen under it refocuses its remembered row. */
    var tick by mutableIntStateOf(0)
        private set

    fun popupClosed() {
        quietUntil = System.currentTimeMillis() + QUIET_MS
        tick++
    }

    private var quietUntil = 0L

    /**
     * True for a moment after a pop-up closes: Android hands focus to whatever it finds first, and that must not be written down as
     * where the owner was. The remembered place stays, and the screen puts focus back on it.
     */
    fun isQuiet(): Boolean = System.currentTimeMillis() < quietUntil

    fun row(screen: String): Int? = values["row#$screen"]

    fun setRow(screen: String, id: Int) {
        if (!isQuiet()) values["row#$screen"] = id
    }

    fun scroll(screen: String): Int = values["scroll#$screen"] ?: 0

    fun setScroll(screen: String, index: Int) {
        if (!isQuiet()) values["scroll#$screen"] = index
    }

    /** A screen has just been shown: for a moment its remembered row may claim focus. */
    fun enter(screen: String) {
        entered[screen] = System.currentTimeMillis()
    }

    fun isEntering(screen: String): Boolean = System.currentTimeMillis() - (entered[screen] ?: 0L) < ENTERING_MS

    fun forget(screen: String) {
        values.remove("row#$screen")
        values.remove("scroll#$screen")
        entered.remove(screen)
    }

    fun forgetAll() {
        values.clear()
        entered.clear()
    }
}

/** Set by the host around each route; null (or an empty screen key) means the screen does not remember focus, as for pop-ups. */
val LocalFocusMemory = androidx.compose.runtime.compositionLocalOf<FocusMemory?> { null }
val LocalScreenKey = androidx.compose.runtime.compositionLocalOf { "" }

/**
 * Standard bottom-screen page: gold title, optional note, content, hint bar. The first focusable item gets focus once the
 * window has it. Pass [focusIndex] to restore a remembered position, and [firstFocus] to attach to the item that should start focused.
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun YggPage(
    title: String,
    hints: List<Hint>,
    modifier: Modifier = Modifier,
    note: String? = null,
    firstFocus: FocusRequester? = null,
    scrolls: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val inputMode = LocalInputModeManager.current
    val memory = LocalFocusMemory.current
    val screen = LocalScreenKey.current
    // Coming back to a screen: its remembered row takes focus itself, so the first row must not grab it first.
    val remembered = remember { memory != null && screen.isNotEmpty() && memory.row(screen) != null }
    remember { if (memory != null && screen.isNotEmpty()) memory.enter(screen) }
    var holdsFocus by remember { mutableStateOf(false) }
    val shownBefore = remember { booleanArrayOf(false) }
    LaunchedEffect(windowFocused) {
        if (!windowFocused || firstFocus == null) return@LaunchedEffect
        if (shownBefore[0]) {
            // The window came back (a pop-up, the file picker, another app): the remembered row takes focus again, not the first one.
            memory?.popupClosed()
            delay(FOCUS_DELAY_MS + RESTORE_WAIT_MS)
            if (!holdsFocus) runCatching { firstFocus.requestFocus() }
            return@LaunchedEffect
        }
        shownBefore[0] = true
        delay(FOCUS_DELAY_MS)
        inputMode.requestInputMode(InputMode.Keyboard)
        if (remembered) {
            delay(RESTORE_WAIT_MS)
            if (holdsFocus) return@LaunchedEffect
        }
        runCatching { firstFocus.requestFocus() }
    }
    Column(
        modifier.fillMaxSize().onFocusChanged {
            holdsFocus = it.hasFocus
        }.background(YggTheme.colors.ground).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp),
    ) {
        Text(title, style = YggTheme.type.title, color = YggTheme.colors.accent)
        if (note != null) {
            Text(
                note,
                style = YggTheme.type.label,
                color = YggTheme.colors.textMuted,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        // A page with more rows than fit scrolls, and moving focus brings the focused row into view. The inner padding keeps a
        // focused row's growth from being clipped at the edges.
        val scroll = rememberScrollState()
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp).then(if (scrolls) Modifier.verticalScroll(scroll) else Modifier)
                .padding(horizontal = if (scrolls) 6.dp else 0.dp, vertical = if (scrolls) 4.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
        HintBar(hints)
    }
}

/**
 * Marks one item of a screen as the one to come back to: it notes when it has focus, takes focus back when the screen is shown again, and
 * takes it back after a pop-up over the screen closes. [id] must be stable for the item and different from its neighbours.
 */
@Composable
fun Modifier.rememberFocus(id: Int): Modifier {
    val memory = LocalFocusMemory.current
    val screen = LocalScreenKey.current
    val on = memory != null && screen.isNotEmpty()
    val self = remember { FocusRequester() }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val wanted = remember { on && memory?.isEntering(screen) == true && memory.row(screen) == id }
    if (wanted) {
        LaunchedEffect(windowFocused) {
            if (!windowFocused) return@LaunchedEffect
            delay(FOCUS_DELAY_MS + FOCUS_STEP_MS)
            runCatching { self.requestFocus() }
        }
    }
    val tick = memory?.tick ?: 0
    val startTick = remember { tick }
    if (on && tick != startTick) {
        LaunchedEffect(tick) {
            if (memory?.row(screen) != id) return@LaunchedEffect
            delay(FOCUS_STEP_MS)
            runCatching { self.requestFocus() }
        }
    }
    return focusRequester(self).onFocusChanged { if (it.isFocused && on) memory?.setRow(screen, id) }
}

/** For a screen that keeps its own cursor: puts focus back on [target] after a pop-up over the screen closes. */
@Composable
fun RefocusAfterPopup(target: () -> FocusRequester?) {
    val memory = LocalFocusMemory.current
    val tick = memory?.tick ?: 0
    val startTick = remember { tick }
    if (tick != startTick) {
        LaunchedEffect(tick) {
            delay(FOCUS_STEP_MS)
            runCatching { target()?.requestFocus() }
        }
    }
}

/** A grid's scroll state that remembers how far it was scrolled, like a [YggList]. */
@Composable
fun rememberYggGridState(): androidx.compose.foundation.lazy.grid.LazyGridState {
    val memory = LocalFocusMemory.current
    val screen = LocalScreenKey.current
    val remembers = memory != null && screen.isNotEmpty()
    val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState(if (remembers) memory?.scroll(screen) ?: 0 else 0)
    if (remembers) {
        LaunchedEffect(state) {
            androidx.compose.runtime.snapshotFlow { state.firstVisibleItemIndex }.collect { memory?.setScroll(screen, it) }
        }
    }
    return state
}

/** A focusable list that scrolls to keep focus visible. [firstFocus] goes on the first row. */
@Composable
fun YggList(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    val memory = LocalFocusMemory.current
    val screen = LocalScreenKey.current
    val remembers = memory != null && screen.isNotEmpty()
    val state = rememberLazyListState(initialFirstVisibleItemIndex = if (remembers) memory?.scroll(screen) ?: 0 else 0)
    if (remembers) {
        LaunchedEffect(state) {
            androidx.compose.runtime.snapshotFlow { state.firstVisibleItemIndex }.collect { memory?.setScroll(screen, it) }
        }
    }
    LazyColumn(
        modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** A row that Left and Right change in steps of ten percent, for brightness, volume and the like. */
@Composable
fun YggLevelRow(
    title: String,
    percent: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    shown: String = "$percent%",
    onFocus: () -> Unit = {},
    showHint: Boolean = true,
    step: Int = LEVEL_STEP,
) {
    YggRow(
        title,
        modifier.onPreviewKeyEvent { event ->
            val delta =
                when (event.key) {
                    Key.DirectionLeft -> -step
                    Key.DirectionRight -> step
                    else -> 0
                }
            if (delta != 0 && event.type == KeyEventType.KeyDown) onChange((percent + delta).coerceIn(0, 100))
            delta != 0
        },
        detail = detail ?: if (showHint) "Left and Right to change" else null,
        trailing = "◀  $shown  ▶",
        trailingColor = YggTheme.colors.accent,
        onFocus = onFocus,
    )
}

private const val LEVEL_STEP = 10

/** A row: title, optional detail line, trailing text. */
@Composable
fun YggRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailing: String? = null,
    trailingColor: Color = YggTheme.colors.textMuted,
    onFocus: () -> Unit = {},
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().rememberFocus(title.hashCode()).onFocusChanged {
            if (it.isFocused) onFocus()
        }.yggFocusable(onClick = onClick, cornerRadius = 14.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = YggTheme.type.heading.copy(fontSize = 16.sp), color = YggTheme.colors.text)
            if (detail != null) Text(detail, style = YggTheme.type.label, color = YggTheme.colors.textMuted)
        }
        if (trailing != null) Text(trailing, style = YggTheme.type.label.copy(fontSize = 13.sp), color = trailingColor)
    }
}

/** The switch graphic used by toggle rows. */
@Composable
fun YggSwitch(on: Boolean, modifier: Modifier = Modifier) {
    val track = if (on) YggTheme.colors.accent else YggTheme.colors.track
    Box(modifier.size(width = 44.dp, height = 24.dp).background(track, CircleShape).padding(3.dp)) {
        Box(
            Modifier.size(18.dp).align(if (on) Alignment.CenterEnd else Alignment.CenterStart)
                .background(if (on) YggTheme.colors.surface else YggTheme.colors.textSoft, CircleShape),
        )
    }
}

/** Thin progress bar, 0f..1f. */
@Composable
fun YggProgress(value: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(6.dp).background(YggTheme.colors.track, CircleShape)) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(6.dp).background(YggTheme.colors.accent, CircleShape))
    }
}

/** A gold or red button. Danger = red, for destructive confirms. */
@Composable
fun YggButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, primary: Boolean = true) {
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // The focus ring is gold, which vanishes against a gold button, so a focused gold button turns white.
    val lit = focused && primary && !danger
    val bg =
        if (lit) {
            Color.White
        } else if (!primary) {
            YggTheme.colors.surfaceHigh
        } else if (danger) {
            YggTheme.colors.danger
        } else {
            YggTheme.colors.accent
        }
    val fg =
        if (lit) {
            Color.Black
        } else if (!primary) {
            YggTheme.colors.text
        } else {
            YggTheme.colors.surface
        }
    Box(
        modifier.onFocusChanged { focused = it.hasFocus }.yggFocusable(onClick = onClick, background = bg, cornerRadius = 22.dp)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = YggTheme.type.heading.copy(fontSize = 15.sp), color = fg) }
}

/** Modal confirm. Gold for normal actions, red for destructive ones. The caller handles B (cancel) via [onCancel]. */
@Composable
fun YggConfirm(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(FOCUS_DELAY_MS)
        runCatching { first.requestFocus() }
    }
    Box(modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth(0.82f).background(YggTheme.colors.popup, RoundedCornerShape(20.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = YggTheme.type.heading.copy(fontSize = 20.sp), color = YggTheme.colors.text)
            Text(body, style = YggTheme.type.body, color = YggTheme.colors.textMuted)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                YggButton(confirmLabel, onConfirm, Modifier.focusRequester(first), danger = danger)
                secondaryLabel?.let { YggButton(it, onSecondary) }
                YggButton("Cancel", onCancel, primary = false)
            }
        }
    }
}

/** A short message at the bottom of the screen. The caller clears it after about three seconds. */
@Composable
fun YggToast(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(bottom = 36.dp), contentAlignment = Alignment.BottomCenter) {
        Text(
            text,
            style = YggTheme.type.label.copy(fontSize = 13.sp),
            color = YggTheme.colors.text,
            modifier =
                Modifier.background(
                    YggTheme.colors.surfaceHigh,
                    RoundedCornerShape(18.dp),
                ).padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}

/** An empty list, with a plain sentence and B to go back. */
@Composable
fun YggEmptyPage(title: String, message: String, modifier: Modifier = Modifier) {
    YggPage(title, listOf(Hint("B", "Back")), modifier) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(message, style = YggTheme.type.body, color = YggTheme.colors.textMuted)
        }
    }
}

/**
 * A text box that uses the handheld's own keyboard, whichever one it has set. It is a real Android EditText, because only that can ask
 * the keyboard not to take over the whole screen. The keyboard opens as soon as the box shows; its action key calls [onDone].
 */
@Composable
fun YggTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    maxLength: Int = 0,
    imeAction: Int = EditorInfo.IME_ACTION_SEARCH,
    secret: Boolean = false,
    onDone: () -> Unit = {},
) {
    val text = YggTheme.colors.text.toArgb()
    val muted = YggTheme.colors.textMuted.toArgb()
    val accent = YggTheme.colors.accent.toArgb()
    val latest = rememberUpdatedState(onValueChange)
    val done = rememberUpdatedState(onDone)
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { ctx ->
            EditText(ctx).apply {
                background = null
                setSingleLine()
                setPadding(0, TEXT_PAD, 0, TEXT_PAD)
                imeOptions = imeAction or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                if (maxLength > 0) filters = arrayOf(InputFilter.LengthFilter(maxLength))
                inputType =
                    if (secret) {
                        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    } else {
                        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    }
                textSize = TEXT_SP
                hint = placeholder
                addTextChangedListener(
                    object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) = Unit

                        override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) = Unit

                        override fun afterTextChanged(s: Editable?) = latest.value(s?.toString().orEmpty())
                    },
                )
                setOnEditorActionListener { view, _, _ ->
                    (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(view.windowToken, 0)
                    done.value()
                    true
                }
                post {
                    requestFocus()
                    (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(this, 0)
                }
            }
        },
        update = { edit ->
            edit.setTextColor(text)
            edit.setHintTextColor(muted)
            edit.highlightColor = accent
            if (edit.text.toString() != value) {
                edit.setText(value)
                edit.setSelection(value.length)
            }
        },
    )
}

private const val TEXT_SP = 20f
private const val TEXT_PAD = 12
