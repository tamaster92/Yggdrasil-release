package dev.yggdrasil.app

import dev.yggdrasil.core.data.ContentRepository
import dev.yggdrasil.core.data.LibraryRepository
import dev.yggdrasil.core.model.AndroidGames
import dev.yggdrasil.core.model.EmulatorStatus
import dev.yggdrasil.core.model.FocusedItem
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.HomeZoom
import dev.yggdrasil.core.model.Hotbar
import dev.yggdrasil.core.model.OptionItem
import dev.yggdrasil.core.model.OptionsMenu
import dev.yggdrasil.core.model.Route
import dev.yggdrasil.core.model.ShellEvent
import dev.yggdrasil.core.model.ShellState
import dev.yggdrasil.core.model.Shortcuts
import dev.yggdrasil.core.model.WidgetCatalogue
import dev.yggdrasil.core.model.WidgetSize
import javax.inject.Inject
import javax.inject.Singleton

/** Builds the Options menu (Y) for whatever is focused. Contexts: Game, In a collection, System, App, Home tile, Save. */
@Singleton
@Suppress("TooManyFunctions")
class OptionsFactory
    @Inject
    constructor(
        private val library: LibraryRepository,
        private val content: ContentRepository,
    ) {
        @Suppress("CyclomaticComplexMethod")
        fun build(state: ShellState, store: ShellStore): OptionsMenu? {
            val route = state.current
            val focus = state.focus
            val gameId = (focus as? FocusedItem.Game)?.id ?: route.arg.takeIf { route.root == "game" }
            return when {
                route.path.startsWith("library/collection/") && gameId != null ->
                    collectionMenu(
                        route.arg.substringAfter('/'),
                        gameId,
                        store,
                    )
                gameId != null -> gameMenu(gameId, store)
                route.path == "emulators" && focus is FocusedItem.Emulator -> emulatorMenu(focus.id, store)
                route.path == "tools" && focus is FocusedItem.App -> toolsMenu(focus.id, store)
                focus is FocusedItem.App -> appMenu(focus.id, store)
                route.root == "system" -> systemMenu(route.arg, store)
                focus is FocusedItem.System -> tileMenu(focus.id, store, route.path == "edithome")
                focus is FocusedItem.HomeWidget && focus.id.startsWith("empty:") -> emptyCellMenu(focus.id, store)
                focus is FocusedItem.HomeWidget && focus.id.startsWith("hotbar:") -> hotbarMenu(focus.id, store, route.path == "edithome")
                focus is FocusedItem.HomeWidget && !focus.id.startsWith("widget:") -> placedMenu(focus, store, route.path == "edithome")
                focus is FocusedItem.HomeWidget -> widgetMenu(focus, store, route.path == "edithome")
                else -> null
            }
        }

        private fun gameMenu(id: String, store: ShellStore): OptionsMenu? {
            val game = library.game(id) ?: return null
            return OptionsMenu(
                "Game",
                game.title,
                listOf(
                    OptionItem("Play") { store.go(Route("launch/$id")) },
                    OptionItem(if (game.favourite) "Remove from favourites" else "Add to favourites") { library.toggleFavourite(id) },
                    homeToggle(HomeItemKind.Game, id, game.title, store),
                    OptionItem("Edit details") { store.go(Route("options/flows/edit/$id")) },
                    OptionItem("Choose art") { store.go(Route("options/flows/art/$id")) },
                    OptionItem("Fix match") { store.go(Route("options/flows/match/$id")) },
                ) +
                    (
                        if (store.ra.account.value.ready && store.ra.supports(game.systemId)) {
                            listOf(OptionItem("Fix RetroAchievements match") { store.go(Route("options/flows/ramatch/$id")) })
                        } else {
                            emptyList()
                        }
                    ) +
                    (
                        game.androidPackage?.let { pkg ->
                            listOf(
                                OptionItem("Remove from Android games", danger = true) {
                                    store.toggleAndroidGame(pkg, game.title, false)
                                    store.dispatch(ShellEvent.Back)
                                },
                            )
                        } ?: listOf(
                            OptionItem("Change emulator") { store.go(Route("options/flows/emulator/$id")) },
                            OptionItem("Match an app") { store.go(Route("options/flows/matchapp/$id")) },
                        )
                    ) +
                    listOf(
                        OptionItem("Add to a collection") { store.go(Route("options/flows/collection/$id")) },
                        OptionItem("Open companion") { store.go(Route("companion/$id")) },
                        OptionItem(if (game.hidden) "Unhide game" else "Hide game") {
                            library.setHidden(id, !game.hidden)
                            store.toast(
                                if (game.hidden) {
                                    "${game.title} is back in the lists"
                                } else {
                                    "${game.title} hidden. Turn on Show hidden games in Settings > Library to bring it back"
                                },
                            )
                        },
                    ),
            )
        }

        private fun collectionMenu(collectionId: String, gameId: String, store: ShellStore): OptionsMenu? {
            val game = library.game(gameId) ?: return null
            return OptionsMenu(
                "In a collection",
                game.title,
                listOf(
                    OptionItem("Open game") { store.go(Route.game(gameId)) },
                    OptionItem("Reorder this collection") { store.go(Route("options/flows/reorder/$collectionId")) },
                    OptionItem("Remove from collection", danger = true) {
                        content.toggleInCollection(collectionId, gameId)
                        store.toast("Removed from collection")
                    },
                ),
            )
        }

        private fun systemMenu(id: String, store: ShellStore): OptionsMenu? {
            val system = library.systems.firstOrNull { it.id == id } ?: return null
            if (id == AndroidGames.SYSTEM_ID) {
                return OptionsMenu(
                    "System",
                    system.name,
                    listOf(
                        OptionItem("Choose Android games") { store.go(Route("apps/games")) },
                        OptionItem("Choose art") { store.go(Route("options/flows/sysart/$id")) },
                        OptionItem("Hide from home") { removeTile(id, store) },
                    ),
                )
            }
            return OptionsMenu(
                "System",
                system.name,
                listOf(
                    OptionItem("Rescan this system") { store.rescanSystem(id, system.name) },
                    OptionItem("Set default emulator") { store.go(Route("options/flows/sysemu/$id")) },
                    OptionItem("Choose art") { store.go(Route("options/flows/sysart/$id")) },
                    OptionItem("Hide from home") { removeTile(id, store) },
                ),
            )
        }

        private fun layout() =
            HomeGrid.resolve(content.state.value.homeLayout, content.state.value.homeOrder, library.systems.map { it.id })

        private fun tileMenu(id: String, store: ShellStore, editing: Boolean): OptionsMenu? {
            val system = library.systems.firstOrNull { it.id == id } ?: return null
            val items =
                buildList {
                    if (!editing) {
                        add(OptionItem("Open") { store.go(Route.system(id)) })
                        add(OptionItem("Rescan this system") { store.rescanSystem(id, system.name) })
                        add(OptionItem("Set default emulator") { store.go(Route("options/flows/sysemu/$id")) })
                        add(OptionItem("Choose art") { store.go(Route("options/flows/sysart/$id")) })
                        add(OptionItem("Move tile") { store.go(Route("edithome")) })
                    }
                    add(OptionItem("Remove from home", danger = true) { removeTile(id, store) })
                }
            return OptionsMenu("Home tile", system.name, items)
        }

        private fun widgetMenu(focus: FocusedItem.HomeWidget, store: ShellStore, editing: Boolean): OptionsMenu {
            val def = WidgetCatalogue.def(focus.ref)
            val item = layout().firstOrNull { it.id == focus.id }
            val next = item?.let(HomeGrid::nextSize)
            val items =
                buildList {
                    if (!editing) add(OptionItem("Edit home") { store.go(Route("edithome")) })
                    if (def?.ref == WidgetCatalogue.RANDOM) {
                        add(
                            OptionItem("Pick another game") {
                                RandomRolls.rolls[focus.id] = (RandomRolls.rolls[focus.id] ?: 0) + 1
                            },
                        )
                    }
                    if (next != null) add(OptionItem("Resize to ${next.label}") { resize(focus.id, next, store) })
                    if (def != null && (def.options.isNotEmpty() || def.ref == WidgetCatalogue.NOW_PLAYING)) {
                        add(
                            OptionItem(
                                "Widget settings",
                            ) { store.go(Route("edithome/options/${focus.id.removePrefix("widget:").replace(':', '-')}")) },
                        )
                    }
                    add(OptionItem("Remove from home", danger = true) { removeItem(focus.id, store) })
                }
            return OptionsMenu("Home tile", def?.title ?: focus.ref, items)
        }

        /** In Edit home the layout is edited on the grid of the current zoom and flowed back; anywhere else the saved one is edited. */
        private fun editing(store: ShellStore) = store.state.value.stack.any { it.path == "edithome" }

        private fun resize(id: String, size: WidgetSize, store: ShellStore) {
            val (cols, rows) = HomeZoom.cols(content.state.value.homeZoom) to HomeZoom.rows(content.state.value.homeZoom)
            val zoomed = editing(store)
            val out =
                if (zoomed) {
                    HomeGrid.resize(
                        HomeGrid.reflow(layout(), cols, rows),
                        id,
                        size,
                        cols,
                        rows,
                    )
                } else {
                    HomeGrid.resize(layout(), id, size)
                }
            when {
                out == null -> store.toast("No room for ${size.label} there")
                zoomed -> content.setHomeLayout(HomeGrid.unflow(out, cols, rows))
                else -> content.setHomeLayout(out)
            }
        }

        private fun removeItem(id: String, store: ShellStore) {
            val (cols, rows) = HomeZoom.cols(content.state.value.homeZoom) to HomeZoom.rows(content.state.value.homeZoom)
            val kept = HomeGrid.remove(if (editing(store)) HomeGrid.reflow(layout(), cols, rows) else layout(), id)
            content.setHomeLayout(if (editing(store)) HomeGrid.unflow(kept, cols, rows) else kept)
            store.toast("Removed. Add it back in Edit home")
        }

        /** Y on an app in the Tools popup: open it, move it along the list, or take it out. */
        private fun toolsMenu(pkg: String, store: ShellStore): OptionsMenu? {
            val list = content.state.value.toolApps
            val at = list.indexOf(pkg)
            if (at < 0) return null
            val apps = if (store.control.useFake.value) content.state.value.apps else store.realContent.state.value.apps
            val name = apps.firstOrNull { it.id == pkg }?.name ?: pkg

            fun moved(by: Int) = list.toMutableList().also { java.util.Collections.swap(it, at, at + by) }
            return OptionsMenu(
                "Tools",
                name,
                buildList {
                    add(OptionItem("Open") { if (!store.openApp(pkg)) store.toast("$name cannot be opened") })
                    val toolId = store.appUpdates.toolIdOf(pkg)
                    val update = store.appUpdates.toolUpdate(pkg)
                    if (toolId != null && update != null) add(OptionItem("Update to ${update.tag}") { store.updateTool(toolId) })
                    if (at > 0) add(OptionItem("Move earlier") { content.setToolApps(moved(-1)) })
                    if (at < list.lastIndex) add(OptionItem("Move later") { content.setToolApps(moved(1)) })
                    add(OptionItem("Remove from Tools", danger = true) { content.setToolApps(list - pkg) })
                },
            )
        }

        private fun emulatorMenu(id: String, store: ShellStore): OptionsMenu? {
            val emulator = store.realContent.state.value.emulators.firstOrNull { it.id == id } ?: return null
            val update = store.appUpdates.updateFor(id)
            val viaStore = store.appUpdates.viaStore(id)
            val updateItem =
                when {
                    update != null && viaStore -> OptionItem("Update on Play Store (${update.tag})") { store.updateEmulator(id) }
                    update != null -> OptionItem("Update to ${update.tag}") { store.updateEmulator(id) }
                    viaStore && emulator.status == EmulatorStatus.Installed ->
                        OptionItem(
                            "Open Play Store page",
                        ) { store.updateEmulator(id) }
                    else -> null
                }
            val items =
                listOfNotNull(updateItem) +
                    listOf(
                        OptionItem("Rename") { store.go(Route("emulators/rename/$id")) },
                        OptionItem("Make primary") { store.makePrimaryEmulator(id, emulator.name) },
                    )
            val remove = OptionItem("Remove", danger = true) { store.removeCustomEmulator(id, emulator.name) }
            val uninstall =
                OptionItem("Uninstall", danger = true) {
                    val systems = emulator.defaultFor.joinToString(", ")
                    store.confirm(
                        ConfirmRequest(
                            "Uninstall ${emulator.name}?",
                            "Android asks you to confirm. Its settings and saves inside the app go with it, " +
                                "and games for $systems will not open until you pick another emulator.",
                            "Continue",
                            danger = true,
                        ) {
                            store.dismissConfirm()
                            store.uninstallApp(emulator.packageName, emulator.name)
                        },
                    )
                }
            val canUninstall = emulator.status == EmulatorStatus.Installed && emulator.packageName.isNotBlank()
            return OptionsMenu(
                "Emulator",
                emulator.name,
                items + listOfNotNull(uninstall.takeIf { canUninstall }, remove.takeIf { emulator.custom }),
            )
        }

        private fun appMenu(id: String, store: ShellStore): OptionsMenu? {
            val apps = if (store.control.useFake.value) content.state.value.apps else store.realContent.state.value.apps
            val app = apps.firstOrNull { it.id == id } ?: return null
            val android = library.games.value.mapNotNull { it.androidPackage }.toSet()
            return OptionsMenu(
                "App",
                app.name,
                listOf(
                    OptionItem("Open") { if (!store.openApp(id)) store.toast("${app.name} cannot be opened") },
                    homeToggle(HomeItemKind.App, id, app.name, store),
                    OptionItem(if (id in android) "Remove from Android games" else "Add to Android games") {
                        store.toggleAndroidGame(id, app.name, id !in android)
                    },
                    OptionItem(if (app.hidden) "Unhide app" else "Hide app") { store.hideApp(app.id, app.name, !app.hidden) },
                ) +
                    if (app.system) {
                        emptyList()
                    } else {
                        listOf(
                            OptionItem("Uninstall", danger = true) {
                                store.confirm(
                                    ConfirmRequest("Uninstall ${app.name}?", "Android asks you to confirm.", "Continue", danger = true) {
                                        store.dismissConfirm()
                                        store.uninstallApp(app.id, app.name)
                                    },
                                )
                            },
                        )
                    },
            )
        }

        private fun removeTile(id: String, store: ShellStore) = removeItem(HomeGrid.systemId(id), store)

        /** Add to Home or Remove from Home, whichever the item needs. The item goes in the first free spot; Edit home moves it. */
        private fun homeToggle(kind: HomeItemKind, ref: String, name: String, store: ShellStore): OptionItem {
            val id = HomeGrid.itemId(kind, ref)
            return if (layout().any { it.id == id }) {
                OptionItem("Remove from Home") { removeItem(id, store) }
            } else {
                OptionItem("Add to Home") {
                    content.setHomeLayout(HomeGrid.add(layout(), HomeGrid.tileItem(kind, ref)))
                    store.toast("$name added to Home")
                }
            }
        }

        private fun emptyCellMenu(id: String, store: ShellStore): OptionsMenu {
            val (col, row) = id.removePrefix("empty:").split(':').map { it.toIntOrNull() ?: 0 }.let { it[0] to it.getOrElse(1) { 0 } }
            return OptionsMenu(
                "Empty cell",
                "Nothing here yet",
                listOf(OptionItem("Add here") { store.go(Route("edithome/add/c${col}r$row")) }),
            )
        }

        private fun hotbarMenu(id: String, store: ShellStore, editing: Boolean): OptionsMenu? {
            if (!editing) return null
            val slot = id.removePrefix("hotbar:").toIntOrNull() ?: return null
            val bar = Hotbar.resolve(content.state.value.hotbar)
            val items =
                buildList {
                    add(
                        OptionItem(
                            if (bar[slot].kind == HomeItemKind.Empty) "Add" else "Replace",
                        ) { store.go(Route("edithome/add/s$slot")) },
                    )
                    if (slot > 0) add(OptionItem("Move left") { Hotbar.move(bar, slot, -1)?.let(content::setHotbar) })
                    if (slot < bar.lastIndex) add(OptionItem("Move right") { Hotbar.move(bar, slot, 1)?.let(content::setHotbar) })
                    if (bar[slot].kind != HomeItemKind.Empty) {
                        add(
                            OptionItem("Clear slot", danger = true) { content.setHotbar(Hotbar.clear(bar, slot)) },
                        )
                    }
                }
            return OptionsMenu("Hotbar slot", "Slot ${slot + 1}", items)
        }

        /** A shortcut or folder on the grid. */
        private fun placedMenu(focus: FocusedItem.HomeWidget, store: ShellStore, editing: Boolean): OptionsMenu {
            val name =
                when {
                    focus.id.startsWith("folder:") -> content.state.value.collections.firstOrNull { it.id == focus.ref }?.name ?: focus.ref
                    else -> Shortcuts.def(focus.ref)?.label ?: focus.ref
                }
            val items =
                buildList {
                    if (!editing && focus.id.startsWith("folder:")) add(OptionItem("Open") { store.go(Route("folder/${focus.ref}")) })
                    if (!editing && focus.id.startsWith("folder:")) {
                        add(OptionItem("Choose art") { store.go(Route("options/flows/folderart/${focus.ref}")) })
                    }
                    add(OptionItem("Remove from Home", danger = true) { removeItem(focus.id, store) })
                }
            return OptionsMenu("Home tile", name, items)
        }
    }
