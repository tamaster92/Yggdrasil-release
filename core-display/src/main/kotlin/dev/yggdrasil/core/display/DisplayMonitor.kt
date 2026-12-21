package dev.yggdrasil.core.display

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import dev.yggdrasil.core.model.DisplayInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Reads displays from `DisplayManager` and emits the full list whenever one is added, removed or changed. */
class DisplayMonitor(context: Context) {
    private val manager = context.applicationContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager

    fun snapshot(): List<DisplayInfo> = manager.displays.map { it.toInfo() }

    fun display(id: Int): Display? = manager.getDisplay(id)

    fun changes(): Flow<List<DisplayInfo>> =
        callbackFlow {
            val listener =
                object : DisplayManager.DisplayListener {
                    override fun onDisplayAdded(displayId: Int) {
                        trySend(snapshot())
                    }

                    override fun onDisplayRemoved(displayId: Int) {
                        trySend(snapshot())
                    }

                    override fun onDisplayChanged(displayId: Int) {
                        trySend(snapshot())
                    }
                }
            manager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
            trySend(snapshot())
            awaitClose { manager.unregisterDisplayListener(listener) }
        }

    private fun Display.toInfo(): DisplayInfo {
        val metrics = android.util.DisplayMetrics()

        @Suppress("DEPRECATION")
        getRealMetrics(metrics)
        return DisplayInfo(
            id = displayId,
            name = name,
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            densityDpi = metrics.densityDpi,
            refreshRate = refreshRate,
            rotation = rotation,
            flags = flags,
            isDefault = displayId == Display.DEFAULT_DISPLAY,
        )
    }
}
