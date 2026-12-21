package dev.yggdrasil.core.model

/** How a platform's games are laid out in the popup that opens over Home. */
enum class PopupView(val label: String) {
    Grid("Grid"),
    Carousel("Carousel"),
    List("List"),
}

/** Keys of the per-platform choices kept in [ContentState.platformPrefs]: the view and the filter each platform last used. */
object PlatformPrefs {
    fun viewKey(systemId: String) = "view:$systemId"

    fun filterKey(systemId: String) = "filter:$systemId"

    fun view(prefs: Map<String, Int>, systemId: String): PopupView =
        PopupView.entries.getOrElse(prefs[viewKey(systemId)] ?: 0) {
            PopupView.Grid
        }

    fun filter(prefs: Map<String, Int>, systemId: String): GameFilter =
        GameFilter.entries.getOrElse(prefs[filterKey(systemId)] ?: 0) {
            GameFilter.All
        }
}
