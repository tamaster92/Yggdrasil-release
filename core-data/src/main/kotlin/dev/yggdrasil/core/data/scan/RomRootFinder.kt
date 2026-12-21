package dev.yggdrasil.core.data.scan

import java.io.File

/** A folder that looks like a ROM root: its subfolders are named after systems and hold games. */
data class RomRootCandidate(val path: String, val systems: Int, val games: Int, val unmatchedFolders: Int)

/** Looks through storage volumes for ROM roots, so the owner picks from a list instead of typing a path. */
class RomRootFinder(private val scanner: RomScanner) {
    fun find(volumes: List<File>): List<RomRootCandidate> =
        volumes
            .flatMap { candidateDirs(it) }
            .mapNotNull { dir -> candidate(dir) }
            .sortedByDescending { it.games }

    private fun candidate(dir: File): RomRootCandidate? {
        val report = scanner.scan(dir)
        val systems = report.games.map { it.systemId }.toSet().size
        val plausible = SD_ROOT_NAMES.contains(dir.name.lowercase()) || systems >= MIN_SYSTEMS_ANYWHERE
        return if (report.games.isNotEmpty() && plausible) {
            RomRootCandidate(dir.path, systems, report.games.size, report.unmatchedFolders.size)
        } else {
            null
        }
    }

    /** Folders one level below the volume, and below containers such as Emulation, where ROM roots usually sit. */
    private fun candidateDirs(volume: File): List<File> {
        val top = subdirs(volume).filter { it.name.lowercase() !in SKIP }
        return top + top.filter { it.name.lowercase() in CONTAINERS }.flatMap { subdirs(it) }
    }

    private fun subdirs(dir: File): List<File> =
        dir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }.orEmpty().sortedBy {
            it.name.lowercase()
        }

    private companion object {
        const val MIN_SYSTEMS_ANYWHERE = 2
        val SD_ROOT_NAMES = setOf("roms", "rom", "games")
        val CONTAINERS = setOf("emulation", "retro", "retrogames", "games")
        val SKIP =
            setOf(
                "android", "dcim", "download", "downloads", "pictures", "music", "movies", "documents",
                "alarms", "notifications", "podcasts", "ringtones", "audiobooks", "recordings",
            )
    }
}
