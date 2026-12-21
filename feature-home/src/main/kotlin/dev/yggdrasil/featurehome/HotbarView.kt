package dev.yggdrasil.featurehome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.design.AppIcon
import dev.yggdrasil.core.design.GameCover
import dev.yggdrasil.core.design.StrokeIcon
import dev.yggdrasil.core.design.SystemIcon
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.HotbarSlot

private val SlotSize = 56.dp
private val SideSize = 44.dp

/**
 * A round button beside the hotbar that opens a popup. It is not one of the five slots: Edit home never touches it, and it shows no
 * text. [requester] lets Home put focus back on it when the popup closes.
 */
class SideButton(
    val icon: String,
    val requester: FocusRequester,
    val onOpen: () -> Unit,
    val onFocus: () -> Unit = {},
    /** True to draw a small dot on the button, for something waiting inside its popup. */
    val badge: Boolean = false,
)

/**
 * The hotbar: a fixed row of quick slots under the grid, always shown, with an icon and no text. [upFrom] says where Up goes (the grid
 * item above, which depends on the page); Left and Right stop at the ends so focus never jumps back into the grid.
 */
@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun HotbarView(
    slots: List<HotbarSlot>,
    requesters: List<FocusRequester>,
    systems: Map<String, GameSystem>,
    gameOf: (String) -> Game?,
    upFrom: (Int) -> FocusRequester?,
    onFocus: (HotbarSlot) -> Unit,
    onActivate: (HotbarSlot) -> Unit,
    modifier: Modifier = Modifier,
    /** In Edit home an empty slot shows a plus; outside it an empty slot is blank. */
    editing: Boolean = false,
    /** When set, a press names the slot by position (Edit home needs it, since empty slots look alike) instead of passing the slot. */
    onActivateAt: ((Int) -> Unit)? = null,
    onFocusAt: ((Int) -> Unit)? = null,
    /** Buttons just outside the slots, left and right. Left and Right from the end slots reach them. */
    leading: SideButton? = null,
    trailing: SideButton? = null,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            SideButtonView(leading, left = null, right = requesters.firstOrNull(), up = upFrom(0))
            Spacer(Modifier.width(SIDE_GAP))
        }
        slots.forEachIndexed { index, slot ->
            val focus =
                Modifier
                    .focusRequester(requesters[index])
                    .focusProperties {
                        left = requesters.getOrNull(index - 1) ?: leading?.requester ?: FocusRequester.Cancel
                        right = requesters.getOrNull(index + 1) ?: trailing?.requester ?: FocusRequester.Cancel
                        up = upFrom(index) ?: FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    }
                    .onFocusChanged { if (it.isFocused) (onFocusAt?.invoke(index) ?: onFocus(slot)) }
            val shown = if (slot.kind == HomeItemKind.Empty && !editing) null else slot
            Box(
                Modifier.size(
                    SlotSize,
                ).then(focus).yggFocusable(onClick = {
                    onActivateAt?.invoke(index) ?: onActivate(slot)
                }, background = YggTheme.colors.hotbar, cornerRadius = 14.dp).clip(RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (shown != null) SlotIcon(shown, systems, gameOf)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(SIDE_GAP))
            SideButtonView(trailing, left = requesters.lastOrNull(), right = null, up = upFrom(slots.lastIndex))
        }
    }
}

private val SIDE_GAP = 10.dp

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun SideButtonView(button: SideButton, left: FocusRequester?, right: FocusRequester?, up: FocusRequester?) {
    Box(
        Modifier
            .size(SideSize)
            .focusRequester(button.requester)
            .focusProperties {
                this.left = left ?: FocusRequester.Cancel
                this.right = right ?: FocusRequester.Cancel
                this.up = up ?: FocusRequester.Cancel
                down = FocusRequester.Cancel
            }
            .onFocusChanged { if (it.isFocused) button.onFocus() }
            .yggFocusable(onClick = button.onOpen, background = YggTheme.colors.hotbar, cornerRadius = SideSize / 2)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        StrokeIcon(button.icon, 24f, YggTheme.colors.textSoft, Modifier.size(22.dp))
        if (button.badge) {
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(9.dp).background(YggTheme.colors.accent, CircleShape))
        }
    }
}

@Composable
private fun SlotIcon(slot: HotbarSlot, systems: Map<String, GameSystem>, gameOf: (String) -> Game?) {
    val icon = Modifier.size(26.dp)
    when (slot.kind) {
        HomeItemKind.Shortcut -> HomeIcons.of(slot.ref)?.let { StrokeIcon(it, 24f, YggTheme.colors.accent, icon) }
        HomeItemKind.System -> systems[slot.ref]?.let { SystemIcon(it, icon) }
        HomeItemKind.Game -> gameOf(slot.ref)?.let { GameCover(it, Modifier.size(SlotSize), showTitle = false) }
        HomeItemKind.App -> AppIcon(slot.ref, Modifier.size(34.dp)) {}
        HomeItemKind.Folder -> StrokeIcon(HomeIcons.FOLDER, 24f, YggTheme.colors.accent, icon)
        HomeItemKind.Empty -> StrokeIcon(HomeIcons.PLUS, 24f, YggTheme.colors.textMuted, icon)
        else -> Unit
    }
}
