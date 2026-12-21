package dev.yggdrasil.app.probe

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import dev.yggdrasil.core.model.ProbeSection
import java.io.File

/** Report-only: what can a non-system app read or set for brightness, volume, thermals and performance. Changes nothing. */
object ControlsProbe {
    private val interesting =
        Regex("perf|fan|thermal|game|turbo|boost|cpu|gpu|clock|speed|mode|bright|vibrat|stick|rgb|led", RegexOption.IGNORE_CASE)

    fun run(activity: Activity): ProbeSection {
        val lines = mutableListOf<String>()
        lines += brightness(activity)
        lines += volume(activity)
        lines += power(activity)
        lines += "Settings.System.canWrite = ${Settings.System.canWrite(activity)}"
        lines += "DND policy access = ${(activity.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .isNotificationPolicyAccessGranted}"
        lines += "Wi-Fi / Bluetooth toggles: not settable by third-party apps on API 29+ (open the system panel instead)"
        lines += settingsKeys(activity)
        lines += sysfs()
        return ProbeSection("Brightness, volume, performance", lines)
    }

    private fun brightness(activity: Activity): List<String> {
        val resolver = activity.contentResolver
        val value = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, -1)
        val mode = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, -1)
        return listOf(
            "System brightness (read) = $value of 255, auto mode = $mode",
            "Per-window brightness (WindowManager.LayoutParams.screenBrightness): no permission, applies to one activity's display",
        )
    }

    private fun volume(activity: Activity): List<String> {
        val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val setResult = runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, current, 0) }
        return listOf(
            "Music volume = $current of $max, ringer mode = ${audio.ringerMode}",
            "setStreamVolume (same value, no change) = " + (setResult.exceptionOrNull()?.let { "refused: $it" } ?: "accepted"),
        )
    }

    private fun power(activity: Activity): List<String> {
        val power = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
        return listOf(
            "Power save mode = ${power.isPowerSaveMode}",
            "Thermal status = ${power.currentThermalStatus} (0 none .. 6 shutdown)",
            "Thermal headroom (${HEADROOM_SECONDS}s) = ${power.getThermalHeadroom(HEADROOM_SECONDS)}",
            "Sustained performance mode supported = ${power.isSustainedPerformanceModeSupported}",
        )
    }

    /** Lists readable setting names that look performance, fan, LED or display related, in the three settings tables. */
    private fun settingsKeys(activity: Activity): List<String> {
        val tables =
            mapOf("system" to Settings.System.CONTENT_URI, "global" to Settings.Global.CONTENT_URI, "secure" to Settings.Secure.CONTENT_URI)
        return tables.map { (name, uri) -> "settings $name: " + names(activity, uri).ifEmpty { "no matching readable keys" } }
    }

    private fun names(activity: Activity, uri: Uri): String {
        val found = mutableListOf<String>()
        runCatching {
            activity.contentResolver.query(uri, arrayOf("name", "value"), null, null, null)?.use { cursor ->
                while (cursor.moveToNext() && found.size < MAX_KEYS) {
                    val key = cursor.getString(0).orEmpty()
                    if (interesting.containsMatchIn(key)) found += "$key=${cursor.getString(1)}"
                }
            }
        }
        return found.joinToString("; ")
    }

    private fun sysfs(): List<String> {
        val paths =
            listOf(
                "/sys/class/thermal/thermal_zone0/temp",
                "/sys/class/power_supply/battery/capacity",
                "/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor",
                "/sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq",
            )
        val cooling =
            File("/sys/class/thermal").listFiles { f -> f.name.startsWith("cooling_device") }.orEmpty()
                .map { "${it.name}: " + runCatching { File(it, "type").readText().trim() }.getOrDefault("unreadable") }
        return paths.map { "$it readable=${File(it).canRead()} writable=${File(it).canWrite()}" } +
            "cooling devices: ${cooling.joinToString().ifEmpty { "none visible" }}"
    }

    private const val MAX_KEYS = 40
    private const val HEADROOM_SECONDS = 10
}
