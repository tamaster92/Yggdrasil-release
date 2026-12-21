package dev.yggdrasil.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.yggdrasil.app.ShellStore
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.Hotbar
import dev.yggdrasil.core.model.HotbarSlot
import dev.yggdrasil.core.model.PlatformPrefs
import dev.yggdrasil.core.model.Route
import dev.yggdrasil.core.model.ShellEvent
import dev.yggdrasil.core.model.Shortcuts
import dev.yggdrasil.core.model.WidgetCatalogue
import dev.yggdrasil.featureedithome.NameEntryScreen
import dev.yggdrasil.featurehome.PlatformPopup
import dev.yggdrasil.featurehome.PopupActions

/** Where an added item goes: the first free spot, a chosen cell, or a hotbar slot. In the route: auto, c<col>r<row> or s<slot>. */
private sealed interface AddTarget {
    data object Auto : AddTarget

    data class Cell(val col: Int, val row: Int) : AddTarget

    data class Slot(val index: Int) : AddTarget

    companion object {
        fun parse(text: String): AddTarget =
            when {
                text.startsWith("s") -> Slot(text.drop(1).toIntOrNull() ?: 0)
                text.startsWith("c") -> {
                    val (c, r) = text.drop(1).split('r').map { it.toIntOrNull() ?: 0 }.let { it[0] to it.getOrElse(1) { 0 } }
                    Cell(c, r)
                }
                else -> Auto
            }
    }
}

private val Kinds =
    listOf(
        Triple("game", "Game", "A game from one of your platforms"),
        Triple("platform", "Platform", "A platform tile"),
        Triple("widget", "Widget", "Continue, Random, Clock and the others"),
        Triple("folder", "Folder", "A group of games you choose"),
        Triple("app", "App", "Any installed app"),
        Triple("shortcut", "Shortcut", "Library, Apps, Settings and more"),
    )

/** The Add sheet and the pickers behind it, reached from Edit home. Returns false when the route is not one of them. */
@Composable
@Suppress("CyclomaticComplexMethod", "ReturnCount")
fun AddRoute(c: HostContext, route: Route, modifier: Modifier): Boolean {
    val parts = route.path.split('/')
    if (parts.size < 3 || parts[0] != "edithome" || parts[1] != "add") return false
    val raw = parts[2]
    val target = AddTarget.parse(raw)
    val kind = parts.getOrNull(3)
    val arg = parts.getOrNull(4)
    val where =
        when (target) {
            is AddTarget.Slot -> "Add to slot ${target.index + 1}"
            else -> "Add to home"
        }
    when (kind) {
        null -> AddSheet(where, target, { c.store.go(Route("edithome/add/$raw/$it")) }, modifier)
        "game" -> if (arg == null) GamePlatforms(c, raw, modifier) else GamePicker(c, arg, target)
        "platform" -> {
            val shown = c.homeItems().filter { it.kind == HomeItemKind.System }.map { it.ref }.toSet()
            val systems = c.library.systems.filter { !it.isAllGames && (target is AddTarget.Slot || it.id !in shown) }
            Rows("Platform", where, systems.map { it.name to "${it.gameCount} games" }, modifier) { i ->
                place(c, target, HomeGrid.systemItem(systems[i].id, 0, 0), systems[i].name)
            }
        }
        "widget" -> {
            val defs = WidgetCatalogue.available()
            Rows("Widget", where, defs.map { it.title to it.detail }, modifier) { i ->
                val def = defs[i]
                val id = HomeGrid.newWidgetId(c.homeItems(), def.ref)
                place(c, target, HomeItem(id, HomeItemKind.Widget, def.ref, def.sizes.first(), 0, 0), def.title)
            }
        }
        "folder" -> FolderPicker(c, raw, where, target, modifier)
        "folder-new" -> NewFolder(c, target, modifier)
        "app" -> {
            val apps = c.contentState.apps.filter { !it.system && !it.hidden }
            Rows("App", where, apps.map { it.name to "" }, modifier) { i ->
                place(c, target, HomeGrid.tileItem(HomeItemKind.App, apps[i].id), apps[i].name)
            }
        }
        "shortcut" -> {
            val defs = Shortcuts.all
            Rows("Shortcut", where, defs.map { it.label to "" }, modifier) { i ->
                place(c, target, HomeGrid.tileItem(HomeItemKind.Shortcut, defs[i].key), defs[i].label)
            }
        }
        else -> return false
    }
    return true
}

@Composable
private fun AddSheet(title: String, target: AddTarget, onPick: (String) -> Unit, modifier: Modifier) {
    val first = remember { FocusRequester() }
    YggPage(title, listOf(Hint("B", "Back"), Hint("A", "Choose")), modifier, firstFocus = first) {
        YggList {
            val kinds = Kinds.filter { target !is AddTarget.Slot || it.first != "widget" }
            items(kinds.size) { i ->
                val (key, label, detail) = kinds[i]
                YggRow(label, if (i == 0) Modifier.focusRequester(first) else Modifier, detail = detail, onClick = { onPick(key) })
            }
        }
    }
}

