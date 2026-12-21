package dev.yggdrasil.core.data.emulator

import dev.yggdrasil.core.data.update.Versions
import org.json.JSONArray
import org.json.JSONException
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** Where the newest version of an app can be read from. A profile or tool names one; nothing here depends on Android. */
sealed interface ReleaseSource {
    /** The releases of a GitHub repository. [asset] is a regular expression that picks the APK; [pre] allows pre-releases. */
    data class GitHub(val repo: String, val asset: String, val pre: Boolean = false) : ReleaseSource

    /** The releases of a Forgejo or Gitea server ([host] is a name such as git.eden-emu.dev), which answer like GitHub does. */
    data class Forgejo(val host: String, val repo: String, val asset: String, val pre: Boolean = false) : ReleaseSource

    /** The stable folders of the libretro build server; [file] is the APK inside a version's android folder. */
    data class RetroArch(val file: String) : ReleaseSource

    /** Only the newest release name of a GitHub repository: the app itself comes from somewhere else (the Play Store). */
    data class GitHubTag(val repo: String) : ReleaseSource

    /**
     * A web page that links to the download: [pattern] finds the link on the page at [page], [base] is put in front of it, and the
     * highest version number inside the matched text is the release name.
     */
    data class Page(val page: String, val pattern: String, val base: String) : ReleaseSource

    /** The address to ask for the releases (or, for [RetroArch], the folder listing). */
    val listUrl: String
        get() =
            when (this) {
                is GitHub -> "https://api.github.com/repos/$repo/releases?per_page=$PAGE"
                is Forgejo -> "https://$host/api/v1/repos/$repo/releases?limit=$PAGE"
                is RetroArch -> "https://buildbot.libretro.com/stable/"
                is GitHubTag -> "https://api.github.com/repos/$repo/releases?per_page=$PAGE"
                is Page -> page
            }

    companion object {
        const val PAGE = 10

        /**
         * The source a profile's `source:` section names, or null when it names none: `github: owner/repo`,
         * `forgejo: host/owner/repo`, `buildbot: file.apk` or `tag: owner/repo`, with `asset:` (a regular expression)
         * and `pre: true` where they apply.
         */
        fun fromYaml(m: Map<String, Any>): ReleaseSource? {
            val asset = m["asset"] as? String ?: ".*\\.apk"
            val pre = m["pre"] == "true"
            val forgejo = (m["forgejo"] as? String)?.split('/', limit = 2)
            return when {
                m["github"] is String -> GitHub(m["github"] as String, asset, pre)
                forgejo != null && forgejo.size == 2 -> Forgejo(forgejo[0], forgejo[1], asset, pre)
                m["buildbot"] is String -> RetroArch(m["buildbot"] as String)
                m["tag"] is String -> GitHubTag(m["tag"] as String)
                else -> null
            }
        }
    }
}

/** The newest version found: its name, when it was published (0 when unknown), the file to download, and the size in MB. */
data class LatestRelease(val tag: String, val publishedMs: Long, val url: String?, val sizeMb: Int)

/** Turns the answer of a [ReleaseSource] into a [LatestRelease]. Pure text in, value out, so it is tested without a network. */
object ReleaseParsers {
    fun parse(source: ReleaseSource, body: String): LatestRelease? =
        when (source) {
            is ReleaseSource.GitHub -> releases(body, source.asset, source.pre)
            is ReleaseSource.Forgejo -> releases(body, source.asset, source.pre)
            is ReleaseSource.GitHubTag -> releases(body, null, false)
            is ReleaseSource.RetroArch -> retroArch(body, source.file)
            is ReleaseSource.Page -> page(body, source.pattern, source.base)
        }

    /** The newest published release that has a file matching [asset] (any release when null). Drafts never count. */
    fun releases(json: String, asset: String?, pre: Boolean): LatestRelease? {
        val pattern = asset?.let { Regex(it) }
        return try {
            val list = JSONArray(json)
            (0 until list.length()).asSequence().map { list.getJSONObject(it) }
                .filter { !it.optBoolean("draft") && (pre || !it.optBoolean("prerelease")) }
                .firstNotNullOfOrNull { release ->
                    val tag = release.optString("tag_name")
                    val published = time(release.optString("published_at").ifBlank { release.optString("created_at") })
                    if (pattern == null) {
                        tag.takeIf { it.isNotBlank() }?.let { LatestRelease(it, published, null, 0) }
                    } else {
                        val files = release.optJSONArray("assets") ?: JSONArray()
                        (0 until files.length()).map { files.getJSONObject(it) }
                            .firstOrNull { pattern.matches(it.optString("name")) }
                            ?.let { LatestRelease(tag, published, it.optString("browser_download_url"), megabytes(it.optLong("size"))) }
                    }
                }
        } catch (_: JSONException) {
            null
        }
    }

