package dev.yggdrasil.core.model

/** One permission row in the setup wizard: what it is for, whether the app needs it, and whether it is granted right now. */
data class SetupPermission(val id: String, val title: String, val detail: String, val required: Boolean, val granted: Boolean)

/** How far Shizuku is: not on the device, installed but not running, running but not allowed for Yggdrasil, or ready. */
enum class ShizukuStage { Missing, Stopped, NeedsPermission, Ready }

/** Where one download-and-install is, on the Shizuku page and in the emulator popup. */
enum class InstallStage { Waiting, Downloading, Installing, Done, Failed }

data class SetupInstall(val id: String, val name: String, val stage: InstallStage, val progress: Float, val detail: String)

/** One launcher setting on the setup's settings page: a switch, or a value that steps through its options. */
data class SetupSettingRow(
    val id: String,
    val group: String,
    val title: String,
    val detail: String,
    val toggle: Boolean,
    val on: Boolean = false,
    val value: String = "",
)

/** One ROM folder found on a storage volume, and whether the owner has it included in the library. */
data class SetupFolder(val path: String, val volume: String, val systems: Int, val games: Int, val included: Boolean)

/** How many games the included folders hold for one platform. */
data class SetupPlatformCount(val name: String, val games: Int)

/** The folder step: still looking, done looking, what was found, the platforms in it, and folders that matched no platform. */
data class SetupFolders(
    val searching: Boolean = false,
    val searched: Boolean = false,
    val rows: List<SetupFolder> = emptyList(),
    val platforms: List<SetupPlatformCount> = emptyList(),
    val unmatched: List<String> = emptyList(),
)

/** One emulator (or RetroArch core) offered for a platform: on the device or not, ticked or not, and its install if one is running. */
data class SetupEmuOption(
    val id: String,
    val name: String,
    val installed: Boolean,
    val ticked: Boolean,
    val isDefault: Boolean,
    val canDownload: Boolean,
    val install: SetupInstall?,
    /** True when installing means opening the Play Store page. */
    val viaStore: Boolean = false,
    /** True for a RetroArch core: it is installed by adding a file to RetroArch's cores folder. */
    val retro: Boolean = false,
)

/** One optional app on the Tools step: on the device or not, whether it comes from the Play Store, and its install if one is running. */
data class SetupTool(
    val id: String,
    val name: String,
    val group: String,
    val detail: String,
    val sizeMb: Int,
    val installed: Boolean,
    val viaStore: Boolean,
    val install: SetupInstall?,
)

/** One platform on the Emulators page with the emulators that can run it. */
data class SetupPlatform(val id: String, val name: String, val options: List<SetupEmuOption>) {
    val ticked: List<SetupEmuOption> get() = options.filter { it.ticked }
}

/** One box in an account form. A secret one hides what is typed. */
data class SetupField(val id: String, val label: String, val secret: Boolean = false)

/** One service on the Accounts page: what it adds, whether its keys are saved and have passed a test, and the boxes of its form. */
data class SetupAccount(
    val id: String,
    val title: String,
    val detail: String,
    val hint: String,
    val fields: List<SetupField>,
    val recommended: Boolean = false,
    val ready: Boolean = false,
    val tested: Boolean = false,
)

/** The last page's two jobs: the library scan, then the art and details fetch. */
data class SetupWork(
    val scanning: Boolean = false,
    val scanned: Boolean = false,
    val games: Int = 0,
    val systems: Int = 0,
    val fetching: Boolean = false,
    val fetchDone: Int = 0,
    val fetchTotal: Int = 0,
)
