package dev.yggdrasil.core.model

/** A screen, named as in docs/SCREENS.md (for example `home`, `system/ps2`, `game/g-0`). */
data class Route(val path: String) {
    val root: String get() = path.substringBefore('/')
    val arg: String get() = path.substringAfter('/', "")

    companion object {
        val Home = Route("home")
        val XMenu = Route("xmenu")
        val Debug = Route("debug")

        fun system(id: String) = Route("system/$id")

        fun game(id: String) = Route("game/$id")
    }
}

/** What the player pressed, after the Thor's duplicate keys are removed. See `core-input` KeyMap. */
enum class GamepadAction { Back, XMenu, Options, SwapScreens, TabPrevious, TabNext, Start, SelectButton }

/** The thing the bottom screen has focused. The top screen shows it large. */
sealed interface FocusedItem {
    data class System(val id: String) : FocusedItem

    data class Game(val id: String) : FocusedItem

    data class App(val id: String) : FocusedItem

    /** A row on the Emulators screen. */
    data class Emulator(val id: String) : FocusedItem

    /** A widget on the home grid: [id] is its item id, [ref] its type (see WidgetCatalogue). */
    data class HomeWidget(val id: String, val ref: String) : FocusedItem
}

data class ShellState(
    val stack: List<Route> = listOf(Route.Home),
    val focus: FocusedItem? = null,
    /** True after RT: the two displays trade what they show. */
    val swapped: Boolean = false,
    /** Last focused index per route, so focus is restored when coming back. */
    val memory: Map<String, Int> = emptyMap(),
) {
    val current: Route get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1
}

sealed interface ShellEvent {
    data class Navigate(val route: Route) : ShellEvent

    data object Back : ShellEvent

    data class Focus(val item: FocusedItem?) : ShellEvent

    data class Remember(val path: String, val index: Int) : ShellEvent

    data object Swap : ShellEvent

    /** Goes back to the nearest screen on the stack with this path, dropping everything opened after it. Does nothing if it isn't there. */
    data class PopTo(val path: String) : ShellEvent

    /** Start over from one screen (after the setup wizard or quitting a game). */
    data class Reset(val route: Route) : ShellEvent
}

/**
 * Pure reducer so navigation rules are unit-tested. B goes back one level; a screen opened with nothing behind it
 * goes to Home, and on Home it does nothing.
 */
fun ShellState.reduce(event: ShellEvent): ShellState =
    when (event) {
        is ShellEvent.Navigate -> if (event.route == current) this else copy(stack = stack + event.route, focus = null)
        ShellEvent.Back ->
            when {
                canGoBack -> copy(stack = stack.dropLast(1), focus = null)
                current != Route.Home -> copy(stack = listOf(Route.Home), focus = null)
                else -> this
            }
        is ShellEvent.PopTo ->
            stack.indexOfLast { it.path == event.path }.let { at -> if (at < 0) this else copy(stack = stack.take(at + 1), focus = null) }
        is ShellEvent.Focus -> copy(focus = event.item)
        is ShellEvent.Remember -> copy(memory = memory + (event.path to event.index))
        ShellEvent.Swap -> copy(swapped = !swapped)
        is ShellEvent.Reset -> copy(stack = listOf(event.route), focus = null)
    }
