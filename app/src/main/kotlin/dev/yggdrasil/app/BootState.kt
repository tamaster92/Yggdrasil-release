package dev.yggdrasil.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The start-up animation, shared by both windows so they play it in step. It plays once per process: the first window that
 * opens decides whether it runs (Settings > Display > Boot animation), and a window that opens a moment later joins at the
 * same point of the timeline instead of starting over.
 */
@Singleton
class BootState
    @Inject
    constructor() {
        private val mutable = MutableStateFlow(false)
        val playing: StateFlow<Boolean> = mutable.asStateFlow()

        private var decided = false

        /** Clock reading (elapsed realtime, ms) at which the animation began. */
        @Volatile
        var startedAt: Long = 0L
            private set

        /** The first call decides for the whole process; later calls do nothing. */
        @Synchronized
        fun begin(enabled: Boolean, now: Long) {
            if (decided) return
            decided = true
            if (!enabled) return
            startedAt = now
            mutable.value = true
        }

        /** Debug menu: plays it again now, whether or not it already ran or is switched off. */
        @Synchronized
        fun replay(now: Long) {
            decided = true
            startedAt = now
            mutable.value = true
        }

        /** Any button or touch ends it early; the animation also calls this when it reaches the end. */
        fun end() {
            mutable.value = false
        }
    }

/** The look of the animation as a function of time, so the maths can be tested without a screen. */
object BootTimeline {
    const val DURATION_MS = 2_500L

    private const val FADE_FROM = 0.88f
    private const val WORDMARK_FROM = 0.6f
    private const val WORDMARK_TO = 0.82f

    /** 0 at the start, 1 at the end, clamped. */
    fun progress(startedAt: Long, now: Long): Float = ((now - startedAt).toFloat() / DURATION_MS).coerceIn(0f, 1f)

    /** The black cover stays solid while the tree grows, then fades out over Home. */
    fun coverAlpha(progress: Float): Float = if (progress < FADE_FROM) 1f else ((1f - progress) / (1f - FADE_FROM)).coerceIn(0f, 1f)

    fun wordmarkAlpha(progress: Float): Float = ((progress - WORDMARK_FROM) / (WORDMARK_TO - WORDMARK_FROM)).coerceIn(0f, 1f)

    /** How much of a stroke that runs from [start] to [end] is drawn at [progress], eased out. */
    fun strokeFraction(progress: Float, start: Float, end: Float): Float {
        val linear = ((progress - start) / (end - start)).coerceIn(0f, 1f)
        return 1f - (1f - linear) * (1f - linear)
    }
}
