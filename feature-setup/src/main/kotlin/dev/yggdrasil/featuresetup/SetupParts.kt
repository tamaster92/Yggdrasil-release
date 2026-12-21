package dev.yggdrasil.featuresetup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggSwitch
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A wizard row with room around it. When the row takes focus the scroll aims at the padded box, so the grown focus ring is not
 * trimmed by the edge of the list.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SetupRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    trailing: String? = null,
    trailingColor: Color = YggTheme.colors.textMuted,
    onFocus: () -> Unit = {},
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.bringIntoViewRequester(requester)
            .onFocusChanged { if (it.hasFocus) scope.launch { requester.bringIntoView() } }
            .padding(vertical = ROW_ROOM),
    ) {
        YggRow(title, modifier, detail, trailing, trailingColor, onFocus, onClick, leading)
    }
}

/** A row with a switch on its right. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SwitchRow(
    title: String,
    detail: String,
    on: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Box(
        Modifier.bringIntoViewRequester(requester)
            .onFocusChanged { if (it.hasFocus) scope.launch { requester.bringIntoView() } }
            .padding(vertical = ROW_ROOM),
    ) {
        Row(
            modifier.fillMaxWidth().yggFocusable(onClick = if (enabled) onClick else null, cornerRadius = 14.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = YggTheme.type.heading.copy(fontSize = 16.sp), color = YggTheme.colors.text)
                Text(detail, style = YggTheme.type.label, color = YggTheme.colors.textMuted)
            }
            YggSwitch(on && enabled)
        }
    }
}

/** A full-width dim over the page with [content] centred on it. It is as tall as the content needs, up to the whole page. */
@Composable
internal fun OverlayPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(YggTheme.colors.ground.copy(alpha = DIM)), contentAlignment = Alignment.Center) {
        Column(
            modifier.fillMaxWidth(PANEL_WIDTH).heightIn(max = maxHeight).background(YggTheme.colors.popup, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

/** The right stick as the wizard sees it: -1 pushed up, 1 pushed down. Pages under a pop-up get zero so only the pop-up scrolls. */
internal val LocalStick = compositionLocalOf<() -> Float> { { 0f } }
internal val LocalPageStick = compositionLocalOf<() -> Float> { { 0f } }

/** Scrolls by the right stick while this is in the composition: [scrollBy] is given the pixels to move each frame. */
@Composable
private fun StickScroll(stick: () -> Float, scrollBy: suspend (Float) -> Unit) {
    val latest = rememberUpdatedState(stick)
    val move = rememberUpdatedState(scrollBy)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            delay(TICK_MS)
            val now = System.nanoTime()
            val y = latest.value()
            if (kotlin.math.abs(y) > DEADZONE && last != 0L) move.value(y * PX_PER_SECOND * (now - last) / NANOS)
            last = now
        }
    }
}

/** A column that scrolls with the right stick and shows a thin bar on its right edge when there is more to see. */
@Composable
internal fun ScrollArea(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(),
    stick: () -> Float = LocalPageStick.current,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    StickScroll(stick) { scroll.scrollBy(it) }
    Box(modifier) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(padding).padding(end = BAR_ROOM), content = content)
        ScrollBar(Modifier.align(Alignment.CenterEnd).fillMaxHeight()) {
            val room = scroll.maxValue
            if (room <= 0) null else Pair(it / (it + room), scroll.value.toFloat() / room)
        }
    }
}

/** The same, for a long list: the stick scrolls it and the bar follows. */
@Composable
internal fun ScrollList(modifier: Modifier = Modifier, stick: () -> Float = LocalPageStick.current, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    StickScroll(stick) { state.scrollBy(it) }
    Box(modifier) {
        LazyColumn(
            Modifier.fillMaxSize().padding(end = BAR_ROOM),
            state = state,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            content = content,
        )
        ScrollBar(Modifier.align(Alignment.CenterEnd).fillMaxHeight()) {
            val info = state.layoutInfo
            val total = info.totalItemsCount
            val shown = info.visibleItemsInfo.size
            if (total <= shown || shown == 0) {
                null
            } else {
                val first = info.visibleItemsInfo.first()
                val into = if (first.size > 0) -first.offset.toFloat() / first.size else 0f
                Pair(shown.toFloat() / total, ((first.index + into) / (total - shown)).coerceIn(0f, 1f))
            }
        }
    }
}

/** A slim bar down the right edge. [measure] gets the height in pixels and returns the thumb's share and place, or null for no bar. */
@Composable
private fun ScrollBar(modifier: Modifier, measure: (Float) -> Pair<Float, Float>?) {
    val track = YggTheme.colors.track
    val thumb = YggTheme.colors.accent
    Canvas(modifier.width(BAR_WIDTH)) {
        val m = measure(size.height) ?: return@Canvas
        val share = m.first.coerceIn(MIN_THUMB, 1f)
        val r = androidx.compose.ui.geometry.CornerRadius(size.width / 2)
        drawRoundRect(track, size = size, cornerRadius = r)
        val h = size.height * share
        drawRoundRect(
            thumb,
            topLeft = androidx.compose.ui.geometry.Offset(0f, (size.height - h) * m.second.coerceIn(0f, 1f)),
            size = androidx.compose.ui.geometry.Size(size.width, h),
            cornerRadius = r,
        )
    }
}

private val BAR_WIDTH = 5.dp
private val BAR_ROOM = 12.dp
private const val MIN_THUMB = 0.08f
private const val TICK_MS = 16L
private const val DEADZONE = 0.2f
private const val PX_PER_SECOND = 900f
private const val NANOS = 1_000_000_000f

/** Marks the page under an overlay as not focusable, so the d-pad stays in the overlay. */
internal fun Modifier.blockedWhen(blocked: Boolean): Modifier = if (blocked) focusProperties { canFocus = false } else this

/** A short paragraph of grey text. */
@Composable
internal fun Note(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(
        text,
        modifier.fillMaxWidth(),
        style = YggTheme.type.body,
        color = YggTheme.colors.textMuted,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
    )
}

internal val ROW_ROOM = 4.dp
private const val DIM = 0.75f
private const val PANEL_WIDTH = 0.86f
