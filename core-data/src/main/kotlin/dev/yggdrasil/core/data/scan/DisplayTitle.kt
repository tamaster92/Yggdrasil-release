package dev.yggdrasil.core.data.scan

/**
 * Which title a game shows. Arcade and Neo Geo files are named by short codes (`sf2`, `mslug`),
 * so a matched game shows the scraped title instead.
 */
object DisplayTitle {
    const val ARCADE = "arcade"
    private const val NEO_GEO = "neogeo"

    private val CODE_NAMED = setOf(ARCADE, NEO_GEO)
    private val SCRAPED = setOf("found", "ready")

    fun of(systemId: String, fileTitle: String, scrapedTitle: String?, scrapeStatus: String?): String {
        val matched = systemId in CODE_NAMED && scrapeStatus in SCRAPED
        return if (matched && !scrapedTitle.isNullOrBlank()) scrapedTitle.trim() else fileTitle
    }
}
