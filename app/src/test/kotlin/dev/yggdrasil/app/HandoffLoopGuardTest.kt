package dev.yggdrasil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandoffLoopGuardTest {
    @Test
    fun slowHandoffsNeverCountAsALoop() {
        val guard = HandoffLoopGuard()
        assertFalse((0..20).any { guard.record(it * 5_000L) })
    }

    @Test
    fun aRapidRunOfHandoffsTripsTheGuard() {
        val guard = HandoffLoopGuard()
        val results = (0..5).map { guard.record(it * 30L) }
        assertEquals(listOf(false, false, false, true, true, true), results)
    }

    @Test
    fun oldHandoffsFallOutOfTheWindow() {
        val guard = HandoffLoopGuard()
        repeat(3) { guard.record(it * 30L) }
        assertFalse(guard.record(10_000L))
        assertTrue((1..3).map { guard.record(10_000L + it * 30L) }.last())
    }
}
