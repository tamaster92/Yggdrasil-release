package dev.yggdrasil.featureedithome

import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTextField

/** Type a name on the handheld's keyboard, then press the row under it (or the keyboard's own Done key). */
@Composable
fun NameEntryScreen(
    title: String,
    name: String,
    actionLabel: String,
    onName: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    maxLength: Int = 0,
) {
    YggPage(title, listOf(Hint("B", "Back"), Hint("A", "Create")), modifier) {
        YggTextField(name, onName, "Type a name…", maxLength = maxLength, imeAction = EditorInfo.IME_ACTION_DONE, onDone = {
            if (name.isNotBlank()) onDone()
        })
        YggRow(actionLabel, detail = if (name.isBlank()) "Type a name first" else null, onClick = onDone)
    }
}
