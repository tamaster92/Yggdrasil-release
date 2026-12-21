package dev.yggdrasil.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.emulator.ReleaseSource
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.SetupInstall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads emulators from the official address in their profile and hands them to Android's installer, one at a time.
 * Android shows its own confirm screen for each install; this class only starts it on the right display.
 */
@Singleton
@Suppress("TooManyFunctions")
class EmulatorInstaller
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val scope: CoroutineScope,
        private val lookup: ReleaseLookup,
        private val records: InstallRecords,
    ) {
        /** One app to install: [url] is the pinned file, used when [source] cannot be reached or names no newer file. */
        data class Item(val id: String, val name: String, val url: String?, val source: ReleaseSource?)

        private val jobsMutable = MutableStateFlow<List<SetupInstall>>(emptyList())
        val jobs: StateFlow<List<SetupInstall>> = jobsMutable.asStateFlow()

        private val runningMutable = MutableStateFlow(false)
        val running: StateFlow<Boolean> = runningMutable.asStateFlow()

        private var confirmDisplay = 0
        private val pending = mutableMapOf<String, kotlinx.coroutines.CompletableDeferred<Boolean>>()

        init {
            val filter = IntentFilter(ACTION_RESULT)
            context.registerReceiver(
                object : BroadcastReceiver() {
                    override fun onReceive(c: Context, intent: Intent) = onResult(intent)
                },
                filter,
                Context.RECEIVER_NOT_EXPORTED,
            )
        }

        /** Forgets the last run's rows, so a second pass through the wizard starts clean. Does nothing while installs are running. */
        fun clear() {
            if (!runningMutable.value) jobsMutable.value = emptyList()
        }

        fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

        fun allowInstallsIntent(): Intent =
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Downloads and installs the newest version of [profiles] in order. [displayId] is where the confirm screen should appear. */
        fun start(profiles: List<EmulatorProfile>, displayId: Int) =
            startAll(profiles.map { Item(it.id, it.name, it.sourceUrl, it.release) }, displayId)

        /** Downloads and installs one app under [id], for something that has no emulator profile (Shizuku, the tools). */
        fun startUrl(id: String, name: String, url: String, displayId: Int, source: ReleaseSource? = null) =
            startAll(listOf(Item(id, name, url, source)), displayId)

        /** Downloads and installs [items] in order, each from its newest release when its source answers, else from its pinned file. */
        fun startAll(items: List<Item>, displayId: Int) {
            if (runningMutable.value || items.isEmpty()) return
            confirmDisplay = displayId
            runningMutable.value = true
            jobsMutable.value = items.map { SetupInstall(it.id, it.name, InstallStage.Waiting, 0f, "Waiting") }
            scope.launch(Dispatchers.IO) {
                items.forEach { runOne(it) }
                runningMutable.value = false
            }
        }

        private suspend fun runOne(item: Item) {
            val id = item.id
            set(id, InstallStage.Downloading, 0f, "Looking for the newest version")
            val latest = item.source?.let { (lookup.latest(it) as? LookupAnswer.Found)?.release }?.takeIf { it.url != null }
            val url = latest?.url ?: item.url ?: return fail(id, "No download address")
            set(id, InstallStage.Downloading, 0f, "Downloading")
            val file = File(File(context.cacheDir, "installs").apply { mkdirs() }, "$id.apk")
            val error = download(url, file) { set(id, InstallStage.Downloading, it, "Downloading ${(it * PERCENT).toInt()}%") }
            if (error != null) return fail(id, error)
            set(id, InstallStage.Installing, 1f, "Confirm the install on screen")
            val installed = install(id, file)
            file.delete()
            if (installed) {
                if (latest != null) records.put(id, latest.tag, latest.publishedMs) else records.clear(id)
                set(id, InstallStage.Done, 1f, "Installed")
            } else {
                fail(id, jobs.value.first { it.id == id }.detail)
            }
        }

        /** Returns null on success, or a short reason. Streams to [dest] and checks the size the server promised. */
        private fun download(url: String, dest: File, onProgress: (Float) -> Unit): String? =
            try {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                if (connection.responseCode !in OK_RANGE) {
                    "The download server answered ${connection.responseCode}. Try again later"
                } else {
                    val total = connection.contentLengthLong
                    val done = copy(connection, dest, total, onProgress)
                    if (total > 0 && done != total) "Download incomplete. Try again" else null
                }
            } catch (e: IOException) {
                "Download failed (${e.message}). Check the Wi-Fi and try again"
            }

        private fun copy(connection: HttpURLConnection, dest: File, total: Long, onProgress: (Float) -> Unit): Long =
            connection.inputStream.use { input -> dest.outputStream().use { out -> pump(input, out, total, onProgress) } }

        private fun pump(input: java.io.InputStream, out: java.io.OutputStream, total: Long, onProgress: (Float) -> Unit): Long {
            val buffer = ByteArray(BUFFER)
            var done = 0L
            var lastPercent = -1
            var n = input.read(buffer)
            while (n >= 0) {
                out.write(buffer, 0, n)
                done += n
                val percent = if (total > 0) (done * PERCENT / total).toInt() else 0
                if (percent != lastPercent) onProgress(percent / PERCENT)
                lastPercent = percent
                n = input.read(buffer)
            }
            return done
        }

        /** Writes the APK into an install session and waits for Android's verdict. */
        private suspend fun install(id: String, apk: File): Boolean {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            val session = installer.openSession(installer.createSession(params))
            val result = kotlinx.coroutines.CompletableDeferred<Boolean>()
            pending[id] = result
            session.use { s ->
                s.openWrite(id, 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    s.fsync(out)
                }
                val intent = Intent(ACTION_RESULT).setPackage(context.packageName).putExtra(EXTRA_ID, id)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                s.commit(PendingIntent.getBroadcast(context, id.hashCode(), intent, flags).intentSender)
            }
            return result.await().also { pending.remove(id) }
        }

        private fun onResult(intent: Intent) {
            val id = intent.getStringExtra(EXTRA_ID) ?: return
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> showConfirm(intent)
                PackageInstaller.STATUS_SUCCESS -> pending[id]?.complete(true)
                else -> {
                    set(id, InstallStage.Failed, 0f, message.ifEmpty { "Install was cancelled" })
                    pending[id]?.complete(false)
                }
            }
        }

        @Suppress("DEPRECATION")
        private fun showConfirm(result: Intent) {
            val confirm = result.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            val options = android.app.ActivityOptions.makeBasic().setLaunchDisplayId(confirmDisplay)
            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options.toBundle())
        }

        private fun fail(id: String, reason: String) = set(id, InstallStage.Failed, 0f, reason)

        private fun set(id: String, stage: InstallStage, progress: Float, detail: String) {
            jobsMutable.update {
                    list ->
                list.map { if (it.id == id) it.copy(stage = stage, progress = progress, detail = detail) else it }
            }
        }

        private companion object {
            const val ACTION_RESULT = "dev.yggdrasil.INSTALL_RESULT"
            const val EXTRA_ID = "emulator"
            const val TIMEOUT_MS = 30_000
            const val BUFFER = 64 * 1024
            const val PERCENT = 100f
            val OK_RANGE = 200..299
        }
    }
