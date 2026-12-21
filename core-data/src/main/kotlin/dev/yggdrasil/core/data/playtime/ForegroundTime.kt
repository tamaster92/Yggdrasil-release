package dev.yggdrasil.core.data.playtime

/** An emulator activity coming to the front ([resumed]) or leaving it, as Android's usage events report it. */
data class UsageEvent(val time: Long, val resumed: Boolean, val activity: String)

/** How long the app was in front, and whether it still is at the end of the window. */
data class Foreground(val millis: Long, val stillOpen: Boolean)

/** Adds up the time an app spent in front from its activity resume and pause events. */
object ForegroundTime {
    fun of(events: List<UsageEvent>, to: Long): Foreground {
        val open = mutableSetOf<String>()
        var since = 0L
        var total = 0L
        for (e in events.sortedBy { it.time }) {
            val wasOpen = open.isNotEmpty()
            if (e.resumed) open.add(e.activity) else open.remove(e.activity)
            if (!wasOpen && open.isNotEmpty()) since = e.time
            if (wasOpen && open.isEmpty()) total += e.time - since
        }
        val still = open.isNotEmpty()
        if (still) total += (to - since).coerceAtLeast(0L)
        return Foreground(total, still)
    }
}
