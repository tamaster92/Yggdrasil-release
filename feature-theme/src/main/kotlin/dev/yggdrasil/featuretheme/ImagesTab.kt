package dev.yggdrasil.featuretheme

import androidx.compose.runtime.Composable
import dev.yggdrasil.core.design.ThemeImages
import dev.yggdrasil.core.design.YggLevelRow
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.model.ThemeSettings

private const val DIM_STEP = 10
private const val BLUR_PER_PERCENT = 5

/** Background pictures for Home and the top screen, with how dim and blurred they are. [images] is what is in effect now. */
@Composable
internal fun ImagesTab(settings: ThemeSettings, images: ThemeImages, onChange: (ThemeSettings) -> Unit, actions: ThemeActions) {
    PictureRows("Home picture", "home", images.home, actions)
    PictureRows("Top screen picture", "top", images.top, actions)
    if (!images.any) {
        YggRow("No pictures yet", detail = "Choose one above. Pictures are shrunk to fit and travel inside a shared theme.")
        return
    }
    YggLevelRow(
        "Dim",
        images.dim,
        { onChange(settings.copy(imageDim = it.coerceIn(0, ThemeImages.MAX_DIM))) },
        detail = "Darkens the picture so text stays easy to read",
        step = DIM_STEP,
    )
    YggLevelRow(
        "Blur",
        images.blur * BLUR_PER_PERCENT,
        { onChange(settings.copy(imageBlur = (it / BLUR_PER_PERCENT).coerceIn(0, ThemeImages.MAX_BLUR))) },
        detail = "Softens the picture",
        shown = "${images.blur}",
        step = BLUR_PER_PERCENT * 2,
    )
}

@Composable
private fun PictureRows(title: String, kind: String, current: String, actions: ThemeActions) {
    YggRow(
        title,
        detail = if (current.isEmpty()) "None" else "Set",
        trailing = "Choose",
        onClick = { actions.pickImage(kind) },
    )
    if (current.isNotEmpty()) {
        YggRow("Remove $title", trailing = "Remove", onClick = { actions.clearImage(kind) })
    }
}
