package dev.yggdrasil.app

import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.view.Display
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.LibraryRepository
import dev.yggdrasil.core.data.emulator.CustomEmulators
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.scan.SystemDef
import dev.yggdrasil.core.model.AndroidGames
import dev.yggdrasil.core.model.AppInfo
import dev.yggdrasil.core.model.ContentState
import dev.yggdrasil.core.model.Emulator
import dev.yggdrasil.core.model.EmulatorStatus
import dev.yggdrasil.core.model.HealthIssue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** What the Apps, Emulators and Library health screens show when the real library is on: read from the device, not invented. */
data class RealContentState(
    val apps: List<AppInfo> = emptyList(),
    val emulators: List<Emulator> = emptyList(),
    val health: List<HealthIssue> = emptyList(),
)

@Singleton
@Suppress("TooManyFunctions")
class RealContent
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val bundled: List<EmulatorProfile>,
        private val custom: CustomEmulatorControl,
        private val defs: List<SystemDef>,
        private val library: LibraryRepository,
        private val control: LibraryControl,
        private val scope: CoroutineScope,
    ) {
        private val prefs = context.getSharedPreferences("apps", Context.MODE_PRIVATE)

        /** The bundled emulators and the ones the owner added. */
        private val profiles: List<EmulatorProfile> get() = (bundled + custom.profiles.value).map(custom::named)
        private val mutable = MutableStateFlow(RealContentState())
        val state: StateFlow<RealContentState> = mutable.asStateFlow()

        init {
            // Adding or removing an emulator changes the Emulators list and which games can launch.
            scope.launch { custom.profiles.drop(1).collect { refresh() } }
            // An install, update or removal while Home is already in front sends no resume, so the lists went stale until a restart.
            val filter =
                IntentFilter().apply {
                    addAction(Intent.ACTION_PACKAGE_ADDED)
                    addAction(Intent.ACTION_PACKAGE_REMOVED)
                    addAction(Intent.ACTION_PACKAGE_REPLACED)
                    addDataScheme("package")
                }
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        c: Context,
                        intent: Intent,
                    ) = refresh()
                }
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        }

        /** Re-reads installed apps and emulators and re-checks the library. Call on resume and after a scan. */
        fun refresh() {
            scope.launch(Dispatchers.IO) {
                val emulators = emulators()
                mutable.value = RealContentState(apps(), emulators, health(emulators))
            }
        }

        fun merge(base: ContentState, real: RealContentState): ContentState =
            base.copy(apps = real.apps, emulators = real.emulators, health = real.health)

        /** Opens an installed app the way a launcher does. Returns false if it has no launch entry. */
        fun open(packageName: String, displayId: Int? = null): Boolean {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val options = displayId?.let { ActivityOptions.makeBasic().setLaunchDisplayId(it).toBundle() }
            return runCatching { context.startActivity(intent, options) }.isSuccess
        }

        /** The name an installed app shows under in the Apps list, or null if it is not listed. */
        fun appName(packageName: String): String? = mutable.value.apps.firstOrNull { it.id == packageName }?.name

        /** True when a second display is attached, so there is a screen to choose. */
        fun hasSecondScreen(): Boolean = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).displays.size > 1

        /** Adds an installed app to the library as an Android game, or takes it out again. */
        fun setAndroidGame(packageName: String, title: String, game: Boolean) {
            if (game) library.markAndroidGame(packageName, title) else library.unmarkAndroidGame(packageName)
        }

        /** Hides an app from the Apps list, or brings it back. Only the list changes; the app stays installed. */
        fun setAppHidden(packageName: String, hidden: Boolean) {
            val now = prefs.getStringSet("hidden", emptySet()).orEmpty().toMutableSet()
            if (hidden) now += packageName else now -= packageName
            prefs.edit().putStringSet("hidden", now).apply()
            mutable.value = mutable.value.copy(apps = mutable.value.apps.map { if (it.id == packageName) it.copy(hidden = hidden) else it })
        }

        /**
         * Hands an app to Android's own uninstall dialog, on the second screen so it appears where the controller is. Returns false when
         * the dialog cannot be started. The app list is re-read on the next resume.
         */
        fun uninstall(packageName: String): Boolean =
            startOnOtherDisplay(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))

        /** The display that is not the default one (the bottom screen on the Thor), or the default when there is only one. */
        fun otherDisplayId(): Int {
            val displays = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            return displays.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }?.displayId ?: Display.DEFAULT_DISPLAY
        }

        /** How many displays are attached: 2 on the Thor with both screens. */
        fun screenCount(): Int = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).displays.size

        /** Starts [intent] on the other display; true when Android accepted it. */
        fun startOnOtherDisplay(intent: Intent): Boolean =
            runCatching {
                context.startActivity(
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    ActivityOptions.makeBasic().setLaunchDisplayId(otherDisplayId()).toBundle(),
                )
            }.isSuccess

        private fun apps(): List<AppInfo> {
            val hidden = prefs.getStringSet("hidden", emptySet()).orEmpty()
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            return pm.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.applicationInfo }
                .filter { it.packageName != context.packageName }
                .distinctBy { it.packageName }
                .map { info ->
                    val isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
                    val updated = info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
                    val system = isSystem && !updated
                    AppInfo(
                        info.packageName,
                        info.loadLabel(pm).toString(),
                        (File(info.sourceDir).length() / BYTES_PER_MB).toInt(),
                        system,
                        (info.packageName.hashCode().mod(HUE_RANGE)).toFloat(),
                        info.packageName in hidden,
                    )
                }
                .sortedBy { it.name.lowercase() }
        }

        /** Every system an emulator runs, counting the alternative cores that are listed under it. */
        private fun systemsOf(p: EmulatorProfile): List<String> =
            (listOf(p) + profiles.filter { it.group == p.id }).flatMap { it.systems }.distinct()

        private fun emulators(): List<Emulator> =
            profiles.filter { it.group == null }.map { p ->
                val info = runCatching { context.packageManager.getPackageInfo(p.packageName, 0) }.getOrNull()
                val source = info?.applicationInfo?.sourceDir
                Emulator(
                    p.id,
                    p.name,
                    info?.versionName.orEmpty(),
                    if (info != null) EmulatorStatus.Installed else EmulatorStatus.Available,
                    source?.let { (File(it).length() / BYTES_PER_MB).toInt() } ?: p.sourceMb,
                    systemsOf(p).map { id -> defs.firstOrNull { it.id == id }?.name ?: id },
                    p.packageName,
                    CustomEmulators.isCustom(p.id),
                )
            }

        private fun health(emulators: List<Emulator>): List<HealthIssue> {
            val issues = mutableListOf<HealthIssue>()
            if (!isDefaultHome(context)) {
                val detail = "Pressing Home opens a chooser or another launcher. Pick Yggdrasil under Default apps > Home app."
                issues += HealthIssue("home", "Yggdrasil is not the default home app", detail)
            }
            val games = library.games.value
            emulators.filter { it.status == EmulatorStatus.Available }.forEach { e ->
                val systemIds = systemsOf(profiles.first { it.id == e.id }).toSet()
                val affected = games.count { it.systemId in systemIds }
                if (affected > 0) issues += HealthIssue("emu-${e.id}", "${e.name} is not installed", "$affected games cannot launch")
            }
            control.chosenRoots().orEmpty().filter { !File(it).isDirectory }.forEach {
                val detail = "$it (an SD card taken out? Its games stay until it is back)"
                issues += HealthIssue("root-" + it.hashCode(), "A game folder is missing", detail)
            }
            val missing = games.count { it.path.isNotEmpty() && !AndroidGames.isAppPath(it.path) && !File(it.path).exists() }
            if (missing > 0) issues += HealthIssue("missing", "$missing games have missing files", "Rescan to remove them from the library")
            val folders = control.unmatchedFolders.value
            if (folders.isNotEmpty()) {
                val title = "${folders.size} ROM folders are for systems not set up yet"
                issues += HealthIssue("unmatched", title, folders.take(MAX_LISTED).joinToString(", "))
            }
            return issues
        }

        private companion object {
            const val BYTES_PER_MB = 1_048_576L
            const val HUE_RANGE = 360
            const val MAX_LISTED = 4
        }
    }

/**
 * Android forgets the default home app when another launcher is installed, updated or switched on, and then asks which one to use on
 * every Home press. True when pressing Home goes straight to this app.
 */
private fun isDefaultHome(context: Context): Boolean {
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val chosen = context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
    return chosen?.activityInfo?.packageName == context.packageName
}
