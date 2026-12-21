package dev.yggdrasil.core.data.scrape

import dev.yggdrasil.core.data.scan.SystemDef

/**
 * A web database that can name a game and give its art, searched by title. ScreenScraper also matches by file hash, so it is handled
 * apart.
 */
interface MetaSource {
    /** The key this source is listed under in [ScraperAccounts.order] and in [ScrapeCandidate.source]. */
    val id: String

    /** True when the owner has set up what this source needs. */
    fun ready(a: ScraperAccounts): Boolean

    /** The best match for a title, or [ScrapeOutcome.NotFound] when nothing fits closely enough. */
    fun findGame(title: String, system: SystemDef?): ScrapeOutcome

    /** Titles that fit a search, for a hand correction. Null if the request failed. */
    fun searchGames(query: String, system: SystemDef?): List<ScrapeCandidate>?

    /** Every cover, backdrop, logo and screenshot the source has for one of its games, by its id. */
    fun artFor(providerGameId: String, anyShape: Boolean = false): List<ArtOption>

    /** The details and art for one game the owner picked from [searchGames]. */
    fun matchGame(providerGameId: String, title: String): ScrapeOutcome
}

/** A title reduced to lower-case letters and digits, so "Ratchet & Clank: Size Matters" and "ratchet clank size matters" compare equal. */
fun normalizeTitle(title: String): String = title.lowercase().filter { it.isLetterOrDigit() }

/**
 * True when a database's [found] title is close enough to the [wanted] one to use without asking: equal once punctuation is ignored, or one
 * contains the other and the shorter is at least 60% of the longer (so a subtitle or an edition tag does not stop a match).
 */
fun titlesAgree(wanted: String, found: String): Boolean {
    val a = normalizeTitle(wanted)
    val b = normalizeTitle(found)
    if (a.isEmpty() || b.isEmpty()) return false
    if (a == b) return true
    val (short, long) = if (a.length <= b.length) a to b else b to a
    return long.contains(short) && short.length * SHORT_PERCENT >= long.length * PERCENT
}

private const val SHORT_PERCENT = 100
private const val PERCENT = 60

/** A source that also has pictures of whole platforms (tile, backdrop, logo), not only of games. */
interface PlatformArtSource : MetaSource {
    /** Every platform picture on offer, best first. Empty if the source has none, null if it could not be asked. */
    fun platformArt(def: dev.yggdrasil.core.data.scan.SystemDef): List<ArtOption>?
}
