package dev.yggdrasil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocusParserTest {
    private fun dump(top: Int) =
        """
        WINDOW MANAGER DISPLAY CONTENTS (dumpsys window displays)
          Display: mDisplayId=4 (organized)
          mCurrentFocus=Window{db795a7 u0 dev.yggdrasil.launcher/dev.yggdrasil.app.HomeActivity}
          Display: mDisplayId=0 (organized)
          mCurrentFocus=Window{abf5f34 u0 org.ppsspp.ppsspp/org.ppsspp.ppsspp.PpssppActivity}
        WINDOW MANAGER WINDOWS (dumpsys window windows)
          mTopFocusedDisplayId=$top
        """.trimIndent()

    @Test fun theTopFocusedDisplayDecides() {
        assertEquals("org.ppsspp.ppsspp", FocusParser.topFocusedPackage(dump(0)))
        assertEquals("dev.yggdrasil.launcher", FocusParser.topFocusedPackage(dump(4)))
    }

    @Test fun theFocusedActivityClassIsReadPerDisplay() {
        assertEquals("org.ppsspp.ppsspp" to "org.ppsspp.ppsspp.PpssppActivity", FocusParser.focusedComponent(dump(0), 0))
        assertEquals("dev.yggdrasil.launcher" to "dev.yggdrasil.app.HomeActivity", FocusParser.focusedComponent(dump(0), 4))
        assertNull(FocusParser.focusedComponent(dump(0), 9))
    }

    @Test fun unreadableTextGivesNull() {
        assertNull(FocusParser.topFocusedPackage("nothing useful"))
        assertNull(FocusParser.topFocusedPackage(dump(7)))
    }
}
