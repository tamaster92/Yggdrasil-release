package dev.yggdrasil.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.ContentRepository
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.SetupTool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The setup wizard's Tools step: which of the optional apps are on the device, installing them, and adding each one installed
 * during setup to the Tools popup on Home. An app that was already there is left alone.
 */
@Singleton
class ToolsControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val installer: EmulatorInstaller,
        private val content: ContentRepository,
        private val scope: CoroutineScope,
    ) {
        private val prefs = context.getSharedPreferences("setup_tools", Context.MODE_PRIVATE)
        private val toolsMutable = MutableStateFlow<List<SetupTool>>(emptyList())
        val tools: StateFlow<List<SetupTool>> = toolsMutable.asStateFlow()

        /** Tool id to the packages on the device just before its install started, to find the package the install added. */
        private val before = mutableMapOf<String, Set<String>>()

        /** Tools the owner went to the Play Store for, to add to the Tools popup once they are on the device. */
        private val awaitingStore = mutableSetOf<String>()

        init {
            scope.launch {
                installer.jobs.collect { jobs ->
                    jobs.filter { it.stage == InstallStage.Done && it.id.startsWith(PREFIX) }.forEach {
                        finished(
                            it.id.removePrefix(PREFIX),
                        )
                    }
                    refresh()
                }
            }
        }

        /** Reads which tools are on the device. Also adds a Play Store app to the Tools popup once it has arrived. */
        fun refresh() {
            installedPackages(fresh = true)
            awaitingStore.filter { id -> packageOf(id) != null }.forEach { id ->
                awaitingStore -= id
                addToTools(packageOf(id))
            }
            val jobs = installer.jobs.value
            toolsMutable.value =
                ToolCatalog.all.map { def ->
                    SetupTool(
                        def.id, def.name, def.group, def.detail, def.sizeMb, packageOf(def.id) != null, def.url == null,
                        jobs.firstOrNull {
                            it.id == PREFIX + def.id
                        },
                    )
                }
        }

        /** Forgets the last install run, so a second pass starts clean, and reads the device. */
        fun enter() {
            installer.clear()
            refresh()
        }

        /** The Play Store page for a Play Store tool, or null when [id] is installed from a release file (installed here). */
        fun install(id: String, displayId: Int): Intent? {
            val def = ToolCatalog.all.firstOrNull { it.id == id } ?: return null
            val url = def.url
            val pkg = def.packages.firstOrNull()
            return if (url != null) {
                if (!installer.running.value) {
                    before[id] = installedPackages(fresh = true)
                    installer.startUrl(PREFIX + id, def.name, url, displayId, def.release)
                }
                null
            } else if (pkg != null) {
                awaitingStore += id
                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
                    .setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } else {
                null
            }
        }

        private fun finished(id: String) {
            val def = ToolCatalog.all.firstOrNull { it.id == id } ?: return
            val added = installedPackages(fresh = true) - before.remove(id).orEmpty()
            val pkg = added.singleOrNull() ?: def.packages.firstOrNull { it in installedPackages() }
            if (pkg != null) {
                prefs.edit().putString(PKG + id, pkg).apply()
                addToTools(pkg)
            }
        }

        private fun addToTools(pkg: String?) {
            if (pkg == null) return
            val now = content.state.value.toolApps
            if (pkg !in now) content.setToolApps(now + pkg)
        }

        /** The package of an installed tool, or null when it is not on the device. */
        fun installedPackage(id: String): String? = packageOf(id)

        /** The package of a tool that is on the device: the one an install found, else one of its known names. */
        private fun packageOf(id: String): String? {
            val here = installedPackages()
            val saved = prefs.getString(PKG + id, null)
            return saved?.takeIf { it in here } ?: ToolCatalog.all.firstOrNull { it.id == id }?.packages?.firstOrNull { it in here }
        }

        private var cachedPackages: Set<String> = emptySet()
        private var cachedAt = 0L

        /**
         * Every package on the device. Reading them is a slow call, and the Tools popup asks once per tool per redraw, which made it open
         * in seconds. So the answer is kept for a few seconds; [fresh] reads it again (when an install may have changed it).
         */
        @Synchronized
        private fun installedPackages(fresh: Boolean = false): Set<String> {
            val now = SystemClock.elapsedRealtime()
            if (fresh || cachedAt == 0L || now - cachedAt > PACKAGE_CACHE_MS) {
                cachedPackages = context.packageManager.getInstalledPackages(0).map { it.packageName }.toSet()
                cachedAt = now
            }
            return cachedPackages
        }

        private companion object {
            const val PREFIX = "tool."
            const val PKG = "pkg."
            const val PACKAGE_CACHE_MS = 5_000L
        }
    }
