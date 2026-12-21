package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.feedback.FeedbackDevice
import dev.yggdrasil.core.data.feedback.FeedbackGame
import dev.yggdrasil.core.data.feedback.FeedbackReport
import dev.yggdrasil.core.data.feedback.FeedbackType
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackReportTest {
    private val device = FeedbackDevice("0.21.0", "AYN Thor", "13", 2)

    @Test
    fun theTitleIsTheTypeAndTheFirstLine() {
        val report = FeedbackReport(FeedbackType.Bug, "\n  Home freezes  \nwhen I swap screens")
        assertEquals("[Bug] Home freezes", report.title)
    }

    @Test
    fun aLongFirstLineIsCutWithAnEllipsis() {
        val title = FeedbackReport(FeedbackType.Idea, "x".repeat(200)).title
        assertTrue(title.endsWith("…"))
        assertTrue(title.length <= "[Idea] ".length + 70)
    }

    @Test
    fun theBodyHoldsOnlyWhatWasTicked() {
        val bare = FeedbackReport(FeedbackType.Other, "hello").markdown()
        assertEquals("hello", bare)
        val full =
            FeedbackReport(FeedbackType.Bug, "hello", device, "settings/about", FeedbackGame("PlayStation 2", "ARMSX2")).markdown()
        assertTrue(full.contains("App: 0.21.0"))
        assertTrue(full.contains("Device: AYN Thor, Android 13, 2 screen(s)"))
        assertTrue(full.contains("Screen: settings/about"))
        assertTrue(full.contains("Game: PlayStation 2 on ARMSX2"))
    }

    @Test
    fun aGameCarriesNoTitleOrPath() {
        val text = FeedbackReport(FeedbackType.Bug, "x", game = FeedbackGame("PSP", "PPSSPP")).markdown()
        assertFalse(text.contains("/"))
        assertTrue(text.contains("PSP on PPSSPP"))
    }

    @Test
    fun theRelayGetsTypeTitleAndBody() {
        val json = JSONObject(FeedbackReport(FeedbackType.Idea, "dark mode", device).toJson())
        assertEquals("idea", json.getString("type"))
        assertEquals("[Idea] dark mode", json.getString("title"))
        assertTrue(json.getString("body").startsWith("dark mode"))
    }

    @Test
    fun controlCharactersAreDroppedAndTheNoteIsCapped() {
        val report = FeedbackReport(FeedbackType.Bug, "a\u0000b\u0007c\nd" + "z".repeat(FeedbackReport.MAX_NOTE))
        val body = report.markdown()
        assertTrue(body.startsWith("abc\nd"))
        assertEquals(FeedbackReport.MAX_NOTE, body.length)
    }
}
