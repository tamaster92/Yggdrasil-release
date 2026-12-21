package dev.yggdrasil.featurehome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.AppIcon
import dev.yggdrasil.core.design.ArtImage
import dev.yggdrasil.core.design.GameCover
import dev.yggdrasil.core.design.StrokeIcon
import dev.yggdrasil.core.design.SystemIcon
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.Shortcuts

private val TileShape = RoundedCornerShape(14.dp)

/** A platform on the grid: its cover, cropped to fill the square, or its icon on the platform colour when it has none. */
@Composable
internal fun SystemTile(system: GameSystem, item: HomeItem, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(widthOf(item.size), heightOf(item.size))
            .yggFocusable(onClick = onClick, background = Color.Unspecified, cornerRadius = 14.dp)
            .clip(TileShape)
            .background(Brush.linearGradient(listOf(Color(system.tileBg), Color(0xFF15171D)))),
        contentAlignment = Alignment.Center,
    ) {
        val cover = system.coverPath
        if (cover != null) {
            ArtImage(cover, Modifier.fillMaxSize(), ContentScale.Crop)
            // A dark foot so the tile still reads as a tile on pale pictures.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66050506)))))
        } else {
            SystemIcon(system, Modifier.size(widthOf(item.size) * 0.5f))
        }
    }
}

/** A game, an app, a shortcut or a folder placed on the grid. A game fills the square with its cover, cropped. */
@Composable
internal fun PlainTile(
    item: HomeItem,
    game: Game?,
    modifier: Modifier,
    onClick: () -> Unit,
    folderName: (String) -> String = { it },
    folderCover: (String) -> String? = { null },
) {
    val box = modifier.size(widthOf(item.size), heightOf(item.size)).yggFocusable(onClick = onClick, cornerRadius = 14.dp).clip(TileShape)
    when {
        item.kind == HomeItemKind.Game && game != null -> GameCover(game, box, showTitle = false)
        item.kind == HomeItemKind.App ->
            Box(box, contentAlignment = Alignment.Center) {
                AppIcon(item.ref, Modifier.size(widthOf(item.size) * 0.6f)) { Label(item.ref) }
            }
        item.kind == HomeItemKind.Shortcut ->
            Column(
                box.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                Shortcuts.def(item.ref)?.let { def ->
                    HomeIcons.of(def.key)?.let { StrokeIcon(it, 24f, YggTheme.colors.accent, Modifier.size(28.dp)) }
                    Label(def.label)
                }
            }
        item.kind == HomeItemKind.Folder && folderCover(item.ref) != null ->
            Box(box, contentAlignment = Alignment.BottomCenter) {
                ArtImage(folderCover(item.ref).orEmpty(), Modifier.fillMaxSize(), ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC050506)))))
                Box(Modifier.padding(6.dp)) { Label(folderName(item.ref)) }
            }
        item.kind == HomeItemKind.Folder ->
            Column(
                box.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                StrokeIcon(HomeIcons.FOLDER, 24f, YggTheme.colors.accent, Modifier.size(28.dp))
                Label(folderName(item.ref))
            }
        item.kind == HomeItemKind.Empty ->
            Box(
                modifier.size(widthOf(item.size), heightOf(item.size)).yggFocusable(onClick = onClick, cornerRadius = 14.dp).clip(TileShape)
                    .background(YggTheme.colors.surfaceHigh.copy(alpha = EMPTY_ALPHA)),
                contentAlignment = Alignment.Center,
            ) { StrokeIcon(HomeIcons.PLUS, 24f, YggTheme.colors.textMuted, Modifier.size(22.dp)) }
        else -> Box(box, contentAlignment = Alignment.Center) { Label(item.ref) }
    }
}

private const val EMPTY_ALPHA = 0.45f

@Composable
private fun Label(text: String) =
    Text(
        text,
        style = YggTheme.type.label.copy(fontSize = 10.sp),
        color = YggTheme.colors.textMuted,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )

/** Stroke icons for the shortcuts, on a 24 unit grid. */
internal object HomeIcons {
    private const val TROPHY = "M7 4h10v5a5 5 0 0 1-10 0z M7 6H3v2a3 3 0 0 0 4 3M17 6h4v2a3 3 0 0 1-4 3 M12 14v4M8 21h8"

    private val paths =
        mapOf(
            "resume" to "M8 5v14l11-7z",
            "library" to "M4 4h7v7H4z M13 4h7v7h-7z M4 13h7v7H4z M13 13h7v7h-7z",
            "favourites" to "M12 3l2.6 5.6 6.1.7-4.5 4.2 1.2 6L12 16.6 6.6 19.5l1.2-6L3.3 9.3l6.1-.7z",
            "apps" to "M5 5h4v4H5z M15 5h4v4h-4z M5 15h4v4H5z M15 15h4v4h-4z",
            "settings" to "M4 7h10 M18 7h2 M4 17h2 M10 17h10 M14 5v4 M6 15v4",
            "search" to "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14z M20 20l-4-4",
            "achievements" to TROPHY,
            "emulators" to "M6 8h12a3 3 0 0 1 3 3v3a3 3 0 0 1-5 2l-1-1h-6l-1 1a3 3 0 0 1-5-2v-3a3 3 0 0 1 3-3z M8 11v3 M6.5 12.5h3",
            "transfer" to "M12 4v12 M7 11l5 5 5-5 M5 20h14",
        )

    /** The round button left of the hotbar (quick settings) and the one right of it (tools). */
    const val QUICK =
        "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z M12 3v2 M12 19v2 M3 12h2 M19 12h2 " +
            "M5.6 5.6l1.4 1.4 M17 17l1.4 1.4 M5.6 18.4l1.4-1.4 M17 7l1.4-1.4"
    const val TOOLBOX = "M4 9h16v10H4z M9 9V6h6v3 M4 14h16"

    const val FOLDER = "M3 7h6l2 2h10v10H3z"
    const val PLUS = "M12 5v14 M5 12h14"

    fun of(key: String): String? = paths[key]
}
