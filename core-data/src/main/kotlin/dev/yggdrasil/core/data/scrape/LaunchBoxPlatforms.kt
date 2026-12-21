package dev.yggdrasil.core.data.scrape

/** The LaunchBox platform name for each Yggdrasil platform, so a search can be limited to the right one and the import can skip others. */
object LaunchBoxPlatforms {
    private val names =
        mapOf(
            "3ds" to "Nintendo 3DS",
            "android" to "Android",
            "atari2600" to "Atari 2600",
            "dreamcast" to "Sega Dreamcast",
            "gamecube" to "Nintendo GameCube",
            "gb" to "Nintendo Game Boy",
            "gba" to "Nintendo Game Boy Advance",
            "gbc" to "Nintendo Game Boy Color",
            "genesis" to "Sega Genesis",
            "mastersystem" to "Sega Master System",
            "n64" to "Nintendo 64",
            "nds" to "Nintendo DS",
            "nes" to "Nintendo Entertainment System",
            "pc" to "Windows",
            "ps1" to "Sony Playstation",
            "ps2" to "Sony Playstation 2",
            "ps3" to "Sony Playstation 3",
            "psp" to "Sony PSP",
            "saturn" to "Sega Saturn",
            "segacd" to "Sega CD",
            "snes" to "Super Nintendo Entertainment System",
            "switch" to "Nintendo Switch",
            "switch2" to "Nintendo Switch 2",
            "vita" to "Sony Playstation Vita",
            "wii" to "Nintendo Wii",
            "wiiu" to "Nintendo Wii U",
            "x360" to "Microsoft Xbox 360",
            "xbox" to "Microsoft Xbox",
        )

    private val wanted = names.values.toSet()

    /** LaunchBox's name for a Yggdrasil platform id, or null when none is known. */
    fun of(systemId: String?): String? = systemId?.let { names[it] }

    /** True for the platforms worth keeping from the download. */
    fun isWanted(platform: String) = platform in wanted
}
