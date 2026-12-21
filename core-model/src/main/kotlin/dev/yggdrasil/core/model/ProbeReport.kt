package dev.yggdrasil.core.model

/** Text result of a report-only probe. Nothing here changes device state. */
data class ProbeSection(
    val title: String,
    val lines: List<String>,
)

object ProbeReport {
    fun render(sections: List<ProbeSection>): String =
        sections.joinToString("\n\n") { section ->
            buildString {
                append("## ").append(section.title)
                section.lines.forEach { append("\n- ").append(it) }
            }
        }
}
