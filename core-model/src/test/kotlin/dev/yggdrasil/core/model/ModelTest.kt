package dev.yggdrasil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    private fun display(id: Int, default: Boolean = id == 0) = DisplayInfo(id, "d$id", 1920, 1080, 320, 60f, 0, 0, default)

    private fun entry(code: Int, device: String = "pad") = KeyLogEntry(0, 0, "DOWN", code, "K$code", 0, "gamepad", device)

    @Test fun homeGoesOnTheNonDefaultDisplay() {
        val plan = DisplayPlanner.plan(listOf(display(0), display(4)))
        assertEquals(4, plan.homeId)
        assertEquals(0, plan.showcaseId)
        assertTrue(!plan.isSingleScreen)
    }

    @Test fun oneDisplayIsSingleScreen() {
        val plan = DisplayPlanner.plan(listOf(display(0)))
        assertNull(plan.showcaseId)
        assertTrue(plan.isSingleScreen)
    }

    @Test fun lowestNonDefaultIdHostsHome() {
        val plan = DisplayPlanner.plan(listOf(display(7), display(0), display(3)))
        assertEquals(3, plan.homeId)
        assertEquals(0, plan.showcaseId)
    }

    @Test fun noDisplaysFallsBackToDefaultId() {
        assertEquals(0, DisplayPlanner.plan(emptyList()).homeId)
    }

    @Test fun keyLogIsBoundedAndNewestFirst() {
        var log = emptyList<KeyLogEntry>()
        repeat(KeyLog.MAX_ENTRIES + 20) { log = KeyLog.append(log, entry(it)) }
        assertEquals(KeyLog.MAX_ENTRIES, log.size)
        assertEquals(KeyLog.MAX_ENTRIES + 19, log.first().keyCode)
    }

    @Test fun distinctKeysKeepFirstSeenOrder() {
        var log = emptyList<KeyLogEntry>()
        listOf(10, 11, 10, 12).forEach { log = KeyLog.append(log, entry(it)) }
        assertEquals(listOf(10, 11, 12), KeyLog.distinctKeys(log).map { it.keyCode })
    }

    @Test fun reportRendersSections() {
        val text = ProbeReport.render(listOf(ProbeSection("A", listOf("x", "y"))))
        assertEquals("## A\n- x\n- y", text)
    }
}
