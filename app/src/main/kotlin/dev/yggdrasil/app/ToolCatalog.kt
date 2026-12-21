package dev.yggdrasil.app

import dev.yggdrasil.core.data.emulator.ReleaseSource

/**
 * One optional app on the setup wizard's Tools step. [url] is its release file (null when it comes from the Play Store), [packages]
 * are the package names it is known by (empty when unknown: the package is read from what the install adds).
 */
data class ToolDef(
    val id: String,
    val name: String,
    val group: String,
    val detail: String,
    val url: String?,
    val sizeMb: Int,
    val packages: List<String> = emptyList(),
    /** A regular expression for the release file's name, to pick it from a newer release. Defaults to any APK. */
    val asset: String? = null,
    /** True when the pinned release is a pre-release, so newer pre-releases count too. */
    val pre: Boolean = false,
    /** Set for a tool whose newest version is not read from GitHub releases. */
    val source: ReleaseSource? = null,
) {
    /** Where the newest version is read from: the page or GitHub repository the pinned file came from, if any. */
    val release: ReleaseSource?
        get() =
            source ?: url?.let { GITHUB.find(it)?.groupValues?.get(1) }?.let { ReleaseSource.GitHub(it, asset ?: ".*\\.apk", pre) }

    private companion object {
        val GITHUB = Regex("^https://github\\.com/([^/]+/[^/]+)/releases/download/")
    }
}

/** The apps the Tools step offers, in the order shown. Each release file is pinned to one version. */
object ToolCatalog {
    const val DEVICE = "Device tools"
    const val HELPERS = "Emulation helpers"
    const val FUN = "Fun"
    const val GAMES = "Games"

    private const val GH = "https://github.com"

