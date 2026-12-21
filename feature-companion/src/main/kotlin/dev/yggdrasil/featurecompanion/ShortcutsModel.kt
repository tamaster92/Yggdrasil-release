package dev.yggdrasil.featurecompanion

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A keyboard key a shortcut can press, with the Android key code the emulator receives. */
data class KeyChoice(val name: String, val keyCode: Int)

/** The keyboard keys offered for a shortcut: the F keys emulators use by default, then a few others. */
object KeyChoices {
    val All: List<KeyChoice> =
        (1..F_KEYS).map { KeyChoice("F$it", F1 + it - 1) } +
            listOf(KeyChoice("Esc", ESC), KeyChoice("Tab", TAB), KeyChoice("Space", SPACE), KeyChoice("Enter", ENTER)) +
            (0..DIGITS).map { KeyChoice("$it", DIGIT_0 + it) } +
            ('A'..'Z').map { KeyChoice("$it", LETTER_A + (it - 'A')) }

    fun nameOf(keyCode: Int): String = All.firstOrNull { it.keyCode == keyCode }?.name ?: "key $keyCode"

    private const val F_KEYS = 12
    private const val F1 = 131
    private const val ESC = 111
    private const val TAB = 61
    private const val SPACE = 62
    private const val ENTER = 66
    private const val DIGITS = 9
    private const val DIGIT_0 = 7
    private const val LETTER_A = 29
}

/** One shortcut as the tab shows it. */
data class ShortcutRow(val combo: String, val keyName: String)

/** What the combination recorder is doing, for the tab to show. */
data class RecorderState(val listening: Boolean = false, val message: String = "")

/** Listens to the controller for a held combination. */
interface ComboRecording {
    val state: StateFlow<RecorderState>

    /** Starts listening. [onDone] gets the buttons when the person lets go, and is not called if nothing usable was pressed. */
    fun start(onDone: (Set<Int>) -> Unit)

    fun cancel()
}

/** A recorder that never records, for screens that cannot offer shortcuts. */
object NoRecorder : ComboRecording {
    override val state: StateFlow<RecorderState> = MutableStateFlow(RecorderState())

    override fun start(onDone: (Set<Int>) -> Unit) = Unit

    override fun cancel() = Unit
}

/**
 * Where the Shortcuts tab is, kept by the route that owns the companion so Back can step out one level at a time:
 * the key list, then the page of one shortcut.
 */
class ShortcutsEditor {
    var selected by mutableStateOf<Int?>(null)
    var changingKey by mutableStateOf(false)
    var newCombo by mutableStateOf<Set<Int>?>(null)
    var newLabel by mutableStateOf("")

    /** True when a page other than the list is open. */
    val inside: Boolean get() = selected != null || newCombo != null

    /** Steps out one level. Returns false when only the list was showing. */
    fun back(): Boolean =
        when {
            newCombo != null -> true.also { newCombo = null }
            changingKey -> true.also { changingKey = false }
            selected != null -> true.also { selected = null }
            else -> false
        }

    fun reset() {
        selected = null
        changingKey = false
        newCombo = null
    }
}
