package dev.yggdrasil.core.model

/** One key or motion event seen by a probe screen. */
data class KeyLogEntry(
    val timeMillis: Long,
    val displayId: Int,
    val action: String,
    val keyCode: Int,
    val keyName: String,
    val scanCode: Int,
    val source: String,
    val deviceName: String,
)

/** Fixed-size log, newest first. */
object KeyLog {
    const val MAX_ENTRIES = 200

    fun append(log: List<KeyLogEntry>, entry: KeyLogEntry): List<KeyLogEntry> = (listOf(entry) + log).take(MAX_ENTRIES)

    /** Distinct keys seen so far, for the HARDWARE.md table. */
    fun distinctKeys(log: List<KeyLogEntry>): List<KeyLogEntry> = log.reversed().distinctBy { it.keyCode to it.deviceName }
}
