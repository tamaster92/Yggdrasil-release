package dev.yggdrasil.core.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateDecisionTest {
    private val day = 24 * 60 * 60 * 1000L

    private fun latest(tag: String, at: Long = 0) = LatestRelease(tag, at, "u", 1)

    @Test
    fun recordedVersionOlderMeansAnUpdate() {
        assertEquals(UpdateState.Available, UpdateDecision.decide(latest("3.0.5"), "3.0.4", 0, null, 0))
        assertEquals(UpdateState.UpToDate, UpdateDecision.decide(latest("3.0.4"), "3.0.4", 0, null, 0))
        assertEquals(UpdateState.UpToDate, UpdateDecision.decide(latest("3.0.3"), "3.0.4", 0, null, 0))
    }

    @Test
    fun aRollingTagUpdatesWhenItIsPublishedAgain() {
        assertEquals(UpdateState.Available, UpdateDecision.decide(latest("nightly", 10 * day), "nightly", 5 * day, null, 0))
        assertEquals(UpdateState.UpToDate, UpdateDecision.decide(latest("nightly", 5 * day), "nightly", 5 * day, null, 0))
    }

    @Test
    fun withoutARecordTheInstalledVersionNameIsCompared() {
        assertEquals(UpdateState.Available, UpdateDecision.decide(latest("v2.0.1"), null, 0, "v2.0", day))
        assertEquals(UpdateState.UpToDate, UpdateDecision.decide(latest("v2.0.1"), null, 0, "v2.0.1", day))
        assertEquals(UpdateState.UpToDate, UpdateDecision.decide(latest("2609b"), null, 0, "2609b", day))
    }

    @Test
    fun unreadableNamesFallBackToDates() {
        assertEquals(UpdateState.Available, UpdateDecision.decide(latest("build-x", 10 * day), null, 0, "weird", 5 * day))
        assertEquals(UpdateState.UpToDate, UpdateDecision.decide(latest("build-x", 5 * day), null, 0, "weird", 10 * day))
        assertEquals(UpdateState.UpToDate, UpdateDecision.decide(latest("build-x", 0), null, 0, "weird", 5 * day))
    }

    @Test
    fun namesWithADifferentNumberOfPartsAreComparedByDate() {
        val build = latest("XenDroid-v261-6e5400e6", 5 * day)
        assertEquals(UpdateState.UpToDate, UpdateDecision.decide(build, null, 0, "0.5.6", 10 * day))
        assertEquals(UpdateState.Available, UpdateDecision.decide(build, null, 0, "0.5.6", 2 * day))
    }

    @Test
    fun aLetterPrefixIsIgnored() {
        assertEquals("0.4.0-preview", UpdateDecision.numeric("r0.4.0-preview"))
        assertEquals(null, UpdateDecision.numeric("nightly"))
        assertEquals(null, UpdateDecision.numeric("333d9c782"))
        assertEquals("1.2.0-352", UpdateDecision.numeric("cherry-v1.2.0-352"))
        assertEquals("2609b", UpdateDecision.numeric("2609b"))
        assertEquals("261-6e5400e6", UpdateDecision.numeric("XenDroid-v261-6e5400e6"))
        assertEquals(null, UpdateDecision.numeric("XenDroid-c4f6863"))
        assertEquals(UpdateState.Available, UpdateDecision.decide(latest("r0.5.0-preview"), "r0.4.0-preview", 0, null, 0))
    }
}
