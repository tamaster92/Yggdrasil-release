package dev.yggdrasil.core.data.feedback

import org.json.JSONObject

enum class FeedbackType(val label: String, val tag: String) {
    Bug("Bug", "bug"),
    Idea("Idea", "idea"),
    Other("Other", "feedback"),
}

/** The device facts a report may carry. None of it identifies the owner. */
data class FeedbackDevice(val appVersion: String, val device: String, val android: String, val screens: Int)

/** The game that was in front, by platform and emulator only: never its title, path or library. */
data class FeedbackGame(val platform: String, val emulator: String)

/**
 * One piece of feedback and what is attached to it. Each attachment is null when the sender left it out, so what the
 * preview shows is exactly what [markdown] and [toJson] send.
 */
data class FeedbackReport(
    val type: FeedbackType,
    val note: String,
    val device: FeedbackDevice? = null,
    val screen: String? = null,
    val game: FeedbackGame? = null,
) {
    private val cleanNote get() = clean(note, MAX_NOTE)

    /** The issue title: the type and the first line of the note. */
    val title: String
        get() {
            val first = cleanNote.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
            return "[${type.label}] " + if (first.length > MAX_TITLE) first.take(MAX_TITLE - 1).trimEnd() + "…" else first
        }

    /** The note, then the attached facts, as the issue body and as the text the share sheet sends. */
    fun markdown(): String =
        buildString {
            append(cleanNote)
            val facts =
                listOfNotNull(
                    device?.let { "App: ${clean(it.appVersion, FACT)}" },
                    device?.let { "Device: ${clean(it.device, FACT)}, Android ${clean(it.android, FACT)}, ${it.screens} screen(s)" },
                    screen?.let { "Screen: ${clean(it, FACT)}" },
                    game?.let { "Game: ${clean(it.platform, FACT)} on ${clean(it.emulator, FACT)}" },
                )
            val list = facts.joinToString("\n") { "- $it" }
            if (facts.isNotEmpty()) append(if (cleanNote.isEmpty()) list else "\n\n---\n$list")
        }

    /** What the relay receives: a title, the label and the body. The relay builds the issue from these alone. */
    fun toJson(): String =
        JSONObject()
            .put("type", type.tag)
            .put("title", title)
            .put("body", markdown())
            .toString()

    companion object {
        const val MAX_NOTE = 4000
        private const val MAX_TITLE = 70
        private const val FACT = 120

        /** Control characters out (a newline and tab stay), whitespace trimmed, cut to [max]. */
        fun clean(text: String, max: Int): String =
            text.filter { it == '\n' || it == '\t' || !it.isISOControl() }.trim().take(max)
    }
}
