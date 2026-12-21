package dev.yggdrasil.app

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.scrape.LaunchBoxDb
import dev.yggdrasil.core.data.scrape.LaunchBoxPlatforms
import dev.yggdrasil.core.data.scrape.LaunchBoxSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Where the LaunchBox download stands. [percent] is 0 to 100 across the download and the import. */
data class LaunchBoxState(val phase: Phase, val percent: Int = 0, val games: Int = 0, val message: String = "") {
    enum class Phase { None, Downloading, Importing, Ready, Failed }
}

/**
 * The LaunchBox Games Database: one download (about 110 MB) of its metadata file, read into a small database on the device so games can be
 * found without the network. Only the platforms Yggdrasil knows are kept.
 */
@Singleton
class LaunchBoxControl
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val scope: CoroutineScope,
    ) {
        private val dir = File(context.filesDir, "launchbox")
        val db = LaunchBoxDb(File(dir, "launchbox.db"))
        val source = LaunchBoxSource(db)

        private val _state =
            MutableStateFlow(
                if (db.exists) {
                    LaunchBoxState(
                        LaunchBoxState.Phase.Ready,
                        100,
                        db.gameCount(),
                    )
                } else {
                    LaunchBoxState(LaunchBoxState.Phase.None)
                },
            )
        val state: StateFlow<LaunchBoxState> = _state.asStateFlow()
        private var job: Job? = null

        val working get() = _state.value.phase.let { it == LaunchBoxState.Phase.Downloading || it == LaunchBoxState.Phase.Importing }

        /** Downloads the file and builds the database in the background. Does nothing while one is already running. */
        fun download() {
            if (working) return
            job =
                scope.launch(Dispatchers.IO) {
                    val zip = File(dir, "Metadata.zip")
                    try {
                        dir.mkdirs()
                        _state.value = LaunchBoxState(LaunchBoxState.Phase.Downloading)
                        fetch(zip)
                        _state.value = LaunchBoxState(LaunchBoxState.Phase.Importing, HALF)
                        val games = import(zip)
                        _state.value = LaunchBoxState(LaunchBoxState.Phase.Ready, FULL, games)
                    } catch (e: IOException) {
                        _state.value = LaunchBoxState(LaunchBoxState.Phase.Failed, message = e.message ?: "download failed")
                    } catch (e: IllegalStateException) {
                        _state.value = LaunchBoxState(LaunchBoxState.Phase.Failed, message = e.message ?: "could not read the file")
                    } finally {
                        zip.delete()
                    }
                }
        }

        private fun fetch(zip: File) {
            val connection = URL(URL_ZIP).openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode != HTTP_OK) throw IOException("LaunchBox answered ${connection.responseCode}")
            val total = connection.contentLengthLong.coerceAtLeast(1)
            var done = 0L
            connection.inputStream.use { input ->
                zip.outputStream().use { out ->
                    val buffer = ByteArray(BUFFER)
                    var n = input.read(buffer)
                    while (n >= 0) {
                        out.write(buffer, 0, n)
                        done += n
                        _state.value = LaunchBoxState(LaunchBoxState.Phase.Downloading, (done * HALF / total).toInt())
                        n = input.read(buffer)
                    }
                }
            }
        }

        private fun import(zip: File): Int {
            val size = zip.length().coerceAtLeast(1)
            var read = 0L
            val counted =
                object : FilterInputStream(FileInputStream(zip)) {
                    override fun read(b: ByteArray, off: Int, len: Int): Int =
                        super.read(b, off, len).also {
                            if (it > 0) {
                                read += it
                                _state.value = LaunchBoxState(LaunchBoxState.Phase.Importing, HALF + (read * HALF / size).toInt())
                            }
                        }
                }
            ZipInputStream(counted as InputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null && entry.name != "Metadata.xml") entry = zis.nextEntry
                checkNotNull(entry) { "Metadata.xml is not in the download" }
                return db.build(zis.reader(Charsets.UTF_8), LaunchBoxPlatforms::isWanted)
            }
        }

        /** Deletes the downloaded database. */
        fun remove() {
            job?.cancel()
            db.delete()
            _state.value = LaunchBoxState(LaunchBoxState.Phase.None)
        }

        private companion object {
            const val URL_ZIP = "https://gamesdb.launchbox-app.com/Metadata.zip"
            const val TIMEOUT_MS = 30_000
            const val HTTP_OK = 200
            const val BUFFER = 1 shl 16
            const val HALF = 50
            const val FULL = 100
        }
    }
