package dev.yggdrasil.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryDefaultTest {
    private val prefs get() =
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(
            "library-test",
            Context.MODE_PRIVATE,
        )

    @Test
    fun aFreshInstallStartsOnTheRealLibrary() {
        prefs.edit().clear().commit()
        assertFalse(LibraryControl.startsFake(prefs))
    }

    @Test
    fun aChoiceAlreadySavedIsKept() {
        prefs.edit().putBoolean("useFake", true).commit()
        assertTrue(LibraryControl.startsFake(prefs))
        prefs.edit().putBoolean("useFake", false).commit()
        assertFalse(LibraryControl.startsFake(prefs))
    }
}
