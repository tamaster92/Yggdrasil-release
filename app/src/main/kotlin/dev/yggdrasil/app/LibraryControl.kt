package dev.yggdrasil.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.RealLibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Which library the screens read, the all-files permission it needs, and the scan that fills it. */
@Singleton
class LibraryControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val real: RealLibraryRepository,
        private val scope: CoroutineScope,
    ) {
        private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
        private val fakeMutable = MutableStateFlow(startsFake(prefs))
        val useFake: StateFlow<Boolean> = fakeMutable.asStateFlow()

        private val grantedMutable = MutableStateFlow(hasAllFiles())
        val allFilesGranted: StateFlow<Boolean> = grantedMutable.asStateFlow()

        private val unmatchedMutable = MutableStateFlow<List<String>>(emptyList())
        val unmatchedFolders: StateFlow<List<String>> = unmatchedMutable.asStateFlow()

        private val scanningMutable = MutableStateFlow(false)
        val scanning: StateFlow<Boolean> = scanningMutable.asStateFlow()

        fun setUseFake(on: Boolean) {
            prefs.edit().putBoolean(FAKE_KEY, on).apply()
            fakeMutable.value = on
        }

        /** Call when the app returns to the front: the user may have just granted access in Settings. */
        fun refreshPermission() {
            grantedMutable.value = hasAllFiles()
        }

        fun requestAllFiles(): Intent =
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** The folders the owner included in setup, or null if setup has not chosen yet. */
        fun chosenRoots(): Set<String>? = prefs.getStringSet("roots", null)

        fun setRoots(paths: Collection<String>) {
            prefs.edit().putStringSet("roots", paths.toSet()).apply()
        }

        /** What a scan reads: the chosen folders, or the default ROMs folder until setup has chosen. */
        fun roots(): List<File> = chosenRoots()?.map { File(it) } ?: listOf(romRoot())

        /** The ROM root: `ROMs` on shared storage, falling back to `Roms`. */
        fun romRoot(): File {
            val base = Environment.getExternalStorageDirectory()
            return listOf("ROMs", "Roms", "roms").map { File(base, it) }.firstOrNull { it.isDirectory } ?: File(base, "ROMs")
        }

        /** Scans in the background and reports a one-line summary. */
        fun scan(systemId: String? = null, onDone: (String) -> Unit) {
            if (scanningMutable.value) return onDone("A scan is already running")
            if (!hasAllFiles()) return onDone("Allow access to all files first")
            scanningMutable.value = true
            scope.launch(Dispatchers.IO) {
                val message =
                    runCatching {
                        val report = real.scan(roots(), onlySystem = systemId)
                        if (systemId != null) return@runCatching "Found ${report.games.size} games here"
                        unmatchedMutable.value = report.unmatchedFolders
                        val systems = report.games.map { it.systemId }.toSet().size
                        "Found ${report.games.size} games in $systems systems" +
                            if (report.unmatchedFolders.isNotEmpty()) " (${report.unmatchedFolders.size} folders not matched)" else ""
                    }.getOrElse { "Scan failed (${it.message}). Check the game folders and try again" }
                scanningMutable.value = false
                onDone(message)
            }
        }

        private fun hasAllFiles() = Environment.isExternalStorageManager()

        companion object {
            private const val FAKE_KEY = "useFake"

            /**
             * Whether the screens start on the made-up library. A fresh install reads the real one; only the debug menu's switch
             * turns the made-up one on, and a choice already saved on a device is kept.
             */
            fun startsFake(prefs: android.content.SharedPreferences): Boolean = prefs.getBoolean(FAKE_KEY, false)
        }
    }
