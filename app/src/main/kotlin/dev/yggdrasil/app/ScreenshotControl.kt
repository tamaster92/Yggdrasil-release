package dev.yggdrasil.app

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Takes a picture of the screen the game is on. Android only lets the shell take it, so this needs Shizuku.
 * Pictures go to Pictures/Yggdrasil, named after the game.
 */
@Singleton
class ScreenshotControl
    @Inject
    constructor(
        private val shizuku: ShizukuControl,
        private val scope: CoroutineScope,
    ) {
        /** Takes the picture in the background and reports the file name, or null when it could not be taken. */
        fun take(gameTitle: String, displayId: Int, onDone: (String?) -> Unit) {
            scope.launch(Dispatchers.IO) { onDone(capture(gameTitle, displayId)) }
        }

        private fun capture(gameTitle: String, displayId: Int): String? {
            val name = "${safe(gameTitle)}-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.png"
            val path = "$DIR/$name"
            if (shizuku.process("mkdir", "-p", DIR)?.waitFor() != 0) return null
            val args = mutableListOf("screencap")
            physicalId(displayId)?.let { args += listOf("-d", it) }
            args += listOf("-p", path)
            @Suppress("SpreadOperator")
            val code = shizuku.process(*args.toTypedArray())?.waitFor()
            Log.i(TAG, "screencap display $displayId exited $code")
            return if (code == 0) name else null
        }

        /**
         * The main display is what screencap takes without being told. For the other one, SurfaceFlinger lists the built-in
         * displays with the main one first, and screencap wants that long id.
         */
        private fun physicalId(displayId: Int): String? {
            if (displayId == 0) return null
            val text = shizuku.process("dumpsys", "SurfaceFlinger", "--display-id")?.inputStream?.bufferedReader()?.readText().orEmpty()
            return Regex("""Display (\d+)""").findAll(text).map { it.groupValues[1] }.toList().getOrNull(1)
        }

        private fun safe(title: String) = title.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').take(MAX_NAME).ifEmpty { "game" }

        private companion object {
            const val TAG = "ygg-shot"
            const val DIR = "/sdcard/Pictures/Yggdrasil"
            const val MAX_NAME = 40
        }
    }
