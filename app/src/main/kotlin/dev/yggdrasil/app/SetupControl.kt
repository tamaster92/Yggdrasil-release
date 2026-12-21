package dev.yggdrasil.app

import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Process
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.scan.RomRootFinder
import dev.yggdrasil.core.data.scan.RomScanner
import dev.yggdrasil.core.data.scan.SystemDef
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.SetupAccount
import dev.yggdrasil.core.model.SetupEmuOption
import dev.yggdrasil.core.model.SetupField
import dev.yggdrasil.core.model.SetupFolder
import dev.yggdrasil.core.model.SetupFolders
import dev.yggdrasil.core.model.SetupInstall
import dev.yggdrasil.core.model.SetupPermission
import dev.yggdrasil.core.model.SetupPlatform
import dev.yggdrasil.core.model.SetupPlatformCount
import dev.yggdrasil.core.model.SetupTool
import dev.yggdrasil.core.model.SetupWork
import dev.yggdrasil.core.model.ShizukuStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * First-run wizard state: whether it has run, which permissions are granted, Shizuku, which emulators are ticked for each platform,
 * which ROM folders are included, the saved account keys, and the scan and fetch the last page starts.
 */
@Singleton
@Suppress("TooManyFunctions", "LongParameterList", "LargeClass")
class SetupControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val library: LibraryControl,
        private val systems: List<SystemDef>,
        private val profiles: List<EmulatorProfile>,
        private val installer: EmulatorInstaller,
        private val hotkeys: HotkeyStore,
        private val achievements: LauncherAchievementsControl,
        private val scope: CoroutineScope,
        private val launcher: EmulatorLauncher,
        private val retro: RetroCores,
        private val toolsControl: ToolsControl,
        private val shizuku: ShizukuControl,
        private val scraping: ScrapingControl,
        private val ra: RaControl,
    ) {
        private val prefs = context.getSharedPreferences("setup", Context.MODE_PRIVATE)
        private val doneMutable = MutableStateFlow(prefs.getBoolean("done", false))
        val done: StateFlow<Boolean> = doneMutable.asStateFlow()

        fun finish() = markDone(true)

        fun reset() = markDone(false)

        private fun markDone(value: Boolean) {
            prefs.edit().putBoolean("done", value).apply()
            doneMutable.value = value
            achievements.evaluate()
        }

        // ---- Permissions ----

        private val permissionsMutable = MutableStateFlow(readPermissions())
        val permissions: StateFlow<List<SetupPermission>> = permissionsMutable.asStateFlow()

        /** Call when the app returns to the front: the owner may have just granted something in Android settings. */
        fun refresh() {
            permissionsMutable.value = readPermissions()
            tickStoreInstalls()
            toolsControl.refresh()
            refreshEmulators()
            refreshShizuku()
        }

        fun settingsIntent(id: String): Intent? {
            val pkg = Uri.parse("package:${context.packageName}")
            val intent =
                when (id) {
                    "home" -> Intent(Settings.ACTION_HOME_SETTINGS)
                    "files" -> library.requestAllFiles()
                    "usage" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkg)
                    "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)
                    "write" -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg)
                    "hotkey" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    "notifications" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    "install" -> installer.allowInstallsIntent()
                    else -> null
                }
            return intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        /** The four the app cannot work without come first, then the four it can do without. */
        private fun readPermissions(): List<SetupPermission> {
            val home = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
            val listener = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
            val files = Environment.isExternalStorageManager()
            val overlay = Settings.canDrawOverlays(context)
            val write = Settings.System.canWrite(context)
            return listOf(
                permission("files", "Access to all files", "To find your games and read their art", true, files),
                permission("overlay", "Display over other apps", "Lets the in-game overlay show over a game", true, overlay),
                permission("hotkey", "Overlay hotkey", "Opens the overlay from your controller", true, hotkeys.serviceEnabled()),
                permission("write", "Change system settings", "Brightness and fan from the quick settings", true, write),
                permission("home", "Set as home app", "So Yggdrasil opens when you press Home", false, home),
                permission("notifications", "Notification access", "Shows what is playing from music apps", false, listener),
                permission("usage", "Usage access", "Counts play time in Android games and apps", false, usageAllowed()),
                permission(
                    "install",
                    "Install unknown apps",
                    "Lets Yggdrasil install emulators and Shizuku",
                    false,
                    installer.canInstall(),
                ),
            )
        }

        private fun permission(id: String, title: String, why: String, needed: Boolean, granted: Boolean) =
            SetupPermission(id, title, why, needed, granted)

        private fun usageAllowed(): Boolean {
            val ops = context.getSystemService(AppOpsManager::class.java)
            return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
                AppOpsManager.MODE_ALLOWED
        }

        // ---- Shizuku ----

        private val shizukuMutable = MutableStateFlow(readShizuku())
        val shizukuStage: StateFlow<ShizukuStage> = shizukuMutable.asStateFlow()

        /** The Shizuku download, when one is running or has just finished. */
        val shizukuInstall: StateFlow<SetupInstall?> =
            MutableStateFlow<SetupInstall?>(null).also { out ->
                scope.launch { installer.jobs.collect { jobs -> out.value = jobs.firstOrNull { it.id == SHIZUKU_ID } } }
            }

        private fun readShizuku(): ShizukuStage =
            when {
                !shizuku.installed() -> ShizukuStage.Missing
                shizuku.status.value == ShizukuStatus.NotRunning -> ShizukuStage.Stopped
                shizuku.status.value == ShizukuStatus.NeedsPermission -> ShizukuStage.NeedsPermission
                else -> ShizukuStage.Ready
            }

        fun refreshShizuku() {
            shizuku.refresh()
            shizukuMutable.value = readShizuku()
        }

        /** Downloads Shizuku from its official release and starts Android's install screen. [displayId] is where that shows. */
        fun installShizuku(displayId: Int) {
            installer.clear()
            installer.startUrl(SHIZUKU_ID, "Shizuku", SHIZUKU_URL, displayId)
        }

        fun openShizuku(): Intent? = shizuku.launchIntent()?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun allowShizuku() {
            shizuku.requestPermission()
        }

        // ---- Emulators, per platform ----

        /** Which emulators are ticked for a platform: "<system>" holds a comma list of ids, "def.<system>" the default among them. */
        private val ticks = context.getSharedPreferences("setup_emulators", Context.MODE_PRIVATE)
        private val awaitingTick = mutableMapOf<String, MutableList<Pair<String, String>>>()
        private val platformsMutable = MutableStateFlow<List<SetupPlatform>>(emptyList())
        val platforms: StateFlow<List<SetupPlatform>> = platformsMutable.asStateFlow()

        private val awaitingCore = mutableMapOf<String, MutableList<Pair<String, String>>>()

        /** The optional apps on the Tools step. */
        val tools: StateFlow<List<SetupTool>> = toolsControl.tools

        fun enterTools() = toolsControl.enter()

        /** Installs a tool, or returns the Play Store page to open for one that comes from there. */
        fun installTool(id: String, displayId: Int): Intent? = toolsControl.install(id, displayId)

        /** True once the owner has allowed access to RetroArch's cores folder. */
        val coresGranted: StateFlow<Boolean> = retro.granted

        /** Where the folder picker opens for the cores folder. */
        fun coresPickerStart(): Uri = retro.pickerStart()

        /** Keeps the cores folder the owner picked; returns a message when it was the wrong folder. */
        fun grantCores(tree: Uri): String? = retro.grant(tree)

        init {
            scope.launch {
                combine(retro.files, retro.jobs, retro.granted) { files, _, _ -> files }.collect { files ->
                    awaitingCore.keys.filter { it in files }.forEach { file ->
                        awaitingCore.remove(file)?.forEach { (system, option) -> addTick(system, option) }
                    }
                    refreshEmulators()
                }
            }
            scope.launch {
                installer.jobs.collect { jobs ->
                    jobs.filter { it.stage == InstallStage.Done }.forEach { job ->
                        awaitingTick.remove(job.id)?.forEach { (system, option) -> addTick(system, option) }
                    }
                    refreshEmulators()
                }
            }
        }

        /** Called when the Emulators page opens: forget the last install run and read which emulators are on the device. */
        fun enterEmulators() {
            installer.clear()
            refreshEmulators()
        }

        fun refreshEmulators() {
            platformsMutable.value = readPlatforms()
        }

        private fun readTicks(system: String): Set<String> {
            val stored = ticks.getString(system, null)
            if (stored != null) return stored.split(',').filter { it.isNotBlank() }.toSet()
            // Nothing chosen yet: the emulator already in use for the platform is ticked, when it is on the device.
            val current = launcher.profileFor(system)
            return if (current != null && launcher.isInstalled(current)) setOf(current.id) else emptySet()
        }

        private fun readPlatforms(): List<SetupPlatform> {
            val jobs = installer.jobs.value
            return systems.filter { it.id != "android" }.sortedBy { it.name.lowercase() }.mapNotNull { def ->
                val all = launcher.profilesFor(def.id)
                if (all.isEmpty()) return@mapNotNull null
                val ticked = readTicks(def.id)
                val default = defaultOf(def.id, ticked)
                SetupPlatform(
                    def.id,
                    def.name,
                    all.map { p -> optionFor(def.id, p, ticked, default, jobs) },
                )
            }
        }

        private fun optionFor(
            system: String,
            p: EmulatorProfile,
            ticked: Set<String>,
            default: String?,
            jobs: List<SetupInstall>,
        ): SetupEmuOption {
            val file = coreFile(p, system)
            val appHere = launcher.isInstalled(p)
            // Until the cores folder is allowed, a core counts as installed when RetroArch is.
            val have = appHere && coreIsThere(file)
            val base = profiles.firstOrNull { it.id == (p.group ?: p.id) }
            val download = base?.sourceUrl != null
            val store = !download && base?.playStore == true
            return SetupEmuOption(
                p.id,
                p.name,
                have,
                have && p.id in ticked,
                have && p.id == default,
                !have && (download || store || (file != null && appHere)),
                jobFor(p, file, jobs),
                !have && store,
                file != null,
            )
        }

        /** A core counts as there when its file is in the cores folder; until the folder is allowed, any core does. */
        private fun coreIsThere(file: String?): Boolean = file == null || !retro.granted.value || file in retro.files.value

        private fun jobFor(p: EmulatorProfile, file: String?, jobs: List<SetupInstall>): SetupInstall? =
            file?.let { retro.jobs.value[it] } ?: jobs.firstOrNull { it.id == (p.group ?: p.id) }

        private fun defaultOf(system: String, ticked: Set<String>): String? {
            val stored = ticks.getString("def.$system", null)
            if (stored != null && stored in ticked) return stored
            val current = launcher.profileFor(system)?.id
            return if (current != null && current in ticked) current else ticked.firstOrNull()
        }

        private fun saveTicks(system: String, now: Set<String>, default: String?) {
            ticks.edit().putString(system, now.joinToString(",")).also { if (default != null) it.putString("def.$system", default) }.apply()
            if (default != null) launcher.choose(system, default)
            refreshEmulators()
        }

        /** Ticks or unticks an installed emulator. The first one ticked becomes the default. */
        fun toggleTick(system: String, option: String) {
            val now = readTicks(system).toMutableSet()
            if (!now.remove(option)) now += option
            saveTicks(system, now, defaultOf(system, now) ?: now.firstOrNull())
        }

        private fun addTick(system: String, option: String) {
            val now = readTicks(system) + option
            saveTicks(system, now, defaultOf(system, now) ?: option)
        }

        fun makeDefault(system: String, option: String) {
            val now = readTicks(system) + option
            saveTicks(system, now, option)
        }

        /** Installs the app behind an emulator or core, and ticks the option once it is on the device. */
        fun installOption(system: String, option: String, displayId: Int) {
            val profile = launcher.profilesFor(system).firstOrNull { it.id == option } ?: return
            val base = profiles.firstOrNull { it.id == (profile.group ?: profile.id) } ?: return
            val file = coreFile(profile, system)
            if (file != null && launcher.isInstalled(profile)) {
                awaitingCore.getOrPut(file) { mutableListOf() } += system to option
                retro.install(file)
            } else if (!installer.running.value) {
                awaitingTick.getOrPut(base.id) { mutableListOf() } += system to option
                installer.start(listOf(base), displayId)
            }
        }

        val installing: StateFlow<Boolean> = installer.running

        /** The install rows, for a screen that wants to report when a download finishes or fails. */
        val installJobs: StateFlow<List<SetupInstall>> = installer.jobs

        /**
         * Install on Settings > Emulators. An emulator with a download address is downloaded and installed here (once installs from
         * Yggdrasil are allowed); a Play Store one opens its store page; anything else says where it has to come from.
         */
        fun installEmulator(id: String, displayId: Int): EmulatorInstallStart {
            val base = profiles.firstOrNull { it.id == id }
            return when {
                base == null -> EmulatorInstallStart(message = "No install for that emulator")
                base.sourceUrl != null ->
                    when {
                        !installer.canInstall() ->
                            EmulatorInstallStart(allowInstallsIntent(), "Allow installs from Yggdrasil, then press Install again")
                        installer.running.value -> EmulatorInstallStart(message = "Another install is running")
                        else -> {
                            installer.start(listOf(base), displayId)
                            EmulatorInstallStart(message = "Downloading ${base.name}, then confirm the install on screen")
                        }
                    }
                base.playStore ->
                    EmulatorInstallStart(
                        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${base.packageName}"))
                            .setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        "Install ${base.name} from the Play Store",
                    )
                else -> EmulatorInstallStart(message = "Install ${base.name} from its own page")
            }
        }

        /** The core file a RetroArch profile loads for [system], or null when the profile is not a RetroArch core. */
        private fun coreFile(profile: EmulatorProfile, system: String): String? =
            if (profile.packageName == RetroCores.PACKAGE) profile.cores[system]?.substringAfterLast('/') else null

        private val awaitingStore = mutableListOf<Pair<String, String>>()

        /** The Play Store page for an emulator that is installed from there, or null when the option is not one of those. */
        fun storeIntent(system: String, option: String): Intent? {
            val profile = launcher.profilesFor(system).firstOrNull { it.id == option }
            val base = profiles.firstOrNull { it.id == (profile?.group ?: profile?.id) }
            if (base == null || !base.playStore || base.sourceUrl != null) return null
            awaitingStore += system to option
            return Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${base.packageName}"))
                .setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        /** Ticks an emulator the owner went to install from the Play Store, once it is on the device. */
        private fun tickStoreInstalls() {
            val done =
                awaitingStore.filter {
                        (system, option) ->
                    launcher.profilesFor(system).any { it.id == option && launcher.isInstalled(it) }
                }
            awaitingStore.removeAll(done.toSet())
            done.forEach { (system, option) -> addTick(system, option) }
        }

        fun canInstall(): Boolean = installer.canInstall()

        fun allowInstallsIntent(): Intent = installer.allowInstallsIntent()

        // ---- Game folders ----

        private val scanner = RomScanner(systems)
        private val finder = RomRootFinder(scanner)
        private val foldersMutable = MutableStateFlow(SetupFolders())
        val folders: StateFlow<SetupFolders> = foldersMutable.asStateFlow()

        /** Looks for ROM folders on every mounted volume. The first time, everything found is included. */
        fun findFolders() {
            if (foldersMutable.value.searching) return
            foldersMutable.update { it.copy(searching = true) }
            scope.launch(Dispatchers.IO) {
                val volumes = mountedVolumes()
                val chosen = library.chosenRoots()
                val rows =
                    finder.find(volumes.map { it.second }).map { c ->
                        SetupFolder(c.path, volumeName(volumes, c.path), c.systems, c.games, chosen?.contains(c.path) ?: true)
                    }
                foldersMutable.value = describe(SetupFolders(searching = false, searched = true, rows = rows))
                if (chosen == null && rows.isNotEmpty()) library.setRoots(rows.map { it.path })
            }
        }

        fun toggleFolder(path: String) {
            val rows = foldersMutable.value.rows.map { if (it.path == path) it.copy(included = !it.included) else it }
            library.setRoots(rows.filter { it.included }.map { it.path })
            foldersMutable.update { it.copy(rows = rows) }
            scope.launch(Dispatchers.IO) { foldersMutable.update { describe(it) } }
        }

        /** Adds the folder picked with Android's folder picker. Returns false when the picked folder is not on shared storage. */
        fun addFolder(tree: Uri): Boolean {
            val path = pathOf(tree) ?: return false
            val dir = File(path)
            if (!dir.isDirectory) return false
            scope.launch(Dispatchers.IO) {
                val report = scanner.scan(dir)
                val volumes = mountedVolumes()
                val row =
                    SetupFolder(path, volumeName(volumes, path), report.games.map { it.systemId }.toSet().size, report.games.size, true)
                val rows = foldersMutable.value.rows.filter { it.path != path } + row
                library.setRoots(rows.filter { it.included }.map { it.path })
                foldersMutable.value = describe(foldersMutable.value.copy(rows = rows, searched = true))
            }
            return true
        }

        /** Counts the games per platform in the included folders and lists folders that matched no platform. Reads the disk. */
        private fun describe(state: SetupFolders): SetupFolders {
            val reports = state.rows.filter { it.included }.map { scanner.scan(File(it.path)) }
            val names = systems.associate { it.id to it.name }
            val counts =
                reports.flatMap { it.games }.groupingBy { it.systemId }.eachCount()
                    .map { (id, n) -> SetupPlatformCount(names[id] ?: id, n) }.sortedByDescending { it.games }
            return state.copy(platforms = counts, unmatched = reports.flatMap { it.unmatchedFolders }.distinct())
        }

        private fun pathOf(tree: Uri): String? {
            val id = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return null
            val volume = id.substringBefore(':')
            val rest = id.substringAfter(':', "")
            return if (volume.equals("primary", ignoreCase = true)) {
                File(Environment.getExternalStorageDirectory(), rest).path
            } else {
                File("/storage/$volume", rest).path
            }
        }

        private fun mountedVolumes(): List<Pair<String, File>> =
            context.getSystemService(StorageManager::class.java).storageVolumes
                .filter { it.state == Environment.MEDIA_MOUNTED }
                .mapNotNull { v -> v.directory?.let { (if (v.isPrimary) "Internal storage" else "SD card") to it } }

        private fun volumeName(volumes: List<Pair<String, File>>, path: String): String =
            volumes.firstOrNull { path.startsWith(it.second.path) }?.first ?: "Storage"

        // ---- Accounts ----

        private val testedMutable = MutableStateFlow<Set<String>>(emptySet())

        /** The five services, with whether each has its keys saved and has passed a test since. */
        fun accounts(tested: Set<String>, scraper: dev.yggdrasil.core.data.scrape.ScraperAccounts, raReady: Boolean): List<SetupAccount> =
            listOf(
                SetupAccount(
                    "screenscraper",
                    "ScreenScraper",
                    "Game art, videos and descriptions. Matches by file, the best source",
                    if (BuiltInKeys.screenScraperDeveloper) {
                        "Your own free account at screenscraper.fr."
                    } else {
                        "Free account at screenscraper.fr. Developer ID and password come from its developer page."
                    },
                    listOfNotNull(
                        SetupField("ssDevId", "Developer ID").takeUnless { BuiltInKeys.screenScraperDeveloper },
                        SetupField("ssDevPassword", "Developer password", secret = true).takeUnless { BuiltInKeys.screenScraperDeveloper },
                        SetupField("ssUser", "User name"),
                        SetupField("ssPassword", "Password", secret = true),
                    ),
                    recommended = true,
                    ready = scraper.screenScraperReady,
                    tested = "screenscraper" in tested,
                ),
                SetupAccount(
                    "steamgriddb",
                    "SteamGridDB",
                    "Extra covers, heroes and logos",
                    "Free. Make an API key in your steamgriddb.com profile, under Preferences.",
                    listOf(SetupField("sgdbKey", "API key", secret = true)),
                    ready = scraper.steamGridReady,
                    tested = "steamgriddb" in tested,
                ),
                SetupAccount(
                    "igdb",
                    "IGDB",
                    "Descriptions, release dates, time to beat",
                    "Free. Create a Twitch developer app and paste its Client ID and Client Secret.",
                    listOf(SetupField("igdbId", "Client ID"), SetupField("igdbSecret", "Client secret", secret = true)),
                    ready = scraper.igdbReady,
                    tested = "igdb" in tested,
                ),
                SetupAccount(
                    "iidb",
                    "iiDB",
                    "Platform and game art from the iiSU database",
                    "Free. Make a key in your iiSU account under developers.",
                    listOf(SetupField("iidbKey", "API key", secret = true)),
                    ready = scraper.iidbReady,
                    tested = "iidb" in tested,
                ),
                SetupAccount(
                    "retroachievements",
                    "RetroAchievements",
                    "Achievements, progress and the unlock toast",
                    "Free. Your user name and Web API key are on retroachievements.org, under Settings.",
                    listOf(SetupField("raUser", "User name"), SetupField("raKey", "Web API key", secret = true)),
                    ready = raReady,
                    tested = "retroachievements" in tested,
                ),
            )

        val testedAccounts: StateFlow<Set<String>> = testedMutable.asStateFlow()

        /** Saves one service's form. Blank boxes keep what is already saved. */
        fun saveAccount(id: String, values: Map<String, String>) {
            fun v(field: String, old: String) = values[field]?.trim()?.takeIf { it.isNotEmpty() } ?: old
            when (id) {
                "screenscraper" ->
                    scraping.update {
                        it.copy(
                            ssDevId = v("ssDevId", it.ssDevId),
                            ssDevPassword = v("ssDevPassword", it.ssDevPassword),
                            ssUser = v("ssUser", it.ssUser),
                            ssPassword = v("ssPassword", it.ssPassword),
                        )
                    }
                "steamgriddb" -> scraping.update { it.copy(sgdbKey = v("sgdbKey", it.sgdbKey)) }
                "igdb" -> scraping.update { it.copy(igdbId = v("igdbId", it.igdbId), igdbSecret = v("igdbSecret", it.igdbSecret)) }
                "iidb" -> scraping.update { it.copy(iidbKey = v("iidbKey", it.iidbKey)) }
                "retroachievements" -> ra.setAccount(v("raUser", ra.account.value.user), v("raKey", ra.account.value.key))
            }
            testedMutable.update { it - id }
        }

        /** Tests one service's saved keys; [onResult] gets whether they work. */
        fun testAccount(id: String, onResult: (Boolean) -> Unit) {
            val finish = { ok: Boolean ->
                if (ok) testedMutable.update { it + id } else testedMutable.update { it - id }
                onResult(ok)
            }
            if (id == "retroachievements") ra.testOk(finish) else scraping.testService(id, finish)
        }

        // ---- The last page ----

        private val workMutable = MutableStateFlow(SetupWork())
        val work: StateFlow<SetupWork> = workMutable.asStateFlow()

        private var workJob: kotlinx.coroutines.Job? = null

        /** Starts the library scan and the art and details fetch the owner switched on; [work] follows their progress. */
        fun startWork(scan: Boolean, fetch: Boolean, runScan: () -> Unit) {
            workMutable.value = SetupWork(scanning = scan, scanned = !scan, fetching = fetch)
            if (scan) {
                runScan()
            } else if (fetch) {
                scraping.start()
            }
            workJob?.cancel()
            workJob =
                scope.launch {
                    launch {
                        library.scanning.collect { running ->
                            val busy = scan && running
                            workMutable.update { it.copy(scanning = busy, scanned = !busy) }
                        }
                    }
                    launch {
                        scraping.queue.collect { q ->
                            val busy = fetch && (q.running || q.done < q.total)
                            workMutable.update { it.copy(fetching = busy, fetchDone = q.done, fetchTotal = q.total) }
                        }
                    }
                }
        }

        private companion object {
            const val SHIZUKU_ID = "shizuku"
            const val SHIZUKU_URL =
                "https://github.com/RikkaApps/Shizuku/releases/download/v13.6.0/shizuku-v13.6.0.r1086.2650830c-release.apk"
        }
    }
