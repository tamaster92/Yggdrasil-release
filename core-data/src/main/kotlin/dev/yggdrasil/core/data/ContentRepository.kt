package dev.yggdrasil.core.data

import dev.yggdrasil.core.model.ContentState
import dev.yggdrasil.core.model.EmulatorStatus
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HotbarSlot
import dev.yggdrasil.core.model.Setting
import kotlinx.coroutines.flow.StateFlow

/** Apps, trophies, emulators, health and settings. M1 uses [FakeContentRepository]. */
@Suppress("TooManyFunctions")
interface ContentRepository {
    val state: StateFlow<ContentState>

    fun setShowSystemApps(show: Boolean)

    fun installEmulator(id: String)

    fun fixHealthIssue(id: String?)

    fun updateSetting(categoryId: String, setting: Setting)

    /** Debug: put the fake content back as it was at start. */
    fun resetAll()

    /** Settings > About > Reset all settings: every setting row back to its default. Home layout, favourites and folders stay. */
    fun resetSettings()

    fun setHealthPresent(present: Boolean)

    fun setHomeLayout(items: List<HomeItem>)

    fun setHotbar(slots: List<HotbarSlot>)

    fun setHomeZoom(step: Int)

    /** Sets the apps in the Tools popup, as package names in the order shown. */
    fun setToolApps(packages: List<String>)

    fun setPlatformPref(key: String, value: Int)

    fun moveInCollection(id: String, from: Int, to: Int)

    fun reorderCollection(id: String, gameIds: List<String>)

    fun setCollectionSort(id: String, sort: String)

    fun toggleInCollection(id: String, gameId: String)

    /** Makes an empty collection and returns its id. Home shows one as a folder. */
    fun createCollection(name: String): String

    fun setEmulatorStatus(id: String, status: EmulatorStatus)
}
