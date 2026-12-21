package dev.yggdrasil.featurecompanion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggChip
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import kotlinx.coroutines.delay

private val Tabs = listOf("Shortcuts", "Widgets", "Guides")
private val RealTabs = listOf("Shortcuts", "Widgets", "Manual", "Guides")
private val Guides = listOf("Harbour walkthrough", "All collectibles", "Boss: the Leviathan", "Fishing spots map", "Secret ending")
private const val WIDGET_REFRESH_MS = 15_000L

/**
 * Companion mode: the game runs on the other screen, this one offers guides, shortcuts and widgets. With [real] left
 * out everything is the M1 sample; with it, only what is built is shown and the rest says so.
 */
@Composable
fun CompanionScreen(gameTitle: String, onToast: (String) -> Unit, modifier: Modifier = Modifier, real: CompanionReal? = null) {
    val first = remember { FocusRequester() }
    // It opens on Shortcuts, unless a guide is already open: then it opens on that guide.
    var tab by remember {
        mutableStateOf(
            if (real?.reading != null) {
                "Guides"
            } else if (real != null) {
                RealTabs.first()
            } else {
                Tabs.first()
            },
        )
    }
    var source by remember { mutableStateOf("Web") }
    var reading by remember { mutableStateOf<String?>(null) }
    val readingReal = real?.reading
    var pageLabel by remember { mutableStateOf("") }
    val hints =
        if (real != null && readingReal != null) {
            listOf(Hint("B", "All guides"), Hint("◀ ▶", "Pages"), Hint("▲ ▼", "Scroll"))
        } else if (real != null && tab == "Shortcuts" && real.editor.inside) {
            listOf(Hint("B", "Back"), Hint("A", "Select"))
        } else if (real != null && tab == "Guides" && source == "Web") {
            listOf(Hint("B", "Back"), Hint("LB RB", "Tabs"), Hint("▲ ▼", "Scroll"))
        } else {
            listOf(Hint("B", "Back"), Hint("A", "Open"))
        }
    // LB and RB step through the tabs (the activity turns them into this), so the controller never gets stuck inside the browser.
    if (real != null) {
        DisposableEffect(real.browser, readingReal) {
            real.browser.tabStepper =
                if (readingReal == null) {
                    { step -> tab = RealTabs[(RealTabs.indexOf(tab) + step).coerceIn(0, RealTabs.lastIndex)] }
                } else {
                    null
                }
            onDispose { real.browser.tabStepper = null }
        }
    }
    YggPage(
        "Companion",
        hints,
        modifier,
        if (pageLabel.isEmpty() || readingReal == null) gameTitle else "$gameTitle · $pageLabel",
        first,
    ) {
        if (readingReal == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (real != null) RealTabs else Tabs).forEachIndexed { i, t ->
                    YggChip(t, t == tab, {
                        tab = t
                        reading = null
                    }, if (i == 0) Modifier.focusRequester(first) else Modifier)
                }
            }
        }
        when (tab) {
            "Guides" ->
                if (real != null) {
                    if (readingReal == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            YggChip("Web", source == "Web", { source = "Web" })
                            YggChip("My files (${real.guides.size})", source == "Files", { source = "Files" })
                        }
                    }
                    if (source == "Web" && readingReal == null) {
                        GuideBrowser(real.browser, real.searchUrl, Modifier.weight(1f))
                    } else {
                        RealGuides(real, readingReal) { pageLabel = it }
                    }
                } else if (reading != null) {
                    Text(reading.orEmpty(), style = YggTheme.type.heading, color = YggTheme.colors.accent)
                    Text(
                        "Follow the harbour wall east, take the lower gate and watch for the tide bell. Save before the lift.",
                        style = YggTheme.type.body.copy(fontSize = 16.sp),
                        color = YggTheme.colors.text,
                    )
                    YggChip("Close guide", false, { reading = null })
                } else {
                    YggList(Modifier.weight(1f)) { items(Guides) { g -> YggRow(g, trailing = "Read", onClick = { reading = g }) } }
                }
            "Shortcuts" ->
                if (real != null) {
                    RealShortcuts(real)
                } else {
                    YggList(Modifier.weight(1f)) {
                        items(listOf("Select + RB  presses  F5", "Select + LB  presses  F7", "Select + R3  presses  Space")) { m ->
                            YggRow(m, trailing = "Test", onClick = { onToast("Key sent to the game") })
                        }
                    }
                }
            "Manual" -> if (real != null) RealManual(real, readingReal) { pageLabel = it }
            else -> WidgetsRow(real)
        }
    }
}

@Composable
private fun ColumnScope.RealGuides(real: CompanionReal, reading: GuideEntry?, onPageLabel: (String) -> Unit) {
    if (reading != null) {
        GuideReaderView(reading, real.reader, onPageLabel, Modifier.weight(1f))
    } else if (real.guides.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("No guides for this game yet", style = YggTheme.type.heading, color = YggTheme.colors.text)
            Text(
                "Put PDFs, pictures or text files in ${real.guideFolder}, either in a folder named after the game " +
                    "or named after it. Anything in the _all folder shows for every game.",
                style = YggTheme.type.body.copy(fontSize = 15.sp),
                color = YggTheme.colors.textMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    } else {
        YggList(Modifier.weight(1f)) {
            items(real.guides) { g -> YggRow(g.title, detail = g.type.name, trailing = "Read", onClick = { real.onOpenGuide(g) }) }
        }
    }
}

@Composable
private fun ColumnScope.RealManual(real: CompanionReal, reading: GuideEntry?, onPageLabel: (String) -> Unit) {
    val manual = real.manual
    if (reading != null) {
        GuideReaderView(reading, real.reader, onPageLabel, Modifier.weight(1f))
    } else if (manual == null) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(real.status.ifBlank { "No manual for this game yet" }, style = YggTheme.type.heading, color = YggTheme.colors.text)
            Text(
                "The manual comes from ScreenScraper the first time this opens, so it needs a Wi-Fi connection and a scraper login.",
                style = YggTheme.type.body.copy(fontSize = 15.sp),
                color = YggTheme.colors.textMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    } else {
        YggList(Modifier.weight(1f)) {
            item { YggRow(manual.title, detail = manual.type.name, trailing = "Read", onClick = { real.onOpenGuide(manual) }) }
        }
    }
}

@Composable
private fun WidgetsRow(real: CompanionReal?) {
    var readings by remember { mutableStateOf(real?.widgets?.invoke() ?: emptyList()) }
    LaunchedEffect(real) {
        while (real != null) {
            delay(WIDGET_REFRESH_MS)
            readings = real.widgets()
        }
    }
    val sample = listOf(WidgetReading("Depth", "", "42 m"), WidgetReading("Oxygen", "", "78%"), WidgetReading("Crew", "", "3 / 4"))
    val shown = if (real != null) readings else sample
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        shown.forEach { w ->
            Box(
                Modifier.weight(1f).height(110.dp).background(YggTheme.colors.surface, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(w.value, style = YggTheme.type.heading.copy(fontSize = 22.sp), color = YggTheme.colors.accent)
                    Text(w.title, style = YggTheme.type.label, color = YggTheme.colors.text)
                    if (w.detail.isNotEmpty()) Text(w.detail, style = YggTheme.type.label, color = YggTheme.colors.textMuted)
                }
            }
        }
    }
}
