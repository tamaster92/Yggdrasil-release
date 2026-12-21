package dev.yggdrasil.app.probe

import android.app.Activity
import android.content.Context
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import dev.yggdrasil.core.display.DisplayMonitor
import dev.yggdrasil.core.model.ProbeSection

/** Report-only: can this app add an overlay window to each display, and what does it need? Adds then removes a 1px view. */
object OverlayProbe {
    @Suppress("TooGenericExceptionCaught")
    fun run(activity: Activity, monitor: DisplayMonitor): ProbeSection {
        val lines = mutableListOf<String>()
        lines += "Settings.canDrawOverlays = ${Settings.canDrawOverlays(activity)}"
        lines += "Needs: SYSTEM_ALERT_WINDOW, granted by the user in Settings > Apps > Special access > Display over other apps"
        monitor.snapshot().forEach { display ->
            val target = monitor.display(display.id)
            lines +=
                if (target == null) {
                    "display ${display.id}: gone"
                } else {
                    try {
                        val context =
                            activity.createDisplayContext(target)
                                .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
                        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                        val view = View(context)
                        val params =
                            WindowManager.LayoutParams(
                                1,
                                1,
                                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                                android.graphics.PixelFormat.TRANSLUCENT,
                            )
                        wm.addView(view, params)
                        wm.removeView(view)
                        "display ${display.id} (${display.sizeLabel}): TYPE_APPLICATION_OVERLAY added and removed OK"
                    } catch (e: RuntimeException) {
                        "display ${display.id} (${display.sizeLabel}): FAILED ${e.javaClass.simpleName}: ${e.message}"
                    }
                }
        }
        val a11y = activity.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabled = a11y.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        lines += "Enabled accessibility services: ${enabled.joinToString { it.id }.ifEmpty { "none" }}"
        lines += "TYPE_ACCESSIBILITY_OVERLAY per display and hotkey capture need a real accessibility service: not tested in M0"
        return ProbeSection("Overlay", lines)
    }
}
