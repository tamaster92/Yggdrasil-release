package dev.yggdrasil.app

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.featurehome.QuickLevels
import dev.yggdrasil.featurehome.QuickRadios
import dev.yggdrasil.featureoverlay.DeviceState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Brightness, volume, battery and fan readings for the overlay's Device and Performance tabs.
 *
 * What each control really does on the Thor (checked over adb, see docs/HARDWARE.md):
 * - Top screen brightness is the system brightness setting, which needs the Write settings permission.
 * - The bottom screen has its own backlight that no setting reaches, so its brightness is set on Yggdrasil's own window while
 *   that window shows the bottom screen (the overlay and Home). Android keeps the last level after that window goes away, and
 *   nothing here can ask for "the system level" again, so the level stays until something else changes it.
 * - Volume is the media stream.
 */
@Singleton
@Suppress("TooManyFunctions")
class DeviceControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val shizuku: ShizukuControl,
        private val tracker: PlayTracker,
    ) {
        private var fpsText = NOT_AVAILABLE
        private val prefs = context.getSharedPreferences("device", Context.MODE_PRIVATE)
        private val overrideMutable = MutableStateFlow(prefs.getFloat(BOTTOM, NONE).takeIf { it >= 0f })

        /** The brightness Yggdrasil's own window asks for on the bottom screen, 0 to 1, or null to follow the system. */
        val bottomOverride: StateFlow<Float?> = overrideMutable.asStateFlow()

        private val audio get() = context.getSystemService(AudioManager::class.java)

        /**
         * Reads everything. Blocks on the fan and frame rate readings when they need Shizuku, so call it off the main thread.
         * The frame rate is measured only when [refreshFrameRate] is set, because the game is paused while the overlay is open.
         */
        fun read(refreshFrameRate: Boolean = false): DeviceState {
            if (refreshFrameRate) fpsText = frameRate()
            val canWrite = Settings.System.canWrite(context)
            val level = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, MAX_SETTING / 2)
            val top = Math.round(level * FULL / MAX_SETTING.toFloat())
            val chosen = overrideMutable.value
            return DeviceState(
                topPercent = top,
                topBlocked = if (canWrite) null else "Needs the Change system settings permission",
                // Android does not tell an app what the bottom backlight is at, so until it is changed here it shows the system level.
                bottomPercent = chosen?.let { (it * FULL).toInt() } ?: top,
                bottomSet = chosen != null,
                volumePercent = volume(),
                battery = battery(),
                fan = fan(),
                frameRate = fpsText,
                cpuTemp = temperature("cpu"),
                gpuTemp = temperature("gpu"),
            )
        }

        /** The three levels the quick settings popup shows. Cheap, unlike [read], so safe on the main thread. */
        fun levels(): QuickLevels {
            val level = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, MAX_SETTING / 2)
            val top = Math.round(level * FULL / MAX_SETTING.toFloat())
            val chosen = overrideMutable.value
            return QuickLevels(top, chosen?.let { (it * FULL).toInt() } ?: top, volume(), !Settings.System.canWrite(context))
        }

        /**
         * Whether Wi-Fi and Bluetooth are on, read from the global settings (no permission needed). Android 13 does not let an app
         * switch either, so [setWifi] and [setBluetooth] go through Shizuku and [QuickRadios.canSwitch] says whether that is ready.
         */
        fun radios(): QuickRadios =
            QuickRadios(
                wifi = Settings.Global.getInt(context.contentResolver, "wifi_on", 0) != 0,
                bluetooth = Settings.Global.getInt(context.contentResolver, "bluetooth_on", 0) != 0,
                canSwitch = shizuku.status.value == ShizukuStatus.Ready,
            )

        /** Opens Android's recent apps as the shell user (key 187, App switch), on the top screen. Blocks; false without Shizuku. */
        fun openRecents(): Boolean = shizuku.process("input", "keyevent", "187")?.waitFor() == 0

        /**
         * Removes the stock launcher's second-screen home task from under ours, so that closing Yggdrasil leaves nothing for Android to
         * show but its Home app. When one of ours shares that stack it goes too, so Home is started again in the same command.
         * Blocks; returns whether anything was removed. False without Shizuku.
         */
        fun dropStockHome(ownPackage: String, homeComponent: String): Boolean {
            val list = shizuku.process("am", "stack", "list")?.inputStream?.bufferedReader()?.readText() ?: return false
            val plans = StockHome.plans(list, ownPackage)
            if (plans.isEmpty()) return false
            val script =
                plans.joinToString("; ") { p ->
                    "am stack remove ${p.root}" + if (p.ownTask) "; am start --display ${p.displayId} -n $homeComponent" else ""
                }
            return shizuku.process("sh", "-c", script)?.waitFor() == 0
        }

        /** Switches Wi-Fi as the shell user (`svc wifi`). Blocks, so call it off the main thread. False when Shizuku is not ready. */
        fun setWifi(on: Boolean): Boolean = shizuku.process("svc", "wifi", if (on) "enable" else "disable")?.waitFor() == 0

        /** Switches Bluetooth as the shell user (`svc bluetooth`). Blocks, so call it off the main thread. */
        fun setBluetooth(on: Boolean): Boolean = shizuku.process("svc", "bluetooth", if (on) "enable" else "disable")?.waitFor() == 0

        /** Sets the top screen's brightness through the system setting. Returns false when the permission is missing. */
        fun setTop(percent: Int): Boolean {
            if (!Settings.System.canWrite(context)) return false
            val level = Math.round(percent.coerceIn(MIN_PERCENT, FULL) * MAX_SETTING / FULL.toFloat()).coerceAtLeast(1)
            val resolver = context.contentResolver
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            return Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, level)
        }

        /** Sets the bottom screen's brightness; the activity showing that screen applies it to its window. */
        fun setBottom(percent: Int) {
            val value = percent.coerceIn(MIN_PERCENT, FULL) / FULL.toFloat() // kept as a plain fraction, see FULL
            prefs.edit().putFloat(BOTTOM, value).apply()
            overrideMutable.value = value
        }

        fun setVolume(percent: Int) {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (percent.coerceIn(0, FULL) * max + FULL / 2) / FULL, 0)
        }

        /** The Android screen where the person can allow changing system settings for Yggdrasil. */
        fun writeSettingsIntent(): Intent =
            Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Opens Android's own Settings app (Settings > Performance > Open device settings). */
        fun openDeviceSettings() {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        private fun volume(): Int {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            return audio.getStreamVolume(AudioManager.STREAM_MUSIC) * FULL / max
        }

        /** The battery level in percent. */
        fun batteryPercent(): Int {
            val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 0
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, FULL).coerceAtLeast(1)
            return intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * FULL / scale
        }

        private fun battery(): String {
            val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return "Unknown"
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, FULL).coerceAtLeast(1)
            val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / TENTHS
            val charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            return "${level * FULL / scale}% · ${"%.1f".format(temp)} °C" + if (charging) " · charging" else ""
        }

        /** The hottest thermal zone whose name starts with [prefix], in degrees, or a plain "Not readable". */
        private fun temperature(prefix: String): String {
            val zones = java.io.File(THERMAL).listFiles { f -> f.name.startsWith("thermal_zone") }.orEmpty()
            val hottest =
                zones.filter { runCatching { java.io.File(it, "type").readText().trim().startsWith(prefix) }.getOrDefault(false) }
                    .mapNotNull { runCatching { java.io.File(it, "temp").readText().trim().toInt() }.getOrNull() }
                    .maxOrNull()
            return hottest?.let { "%.1f °C".format(it / MILLI) } ?: NOT_READABLE
        }

        /**
         * Frames per second the game has been presenting, from the last second of frames SurfaceFlinger still remembers for the
         * game's surface. The overlay pauses the game, so this is the rate it ran at just before.
         */
        @Suppress("ReturnCount")
        private fun frameRate(): String {
            val pkg = tracker.activePackage ?: return NOT_AVAILABLE
            val layers =
                shizuku.process("dumpsys", "SurfaceFlinger", "--list")?.inputStream?.bufferedReader()?.readLines()
                    ?: return NOT_AVAILABLE
            // Most emulators draw into a SurfaceView; RetroArch draws into the activity's own layer. Containers have no frames.
            val own = layers.filter { it.contains(pkg) && !it.startsWith("ActivityRecord") && !Regex("^[0-9a-f]{6,} ").containsMatchIn(it) }
            val candidates =
                own.filterNot { it.startsWith("Bounds for") || it.startsWith("Background for") }
                    .sortedByDescending {
                        if (it.contains("BLAST")) {
                            2
                        } else if (it.startsWith("SurfaceView")) {
                            1
                        } else {
                            0
                        }
                    }
            for (layer in candidates.take(MAX_LAYERS)) {
                val rows = shizuku.process("dumpsys", "SurfaceFlinger", "--latency", layer)?.inputStream?.bufferedReader()?.readLines()
                val presented =
                    rows.orEmpty().drop(1).mapNotNull { it.trim().split(Regex("\\s+")).getOrNull(1)?.toLongOrNull() }
                        .filter { it in 1 until Long.MAX_VALUE }
                if (presented.size > 1) {
                    val last = presented.max()
                    val frames = presented.count { it > last - NANOS_PER_SECOND }
                    return "$frames fps"
                }
            }
            return NOT_AVAILABLE
        }

        private fun fan(): String {
            val rpm =
                runCatching { java.io.File(FAN_SPEED).readText().trim().toInt() }.getOrNull()
                    ?: shizuku.process("cat", FAN_SPEED)?.inputStream?.bufferedReader()?.readText()?.trim()?.toIntOrNull()
            return rpm?.let { "$it rpm" } ?: NOT_READABLE
        }

        private companion object {
            const val BOTTOM = "bottom_brightness"
            const val NONE = -1f
            const val FULL = 100
            const val MAX_SETTING = 255
            const val MIN_PERCENT = 5
            const val TENTHS = 10f
            const val THERMAL = "/sys/class/thermal"
            const val MILLI = 1000f
            const val MAX_LAYERS = 3
            const val NANOS_PER_SECOND = 1_000_000_000L
            const val NOT_AVAILABLE = "Not available"
            const val NOT_READABLE = "Not readable"
            const val FAN_SPEED = "/sys/class/gpio5_pwm2/speed"
        }
    }