@Composable
private fun Rows(title: String, where: String, rows: List<Pair<String, String>>, modifier: Modifier, onPick: (Int) -> Unit) {
    val first = remember { FocusRequester() }
    YggPage("$where: $title", listOf(Hint("B", "Back"), Hint("A", "Add")), modifier, firstFocus = first) {
        if (rows.isEmpty()) {
            YggList { item { YggRow("Nothing to add", detail = "There is nothing of this kind left to put on Home") } }
        } else {
            YggList {
                items(rows.size) { i ->
                    YggRow(
                        rows[i].first,
                        if (i == 0) Modifier.focusRequester(first) else Modifier,
                        detail = rows[i].second.ifEmpty { null },
                        onClick = { onPick(i) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GamePlatforms(c: HostContext, raw: String, modifier: Modifier) {
    val systems = c.library.systems.filter { !it.isAllGames && it.gameCount > 0 }
    Rows("Game, pick a platform", "Add to home", systems.map { it.name to "${it.gameCount} games" }, modifier) { i ->
        c.store.go(Route("edithome/add/$raw/game/${systems[i].id}"))
    }
}

@Composable
private fun GamePicker(c: HostContext, systemId: String, target: AddTarget) {
    val system = c.library.systems.firstOrNull { it.id == systemId } ?: return
    val route = c.shell.current
    val prefs = c.contentState.platformPrefs
    val view = PlatformPrefs.view(prefs, systemId)
    val filter = PlatformPrefs.filter(prefs, systemId)
    val games = filter.apply(c.gamesIn(systemId))
    val indexKey = ShellStore.indexKey(route, filter.ordinal)
    val index = (c.shell.memory[indexKey] ?: 0).coerceIn(0, (games.size - 1).coerceAtLeast(0))
    Box(Modifier.fillMaxSize().background(YggTheme.colors.surface)) {
        PlatformPopup(
            system.name,
            system.gameCount,
            games,
            view,
            filter,
            index,
            PopupActions(
                onClose = { c.store.dispatch(ShellEvent.Back) },
                onOpenGame = {
                        id ->
                    place(c, target, HomeGrid.tileItem(HomeItemKind.Game, id), c.games.firstOrNull { it.id == id }?.title ?: id)
                },
                onView = { c.content.setPlatformPref(PlatformPrefs.viewKey(systemId), it.ordinal) },
                onFilter = { c.content.setPlatformPref(PlatformPrefs.filterKey(systemId), it.ordinal) },
                onIndex = { c.store.remember(indexKey, it) },
                setTabHandler = { c.store.tabInterceptor = it },
                setStartHandler = { c.store.startInterceptor = it },
            ),
        )
    }
}

@Composable
private fun FolderPicker(c: HostContext, raw: String, where: String, target: AddTarget, modifier: Modifier) {
    val cols = c.contentState.collections
    val rows =
        listOf("New folder" to "Name it, then add games from a game's menu") + cols.map { it.name to "${it.gameIds.size} games" }
    Rows("Folder", where, rows, modifier) { i ->
        if (i == 0) {
            c.store.go(
                Route("edithome/add/$raw/folder-new"),
            )
        } else {
            place(c, target, HomeGrid.tileItem(HomeItemKind.Folder, cols[i - 1].id), cols[i - 1].name)
        }
    }
}

@Composable
private fun NewFolder(c: HostContext, target: AddTarget, modifier: Modifier) {
    var name by remember { mutableStateOf("") }
    NameEntryScreen(
        "New folder",
        name,
        "Create folder",
        onName = { name = it },
        maxLength = MAX_NAME,
        onDone = {
            val clean = name.trim().split(' ').filter { it.isNotEmpty() }.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            if (clean.isNotEmpty()) {
                val id = c.content.createCollection(clean)
                place(c, target, HomeGrid.tileItem(HomeItemKind.Folder, id), clean)
            }
        },
        modifier = modifier,
    )
}

/** Puts the item where [target] says, tells the person, and goes back to Edit home. A tile already on Home is not added twice. */
private fun place(c: HostContext, target: AddTarget, item: HomeItem, name: String) {
    val items = c.editItems()
    when (target) {
        is AddTarget.Slot -> {
            c.content.setHotbar(Hotbar.set(Hotbar.resolve(c.contentState.hotbar), target.index, HotbarSlot(item.kind, item.ref)))
            c.store.toast("$name is on the hotbar")
        }
        else -> {
            if (items.any { it.id == item.id }) {
                c.store.toast("$name is already on Home")
                return
            }
            val (cols, rows) = c.zoomCols() to c.zoomRows()
            val out =
                if (target is AddTarget.Cell) {
                    HomeGrid.addAt(
                        items,
                        item,
                        target.col,
                        target.row,
                        cols,
                        rows,
                    )
                } else {
                    HomeGrid.add(items, item, cols, rows)
                }
            c.saveEdit(out)
            c.store.toast("$name added to Home")
        }
    }
    c.store.dispatch(ShellEvent.PopTo("edithome"))
}

private const val MAX_NAME = 24
