package dev.yggdrasil.core.data.update

import dev.yggdrasil.core.data.scrape.HttpFetcher
import org.json.JSONException
import org.json.JSONObject

/** The newest published release: its tag (for example `v0.13.0`), title, notes and the page it lives on. */
data class Release(val tag: String, val name: String, val notes: String, val url: String)

sealed interface UpdateResult {
    data object UpToDate : UpdateResult

    data class Available(val release: Release) : UpdateResult

    data class Failed(val message: String) : UpdateResult
}

object Versions {
    /** `v0.12.1` or `0.12.1-beta` as [0, 12, 1]; null when it has no leading number. */
    fun parse(text: String): List<Int>? {
        val core = text.trim().removePrefix("v").removePrefix("V").takeWhile { it.isDigit() || it == '.' }
        val parts = core.split('.').filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: return null }
        return parts.ifEmpty { null }
    }

    /** True when [latest] is a higher version than [current]. Missing parts count as 0; anything unreadable is never newer. */
    fun isNewer(latest: String, current: String): Boolean {
        val a = parse(latest)
        val b = parse(current)
        if (a == null || b == null) return false
        val differing = (0 until maxOf(a.size, b.size)).firstOrNull { a.getOrElse(it) { 0 } != b.getOrElse(it) { 0 } }
        return differing != null && a.getOrElse(differing) { 0 } > b.getOrElse(differing) { 0 }
    }
}

/**
 * Asks GitHub for the repository's latest release. A private repository answers "not found" without a token, so an optional
 * read-only token (the owner's own, entered on the device) is sent when there is one.
 */
class UpdateChecker(
    private val http: HttpFetcher,
    private val repo: String,
    private val token: () -> String,
) {
    fun check(currentVersion: String): UpdateResult {
        val key = token().trim()
        val headers =
            buildMap {
                put("Accept", "application/vnd.github+json")
                put("User-Agent", "Yggdrasil-launcher")
                if (key.isNotEmpty()) put("Authorization", "Bearer $key")
            }
        val reply = http.get("https://api.github.com/repos/$repo/releases/latest", headers)
        return when (reply.code) {
            HTTP_OK -> parse(reply.body, currentVersion)
            HTTP_UNAUTHORIZED -> UpdateResult.Failed("GitHub rejected the token")
            HTTP_FORBIDDEN -> UpdateResult.Failed("GitHub says too many requests; try again later")
            HTTP_NOT_FOUND ->
                UpdateResult.Failed(
                    if (key.isEmpty()) {
                        "No public releases found. The repository is private, so add a GitHub token"
                    } else {
                        "No release found for that token"
                    },
                )
            else -> UpdateResult.Failed("Could not reach GitHub")
        }
    }

    private fun parse(body: String, current: String): UpdateResult =
        try {
            val o = JSONObject(body)
            val tag = o.optString("tag_name")
            if (tag.isBlank()) {
                UpdateResult.Failed("GitHub sent no release")
            } else if (Versions.isNewer(tag, current)) {
                UpdateResult.Available(Release(tag, o.optString("name"), o.optString("body"), o.optString("html_url")))
            } else {
                UpdateResult.UpToDate
            }
        } catch (_: JSONException) {
            UpdateResult.Failed("GitHub sent something unreadable")
        }

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403
        const val HTTP_NOT_FOUND = 404
    }
}
