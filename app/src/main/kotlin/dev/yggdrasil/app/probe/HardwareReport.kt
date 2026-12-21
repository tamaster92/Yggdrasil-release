package dev.yggdrasil.app.probe

import android.os.Build
import dev.yggdrasil.app.SharedUiState
import dev.yggdrasil.core.model.ProbeReport
import dev.yggdrasil.core.model.ProbeSection

/** Builds the text the owner pastes into docs/HARDWARE.md. */
object HardwareReport {
    fun build(state: SharedUiState): String {
        val device =
            ProbeSection(
                "Device",
                listOf(
                    "Model: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
                    "Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT}, build ${Build.DISPLAY}",
                ),
            )
        val displays =
            ProbeSection(
                "Displays",
                state.displays.map {
                    "id ${it.id} \"${it.name}\" ${it.sizeLabel} ${it.densityDpi}dpi ${it.refreshRate}Hz rot ${it.rotation} " +
                        "flags 0x${"%x".format(it.flags)}${if (it.isDefault) " DEFAULT" else ""}"
                } +
                    listOf(
                        "Plan: home on ${state.plan.homeId}, showcase on ${state.plan.showcaseId ?: "none (single screen)"}",
                        "Showcase launch: ${state.launchStatus}",
                    ),
            )
        val keys =
            ProbeSection(
                "Keys seen (first seen order)",
                state.seenKeys.map {
                    "${it.keyName} code=${it.keyCode} scan=${it.scanCode} source=${it.source} device=${it.deviceName}"
                },
            )
        return ProbeReport.render(listOf(device, displays, keys) + state.probes.values)
    }
}
