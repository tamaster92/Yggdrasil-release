package dev.yggdrasil.core.model

/** What a custom emulator is: an app of its own, or a RetroArch core. */
enum class DraftKind { App, Core }

/** How a custom emulator app is handed the game: an Android content link, a file link or the plain path. */
enum class PassStyle(val label: String, val detail: String) {
    Content("Content link", "What most emulators accept"),
    File("File link", "For emulators that read a file:// link"),
    Path("Plain path", "For emulators that read the path itself, such as Flycast"),
}

/** The Add emulator form while it is being filled in. */
data class EmulatorDraft(
    val kind: DraftKind = DraftKind.App,
    val packageName: String = "",
    val appName: String = "",
    val coreFile: String = "",
    val coreTitle: String = "",
    val systems: Set<String> = emptySet(),
    val style: PassStyle = PassStyle.Content,
    val name: String = "",
) {
    /** The name used when the owner has not typed one. */
    val defaultName: String
        get() =
            when (kind) {
                DraftKind.App -> appName
                DraftKind.Core -> if (coreTitle.isBlank()) "" else "RetroArch \u00b7 $coreTitle"
            }

    val shownName: String get() = name.trim().ifBlank { defaultName }

    /** What is still missing before the emulator can be saved, or null when it is complete. */
    fun missing(): String? =
        when {
            kind == DraftKind.App && packageName.isBlank() -> "Choose the emulator app first"
            kind == DraftKind.Core && coreFile.isBlank() -> "Choose a RetroArch core first"
            systems.isEmpty() -> "Choose at least one system"
            shownName.isBlank() -> "Give the emulator a name"
            else -> null
        }
}

/** One RetroArch core Yggdrasil knows by its usual file name, with the systems it plays. */
data class CoreInfo(val title: String, val file: String, val systems: Set<String>)
