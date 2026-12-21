package dev.yggdrasil.app

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which release Yggdrasil installed for each app (its name and publish time), so the next check compares with what is really there.
 * Keys are a profile id, or `tool.` and a tool id. An app installed some other way has no record and is compared by its version name.
 */
@Singleton
class InstallRecords
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val prefs = context.getSharedPreferences("install_records", Context.MODE_PRIVATE)

        fun put(id: String, tag: String, publishedMs: Long) {
            prefs.edit().putString("$id.tag", tag).putLong("$id.ms", publishedMs).putLong("$id.at", System.currentTimeMillis()).apply()
        }

        fun clear(id: String) {
            prefs.edit().remove("$id.tag").remove("$id.ms").remove("$id.at").apply()
        }

        fun tag(id: String): String? = prefs.getString("$id.tag", null)

        fun publishedMs(id: String): Long = prefs.getLong("$id.ms", 0L)

        /** When the record was written. An app updated after that was updated some other way, so its record is out of date. */
        fun at(id: String): Long = prefs.getLong("$id.at", 0L)
    }
