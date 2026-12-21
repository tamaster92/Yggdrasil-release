package dev.yggdrasil.app

import android.view.KeyEvent
import dev.yggdrasil.core.input.Hotkey
import dev.yggdrasil.featurecompanion.ComboRecording
import dev.yggdrasil.featurecompanion.RecorderState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Records a held button combination from the controller. While it listens, every button press goes to it and nothing else acts
 * on it, so it gives up after a quiet moment and hands the controller back.
 */
@Singleton
class ComboRecorder
    @Inject
    constructor() : ComboRecording {
        private val scope = CoroutineScope(Dispatchers.Main)
        private val mutable = MutableStateFlow(RecorderState())
        override val state: StateFlow<RecorderState> = mutable.asStateFlow()

        /** Every button pressed since the last time none were held, and the ones held right now. */
        private val sweep = linkedSetOf<Int>()
        private val down = mutableSetOf<Int>()
        private var done: ((Set<Int>) -> Unit)? = null
        private var timer: Job? = null

        val listening: Boolean get() = mutable.value.listening

        override fun start(onDone: (Set<Int>) -> Unit) {
            clear()
            done = onDone
            mutable.value = RecorderState(listening = true, message = "Hold two or more buttons together, then let go")
            arm()
        }

        override fun cancel() {
            timer?.cancel()
            done = null
            clear()
            mutable.value = RecorderState()
        }

        /** Feeds a key event to the recorder. Only real buttons count; the duplicates a button also sends are ignored. */
        fun onKey(event: KeyEvent) {
            if (!Hotkey.isButton(event.keyCode)) return
            if (event.action == KeyEvent.ACTION_DOWN) {
                sweep.add(event.keyCode)
                down.add(event.keyCode)
                mutable.value = RecorderState(listening = true, message = Hotkey.labelOf(sweep))
                arm()
            } else if (event.action == KeyEvent.ACTION_UP) {
                down.remove(event.keyCode)
                if (down.isEmpty()) finish()
            }
        }

        private fun finish() {
            timer?.cancel()
            val combo = sweep.toSet()
            if (Hotkey(combo).valid) {
                val callback = done
                done = null
                clear()
                mutable.value = RecorderState()
                callback?.invoke(combo)
            } else {
                clear()
                mutable.value = RecorderState(listening = true, message = "Use two or more buttons together")
                arm()
            }
        }

        private fun arm() {
            timer?.cancel()
            timer =
                scope.launch {
                    delay(LISTEN_TIMEOUT_MS)
                    done = null
                    clear()
                    mutable.value = RecorderState(message = "Stopped listening, nothing pressed")
                }
        }

        private fun clear() {
            sweep.clear()
            down.clear()
        }

        private companion object {
            const val LISTEN_TIMEOUT_MS = 8_000L
        }
    }
