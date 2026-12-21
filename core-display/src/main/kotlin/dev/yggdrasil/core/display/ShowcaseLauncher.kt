package dev.yggdrasil.core.display

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent

/** Result of trying to open an activity on another display. */
sealed interface LaunchResult {
    data class Started(val displayId: Int) : LaunchResult

    data class Failed(val displayId: Int, val reason: String) : LaunchResult
}

object ShowcaseLauncher {
    /**
     * Starts [target] on [displayId] with `ActivityOptions.setLaunchDisplayId`. Never throws. With [reuseTask] an
     * existing task of [target] is brought forward instead of a new one being added next to it.
     */
    fun launch(context: Context, target: Class<*>, displayId: Int, reuseTask: Boolean = false): LaunchResult =
        try {
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(displayId)
            val tasks = if (reuseTask) 0 else Intent.FLAG_ACTIVITY_MULTIPLE_TASK
            val intent = Intent(context, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or tasks)
            context.startActivity(intent, options.toBundle())
            LaunchResult.Started(displayId)
        } catch (e: SecurityException) {
            LaunchResult.Failed(displayId, "SecurityException: ${e.message}")
        } catch (e: IllegalArgumentException) {
            LaunchResult.Failed(displayId, "IllegalArgumentException: ${e.message}")
        } catch (e: android.content.ActivityNotFoundException) {
            LaunchResult.Failed(displayId, "ActivityNotFoundException: ${e.message}")
        }
}
