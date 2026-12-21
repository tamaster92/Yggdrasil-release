package dev.yggdrasil.featureoptions

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/** While a row is picked up, up and down move it instead of the focus. [onMoved] receives the new index. */
internal fun Modifier.reorderKeys(active: Boolean, index: Int, size: Int, onMoved: (Int) -> Unit): Modifier =
    onPreviewKeyEvent { e ->
        if (!active) return@onPreviewKeyEvent false
        val delta =
            when (e.key) {
                Key.DirectionUp -> -1
                Key.DirectionDown -> 1
                else -> return@onPreviewKeyEvent false
            }
        if (e.type == KeyEventType.KeyDown && index + delta in 0 until size) onMoved(index + delta)
        true
    }
