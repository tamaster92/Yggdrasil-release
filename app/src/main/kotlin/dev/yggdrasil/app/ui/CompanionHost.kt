package dev.yggdrasil.app.ui

import dev.yggdrasil.app.DeviceControl
import dev.yggdrasil.app.GuideStore
import dev.yggdrasil.core.data.guides.GuideFinder
import dev.yggdrasil.core.input.Hotkey
import dev.yggdrasil.core.input.Shortcut
import dev.yggdrasil.featurecompanion.BrowserHandle
import dev.yggdrasil.featurecompanion.CompanionReal
import dev.yggdrasil.featurecompanion.GuideEntry
import dev.yggdrasil.featurecompanion.KeyChoices
import dev.yggdrasil.featurecompanion.ShortcutRow
import dev.yggdrasil.featurecompanion.ShortcutsEditor
import dev.yggdrasil.featurecompanion.WidgetReading
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MINUTES_PER_HOUR = 60

/** What the real companion screen shows for [title]. */
@Suppress("LongParameterList")
fun companionReal(
    c: HostContext,
    gameId: String,
    title: String,
    reading: GuideEntry?,
    manual: GuideEntry?,
    status: String,
    browser: BrowserHandle,
    shortcutList: List<Shortcut>,
    editor: ShortcutsEditor,
    onOpen: (GuideEntry?) -> Unit,
): CompanionReal {
    val store = c.store
    val guides: GuideStore = store.guides
    val device: DeviceControl = store.device
    val game = c.games.firstOrNull { it.id == gameId }
    return CompanionReal(
        guides = guides.guidesFor(title),
        reader = guides,
        widgets = {
            val session = store.launcher.sessionMinutes()
            val total = (game?.playtimeMinutes ?: 0) + session
            listOf(
                WidgetReading("Time", "", SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())),
                WidgetReading("Battery", "", "${device.batteryPercent()}%"),
                WidgetReading("This session", "", duration(session)),
                WidgetReading("Total played", "", duration(total)),
            )
        },
        shortcuts = shortcutList.map { ShortcutRow(it.label, KeyChoices.nameOf(it.key)) },
        serviceOn = store.hotkeys.serviceEnabled(),
        recorder = store.recorder,
        editor = editor,
        comboLabel = { Hotkey.labelOf(it) },
        onAddShortcut = { keys, choice ->
            if (keys == store.hotkeys.hotkey.value.keys) {
                store.toast("That is the overlay hotkey")
            } else {
                store.shortcuts.add(Shortcut(keys, choice.keyCode))
            }
        },
        onChangeKey = { index, choice -> store.shortcuts.changeKey(index, choice.keyCode) },
        onRemoveShortcut = { store.shortcuts.remove(it) },
        onTestShortcut = { index -> shortcutList.getOrNull(index)?.let { store.launcher.sendKeyboardKey(it.key) } },
        guideFolder = GuideFinder.ROOT,
        reading = reading,
        onOpenGuide = onOpen,
        browser = browser,
        searchUrl = "https://duckduckgo.com/?q=" + URLEncoder.encode("$title walkthrough", "UTF-8"),
        manual = manual,
        status = status,
    )
}

private fun duration(minutes: Int): String =
    if (minutes < MINUTES_PER_HOUR) "$minutes min" else "${minutes / MINUTES_PER_HOUR} h ${minutes % MINUTES_PER_HOUR} m"
