package dev.yggdrasil.app

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.LibraryRepository
import dev.yggdrasil.core.data.emulator.DataMode
import dev.yggdrasil.core.data.emulator.DocumentUris
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.emulator.LaunchSpec
import dev.yggdrasil.core.data.scan.SystemDef
import dev.yggdrasil.core.model.Game
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Launch error key for an Android game whose app was uninstalled; the game is dropped and no error page is shown. */
const val APP_GONE = "appgone"

/** What happened when a launch was attempted. [errorKey] matches `LaunchError.key` in feature-launch. */
sealed interface LaunchResult {
    data class Started(val emulator: String) : LaunchResult

    data class Failed(val errorKey: String, val emulator: String, val detail: String = "") : LaunchResult
}

/** Starts the emulator for a game from its profile, and times the session until Home gets the controller back. */
@Singleton
@Suppress("TooManyFunctions", "LongParameterList")
class EmulatorLauncher
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val bundled: List<EmulatorProfile>,
        private val custom: CustomEmulatorControl,
        private val defs: List<SystemDef>,
        private val tracker: PlayTracker,
        private val scope: CoroutineScope,
        val shizuku: ShizukuControl,
        private val library: LibraryRepository,
    ) {
        private val choices = context.getSharedPreferences("emulator_choice", Context.MODE_PRIVATE)

        /** The bundled emulators and the ones the owner added. */
        private val profiles: List<EmulatorProfile> get() = (bundled + custom.profiles.value).map(custom::named)

        /** The emulator for a system: the owner's choice if they made one, else the system file's default, else the first that fits. */
        fun profileFor(systemId: String, extension: String? = null): EmulatorProfile? {
            val fits = profiles.filter { it.supports(systemId) && it.accepts(extension) }
            val preferred = choices.getString(systemId, null)
            val default = defs.firstOrNull { it.id == systemId }?.defaultEmulator
            // A choice that no longer exists (a custom emulator that was removed) falls back to the system's default.
            return fits.firstOrNull { it.id == preferred } ?: fits.firstOrNull { it.id == default } ?: fits.firstOrNull()
        }

        /** Every emulator profile that can run this system, for the picker. */
        fun profilesFor(systemId: String): List<EmulatorProfile> = profiles.filter { it.supports(systemId) }

        /** True when the emulator's app is installed (or cannot be told apart from not installed because of package visibility). */
        fun isInstalled(profile: EmulatorProfile): Boolean = installed(profile.packageName)

        /** Makes [profileId] the emulator for every system it runs; returns those systems' names. */
        fun makePrimary(profileId: String): List<String> {
            val profile = profiles.firstOrNull { it.id == profileId } ?: return emptyList()
            profile.systems.forEach { choose(it, profileId) }
            return profile.systems.map { id -> defs.firstOrNull { it.id == id }?.name ?: id }
        }

        /** Makes [profileId] the emulator for every game of [systemId]. */
        fun choose(systemId: String, profileId: String) {
            choices.edit().putString(systemId, profileId).apply()
        }

        /** True when this system's games use both screens, so nothing is left to show the in-game panel on. */
        fun usesBothScreens(systemId: String): Boolean = defs.firstOrNull { it.id == systemId }?.dualScreen == true

        fun emulatorName(systemId: String, extension: String? = null) = profileFor(systemId, extension)?.name ?: "an emulator"

        fun launch(game: Game): LaunchResult {
            pausedMutable.value = false
            game.androidPackage?.let { return launchApp(game, it) }
            val file = File(game.path)
            val profile = profileFor(game.systemId, file.extension)
            val spec = profile?.buildLaunch(game.systemId, game.path)
            return when {
                profile == null -> LaunchResult.Failed("notinstalled", "an emulator", "No profile for ${game.systemId}")
                !installed(profile.packageName) -> {
                    Log.w(TAG, "${profile.packageName} is not visible or not installed")
                    LaunchResult.Failed("notinstalled", profile.name)
                }
                game.path.isEmpty() || !file.exists() -> LaunchResult.Failed("file", profile.name)
                spec == null && (profile.usesTitleId || profile.readsGameId) ->
                    LaunchResult.Failed(
                        "file",
                        profile.name,
                        "No game id in the shortcut file",
                    )
                spec == null -> LaunchResult.Failed("notinstalled", profile.name, "No core for ${game.systemId}")
                else -> start(game, profile.name, spec, file)
            }
        }

        /** An Android game is an installed app: it opens the way a launcher opens it, on the top screen, and is timed like an emulator. */
        private fun launchApp(game: Game, packageName: String): LaunchResult {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent == null) {
                // Uninstalled since it was marked: drop it from the library now instead of leaving a game that cannot start.
                library.unmarkAndroidGame(packageName)
                return LaunchResult.Failed(APP_GONE, game.title)
            }
            return runCatching {
                context.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(TOP_DISPLAY).toBundle())
                tracker.start(game.id, packageName)
                Log.i(TAG, "Started ${game.id} in ${game.title}")
                LaunchResult.Started(game.title)
            }.getOrElse {
                Log.w(TAG, "Launch of $packageName failed", it)
                LaunchResult.Failed("failed", game.title, it.message.orEmpty())
            }
        }

        private fun start(
            game: Game,
            emulator: String,
            spec: LaunchSpec,
            file: File,
        ): LaunchResult {
            val intent = Intent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // A custom emulator names no activity: Android picks the one in its app that handles the game link.
            if (spec.activity.isBlank()) {
                intent.setPackage(
                    spec.packageName,
                )
            } else {
                intent.setComponent(ComponentName(spec.packageName, spec.activity))
            }
            spec.action?.let { intent.action = it }
            fillData(intent, game, spec, file)?.let { return LaunchResult.Failed("file", emulator, it) }
            spec.extras.forEach { (k, v) -> intent.putExtra(k, v) }
            return runCatching {
                // The emulator takes the top screen; Home stays on the bottom one.
                begin(intent, spec)
                tracker.start(game.id, spec.packageName)
                Log.i(TAG, "Started ${game.id} in $emulator")
                LaunchResult.Started(emulator)
            }.getOrElse {
                Log.w(TAG, "Launch of ${spec.packageName} failed", it)
                LaunchResult.Failed("failed", emulator, it.message.orEmpty())
            }
        }

        /** Puts the game on [intent] the way [spec] says; returns why that is not possible, or null when it worked. */
        private fun fillData(
            intent: Intent,
            game: Game,
            spec: LaunchSpec,
            file: File,
        ): String? {
            val shared = if (spec.data.sharesFile) shareUri(file) ?: return "Cannot share ${file.path} with the emulator" else null
            when (spec.data) {
                DataMode.File -> intent.data = Uri.fromFile(file)
                // The plain path as the link, unencoded, for emulators that read it as a path (Flycast).
                DataMode.Path -> intent.data = Uri.parse(file.path)
                DataMode.Content -> {
                    intent.data = shared
                    intent.clipData = ClipData.newRawUri("rom", shared)
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                DataMode.Tree -> {
                    val folders = defs.firstOrNull { it.id == game.systemId }?.folderAliases.orEmpty()
                    val link = DocumentUris.treeDocument(file.path, folders, DocumentUris::onDisk) ?: return "Not in a ROM folder"
                    intent.data = Uri.parse(link)
                }
                DataMode.Link -> intent.data = spec.link?.let { Uri.parse(it) }
                // The way Cocoon opens Yaba Sanshiro Pro: no data, only a clip with read access to the game, in a fresh task.
                DataMode.Clip -> {
                    intent.clipData = ClipData.newRawUri("rom", shared)
                    intent.addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_CLEAR_TASK,
                    )
                }
                DataMode.None -> Unit
            }
            return null
        }

        private val DataMode.sharesFile get() = this == DataMode.Content || this == DataMode.Clip

        /** A link the emulator may read for [file], through Yggdrasil's file provider, or null if the file cannot be shared. */
        private fun shareUri(file: File): Uri? =
            runCatching { FileProvider.getUriForFile(context, "${context.packageName}.roms", file) }.getOrNull()

        /** Starts [intent] on the top screen; an app with no screen for the game link gets its main screen with the link instead. */
        private fun begin(intent: Intent, spec: LaunchSpec) {
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(TOP_DISPLAY).toBundle()
            try {
                context.startActivity(intent, options)
            } catch (e: ActivityNotFoundException) {
                val main = context.packageManager.getLaunchIntentForPackage(spec.packageName)?.component
                if (spec.activity.isNotBlank() || main == null) throw e
                context.startActivity(Intent(intent).setPackage(null).setComponent(main), options)
            }
        }

        /** True while a game started from here is still running. */
        val playing: Boolean get() = tracker.activePackage != null

        fun sessionMinutes() = tracker.sessionMinutes()

        private val pausedMutable = MutableStateFlow(false)

        /** True while the overlay has the game paused under the showcase. */
        val paused: Boolean get() = pausedMutable.value

        private val resumeMutable = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)

        /** Fires when the overlay closes: the showcase answers by sending itself to the back, which uncovers the game. */
        val resumeRequests: SharedFlow<Boolean> = resumeMutable.asSharedFlow()

        /**
         * Pauses the game by putting the showcase over it on the top screen: an emulator that is covered stops running, and
         * the showcase shows the Paused title. [resumeGame] undoes it.
         */
        fun pauseGame() {
            if (!playing) return
            pausedMutable.value = true
            val front =
                Intent(context, ShowcaseActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            context.startActivity(front, ActivityOptions.makeBasic().setLaunchDisplayId(TOP_DISPLAY).toBundle())
        }

        /**
         * Uncovers the game again. The emulation screens are not exported, so the showcase moves itself out of the way.
         * With [giveControls] off the controller stays on the bottom screen, which the companion screen wants.
         */
        fun resumeGame(giveControls: Boolean = true) {
            pausedMutable.value = false
            resumeMutable.tryEmit(giveControls)
        }

        /** Presses one keyboard key in the game on the top screen (the Shortcuts tab's Test button). */
        fun sendKeyboardKey(keyCode: Int) {
            scope.launch(Dispatchers.IO) { shizuku.sendKeyboardKey(TOP_DISPLAY, keyCode) }
        }

        /** Gives the controller back to the game's screen without changing what is shown. */
        fun focusGame() {
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(TOP_DISPLAY)
            context.startActivity(Intent(context, FocusActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options.toBundle())
        }

        /** Call when the showcase regains window focus: the emulator has closed, so the session is over. */
        fun endSession() {
            // The showcase covers a paused game on purpose, so getting focus then does not mean the game closed.
            if (!paused) tracker.end()
        }

        /** Call when the launcher comes up, so a game that is still running keeps being timed. */
        fun resume() = tracker.resume()

        /**
         * Closes the running emulator: puts the showcase back in front on the top screen so the emulator goes to the background,
         * then kills it there (Android only lets an app kill background processes of others).
         */
        fun quit() {
            val pkg = tracker.activePackage ?: return
            pausedMutable.value = false
            val front =
                Intent(
                    context,
                    ShowcaseActivity::class.java,
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            context.startActivity(front, ActivityOptions.makeBasic().setLaunchDisplayId(TOP_DISPLAY).toBundle())
            shizuku.requestPermission()
            scope.launch(Dispatchers.IO) {
                if (shizuku.forceStop(pkg)) {
                    // The showcase may already have been in front (a paused game), so no focus change will end the session.
                    tracker.end()
                    return@launch
                }
                // Without Shizuku Android ignores this request, but keep asking for a few seconds in case it is accepted.
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                repeat(QUIT_ATTEMPTS) {
                    delay(QUIT_DELAY_MS)
                    am.killBackgroundProcesses(pkg)
                }
                Log.i(TAG, "Asked Android to stop $pkg")
            }
        }

        private fun installed(pkg: String) =
            runCatching {
                context.packageManager.getPackageInfo(
                    pkg,
                    0,
                )
            }.map { true }.getOrElse { it !is PackageManager.NameNotFoundException }

        companion object {
            const val TAG = "ygg-launch"
            const val TOP_DISPLAY = 0
            const val QUIT_DELAY_MS = 1_000L
            const val QUIT_ATTEMPTS = 8
        }
    }
