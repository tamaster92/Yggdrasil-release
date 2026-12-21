package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.scan.DisplayTitle
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayTitleTest {
    @Test
    fun aMatchedArcadeGameShowsTheScrapedTitle() {
        assertEquals("The Simpsons", DisplayTitle.of("arcade", "simpsons", "The Simpsons", "found"))
        assertEquals("The Simpsons", DisplayTitle.of("arcade", "simpsons", " The Simpsons ", "ready"))
        assertEquals("Metal Slug", DisplayTitle.of("neogeo", "mslug", "Metal Slug", "found"))
    }

    @Test
    fun anUnmatchedArcadeGameKeepsItsFileName() {
        assertEquals("simpsons", DisplayTitle.of("arcade", "simpsons", "", "found"))
        assertEquals("simpsons", DisplayTitle.of("arcade", "simpsons", null, null))
        assertEquals("simpsons", DisplayTitle.of("arcade", "simpsons", "", "notfound"))
    }

    @Test
    fun otherSystemsAlwaysKeepTheFileTitle() {
        assertEquals("Act Raiser", DisplayTitle.of("snes", "Act Raiser", "ActRaiser", "found"))
    }
}
