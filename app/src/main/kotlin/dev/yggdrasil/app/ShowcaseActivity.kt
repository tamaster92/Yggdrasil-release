package dev.yggdrasil.app

import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.yggdrasil.app.ui.BootGate
import dev.yggdrasil.app.ui.BottomHost
import dev.yggdrasil.app.ui.ProbeActions
import dev.yggdrasil.app.ui.TopHost
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Showcase surface. Reads the same [SharedState] as Home and closes itself when its display goes away. */
@AndroidEntryPoint
class ShowcaseActivity : ProbeActivity() {
    private var resuming = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        boot.begin(shell.bootAnimationEnabled(), android.os.SystemClock.elapsedRealtime())
        // The overlay covers a running game with this screen to pause it; closing the overlay sends the screen to the back again.
        lifecycleScope.launch { shell.launcher.resumeRequests.collect { uncoverGame(it) } }
        setContent {
            AppTheme {
                val ui by shared.state.collectAsStateWithLifecycle()
                val host = rememberHostContext(ProbeActions({}, {}, {}, {}, {}, {}, {}))
                LaunchedEffect(ui.plan.showcaseId) {
                    // If the display disconnected, Android may move this task to the default display. Close instead of showing there.
                    if (ui.plan.showcaseId == null || ui.plan.showcaseId != displayIdOrZero) finish()
                }
                LaunchedEffect(host.shell.swapped) { giveControlsToHome() }
                BootGate(boot, top = !host.shell.swapped) {
                    if (host.shell.swapped) BottomHost(host) else TopHost(host)
                }
            }
        }
    }

    /** Sends this screen to the back so the paused game shows again, then gives the controller to that display. */
    private fun uncoverGame(giveControls: Boolean) {
        moveTaskToBack(true)
        if (!giveControls) return
        resuming = true
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(displayIdOrZero)
        startActivity(Intent(this, FocusActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options.toBundle())
        lifecycleScope.launch {
            delay(RESUME_SETTLE_MS)
            resuming = false
        }
    }

    override fun onStart() {
        super.onStart()
        shared.showcaseAttached(displayIdOrZero)
    }

    override fun onDestroy() {
        if (shared.state.value.showcaseAttachedTo == displayIdOrZero) shared.showcaseAttached(null)
        super.onDestroy()
    }

    /** The controller drives whichever screen shows the bottom-screen UI: Home normally, this one after a screen swap. */
    private fun giveControlsToHome() {
        if (!shell.state.value.swapped) bringToFront(HomeActivity::class.java, shared.state.value.plan.homeId)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // The showcase sits under the emulator while a game runs, so getting focus back means the game closed.
            shell.launcher.endSession()
            if (!resuming) giveControlsToHome()
        }
    }

    private companion object {
        const val RESUME_SETTLE_MS = 800L
    }
}
