package dev.yggdrasil.core.design

import androidx.compose.runtime.compositionLocalOf

/** The soft interface sounds. Each has a file of the same name in the app's raw resources. */
enum class UiSound { Focus, Select, Back, Open, Close, On, Off, Error, Achievement, Startup, Launch, Swap }

/** Something that can play an interface sound. Screens ask for a sound by name and never know how it is played. */
fun interface UiSoundPlayer {
    fun play(sound: UiSound)
}

/** The player screens use. It does nothing until the app provides a real one, so previews and tests stay quiet. */
val LocalUiSounds = compositionLocalOf { UiSoundPlayer { } }
