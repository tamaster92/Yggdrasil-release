package dev.yggdrasil.core.design

/**
 * The sounds a theme may replace: the interface sounds, each a short WAV or OGG named for the sound (`focus.wav`), and one looping
 * music track (`music.ogg` or `music.mp3`), all in the theme's `sounds` folder. Sounds a theme leaves out keep the built-in ones.
 */
object ThemeSounds {
    val ui = UiSound.entries.map { it.name.lowercase() }
    const val MUSIC = "music"
    const val MAX_SOUND_BYTES = 300 * 1024
    const val MAX_MUSIC_BYTES = 5 * 1024 * 1024
    private val soundTypes = setOf("wav", "ogg")
    private val musicTypes = setOf("ogg", "mp3")

    /** All the names a theme can supply: the interface sounds, then music. */
    val names: List<String> = ui + MUSIC

    fun baseOf(fileName: String): String = fileName.substringBeforeLast('.').lowercase()

    fun extensionOf(fileName: String): String = fileName.substringAfterLast('.', "").lowercase()

    /** Whether [fileName] is a name and type a theme may supply, such as `focus.wav` or `music.ogg`. */
    fun valid(fileName: String): Boolean {
        val base = baseOf(fileName)
        val ext = extensionOf(fileName)
        return if (base == MUSIC) ext in musicTypes else base in ui && ext in soundTypes
    }

    fun limitFor(fileName: String): Int = if (baseOf(fileName) == MUSIC) MAX_MUSIC_BYTES else MAX_SOUND_BYTES

    /** The kind of audio [bytes] hold by their first bytes ("wav", "ogg" or "mp3"), or null when they are not one of those. */
    fun typeOf(bytes: ByteArray): String? =
        when {
            isWav(bytes) -> "wav"
            bytes.startsWith("OggS") -> "ogg"
            bytes.startsWith("ID3") || (bytes.size > 2 && bytes[0] == 0xFF.toByte() && (bytes[1].toInt() and MP3_SYNC) == MP3_SYNC) -> "mp3"
            else -> null
        }

    private fun isWav(bytes: ByteArray): Boolean =
        bytes.size > WAV_HEADER && bytes.startsWith("RIFF") && String(bytes, WAV_TAG, WAV_TAG_LENGTH, Charsets.ISO_8859_1) == "WAVE"

    /** Whether [bytes] really are the audio type [fileName] says. */
    fun matches(fileName: String, bytes: ByteArray): Boolean = typeOf(bytes) == extensionOf(fileName)

    private fun ByteArray.startsWith(text: String): Boolean = size >= text.length && text.indices.all { this[it] == text[it].code.toByte() }

    private const val WAV_HEADER = 12
    private const val WAV_TAG = 8
    private const val WAV_TAG_LENGTH = 4
    private const val MP3_SYNC = 0xE0
}
