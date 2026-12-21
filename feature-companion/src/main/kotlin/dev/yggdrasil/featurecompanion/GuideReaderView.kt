package dev.yggdrasil.featurecompanion

import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.YggTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SCROLL_STEP = 260

/** Reads one guide: Left and Right turn pages, Up and Down scroll, and the caller handles Back. */
@Composable
fun GuideReaderView(guide: GuideEntry, reader: GuideReader, onPageLabel: (String) -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var pages by remember(guide.path) { mutableStateOf(1) }
    var index by remember(guide.path) { mutableStateOf(0) }
    var text by remember(guide.path) { mutableStateOf<String?>(null) }
    var picture by remember(guide.path) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(guide.path) { mutableStateOf(false) }
    val widthPx = with(LocalDensity.current) { 1100.dp.roundToPx() }
    LaunchedEffect(guide.path) { runCatching { focus.requestFocus() } }
    LaunchedEffect(guide.path) {
        if (guide.type == GuideType.Text) {
            text = withContext(Dispatchers.IO) { reader.text(guide) }
        } else {
            pages = withContext(Dispatchers.IO) { reader.pageCount(guide) }.coerceAtLeast(1)
        }
    }
    LaunchedEffect(guide.path, index) {
        if (guide.type == GuideType.Text) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { reader.page(guide, index, widthPx) }
        failed = loaded == null
        picture = loaded
        scroll.scrollTo(0)
    }
    LaunchedEffect(index, pages) { onPageLabel(if (pages > 1) "Page ${index + 1} of $pages" else "") }
    Box(
        modifier.fillMaxSize().focusRequester(focus).focusable().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.key) {
                Key.DirectionRight -> index = (index + 1).coerceAtMost(pages - 1)
                Key.DirectionLeft -> index = (index - 1).coerceAtLeast(0)
                Key.DirectionDown -> scope.launch { scroll.animateScrollTo((scroll.value + SCROLL_STEP).coerceAtMost(scroll.maxValue)) }
                Key.DirectionUp -> scope.launch { scroll.animateScrollTo((scroll.value - SCROLL_STEP).coerceAtLeast(0)) }
                else -> return@onPreviewKeyEvent false
            }
            true
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                when {
                    text != null ->
                        Text(
                            text.orEmpty(),
                            style = YggTheme.type.body.copy(fontSize = 17.sp),
                            color = YggTheme.colors.text,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    picture != null -> Image(picture!!, guide.title, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                    failed -> Text("This guide could not be opened.", color = YggTheme.colors.textMuted, modifier = Modifier.padding(12.dp))
                    else -> Text("Opening…", color = YggTheme.colors.textMuted, modifier = Modifier.padding(12.dp))
                }
            }
        }
    }
}
