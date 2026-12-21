package dev.yggdrasil.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
class SecretPrefsTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("secrets-test", Context.MODE_PRIVATE)
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val secrets = SecretPrefs(prefs, { key })

    @Test fun aSavedSecretComesBackAndIsNotStoredAsPlainText() {
        assertTrue(secrets.put("ssPassword", "hunter2"))
        assertEquals("hunter2", secrets.get("ssPassword"))
        assertNull(prefs.getString("ssPassword", null))
        assertFalse(prefs.getString("ssPassword.sealed", "").orEmpty().contains("hunter2"))
    }

    @Test fun aValueFromAnOlderVersionIsSealedAndTheCopyRemoved() {
        prefs.edit().putString("sgdbKey", "old-key").apply()
        assertEquals("old-key", secrets.get("sgdbKey"))
        assertNull(prefs.getString("sgdbKey", null))
        assertEquals("old-key", SecretPrefs(prefs, { key }).get("sgdbKey"))
    }

    @Test fun aBlankValueRemovesTheSecret() {
        secrets.put("iidbKey", "abc")
        secrets.put("iidbKey", " ")
        assertEquals("", secrets.get("iidbKey"))
        assertNull(prefs.getString("iidbKey.sealed", null))
    }

    @Test fun aSecretSealedWithAnotherKeyReadsAsEmpty() {
        secrets.put("raKey", "abc")
        val other = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        assertEquals("", SecretPrefs(prefs, { other }).get("raKey"))
    }

    @Test fun whenSealingFailsNothingChanges() {
        prefs.edit().putString("token", "keep").apply()
        assertFalse(SecretPrefs(prefs, { error("no keystore") }).put("token", "new"))
        assertEquals("keep", prefs.getString("token", null))
    }
}
