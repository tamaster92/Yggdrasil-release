package dev.yggdrasil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseDateTest {
    @Test
    fun yearMonthAndDayFormsAreAccepted() {
        assertTrue(ReleaseDate.valid("2016"))
        assertTrue(ReleaseDate.valid("2016-06"))
        assertTrue(ReleaseDate.valid("2016-06-03"))
    }

    @Test
    fun otherShapesAndImpossibleDatesAreRejected() {
        assertFalse(ReleaseDate.valid(""))
        assertFalse(ReleaseDate.valid("16"))
        assertFalse(ReleaseDate.valid("June 2016"))
        assertFalse(ReleaseDate.valid("2016-13"))
        assertFalse(ReleaseDate.valid("2016-00-10"))
        assertFalse(ReleaseDate.valid("2016-06-32"))
    }

    @Test
    fun theYearIsTakenFromAValidDate() {
        assertEquals(2016, ReleaseDate.year("2016-06-03"))
        assertEquals(0, ReleaseDate.year("nope"))
    }
}
