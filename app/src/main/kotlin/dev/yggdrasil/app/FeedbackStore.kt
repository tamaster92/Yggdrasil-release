package dev.yggdrasil.app

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Owner test notes: one line each (timestamp, route, focused item, text), in the format used by docs/UX_FEEDBACK.md. */
@Singleton
class FeedbackStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val file get() = File(context.filesDir, "feedback.txt")

        fun save(route: String, focus: String, text: String) {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            file.appendText("$stamp | $route | $focus | ${text.trim()}\n")
        }

        fun count(): Int = if (file.exists()) file.readLines().size else 0

        /** Copies the notes file to Downloads so it can be pasted into docs/UX_FEEDBACK.md. */
        fun export(): Boolean {
            if (!file.exists()) return false
            val values =
                ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, "yggdrasil-feedback-${System.currentTimeMillis() / MILLIS}.txt")
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            context.contentResolver.openOutputStream(uri)?.use { it.write(file.readBytes()) }
            return true
        }

        private companion object {
            const val MILLIS = 1000
        }
    }
