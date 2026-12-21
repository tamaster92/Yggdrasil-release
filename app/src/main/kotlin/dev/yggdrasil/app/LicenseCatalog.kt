package dev.yggdrasil.app

/**
 * One line of Settings > About > Licences: what it is, the licence it is under, and the asset (in `assets/licenses`) holding the full
 * text. [covers] lists the Gradle group prefixes of the libraries the entry stands for, so a test can tell when a new dependency has no
 * entry yet.
 */
data class LicenseEntry(
    val id: String,
    val name: String,
    val group: String,
    val licence: String,
    val asset: String,
    val covers: List<String> = emptyList(),
)

/** Everything that ships inside Yggdrasil and needs a licence notice. Written by hand; `LicenseCatalogTest` checks it is complete. */
object LicenseCatalog {
    const val APP = "Yggdrasil"
    const val FONTS = "Fonts"
    const val LIBRARIES = "Libraries"

    private const val OFL = "SIL Open Font License 1.1"
    private const val APACHE = "Apache License 2.0"

    val entries: List<LicenseEntry> =
        listOf(
            LicenseEntry("yggdrasil", "Yggdrasil", APP, "GNU General Public License 3.0", "GPL-3.0.txt"),
            font("audiowide", "Audiowide", "Audiowide-OFL.txt"),
            font("bebas-neue", "Bebas Neue", "BebasNeue-OFL.txt"),
            font("bungee", "Bungee", "Bungee-OFL.txt"),
            font("inter", "Inter", "Inter-OFL.txt"),
            font("jetbrains-mono", "JetBrains Mono", "JetBrainsMono-OFL.txt"),
            font("orbitron", "Orbitron", "Orbitron-OFL.txt"),
            font("oswald", "Oswald", "Oswald-OFL.txt"),
            font("playfair-display", "Playfair Display", "PlayfairDisplay-OFL.txt"),
            font("press-start-2p", "Press Start 2P", "PressStart2P-OFL.txt"),
            font("silkscreen", "Silkscreen", "Silkscreen-OFL.txt"),
            font("source-serif-4", "Source Serif 4", "SourceSerif4-OFL.txt"),
            font("vt323", "VT323", "VT323-OFL.txt"),
            library("androidx", "AndroidX, Jetpack Compose, Room, WorkManager and Media3", listOf("androidx.")),
            library("kotlin", "Kotlin and kotlinx coroutines", listOf("org.jetbrains.kotlin", "org.jetbrains.kotlinx")),
            library("dagger", "Dagger and Hilt", listOf("com.google.dagger")),
            library("coil", "Coil", listOf("io.coil-kt")),
            library("zxing", "ZXing", listOf("com.google.zxing")),
            LicenseEntry("shizuku", "Shizuku API", LIBRARIES, "MIT License", "Shizuku-MIT.txt", listOf("dev.rikka.shizuku")),
        )

    val groups: List<String> = listOf(APP, FONTS, LIBRARIES)

    fun byId(id: String): LicenseEntry? = entries.firstOrNull { it.id == id }

    fun inGroup(group: String): List<LicenseEntry> = entries.filter { it.group == group }

    private fun font(id: String, name: String, asset: String) = LicenseEntry(id, name, FONTS, OFL, asset)

    private fun library(id: String, name: String, covers: List<String>) =
        LicenseEntry(
            id,
            name,
            LIBRARIES,
            APACHE,
            "Apache-2.0.txt",
            covers,
        )
}