    /** The highest version folder on the libretro stable listing, with the APK address inside it. */
    fun retroArch(html: String, file: String): LatestRelease? {
        val best =
            Regex("""href="/stable/(\d+(?:\.\d+)+)/"""").findAll(html).map { it.groupValues[1] }.toSet()
                .maxWithOrNull { a, b -> compareVersions(a, b) } ?: return null
        return LatestRelease(best, 0, "https://buildbot.libretro.com/stable/$best/android/$file", 0)
    }

    /** The link with the highest version among those [pattern] finds on a web page. */
    fun page(html: String, pattern: String, base: String): LatestRelease? =
        Regex(pattern).findAll(html).map { it.value }.toSet()
            .mapNotNull { link -> Regex("""\d+(?:\.\d+)+""").find(link)?.value?.let { it to link } }
            .maxWithOrNull { a, b -> compareVersions(a.first, b.first) }
            ?.let { (version, link) -> LatestRelease(version, 0, base + link, 0) }

    private fun compareVersions(a: String, b: String): Int =
        when {
            Versions.isNewer(a, b) -> 1
            Versions.isNewer(b, a) -> -1
            else -> 0
        }

    private fun time(text: String): Long =
        try {
            OffsetDateTime.parse(text).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            0
        }

    private fun megabytes(bytes: Long): Int = if (bytes <= 0) 0 else ((bytes + HALF_MB) / MB).toInt()

    private const val MB = 1024L * 1024L
    private const val HALF_MB = MB / 2
}

/** What the comparison of an installed app with the newest release says. */
enum class UpdateState { UpToDate, Available }

/** Decides whether [latest] is newer than what is installed. All inputs are plain values so every case is tested. */
object UpdateDecision {
    private const val GRACE_MS = 60 * 60 * 1000L

    /**
     * [recordedTag] and [recordedMs] are the release Yggdrasil installed (null when the app came from elsewhere);
     * [installedName] and [installedMs] are what Android reports.
     */
    fun decide(
        latest: LatestRelease,
        recordedTag: String?,
        recordedMs: Long,
        installedName: String?,
        installedMs: Long,
    ): UpdateState {
        val newer =
            when {
                recordedTag != null && recordedTag == latest.tag -> latest.publishedMs > recordedMs + GRACE_MS && recordedMs > 0
                recordedTag != null -> newerThan(latest, recordedTag, recordedMs)
                else -> newerThan(latest, installedName, installedMs)
            }
        return if (newer) UpdateState.Available else UpdateState.UpToDate
    }

    private fun newerThan(latest: LatestRelease, have: String?, haveMs: Long): Boolean {
        val a = numeric(latest.tag)
        val b = have?.let { numeric(it) }
        // A plain build number (261-6e5400e6) and a dotted version (0.5.6) are different numberings, so only dates can compare them.
        val comparable = a != null && b != null && (Versions.parse(a)?.size == 1) == (Versions.parse(b)?.size == 1)
        return when {
            comparable -> Versions.isNewer(a.orEmpty(), b.orEmpty())
            latest.publishedMs > 0 && haveMs > 0 -> latest.publishedMs > haveMs + GRACE_MS
            else -> false
        }
    }

    private val namePrefix = Regex("^(?:[A-Za-z]+[-_ ]*)+(?=\\d)")
    private val versionShape = Regex("^\\d+(\\.\\d+)*[a-z]?([-+].*)?$")

    /**
     * `r0.4.0-preview`, `v2.0.1`, `cherry-v1.2.0-352` and `2609b` as text [Versions] can read. Null for a name that is no version
     * (a commit hash such as `333d9c782`, or `nightly`), so those are compared by date instead.
     */
    fun numeric(text: String): String? =
        text.trim().replace(namePrefix, "").takeIf { versionShape.matches(it) && Versions.parse(it) != null }
}
