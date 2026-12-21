package dev.yggdrasil.app

import dev.yggdrasil.core.model.DisplayInfo
import dev.yggdrasil.core.model.DisplayPlan
import dev.yggdrasil.core.model.DisplayPlanner
import dev.yggdrasil.core.model.KeyLog
import dev.yggdrasil.core.model.KeyLogEntry
import dev.yggdrasil.core.model.ProbeSection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class SharedUiState(
    val displays: List<DisplayInfo> = emptyList(),
    val plan: DisplayPlan = DisplayPlan(homeId = 0, showcaseId = null),
    val counter: Int = 0,
    val keyLog: List<KeyLogEntry> = emptyList(),
    /** Every distinct key or axis seen, kept even after it scrolls out of the bounded [keyLog]. */
    val seenKeys: List<KeyLogEntry> = emptyList(),
    val displayEvents: List<String> = emptyList(),
    val showcaseAttachedTo: Int? = null,
    val launchStatus: String = "not attempted",
    val probes: Map<String, ProbeSection> = emptyMap(),
)

/**
 * The one process-wide state holder. HomeActivity (control surface) and ShowcaseActivity both read and write it,
 * so neither surface talks to the other through intents.
 */
@Singleton
class SharedState
    @Inject
    constructor() {
        private val mutable = MutableStateFlow(SharedUiState())
        val state: StateFlow<SharedUiState> = mutable.asStateFlow()

        fun onDisplays(displays: List<DisplayInfo>) =
            mutable.update { old ->
                val oldIds = old.displays.map { it.id }.toSet()
                val newIds = displays.map { it.id }.toSet()
                val events =
                    buildList {
                        (newIds - oldIds).forEach { add("display $it added") }
                        (oldIds - newIds).forEach { add("display $it removed") }
                    }.let { added -> if (old.displays.isEmpty()) emptyList() else added }
                old.copy(
                    displays = displays,
                    plan = DisplayPlanner.plan(displays),
                    displayEvents = (events.map { "${System.currentTimeMillis() % TIME_WRAP} $it" } + old.displayEvents).take(MAX_EVENTS),
                )
            }

        fun increment() = mutable.update { it.copy(counter = it.counter + 1) }

        fun log(entries: List<KeyLogEntry>) =
            mutable.update { old ->
                old.copy(
                    keyLog = entries.fold(old.keyLog) { log, entry -> KeyLog.append(log, entry) },
                    seenKeys =
                        entries.fold(old.seenKeys) { seen, entry ->
                            if (seen.any { it.keyCode == entry.keyCode && it.deviceName == entry.deviceName }) seen else seen + entry
                        },
                )
            }

        fun showcaseAttached(displayId: Int?) = mutable.update { it.copy(showcaseAttachedTo = displayId) }

        fun launchStatus(text: String) = mutable.update { it.copy(launchStatus = text) }

        fun probe(section: ProbeSection) = mutable.update { it.copy(probes = it.probes + (section.title to section)) }

        private companion object {
            const val MAX_EVENTS = 12
            const val TIME_WRAP = 100_000
        }
    }
