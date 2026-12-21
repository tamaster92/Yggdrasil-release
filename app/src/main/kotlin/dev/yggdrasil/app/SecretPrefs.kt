package dev.yggdrasil.app

import android.content.SharedPreferences
import javax.crypto.SecretKey

/**
 * Keeps secrets in a preferences file sealed with the Keystore key, under `<name>.sealed`. A value saved by an older version is read
 * as it is, then sealed and the plain copy removed. A sealed value that cannot be opened reads as empty, so the owner types it again.
 */
class SecretPrefs(
    private val prefs: SharedPreferences,
    private val key: () -> SecretKey = KeystoreKey::get,
) {
    fun get(name: String): String {
        val sealed = prefs.getString(sealedName(name), null)
        if (sealed != null) return runCatching { AesGcm.decrypt(key(), sealed) }.getOrNull().orEmpty()
        val legacy = prefs.getString(name, null).orEmpty()
        if (legacy.isNotEmpty()) put(name, legacy)
        return legacy
    }

    /** Saves [value] sealed and removes any plain copy. A blank value removes the secret. False when it could not be sealed. */
    fun put(name: String, value: String): Boolean {
        if (value.isBlank()) {
            prefs.edit().remove(name).remove(sealedName(name)).apply()
            return true
        }
        val sealed = runCatching { AesGcm.encrypt(key(), value) }.getOrNull() ?: return false
        prefs.edit().remove(name).putString(sealedName(name), sealed).apply()
        return true
    }

    private fun sealedName(name: String) = "$name.sealed"
}
