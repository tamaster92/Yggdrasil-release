package dev.yggdrasil.app

import android.content.Context
import android.content.pm.PackageInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.emulator.ReleaseSource
import dev.yggdrasil.core.data.emulator.UpdateDecision
import dev.yggdrasil.core.data.emulator.UpdateState
import dev.yggdrasil.core.model.AppUpdate
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.UpdateMark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds out which installed emulators and tools have a newer version. Each one is compared with what its project publishes (see
 * [ReleaseSource]); apps that only come from the Play Store are left to it and just get a hint. The result is kept between runs.
 */
@Singleton
@Suppress("TooManyFunctions")
class AppUpdates
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val bundled: List<EmulatorProfile>,
        private val lookup: ReleaseLookup,
        private val records: InstallRecords,
        private val tools: ToolsControl,
        private val installer: EmulatorInstaller,
        scope: CoroutineScope,
    ) {
        private data class Target(val id: String, val name: String, val packageName: String, val source: ReleaseSource, val sizeMb: Int)

        private val prefs = context.getSharedPreferences("app_updates", Context.MODE_PRIVATE)

        private val availableMutable = MutableStateFlow(load())

        /** Newer versions found by the last check, minus any installed since. */
        val available: StateFlow<List<AppUpdate>> = availableMutable.asStateFlow()

        private val checkingMutable = MutableStateFlow(false)
        val checking: StateFlow<Boolean> = checkingMutable.asStateFlow()

        private val checkedMutable = MutableStateFlow(prefs.getLong(CHECKED, 0L))

        /** When the last check finished, or 0 if there has not been one. */
        val checkedAt: StateFlow<Long> = checkedMutable.asStateFlow()

        init {
            scope.launch {
                installer.jobs.collect { jobs -> jobs.filter { it.stage == InstallStage.Done }.forEach { remove(it.id) } }
            }
        }

        /** Marks for the Emulators list: an update where one is ready, a Play Store hint for an installed app that updates there. */
        fun emulatorMarks(): Map<String, UpdateMark> {
            val marks = mutableMapOf<String, UpdateMark>()
            bundled.filter { it.group == null && installed(it.packageName) != null }.forEach { p ->
                val update = availableMutable.value.firstOrNull { it.id == p.id }
                val viaStore = p.playStore && p.sourceUrl == null
                val checked = checkedMutable.value > 0
                marks[p.id] =
                    when {
                        update != null && viaStore -> UpdateMark("Update ${update.tag} on Play Store", true)
                        update != null -> UpdateMark("Update to ${update.tag}", true)
                        viaStore && p.release != null && checked -> UpdateMark("Up to date", false)
                        viaStore -> UpdateMark(STORE_HINT, false)
                        else -> return@forEach
                    }
            }
            return marks
        }

        /** The update waiting for emulator [id], or null. */
        fun updateFor(id: String): AppUpdate? = availableMutable.value.firstOrNull { it.id == id }

        /** True when the emulator is installed from the Play Store, so its update is done there and not from Yggdrasil. */
        fun viaStore(id: String): Boolean = bundled.firstOrNull { it.id == id }?.let { it.playStore && it.sourceUrl == null } == true

        /**
         * Starts the update of everything that has one and can be installed from here, one after another. Returns a sentence for the
         * screen, and says how many were left for the Play Store.
         */
        fun installAll(displayId: Int): String {
            if (installer.running.value) return "Another install is running"
            val items =
                availableMutable.value.mapNotNull { u ->
                    if (u.id.startsWith(TOOL)) {
                        ToolCatalog.all.firstOrNull { it.id == u.id.removePrefix(TOOL) }?.let {
                            EmulatorInstaller.Item(u.id, it.name, it.url, it.release)
                        }
                    } else {
                        bundled.firstOrNull { it.id == u.id }?.takeIf { it.sourceUrl != null }?.let {
                            EmulatorInstaller.Item(it.id, it.name, it.sourceUrl, it.release)
                        }
                    }
                }
            val store = availableMutable.value.size - items.size
            if (items.isEmpty()) return if (store > 0) "Open each app's Play Store page to update it" else "Everything is up to date"
            installer.startAll(items, displayId)
            val plural = if (items.size == 1) "" else "s"
            return "Updating ${items.size} app$plural" + if (store > 0) "; $store more on the Play Store" else ""
        }

        /** The tool's update text for an installed [packageName] in the Tools popup, or null. */
        fun toolUpdate(packageName: String): AppUpdate? =
            availableMutable.value.firstOrNull {
                    u ->
                u.id.startsWith(TOOL) && tools.installedPackage(u.id.removePrefix(TOOL)) == packageName
            }

        /** The id of an installed tool with this package, or null. */
        fun toolIdOf(packageName: String): String? = ToolCatalog.all.firstOrNull { tools.installedPackage(it.id) == packageName }?.id

        /** Asks every installed app's project for its newest version. Returns a short sentence for the screen. */
        suspend fun check(): String =
            withContext(Dispatchers.IO) {
                if (checkingMutable.value) return@withContext "Already checking"
                checkingMutable.value = true
                try {
                    val found = mutableListOf<AppUpdate>()
                    var failed = 0
                    var tooMany = false
                    val answers = mutableMapOf<String, LookupAnswer>()
                    for (t in targets()) {
                        if (tooMany) break
                        val answer = answers.getOrPut(t.source.listUrl) { lookup.latest(t.source) }
                        when (answer) {
                            is LookupAnswer.Failed -> {
                                failed++
                                tooMany = answer.tooMany
                            }
                            is LookupAnswer.Found ->
                                if (isNewer(
                                        t,
                                        answer,
                                    )
                                ) {
                                    found += AppUpdate(t.id, t.name, answer.release.tag, size(t, answer))
                                }
                        }
                    }
                    availableMutable.value = found
                    save()
                    checkedMutable.value = System.currentTimeMillis()
                    prefs.edit().putLong(CHECKED, checkedMutable.value).apply()
                    summary(found.size, failed, tooMany)
                } finally {
                    checkingMutable.value = false
                }
            }

        private fun summary(found: Int, failed: Int, tooMany: Boolean): String =
            when {
                tooMany -> "A site says too many requests. Try again later"
                found > 0 -> "$found update" + (if (found == 1) "" else "s") + " available"
                failed > 0 -> "Up to date, but $failed could not be checked"
                else -> "Everything is up to date"
            }

        private fun isNewer(t: Target, answer: LookupAnswer.Found): Boolean {
            val info = installed(t.packageName) ?: return false
            val recordUsable = records.tag(t.id) != null && info.lastUpdateTime <= records.at(t.id) + STALE_MS
            val state =
                UpdateDecision.decide(
                    answer.release,
                    records.tag(t.id).takeIf { recordUsable },
                    if (recordUsable) records.publishedMs(t.id) else 0L,
                    info.versionName,
                    info.lastUpdateTime,
                )
            return state == UpdateState.Available
        }

        private fun size(t: Target, answer: LookupAnswer.Found): Int = answer.release.sizeMb.takeIf { it > 0 } ?: t.sizeMb

        private fun targets(): List<Target> {
            val emulators =
                bundled.filter { it.group == null }.mapNotNull {
                        p ->
                    p.release?.let { Target(p.id, p.name, p.packageName, it, p.sourceMb) }
                }
            val extras =
                ToolCatalog.all.mapNotNull { d ->
                    val source = d.release ?: return@mapNotNull null
                    val pkg = tools.installedPackage(d.id) ?: return@mapNotNull null
                    Target(TOOL + d.id, d.name, pkg, source, d.sizeMb)
                }
            return (emulators + extras).filter { installed(it.packageName) != null }
        }

        private fun installed(packageName: String): PackageInfo? =
            runCatching { context.packageManager.getPackageInfo(packageName, 0) }.getOrNull()

        private fun remove(id: String) {
            if (availableMutable.value.any { it.id == id }) {
                availableMutable.update { list -> list.filter { it.id != id } }
                save()
            }
        }

        private fun save() {
            val array = JSONArray()
            availableMutable.value.forEach {
                array.put(JSONObject().put("id", it.id).put("name", it.name).put("tag", it.tag).put("mb", it.sizeMb))
            }
            prefs.edit().putString(AVAILABLE, array.toString()).apply()
        }

        private fun load(): List<AppUpdate> =
            try {
                val array = JSONArray(prefs.getString(AVAILABLE, "[]"))
                (0 until array.length()).map { array.getJSONObject(it) }
                    .map { AppUpdate(it.getString("id"), it.getString("name"), it.getString("tag"), it.optInt("mb")) }
            } catch (_: JSONException) {
                emptyList()
            }

        companion object {
            const val TOOL = "tool."
            const val STORE_HINT = "Check Play Store for updates"
            private const val AVAILABLE = "available"
            private const val CHECKED = "checked"
            private const val STALE_MS = 10 * 60 * 1000L
        }
    }
