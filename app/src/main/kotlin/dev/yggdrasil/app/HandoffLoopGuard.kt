package dev.yggdrasil.app

/**
 * Spots Android starting Home on the top screen over and over. That only happens when nothing else holds the top
 * screen, because each copy hands itself to the bottom screen and closes, and Android answers with another one.
 */
class HandoffLoopGuard(private val limit: Int = LIMIT, private val windowMs: Long = WINDOW_MS) {
    private val times = ArrayDeque<Long>()

    /** Notes one hand-off at [nowMs] and returns true once [limit] of them fall inside the window. */
    fun record(nowMs: Long): Boolean {
        times.addLast(nowMs)
        while (times.isNotEmpty() && nowMs - times.first() > windowMs) times.removeFirst()
        return times.size >= limit
    }

    private companion object {
        const val LIMIT = 4
        const val WINDOW_MS = 2_000L
    }
}
