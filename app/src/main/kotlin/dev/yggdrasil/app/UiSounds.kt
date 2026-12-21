package dev.yggdrasil.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.design.UiSound
import dev.yggdrasil.core.design.UiSoundPlayer
import java.io.File
import java.util.EnumMap
import javax.inject.Inject
import javax.inject.Singleton

/** What the owner has chosen for interface sounds, and whether a game is running. */
data class SoundPolicy(val enabled: Boolean, val volume: Float, val muted: Boolean) {
    companion object {
        val Off = SoundPolicy(enabled = false, volume = 0f, muted = true)

        /** The Sounds setting's volume names as a gain: soft by default, because these should barely be noticed. */
        fun volumeOf(name: String?): Float =
            when (name) {
                "Loud" -> LOUD
                "Medium" -> MEDIUM
                else -> SOFT
            }

        const val SOFT = 0.4f
        const val MEDIUM = 0.7f
        const val LOUD = 1f
    }
}

/** Plays the interface sounds quietly, and not at all while a game is running or when they are switched off. */
@Singleton
class UiSounds
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : UiSoundPlayer {
        /** Set by the shell: reads the Sounds settings and whether a game is running. */
        @Volatile
        var policy: () -> SoundPolicy = { SoundPolicy.Off }

        private val pool =
            SoundPool.Builder().setMaxStreams(MAX_STREAMS).setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            ).build()
        private val ids = EnumMap<UiSound, Int>(UiSound::class.java)
        private var themeIds = EnumMap<UiSound, Int>(UiSound::class.java)
        private val lastPlayed = EnumMap<UiSound, Long>(UiSound::class.java)

        init {
            UiSound.entries.forEach { sound ->
                val res = context.resources.getIdentifier("ui_${sound.name.lowercase()}", "raw", context.packageName)
                if (res != 0) ids[sound] = pool.load(context, res, 1)
            }
        }

        /** Replaces the built-in sounds with the files a theme supplies; a sound with no file goes back to the built-in one. */
        @Synchronized
        fun useFiles(files: Map<UiSound, File>) {
            themeIds.values.forEach { pool.unload(it) }
            themeIds = EnumMap(UiSound::class.java)
            files.forEach { (sound, file) -> themeIds[sound] = pool.load(file.absolutePath, 1) }
        }

        /** Plays [sound] once at the chosen volume even when interface sounds are switched off, so the editor can let you hear it. */
        fun preview(sound: UiSound) {
            val id = themeIds[sound] ?: ids[sound] ?: return
            val v = policy().volume.takeIf { it > 0f } ?: SoundPolicy.SOFT
            pool.play(id, v, v, 1, 0, 1f)
        }

        override fun play(sound: UiSound) {
            val now = System.currentTimeMillis()
            // The same sound never fires twice in a row faster than it can be heard, so a held d-pad is a soft patter, not a buzz.
            if (now - (lastPlayed[sound] ?: 0L) < gapOf(sound)) return
            val p = policy()
            if (!p.enabled || p.muted) return
            val id = themeIds[sound] ?: ids[sound] ?: return
            lastPlayed[sound] = now
            pool.play(id, p.volume, p.volume, 1, 0, 1f)
        }

        private fun gapOf(sound: UiSound) = if (sound == UiSound.Focus) FOCUS_GAP_MS else SAME_GAP_MS

        private companion object {
            const val MAX_STREAMS = 4
            const val FOCUS_GAP_MS = 55L
            const val SAME_GAP_MS = 40L
        }
    }
