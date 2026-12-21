package dev.yggdrasil.core.data.scrape

import org.json.JSONException
import org.json.JSONObject
import java.io.File

/** The keys file an owner drops on the device (`Yggdrasil/scrapers.json`). It holds logins in plain text, so it is removed after Import. */
object KeysFile {
    /** True when [file] exists and holds a JSON object, so Import could read it. */
    fun isReadable(file: File): Boolean =
        file.isFile &&
            try {
                JSONObject(file.readText())
                true
            } catch (_: JSONException) {
                false
            }

    /** Deletes [file]. Returns true when it is gone afterwards, including when it was never there. */
    fun delete(file: File): Boolean = !file.exists() || (file.delete() && !file.exists())
}
