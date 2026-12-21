package dev.yggdrasil.app

import android.content.Intent

/** What pressing Install on an emulator did: a screen to open (a store page or Android's install permission), and a short note to show. */
data class EmulatorInstallStart(val intent: Intent? = null, val message: String? = null)
