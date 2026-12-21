package dev.yggdrasil.featurecompanion

import androidx.compose.ui.graphics.ImageBitmap

/** What a guide is, so the reader knows how to show it. */
enum class GuideType { Pdf, Image, Text }

/** One guide in the list. */
data class GuideEntry(val path: String, val title: String, val type: GuideType)

/** One reading shown on the Widgets tab. */
data class WidgetReading(val title: String, val detail: String, val value: String)

/** Opens guides: page count, a page as a picture, or a text file. Calls block, so the screen runs them off the main thread. */
interface GuideReader {
    fun pageCount(guide: GuideEntry): Int

    fun page(guide: GuideEntry, index: Int, widthPx: Int): ImageBitmap?

    fun text(guide: GuideEntry): String
}

/** Everything the real companion screen needs. With this left out the screen shows the M1 sample. */
data class CompanionReal(
    val guides: List<GuideEntry>,
    val reader: GuideReader,
    val widgets: () -> List<WidgetReading>,
    val guideFolder: String,
    val reading: GuideEntry?,
    val onOpenGuide: (GuideEntry?) -> Unit,
    /** The browser in the Guides tab, and the page it opens on (a web search for this game's walkthrough). */
    val browser: BrowserHandle = BrowserHandle(),
    val searchUrl: String = "",
    /** The game's scraped manual, once downloaded. */
    val manual: GuideEntry? = null,
    /** A line about the manual lookup ("Looking for the manual..."), or blank. */
    val status: String = "",
    /** The shortcuts, and whether the accessibility service that watches for them is switched on. */
    val shortcuts: List<ShortcutRow> = emptyList(),
    val serviceOn: Boolean = true,
    val recorder: ComboRecording = NoRecorder,
    val editor: ShortcutsEditor = ShortcutsEditor(),
    val comboLabel: (Set<Int>) -> String = { it.joinToString(" + ") },
    val onAddShortcut: (Set<Int>, KeyChoice) -> Unit = { _, _ -> },
    val onChangeKey: (Int, KeyChoice) -> Unit = { _, _ -> },
    val onRemoveShortcut: (Int) -> Unit = {},
    val onTestShortcut: (Int) -> Unit = {},
)
