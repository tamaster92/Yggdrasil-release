package dev.yggdrasil.app

import android.app.Activity
import android.os.Bundle

/**
 * An invisible activity that closes at once. Starting it on a display makes that display the one that gets the controller,
 * which moving a task to the back does not do; when it closes, the game underneath keeps the focus.
 */
class FocusActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }
}
