package dev.yggdrasil.app

import android.content.pm.PackageManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import javax.inject.Inject
import javax.inject.Singleton

/** What the launcher can do through Shizuku right now. */
enum class ShizukuStatus { NotRunning, NeedsPermission, Ready }

/**
 * Talks to the Shizuku app, which lets the launcher run shell-level commands. Used to force-stop an emulator on Quit,
 * because Android does not let a normal app close another app.
 */
@Singleton
class ShizukuControl
    @Inject
    constructor(
        @ApplicationContext private val context: android.content.Context,
    ) {
        private val _status = MutableStateFlow(compute())
        val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

        init {
            Shizuku.addBinderReceivedListener { refresh() }
            Shizuku.addBinderDeadListener { refresh() }
            Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
        }

        fun refresh() {
            _status.value = compute()
        }

        /** True when the Shizuku app is on the device, whether or not it is running. */
        fun installed(): Boolean = runCatching { context.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess

        /** The intent that opens the Shizuku app, or null when it is not installed. */
        fun launchIntent() = context.packageManager.getLaunchIntentForPackage(PACKAGE)

        /** Shows Shizuku's own permission prompt. Does nothing unless Shizuku is running. */
        fun requestPermission() {
            if (compute() == ShizukuStatus.NeedsPermission) Shizuku.requestPermission(REQUEST_CODE)
        }

        /** Runs `am force-stop` for [packageName] through Shizuku. Blocks, so call it off the main thread. */
        fun forceStop(packageName: String): Boolean {
            val code = process("am", "force-stop", packageName)?.waitFor()
            Log.i(TAG, "force-stop $packageName exited $code")
            return code == 0
        }

        /** Sends one gamepad button press to the window on [displayId] as the shell user. Blocks; false when Shizuku is not ready. */
        fun sendKey(
            displayId: Int,
            keyCode: Int,
        ): Boolean = process("input", "gamepad", "-d", "$displayId", "keyevent", "$keyCode")?.waitFor() == 0

        /** Presses one keyboard key (an Android key code) in the window on [displayId] as the shell user. Blocks; false if not ready. */
        fun sendKeyboardKey(
            displayId: Int,
            keyCode: Int,
        ): Boolean = process("input", "keyboard", "-d", "$displayId", "keyevent", "$keyCode")?.waitFor() == 0

        /** The package that has the input focus right now, read from `dumpsys window`. Blocks; null when Shizuku is not ready. */
        fun focusedPackage(): String? {
            val text = process("dumpsys", "window")?.inputStream?.bufferedReader()?.readText() ?: return null
            return FocusParser.topFocusedPackage(text)
        }

        /** Starts a command as the shell user through Shizuku, or returns null when Shizuku is not ready or the start fails. */
        @Suppress("TooGenericExceptionCaught")
        fun process(vararg args: String): Process? {
            if (compute() != ShizukuStatus.Ready) return null
            return try {
                val newProcess =
                    Shizuku::class.java.getDeclaredMethod(
                        "newProcess",
                        Array<String>::class.java,
                        Array<String>::class.java,
                        String::class.java,
                    )
                newProcess.isAccessible = true
                newProcess.invoke(null, arrayOf(*args), null, null) as Process
            } catch (e: Exception) {
                Log.w(TAG, "could not start ${args.firstOrNull()}", e)
                null
            }
        }

        private fun compute(): ShizukuStatus =
            when {
                !Shizuku.pingBinder() -> ShizukuStatus.NotRunning
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuStatus.Ready
                else -> ShizukuStatus.NeedsPermission
            }

        private companion object {
            const val REQUEST_CODE = 1
            const val TAG = "ygg-shizuku"
            const val PACKAGE = "moe.shizuku.privileged.api"
        }
    }
