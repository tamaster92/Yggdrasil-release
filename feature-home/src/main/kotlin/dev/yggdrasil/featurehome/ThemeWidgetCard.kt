package dev.yggdrasil.featurehome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.StrokeIcon
import dev.yggdrasil.core.design.ThemeParser
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.yggFocusable
import dev.yggdrasil.core.model.ThemeWidget
import dev.yggdrasil.core.model.WidgetBindings
import dev.yggdrasil.core.model.WidgetData
import dev.yggdrasil.core.model.WidgetIcons
import dev.yggdrasil.core.model.WidgetNode

private const val ICON_VIEWPORT = 24f
private const val SPACER_FALLBACK = 0f

/** A widget a theme folder defines, drawn from its layout tree and the live data. A missing definition says so and can still be removed. */
@Composable
internal fun ThemeWidgetCard(widget: ThemeWidget?, data: WidgetData, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.yggFocusable(onClick = onClick, cornerRadius = 16.dp).clip(shape)) {
        if (widget == null) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.Center) {
                Text("Widget not found", style = YggTheme.type.heading.copy(fontSize = 16.sp), color = YggTheme.colors.text)
                Text(
                    "Its theme folder is missing or has an error. Y removes it.",
                    style = YggTheme.type.label.copy(fontSize = 12.sp),
                    color = YggTheme.colors.textMuted,
                )
            }
        } else {
            NodeView(widget.root, data, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun tokenColor(name: String): Color {
    val c = YggTheme.colors
    return when (name) {
        "accent" -> c.accent
        "text" -> c.text
        "textMuted" -> c.textMuted
        "textSoft" -> c.textSoft
        "danger" -> c.danger
        "ground" -> c.ground
        "surface" -> c.surface
        "surfaceRaised" -> c.surfaceRaised
        "surfaceHigh" -> c.surfaceHigh
        "track" -> c.track
        else -> ThemeParser.parseColor(name) ?: c.text
    }
}

@Composable
private fun textStyle(name: String): TextStyle {
    val t = YggTheme.type
    return when (name) {
        "display" -> t.display
        "title" -> t.title
        "heading" -> t.heading
        "label" -> t.label
        else -> t.body
    }
}

@Composable
private fun NodeView(node: WidgetNode, data: WidgetData, modifier: Modifier) {
    when (node) {
        is WidgetNode.Stack -> StackView(node, data, modifier)
        is WidgetNode.Label ->
            Text(
                WidgetBindings.expand(node.text, data),
                style =
                    textStyle(
                        node.style,
                    ).let { if (node.size > 0) it.copy(fontSize = node.size.sp, lineHeight = (node.size * 1.1f).sp) else it },
                color = tokenColor(node.color),
                maxLines = node.maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier,
            )
        is WidgetNode.Glyph ->
            WidgetIcons.paths[node.name]?.let { StrokeIcon(it, ICON_VIEWPORT, tokenColor(node.color), modifier.size(node.size.dp)) }
        is WidgetNode.Bar -> {
            val fraction = ((WidgetBindings.number(node.value, data) ?: 0f) / node.max).coerceIn(0f, 1f)
            Box(modifier.fillMaxWidth().height(node.height.dp).clip(RoundedCornerShape(node.height.dp)).background(YggTheme.colors.track)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(tokenColor(node.color)))
            }
        }
        is WidgetNode.Space -> Spacer(modifier.size(node.size.dp))
    }
}

@Composable
private fun StackView(node: WidgetNode.Stack, data: WidgetData, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val decorated =
        modifier
            .then(if (node.background == "none") Modifier else Modifier.background(tokenColor(node.background), shape))
            .padding(node.padding.dp)
    val gap = node.gap.dp
    if (node.horizontal) {
        val align =
            when (node.align) {
                "center" -> Alignment.CenterVertically
                "end" -> Alignment.Bottom
                else -> Alignment.Top
            }
        val arrangement =
            when (node.justify) {
                "center" -> Arrangement.spacedBy(gap, Alignment.CenterHorizontally)
                "end" -> Arrangement.spacedBy(gap, Alignment.End)
                "spread" -> Arrangement.SpaceBetween
                else -> Arrangement.spacedBy(gap)
            }
        Row(decorated, arrangement, align) {
            node.children.forEach { NodeView(it, data, if (it.weight > SPACER_FALLBACK) Modifier.weight(it.weight) else Modifier) }
        }
    } else {
        val align =
            when (node.align) {
                "center" -> Alignment.CenterHorizontally
                "end" -> Alignment.End
                else -> Alignment.Start
            }
        val arrangement =
            when (node.justify) {
                "center" -> Arrangement.spacedBy(gap, Alignment.CenterVertically)
                "end" -> Arrangement.spacedBy(gap, Alignment.Bottom)
                "spread" -> Arrangement.SpaceBetween
                else -> Arrangement.spacedBy(gap)
            }
        Column(decorated, arrangement, align) {
            node.children.forEach { NodeView(it, data, if (it.weight > SPACER_FALLBACK) Modifier.weight(it.weight) else Modifier) }
        }
    }
}
