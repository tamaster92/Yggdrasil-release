package dev.yggdrasil.core.model

/** Plain description of one Android display, copied out of `android.view.Display`. */
data class DisplayInfo(
    val id: Int,
    val name: String,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val refreshRate: Float,
    val rotation: Int,
    val flags: Int,
    val isDefault: Boolean,
) {
    val sizeLabel: String get() = "${widthPx}x$heightPx"
}

/** Which display hosts which surface. [showcaseId] is null in single-screen mode. */
data class DisplayPlan(
    val homeId: Int,
    val showcaseId: Int?,
) {
    val isSingleScreen: Boolean get() = showcaseId == null
}

object DisplayPlanner {
    const val DEFAULT_DISPLAY_ID = 0

    /**
     * On the Thor the default display is the top screen (docs/HARDWARE.md), but Home belongs on the bottom screen.
     * So with two or more displays Home goes on the lowest-id non-default display and Showcase on the default one.
     * With one display it hosts Home and there is no Showcase.
     */
    fun plan(displays: List<DisplayInfo>): DisplayPlan {
        val default = displays.firstOrNull { it.isDefault } ?: displays.firstOrNull()
        val other = displays.filter { it.id != default?.id }.minByOrNull { it.id }
        return if (default == null) {
            DisplayPlan(homeId = DEFAULT_DISPLAY_ID, showcaseId = null)
        } else if (other == null) {
            DisplayPlan(homeId = default.id, showcaseId = null)
        } else {
            DisplayPlan(homeId = other.id, showcaseId = default.id)
        }
    }
}
