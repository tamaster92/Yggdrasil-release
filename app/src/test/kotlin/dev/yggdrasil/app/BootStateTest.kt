package dev.yggdrasil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootStateTest {
    @Test fun playsOnlyWhenEnabled() {
        val off = BootState().apply { begin(false, 100) }
        assertFalse(off.playing.value)
        val on = BootState().apply { begin(true, 100) }
        assertTrue(on.playing.value)
        assertEquals(100L, on.startedAt)
    }

    @Test fun theFirstWindowDecidesAndALaterOneJoinsTheSameClock() {
        val boot = BootState()
        boot.begin(true, 100)
        boot.begin(true, 900)
        assertEquals(100L, boot.startedAt)
    }

    @Test fun aWindowThatOpensAfterItEndedDoesNotReplayIt() {
        val boot = BootState()
        boot.begin(true, 100)
        boot.end()
        boot.begin(true, 5_000)
        assertFalse(boot.playing.value)
    }

    @Test fun disabledAtFirstStaysOffEvenIfAskedAgain() {
        val boot = BootState()
        boot.begin(false, 100)
        boot.begin(true, 200)
        assertFalse(boot.playing.value)
    }

    @Test fun replayPlaysAgainEvenWhenItAlreadyEndedOrIsOff() {
        val boot = BootState()
        boot.begin(false, 100)
        boot.replay(500)
        assertTrue(boot.playing.value)
        assertEquals(500L, boot.startedAt)
        boot.end()
        boot.replay(900)
        assertTrue(boot.playing.value)
    }

    @Test fun timelineRunsFromZeroToOneAndFadesAtTheEnd() {
        assertEquals(0f, BootTimeline.progress(1_000, 1_000), 0f)
        assertEquals(0.5f, BootTimeline.progress(1_000, 1_000 + BootTimeline.DURATION_MS / 2), 0.001f)
        assertEquals(1f, BootTimeline.progress(1_000, 1_000 + BootTimeline.DURATION_MS * 3), 0f)
        assertEquals(1f, BootTimeline.coverAlpha(0.5f), 0f)
        assertEquals(0f, BootTimeline.coverAlpha(1f), 0f)
        assertEquals(0f, BootTimeline.wordmarkAlpha(0.3f), 0f)
        assertEquals(1f, BootTimeline.wordmarkAlpha(0.9f), 0f)
        assertEquals(0f, BootTimeline.strokeFraction(0.1f, 0.2f, 0.4f), 0f)
        assertEquals(1f, BootTimeline.strokeFraction(0.9f, 0.2f, 0.4f), 0f)
    }
}
