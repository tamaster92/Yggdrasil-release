package dev.yggdrasil.app

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.scan.SystemDef
import dev.yggdrasil.core.data.transfer.TransferEvent
import dev.yggdrasil.core.data.transfer.TransferServer
import dev.yggdrasil.core.model.TransferFile
import dev.yggdrasil.core.model.TransferState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/** Runs the upload server while the Transfer screen is open and rescans the library once new games have arrived. */
@Singleton
class TransferControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val defs: List<SystemDef>,
        private val library: LibraryControl,
        private val realContent: RealContent,
        private val scraping: ScrapingControl,
        private val scope: CoroutineScope,
    ) {
        private val mutable = MutableStateFlow(TransferState())
        val state: StateFlow<TransferState> = mutable.asStateFlow()
        private var server: TransferServer? = null
        private var rescan: Job? = null
        private var added = 0

        /** Whether the foreground service was asked to start and has not been asked to stop yet. */
        private var serviceStarted = false

        fun start() {
            if (server != null) return
            library.refreshPermission()
            val ip = wifiAddress()
            val problem =
                when {
                    !library.allFilesGranted.value -> "Allow access to all files first (Setup, Permissions)."
                    ip == null -> "Connect the Thor to Wi-Fi first."
                    else -> null
                }
            if (problem != null) {
                mutable.value = TransferState(message = problem)
                return
            }
            val pin = "%04d".format(SecureRandom().nextInt(PIN_RANGE))
            val next = TransferServer(defs, { library.roots() }, pin, ::onEvent)
            val port = next.start()
            server = next
            added = 0
            mutable.value = TransferState(running = true, url = "http://$ip:$port", pin = pin)
            ContextCompat.startForegroundService(context, Intent(context, TransferService::class.java))
            serviceStarted = true
        }

        fun stop() {
            server?.stop()
            server = null
            if (serviceStarted) {
                serviceStarted = false
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, TransferService::class.java).setAction(TransferService.ACTION_STOP),
                )
            }
            mutable.update { it.copy(running = false) }
            if (added > 0) rescanNow()
        }

        private fun onEvent(event: TransferEvent) {
            mutable.update { s ->
                when (event) {
                    is TransferEvent.Started ->
                        s.copy(files = listOf(TransferFile(event.id, event.name, event.systemName, 0, event.total, "uploading")) + s.files)
                    is TransferEvent.Progress ->
                        s.copy(
                            files = s.files.map { if (it.id == event.id) it.copy(received = event.received) else it },
                        )
                    is TransferEvent.Done ->
                        s.copy(files = s.files.map { if (it.id == event.id) it.copy(received = it.total, status = "done") else it })
                    is TransferEvent.Failed ->
                        s.copy(files = s.files.map { if (it.id == event.id) it.copy(status = "failed", note = event.reason) else it })
                }
            }
            if (event is TransferEvent.Done) {
                added++
                scheduleRescan()
            }
        }

        /** Waits for the sending to go quiet, then scans once for everything that arrived. */
        private fun scheduleRescan() {
            rescan?.cancel()
            rescan =
                scope.launch {
                    delay(QUIET_MS)
                    while (mutable.value.files.any { it.status == "uploading" }) delay(QUIET_MS)
                    rescanNow()
                }
        }

        private fun rescanNow() {
            rescan?.cancel()
            val count = added
            added = 0
            library.scan {
                realContent.refresh()
                scraping.startIfReady()
                mutable.update { s -> s.copy(message = "$count new in the library. $it") }
            }
        }

        private fun wifiAddress(): String? {
            val all = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { it.isUp && !it.isLoopback }
            val wifi = all.firstOrNull { it.name.startsWith("wlan") } ?: all.firstOrNull()
            return wifi?.inetAddresses?.toList()?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }

        private companion object {
            const val PIN_RANGE = 10_000
            const val QUIET_MS = 3_000L
        }
    }
