package dev.yggdrasil.app

/**
 * The developer tools (the Debug menu, the hardware probes and the route jump used for testing) exist only in builds made for
 * development. A public release is built with `BuildConfig.DEV_MENU` off, and then none of them can be opened, by a button or by
 * another app starting Home with a route.
 */
object DevMenu {
    private val devRoots = setOf("debug", "debugmenu")

    /** Whether this build has the developer tools. */
    val enabled: Boolean get() = BuildConfig.DEV_MENU

    /** Whether the shell may open [path] at all. */
    fun allowsRoute(path: String, enabled: Boolean = this.enabled): Boolean = enabled || path.substringBefore('/') !in devRoots

    /** Whether Home may jump to [path] when another app asks for it. The overlay is the one jump the launcher itself makes. */
    fun allowsJump(path: String, enabled: Boolean = this.enabled): Boolean = enabled || path.startsWith("overlay/")
}
