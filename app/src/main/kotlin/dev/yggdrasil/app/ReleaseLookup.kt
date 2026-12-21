package dev.yggdrasil.app

import dev.yggdrasil.core.data.emulator.LatestRelease
import dev.yggdrasil.core.data.emulator.ReleaseParsers
import dev.yggdrasil.core.data.emulator.ReleaseSource
import dev.yggdrasil.core.data.scrape.HttpFetcher
import dev.yggdrasil.core.data.scrape.UrlConnectionFetcher
import javax.inject.Inject
import javax.inject.Singleton

/** What asking a [ReleaseSource] for its newest version came back with. */
sealed interface LookupAnswer {
    data class Found(val release: LatestRelease) : LookupAnswer

    data class Failed(val message: String, val tooMany: Boolean = false) : LookupAnswer
}

/**
 * Asks the project's own release page for its newest version. No login or token is ever sent: these are public pages of other
 * projects, and the owner's GitHub token (for Yggdrasil's own updates) must not leave for anyone else.
 */
@Singleton
class ReleaseLookup
    @Inject
    constructor() {
        private val http: HttpFetcher = UrlConnectionFetcher()

        /** Blocking: call from a background thread. */
        fun latest(source: ReleaseSource): LookupAnswer {
            val reply = http.get(source.listUrl, HEADERS)
            return when (reply.code) {
                in OK -> ReleaseParsers.parse(source, reply.body)?.let { LookupAnswer.Found(it) } ?: LookupAnswer.Failed("Nothing found")
                HTTP_FORBIDDEN, HTTP_TOO_MANY -> LookupAnswer.Failed("The site says too many requests; try later", tooMany = true)
                UrlConnectionFetcher.NO_REPLY -> LookupAnswer.Failed("No connection")
                else -> LookupAnswer.Failed("The site answered ${reply.code}")
            }
        }

        private companion object {
            val HEADERS =
                mapOf("Accept" to "application/vnd.github+json, application/json, text/html", "User-Agent" to "Yggdrasil-launcher")
            val OK = 200..299
            const val HTTP_FORBIDDEN = 403
            const val HTTP_TOO_MANY = 429
        }
    }
