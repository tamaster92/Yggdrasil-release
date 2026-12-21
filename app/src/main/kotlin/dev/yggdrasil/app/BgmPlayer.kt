package dev.yggdrasil.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Environment
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** What the owner has chosen for background music, and whether a game is running. */
data class BgmPolicy(val choice: String, val volume: Float, val muted: Boolean) {
    companion object {
        const val OFF = "Off"
        const val SHUFFLE = "Shuffle all"
        val Quiet = BgmPolicy(OFF, 0f, muted = true)

        /** The Music volume names as a gain: soft by default, because music should stay in the background. */
        fun volumeOf(name: String?): Float =
            when (name) {
                "Loud" -> LOUD
                "Medium" -> MEDIUM
                else -> SOFT
            }

        private const val SOFT = 0.2f
        private const val MEDIUM = 0.4f
        private const val LOUD = 0.7f
    }
}

/** A track: one of the built-in loops, or an audio file in Yggdrasil/Music on the device. */
data class BgmTrack(val name: String, val resName: String? = null, val file: File? = null)

/** Plays the background music: a chosen track on a loop, or every track shuffled. It fades in and out and never plays over a game. */
@Singleton
class BgmPlayer
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        /** Set by the shell: reads the Music settings and whether a game is running. */
        @Volatile
        var policy: () -> BgmPolicy = { BgmPolicy.Quiet }

        private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        private var player: MediaPlayer? = null
        private var playing: BgmTrack? = null
        private var level = 0f
        private var focusLost = false
        private var focus: AudioFocusRequest? = null
        private val failed = mutableSetOf<String>()

        /** The track that just ended, so shuffle does not play it twice in a row. */
        private var nextAfter: BgmTrack? = null

        private val builtIn =
            listOf(
                BgmTrack("Canopy", "bgm_canopy"),
                BgmTrack("Drift", "bgm_drift"),
                BgmTrack("Roots", "bgm_roots"),
                BgmTrack("Embers", "bgm_embers"),
            )

        /** The music track the selected theme brings, set by the theme store, or null. */
        @Volatile
        var themeTrack: BgmTrack? = null

        /** The built-in loops first, then the theme's own track, then whatever audio files are in Yggdrasil/Music. */
        fun tracks(): List<BgmTrack> {
            val dir = File(Environment.getExternalStorageDirectory(), MUSIC_FOLDER)
            val files = dir.listFiles { f -> f.isFile && f.extension.lowercase() in EXTENSIONS }?.sortedBy { it.name.lowercase() }.orEmpty()
            return builtIn + listOfNotNull(themeTrack) + files.map { BgmTrack(it.nameWithoutExtension, file = it) }
        }

        /** Called a few times a second: moves the volume towards what is wanted, and starts or switches the track. */
        fun tick() {
            val p = policy()
            // A game starting and ending is what lets music come back after another app took the audio.
            if (p.muted) focusLost = false
            val all = tracks().filter { it.name !in failed }
            val shuffle = p.choice == BgmPolicy.SHUFFLE
            val chosen = if (shuffle) playing?.takeIf { it in all } else all.firstOrNull { it.name == p.choice }
            val wantsMusic = wants(p, all) && (shuffle || chosen != null)
            val target = if (wantsMusic) p.volume else 0f
            // A different track was chosen: let the old one go before the new one starts.
            if (playing != null && chosen != playing && !shuffle) release()
            if (wantsMusic && player == null) start(chosen ?: pickNext(all, nextAfter))
            fade(target)
        }

        /** Moves the volume a small step towards the target, and lets the player go once it is silent and should stay so. */
        private fun fade(target: Float) {
            level = if (level < target) minOf(target, level + STEP) else maxOf(target, level - STEP)
            player?.setVolume(level, level)
            if (level == 0f && target == 0f && player != null) release()
        }

        private fun wants(p: BgmPolicy, all: List<BgmTrack>) = p.choice != BgmPolicy.OFF && !p.muted && !focusLost && all.isNotEmpty()

        private fun pickNext(all: List<BgmTrack>, last: BgmTrack?): BgmTrack? = (all.filter { it != last }.ifEmpty { all }).randomOrNull()

        private fun start(track: BgmTrack?) {
            track ?: return
            if (!takeFocus()) return
            val mp =
                runCatching {
                    MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build(),
                        )
                        if (track.file != null) {
                            setDataSource(track.file.absolutePath)
                        } else {
                            val res = context.resources.getIdentifier(track.resName.orEmpty(), "raw", context.packageName)
                            context.resources.openRawResourceFd(res).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                        }
                        prepare()
                        setVolume(0f, 0f)
                    }
                }.onFailure {
                    Log.w("ygg-bgm", "cannot play ${track.name}: ${it.message}")
                    failed += track.name
                }.getOrNull() ?: return
            val shuffle = policy().choice == BgmPolicy.SHUFFLE
            mp.isLooping = !shuffle
            // In shuffle the next track starts on the next tick, once this one has ended.
            if (shuffle) mp.setOnCompletionListener { release() }
            mp.start()
            player = mp
            playing = track
            level = 0f
        }

        private fun release() {
            val last = playing
            runCatching { player?.stop() }
            player?.release()
            player = null
            playing = null
            level = 0f
            nextAfter = last
            giveFocus()
        }

        private fun takeFocus(): Boolean {
            if (focus != null) return true
            val request =
                AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder().setUsage(
                            AudioAttributes.USAGE_MEDIA,
                        ).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                    )
                    .setOnAudioFocusChangeListener { change ->
                        when (change) {
                            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> focusLost = true
                            AudioManager.AUDIOFOCUS_GAIN -> focusLost = false
                        }
                    }
                    .build()
            val granted = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (granted) {
                focus = request
                focusLost = false
            }
            return granted
        }

        private fun giveFocus() {
            focus?.let { audio.abandonAudioFocusRequest(it) }
            focus = null
        }

        private companion object {
            const val MUSIC_FOLDER = "Yggdrasil/Music"
            val EXTENSIONS = setOf("mp3", "ogg", "m4a", "wav", "flac", "opus", "aac")
            const val STEP = 0.02f
        }
    }
