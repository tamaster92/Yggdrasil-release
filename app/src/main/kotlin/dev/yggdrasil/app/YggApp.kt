package dev.yggdrasil.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.yggdrasil.core.display.DisplayMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class YggApp : Application() {
    @Inject lateinit var monitor: DisplayMonitor

    @Inject lateinit var state: SharedState

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        // Nothing depends on the weekly check being queued, and unit tests start this class without WorkManager.
        runCatching { UpdateScheduler.schedule(this) }
        // One process-wide display feed for both surfaces. Lives as long as the process.
        scope.launch { monitor.changes().collect(state::onDisplays) }
    }
}
