package dev.yggdrasil.app

import android.content.Intent
import dev.yggdrasil.core.data.feedback.FeedbackReport
import dev.yggdrasil.core.data.scrape.HttpFetcher
import dev.yggdrasil.core.data.scrape.UrlConnectionFetcher
import javax.inject.Inject
import javax.inject.Singleton

/** How a send ended. [Failed] says why in words the owner can read. */
sealed interface FeedbackResult {
    data object Sent : FeedbackResult

    data object NoRelay : FeedbackResult

    data class Failed(val message: String) : FeedbackResult
}

/**
 * Sends a report to the relay, which turns it into an issue. No token lives here: the relay holds it. When the build has no relay,
 * or it cannot be reached, the report can still go out through Android's share sheet.
 */
@Singleton
class FeedbackSender
    @Inject
    constructor() {
        private val http: HttpFetcher = UrlConnectionFetcher()
        private var lastSentAt = 0L

        /** True when this build knows a relay address. */
        fun hasRelay(): Boolean = BuildConfig.FEEDBACK_URL.isNotBlank()

        /** Blocking: call from a background thread. */
        fun send(report: FeedbackReport, now: Long = System.currentTimeMillis()): FeedbackResult {
            if (!hasRelay()) return FeedbackResult.NoRelay
            if (now - lastSentAt < MIN_GAP_MS) return FeedbackResult.Failed("Wait a minute before sending another")
            val reply =
                http.post(
                    BuildConfig.FEEDBACK_URL,
                    mapOf("Content-Type" to "application/json", "User-Agent" to "Yggdrasil/${BuildConfig.VERSION_NAME}"),
                    report.toJson(),
                )
            return when (reply.code) {
                in OK -> {
                    lastSentAt = now
                    FeedbackResult.Sent
                }
                TOO_MANY -> FeedbackResult.Failed("Too many reports just now. Try again later")
                UrlConnectionFetcher.NO_REPLY -> FeedbackResult.Failed("No connection")
                else -> FeedbackResult.Failed("The feedback service answered ${reply.code}")
            }
        }

        /** The share sheet, so a report can go by email or chat when sending is not possible. */
        fun shareIntent(report: FeedbackReport): Intent =
            Intent.createChooser(
                Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, report.title)
                    .putExtra(Intent.EXTRA_TEXT, report.markdown()),
                "Send feedback with",
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private companion object {
            val OK = 200..299
            const val TOO_MANY = 429
            const val MIN_GAP_MS = 60_000L
        }
    }
