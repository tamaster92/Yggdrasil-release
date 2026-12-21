@file:Suppress("MagicNumber")

package dev.yggdrasil.app.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.yggdrasil.app.BootState
import dev.yggdrasil.app.BootTimeline
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.drawYggTree

/** Shows the start-up animation over [content] while it plays, then fades out to reveal it. */
@Composable
fun BootGate(boot: BootState, top: Boolean, content: @Composable () -> Unit) {
    val playing by boot.playing.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        content()
        if (playing) BootScreen(boot, top)
    }
}

@Composable
private fun BootScreen(boot: BootState, top: Boolean) {
    var progress by remember { mutableFloatStateOf(BootTimeline.progress(boot.startedAt, SystemClock.elapsedRealtime())) }
    LaunchedEffect(boot) {
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            progress = BootTimeline.progress(boot.startedAt, SystemClock.elapsedRealtime())
            if (progress >= 1f) {
                boot.end()
                break
            }
        }
    }
    val colors = YggTheme.colors
    Box(
        Modifier
            .fillMaxSize()
            .alpha(BootTimeline.coverAlpha(progress))
            .background(colors.ground)
            .pointerInput(Unit) { detectTapGestures { boot.end() } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) { drawYggTree(progress, colors.accent, top) }
        Text(
            "YGGDRASIL",
            style = YggTheme.type.display.copy(fontSize = if (top) 72.sp else 52.sp, letterSpacing = 10.sp, textAlign = TextAlign.Center),
            color = colors.accent,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .alpha(BootTimeline.wordmarkAlpha(progress))
                    .padding(bottom = 10.dp),
        )
    }
}
