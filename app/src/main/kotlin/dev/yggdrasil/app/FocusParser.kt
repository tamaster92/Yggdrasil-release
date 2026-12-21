package dev.yggdrasil.app

/** Reads which app has the input focus out of `dumpsys window`. */
object FocusParser {
    private val top = Regex("""mTopFocusedDisplayId=(\d+)""")
    private val display = Regex("""Display: mDisplayId=(\d+)""")
    private val focus = Regex("""mCurrentFocus=Window\{\S+ u\d+ ([\w.]+)/([\w.$]+)""")

    /** The package whose window has the focus on the display that gets the buttons, or null when it cannot be told. */
    fun topFocusedPackage(dump: String): String? {
        val topId = top.find(dump)?.groupValues?.get(1) ?: return null
        return focusedComponent(dump, topId.toInt())?.first
    }

    /** The package and activity class whose window has the focus on [displayId], or null when it cannot be told. */
    fun focusedComponent(dump: String, displayId: Int): Pair<String, String>? {
        val starts = display.findAll(dump).toList()
        val start = starts.indexOfFirst { it.groupValues[1] == displayId.toString() }.takeIf { it >= 0 } ?: return null
        val end = starts.getOrNull(start + 1)?.range?.first ?: dump.length
        return focus.find(dump.substring(starts[start].range.first, end))?.let { it.groupValues[1] to it.groupValues[2] }
    }
}
