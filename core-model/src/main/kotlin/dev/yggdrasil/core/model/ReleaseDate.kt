package dev.yggdrasil.core.model

/** A release date as it is kept: "2016-06-03", "2016-06" or "2016". Used by Edit details to check what was typed. */
object ReleaseDate {
    private val shape = Regex("""\d{4}(-\d{2}(-\d{2})?)?""")
    private const val MONTHS = 12
    private const val DAYS = 31

    fun valid(text: String): Boolean {
        if (!shape.matches(text)) return false
        val parts = text.split('-')
        val month = parts.getOrNull(1)?.toInt()
        val day = parts.getOrNull(2)?.toInt()
        return (month == null || month in 1..MONTHS) && (day == null || day in 1..DAYS)
    }

    /** The year of a valid date, or 0. */
    fun year(text: String): Int = if (valid(text)) text.take(YEAR_LENGTH).toInt() else 0

    private const val YEAR_LENGTH = 4
}
