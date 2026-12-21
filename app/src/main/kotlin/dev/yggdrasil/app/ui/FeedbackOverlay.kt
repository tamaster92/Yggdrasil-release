package dev.yggdrasil.app.ui

import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.yggdrasil.app.DevMenu
import dev.yggdrasil.core.design.YggButton
import dev.yggdrasil.core.design.YggTextField
import dev.yggdrasil.core.design.YggTheme

/** Select + Start: a quick note about what is slow, confusing or ugly, saved with the route and focused item. */
@Composable
fun FeedbackOverlay(
    where: String,
    onSave: (String) -> Unit,
    onSend: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember { mutableStateOf("") }
    Column(
        modifier.fillMaxSize().background(Color(0xEE000000)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Feedback", style = YggTheme.type.title, color = YggTheme.colors.accent)
        Text(where, style = YggTheme.type.label, color = YggTheme.colors.textMuted)
        YggTextField(
            text,
            { text = it },
            "What is slow, confusing or ugly here?",
            Modifier.background(YggTheme.colors.surface, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
            imeAction = EditorInfo.IME_ACTION_DONE,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            YggButton("Send to the developer", { if (text.isNotBlank()) onSend(text) else onCancel() })
            if (DevMenu.enabled) YggButton("Save note", { if (text.isNotBlank()) onSave(text) else onCancel() }, primary = false)
            YggButton("Cancel", onCancel, primary = false)
        }
    }
}