    val all: List<ToolDef> =
        listOf(
            ToolDef(
                "thorvolumelink",
                "ThorVolumeLink",
                DEVICE,
                "Sends the volume keys to either screen",
                "$GH/pth2000/ThorVolumeLink/releases/download/v0.2.4/ThorVolumeLink-v0.2.4-standard.apk",
                3,
                listOf("io.github.thorvolume.control"),
                asset = "ThorVolumeLink-.*-standard\\.apk",
            ),
            ToolDef(
                "thortune",
                "ThorTune",
                DEVICE,
                "Better sound and screen colours for the Thor",
                "$GH/androosio/thortune/releases/download/v1.1.2/ThorTune_1.1.2_release.apk",
                28,
                listOf("com.androosio.thortune"),
                asset = "ThorTune_.*_release\\.apk",
            ),
            ToolDef(
                "pulse",
                "Pulse",
                DEVICE,
                "CPU and GPU limits, no root needed",
                "$GH/keiretrogaming/pulse/releases/download/v2.0.4/PULSE-v2.0.4.apk",
                68,
                listOf("com.kei.pulse"),
                asset = "PULSE-.*\\.apk",
            ),
            ToolDef(
                "sleepmanager",
                "SleepManager",
                DEVICE,
                "Less battery drain in standby",
                "$GH/Baggio94/SleepManager/releases/download/v0.8.1/SleepManager-0.8.1.apk",
                23,
                asset = "SleepManager-[0-9.]+\\.apk",
            ),
            ToolDef(
                "betterdualscreen",
                "Better Dual Screen Assistant",
                DEVICE,
                "Replaces the stock dual-screen assistant",
                "$GH/stormpanda/better-dual-screen-assistant/releases/download/1.3.0/BetterDualScreenAssistant-v1.3.0.apk",
                3,
                listOf("com.stormpanda.betterdualscreenassistant"),
                asset = "BetterDualScreenAssistant-.*\\.apk",
            ),
            ToolDef(
                "obtainium",
                "Obtainium",
                DEVICE,
                "Install and update apps straight from their release pages",
                "$GH/ImranR98/Obtainium/releases/download/v1.7.6/app-arm64-v8a-release.apk",
                33,
                listOf("dev.imranr.obtainium"),
                asset = "app-arm64-v8a-release\\.apk",
            ),
            ToolDef(
                "zarchiver",
                "ZArchiver",
                DEVICE,
                "Open and make zip, 7z and other archives",
                null,
                0,
                listOf("ru.zdevs.zarchiver"),
            ),
            ToolDef("solidexplorer", "Solid Explorer", DEVICE, "File manager", null, 0, listOf("pl.solidexplorer2")),
            ToolDef(
                "emuready",
                "EmuReady Lite",
                HELPERS,
                "Which emulator settings work for which game",
                "$GH/Producdevity/EmuReadyAppReleases/releases/download/v1.1.8/emuready-lite-1.1.8.apk",
                177,
                asset = "emuready-lite-.*\\.apk",
            ),
            ToolDef(
                "raofflineproxy",
                "RAOfflineProxy",
                HELPERS,
                "Earn casual RetroAchievements without internet",
                "$GH/misantronic/RAOfflineProxy/releases/download/v3.3.0-alpha1/RAOfflineProxy-v3.3.0-alpha1.apk",
                8,
                listOf("com.raofflineproxy"),
                asset = "RAOfflineProxy-.*\\.apk",
                pre = true,
            ),
            ToolDef(
                "cia3ds",
                "cia3ds",
                HELPERS,
                "Decrypts 3DS .cia and .3ds files on the device",
                "$GH/Hinoaaaaaf212/cia3ds-android/releases/download/v0.2.9/cia3ds-v0.2.9.apk",
                7,
                listOf("io.github.cia3ds"),
                asset = "cia3ds-.*\\.apk",
            ),
            ToolDef(
                "mimir",
                "Mimir",
                HELPERS,
                "A multi-tool for your ROM library",
                "$GH/ItsRetroPup/Mimir/releases/download/v1.4.1/Mimir.v1.4.1.apk",
                75,
                listOf("pup.app.mimir"),
                asset = "Mimir\\..*\\.apk",
            ),
            ToolDef(
                "syncthing",
                "Syncthing-Fork",
                HELPERS,
                "Keeps saves and ROM folders in sync between devices",
                "$GH/researchxxl/syncthing-android/releases/download/v2.2.0.2/" +
                    "com.github.catfriend1.syncthingfork_release_v2.2.0.2_arm64-v8a.apk",
                19,
                asset = "com\\.github\\.catfriend1\\.syncthingfork_release_.*_arm64-v8a\\.apk",
            ),
            ToolDef(
                "pkforge",
                "PKForge",
                FUN,
                "Pokémon save editor and bank",
                "$GH/sofianeelhor/PKForge/releases/download/v3.2.4/PKForge-v3.2.4.apk",
                82,
                listOf("org.pkforge.app"),
                asset = "PKForge-.*\\.apk",
            ),
            ToolDef(
                "thorstream",
                "Twitch viewer",
                FUN,
                "Stream on top, chat on the bottom",
                "$GH/ajhockey88/ajhockey88.github.io/releases/download/v1.1.2/ThorStream.apk",
                1,
                asset = "ThorStream\\.apk",
            ),
            ToolDef(
                "pocketpass",
                "PocketPass",
                FUN,
                "Meet people nearby over Bluetooth",
                "$GH/Hinoaaaaaf212/pocketpass-release/releases/download/v0.2.8-beta/PocketPass.apk",
                103,
                asset = "PocketPass\\.apk",
                pre = true,
            ),
            ToolDef(
                "pokedaisy",
                "PokeDaisy",
                GAMES,
                "Play Pokémon games on your handheld",
                "https://pokedaisy.com/dl/v1.7.1/PokeDaisy-1.7.1.apk",
                50,
                listOf("com.pokedaisy.app"),
                source = ReleaseSource.Page("https://pokedaisy.com/", "dl/v[0-9.]+/PokeDaisy-[0-9.]+\\.apk", "https://pokedaisy.com/"),
            ),
            ToolDef(
                "moonlight",
                "Moonlight",
                GAMES,
                "Stream games from your PC",
                "$GH/ClassicOldSong/moonlight-android/releases/download/v20.2.6/artemis-nonRoot_game-release.apk",
                12,
                asset = "artemis-nonRoot_game-release\\.apk",
            ),
            ToolDef(
                "recomplauncher",
                "RecompLauncher",
                GAMES,
                "Find, install and play PC recomps",
                "$GH/elripalda/RecompLauncher/releases/download/v0.95.0-beta.2/RecompLauncher_0.95.0-beta.2_arm64.apk",
                28,
                asset = "RecompLauncher_.*_arm64\\.apk",
                pre = true,
            ),
            ToolDef(
                "recompa",
                "Recompa",
                GAMES,
                "Native PC ports in one launcher",
                "$GH/kalasyan/recompa/releases/download/v0.6.3/recompa.apk",
                22,
                listOf("io.github.kalasyan.recompa"),
                asset = "recompa\\.apk",
            ),
        )
}
