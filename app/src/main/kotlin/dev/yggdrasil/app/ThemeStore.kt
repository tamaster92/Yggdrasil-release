package dev.yggdrasil.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.design.Backdrops
import dev.yggdrasil.core.design.PackageRead
import dev.yggdrasil.core.design.ThemeCatalogue
import dev.yggdrasil.core.design.ThemeDef
import dev.yggdrasil.core.design.ThemeImages
import dev.yggdrasil.core.design.ThemePackage
import dev.yggdrasil.core.design.ThemePackager
import dev.yggdrasil.core.design.ThemeParse
import dev.yggdrasil.core.design.ThemeParser
import dev.yggdrasil.core.design.ThemeResolver
import dev.yggdrasil.core.design.ThemeSounds
import dev.yggdrasil.core.design.ThemeWriter
import dev.yggdrasil.core.design.UiSound
import dev.yggdrasil.core.model.ThemeSettings
import dev.yggdrasil.core.model.WidgetCatalogue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The live theme and the themes that can be chosen. Changes apply at once on both screens and survive a restart. */
@Singleton
@Suppress("TooManyFunctions")
class ThemeStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val uiSounds: UiSounds,
        private val bgm: BgmPlayer,
    ) {
        private val prefs = context.getSharedPreferences("theme", Context.MODE_PRIVATE)
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        init {
            // Gold used to be the stored default and always overrode the theme's accent; now "Theme" means no override.
            if (!prefs.getBoolean("accent_v2", false)) {
                if (prefs.getString("accent", "Theme") == "Gold") prefs.edit().putString("accent", "Theme").apply()
                prefs.edit().putBoolean("accent_v2", true).apply()
            }
            // Corners used to default to "Soft" and mean a fixed radius; now empty means the theme's own radius.
            if (!prefs.getBoolean("overrides_v3", false)) {
                val old = prefs.getString("corners", "").orEmpty()
                prefs.edit().putString(
                    "corners",
                    if (old == "Square") {
                        "Sharp"
                    } else if (old == "Soft") {
                        ""
                    } else {
                        old
                    },
                ).putBoolean("overrides_v3", true).apply()
            }
        }

        private val mutable =
            MutableStateFlow(
                ThemeSettings(
                    prefs.getString("preset", "Yggdrasil").orEmpty(),
                    prefs.getString("accent", "Theme").orEmpty(),
                    prefs.getString("background", "Theme").orEmpty(),
                    prefs.getString("corners", "").orEmpty(),
                    prefs.getString("titleFont", "").orEmpty(),
                    prefs.getString("textSize", "").orEmpty(),
                    prefs.getString("tileStyle", "").orEmpty(),
                    prefs.getString("motion", "").orEmpty(),
                    prefs.getString("focusStyle", "").orEmpty(),
                    prefs.getString("tileGap", "").orEmpty(),
                    prefs.getString("borderWidth", "").orEmpty(),
                    prefs.getString("shadow", "").orEmpty(),
                    prefs.getString("iconShape", "").orEmpty(),
                    decodeColours(prefs.getString("colours", "").orEmpty()),
                    prefs.getString("homeImage", "").orEmpty(),
                    prefs.getString("topImage", "").orEmpty(),
                    prefs.getInt("imageDim", -1),
                    prefs.getInt("imageBlur", -1),
                    decodeColours(prefs.getString("sounds", "").orEmpty()),
                ),
            )
        val state: StateFlow<ThemeSettings> = mutable.asStateFlow()

        private val themes = MutableStateFlow(ThemeFiles.loadBuiltIns(context).also(::publishWidgets))
        val catalogue: StateFlow<ThemeCatalogue> = themes.asStateFlow()

        private val imageFiles = ThemeImageFiles(context)
        private val soundFiles = ThemeSoundFiles(context)
        private val backdropsMutable = MutableStateFlow(Backdrops.None)

        /** The theme's background pictures, loaded and sized for the two screens. */
        val backdrops: StateFlow<Backdrops> = backdropsMutable.asStateFlow()

        init {
            reload()
            scope.launch {
                combine(mutable, themes) { settings, loaded ->
                    val theme = loaded.byName(settings.preset)
                    val stamp =
                        ThemeSounds.names.mapNotNull {
                            soundFiles.fileFor(
                                it,
                                theme.id,
                                settings,
                            )
                        }.map { "${it.path}:${it.lastModified()}" }
                    Triple(settings, theme, stamp)
                }.distinctUntilChanged { a, b -> a.third == b.third && a.second.name == b.second.name }.collect { (settings, theme, _) ->
                    applySounds(settings, theme.id, theme.name)
                }
            }
            scope.launch {
                combine(mutable, themes) { settings, loaded ->
                    ThemeResolver.resolve(settings, loaded).images to loaded.byName(settings.preset).id
                }.distinctUntilChanged().collect { (images, id) ->
                    backdropsMutable.value =
                        if (!images.any) {
                            Backdrops.None
                        } else {
                            Backdrops(
                                imageFiles.fileFor(images.home, id)?.let { imageFiles.load(it, HOME_W, HOME_H, images.blur) },
                                imageFiles.fileFor(images.top, id)?.let { imageFiles.load(it, TOP_W, TOP_H, images.blur) },
                                images.dim / PERCENT,
                            )
                        }
                }
            }
        }

        /** Which of the sounds the theme [id] itself supplies, so the editor can say "Theme" or "Built-in". */
        fun themeSupplies(id: String): Set<String> = soundFiles.themeSupplies(id)

        /** Keeps the audio at [uri] as the replacement for the sound [name] (or "music"), returning a message for the toast. */
        fun setSound(name: String, uri: Uri): String {
            val result = soundFiles.import(uri, name)
            if (result.startsWith("!")) return result.removePrefix("!")
            val now = state.value
            set(now.copy(sounds = now.sounds + (name to result)))
            return "Sound set"
        }

        /** The file behind each sound name the theme and the editor's choices supply now. */
        private fun soundFilesFor(settings: ThemeSettings, themeId: String): Map<String, java.io.File> =
            ThemeSounds.names.mapNotNull { n -> soundFiles.fileFor(n, themeId, settings)?.let { n to it } }.toMap()

        /** The sound files a theme made from the editor needs, named as the theme folder will hold them. */
        private fun gatherSounds(settings: ThemeSettings, sourceId: String): List<Pair<String, ByteArray>> =
            soundFilesFor(settings, sourceId).mapNotNull { (n, file) ->
                soundFiles.bytesOf(file)?.let { bytes -> ThemeSounds.typeOf(bytes)?.let { "$n.$it" to bytes } }
            }

        /** Hands the interface sounds and the theme's music track to their players. */
        private fun applySounds(settings: ThemeSettings, themeId: String, themeName: String) {
            val files = soundFilesFor(settings, themeId)
            uiSounds.useFiles(UiSound.entries.mapNotNull { s -> files[s.name.lowercase()]?.let { s to it } }.toMap())
            bgm.themeTrack = files[ThemeSounds.MUSIC]?.let { BgmTrack("$themeName music", file = it) }
        }

        /** Keeps the picture at [uri] as the Home ("home") or top screen ("top") background, returning a message for the toast. */
        fun setImage(kind: String, uri: Uri): String {
            val name = imageFiles.import(uri, kind) ?: return "Could not use that picture"
            val now = state.value
            set(if (kind == "home") now.copy(homeImage = name) else now.copy(topImage = name))
            return "Picture set"
        }

        /** Hides the Home or top screen picture, even one the theme brings. */
        fun clearImage(kind: String) {
            val now = state.value
            set(if (kind == "home") now.copy(homeImage = "none") else now.copy(topImage = "none"))
        }

        /**
         * The pictures a theme made from [settings] needs: their names as the theme folder will hold them (an editor picture becomes
         * home.jpg or top.jpg) and their bytes. [sourceId] is the theme the pictures come from when the editor did not set them.
         */
        private fun gatherImages(def: ThemeDef, sourceId: String): Pair<ThemeImages, List<Pair<String, ByteArray>>> {
            val files = mutableListOf<Pair<String, ByteArray>>()

            fun take(name: String, kind: String): String {
                val bytes = imageFiles.bytesOf(name, sourceId) ?: return ""
                val saved = if (name.startsWith(ThemeImageFiles.APP)) "$kind.jpg" else name.substringAfterLast('/')
                files += saved to bytes
                return saved
            }
            val home = take(def.images.home, "home")
            val top = take(def.images.top, "top")
            return def.images.copy(home = home, top = top) to files
        }

        private val watchingMutable = MutableStateFlow(false)

        /** Whether theme folders are being watched for edits (a debug switch, off until turned on). */
        val watching: StateFlow<Boolean> = watchingMutable.asStateFlow()

        private val reloadsMutable = MutableStateFlow(0)

        /** How many times a change in the theme folders reloaded them since the app started. */
        val reloads: StateFlow<Int> = reloadsMutable.asStateFlow()

        private var watcher: Job? = null

        /** Turns the folder watcher on or off. While on, an edit to any theme file reloads the themes within a couple of seconds. */
        fun setWatching(on: Boolean) {
            watchingMutable.value = on
            watcher?.cancel()
            watcher =
                if (on) {
                    scope.launch {
                        var last = ThemeFiles.fingerprint()
                        while (isActive) {
                            delay(WATCH_MILLIS)
                            val now = ThemeFiles.fingerprint()
                            if (now != last) {
                                last = now
                                reloadsMutable.value += 1
                                reload()
                            }
                        }
                    }
                } else {
                    null
                }
        }

        /** Tells the widget picker which widgets the loaded themes define. */
        private fun publishWidgets(loaded: ThemeCatalogue) {
            WidgetCatalogue.themeWidgets = loaded.widgets.map { (theme, widget) -> widget.toDef(theme) }
        }

        /** Reads the theme folders again, off the main thread. */
        fun reload(then: (ThemeCatalogue) -> Unit = {}) {
            scope.launch {
                val loaded = ThemeFiles.load(context)
                themes.value = loaded
                publishWidgets(loaded)
                then(loaded)
            }
        }

        fun set(settings: ThemeSettings) {
            mutable.value = settings
            prefs.edit()
                .putString("preset", settings.preset).putString("accent", settings.accent).putString("background", settings.background)
                .putString("corners", settings.corners).putString("titleFont", settings.titleFont).putString("textSize", settings.textSize)
                .putString("tileStyle", settings.tileStyle).putString("motion", settings.motion)
                .putString("focusStyle", settings.focusStyle).putString("tileGap", settings.tileGap)
                .putString("borderWidth", settings.borderWidth).putString("shadow", settings.shadow)
                .putString("iconShape", settings.iconShape).putString("colours", encodeColours(settings.colours))
                .putString("homeImage", settings.homeImage).putString("topImage", settings.topImage)
                .putInt("imageDim", settings.imageDim).putInt("imageBlur", settings.imageBlur)
                .putString("sounds", encodeColours(settings.sounds))
                .apply()
        }

        /** Names are typed on a capitals-only keyboard, so they are tidied to "My Theme". */
        private fun tidy(name: String): String =
            name.trim().lowercase().split(
                Regex("\\s+"),
            ).filter { it.isNotEmpty() }.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
                .ifEmpty { "My Theme" }

        private fun idFor(def: ThemeDef): String = if (def.id in ThemeFiles.builtInIds(context)) def.id + "-custom" else def.id

        /** Keeps the current look as a theme folder and selects it, with the editor's overrides folded into the file. */
        fun save(name: String, settings: ThemeSettings): String {
            val clean = tidy(name)
            val baked = ThemeResolver.bake(settings, themes.value, clean, "")
            val id = idFor(baked)
            val (images, files) = gatherImages(baked, themes.value.byName(settings.preset).id)
            val def = baked.copy(images = images)
            if (!ThemeFiles.write(id, ThemeWriter.toJson(def.copy(id = id)))) return "Could not write to Yggdrasil/themes"
            ThemeFiles.writeImages(id, files)
            ThemeFiles.writeSounds(id, gatherSounds(settings, themes.value.byName(settings.preset).id))
            reload { set(ThemeSettings(preset = clean)) }
            return "Saved $clean"
        }

        /** The current look as a theme definition and the bytes of its .yggtheme package: theme, widgets and preview picture. */
        private fun packageFor(name: String, settings: ThemeSettings): Pair<ThemeDef, ByteArray> {
            val baked = ThemeResolver.bake(settings, themes.value, tidy(name), "")
            val source = themes.value.byName(settings.preset).id
            val (images, files) = gatherImages(baked, source)
            val def = baked.copy(images = images)
            val base = ThemeFiles.packageOf(context, source, ThemeWriter.toJson(def), def.name, def.author)
            return def to
                ThemePackager.pack(
                    ThemePackage(base.themeJson, base.widgets, base.preview, base.name, base.author, files, gatherSounds(settings, source)),
                )
        }

        /** Writes the current look to Downloads as a .yggtheme package. */
        fun export(name: String, settings: ThemeSettings): String {
            val (def, bytes) = packageFor(name, settings)
            val file = ThemeFiles.export(def.id, bytes) ?: return "Could not write to Downloads"
            return "Exported to Download/${file.name}"
        }

        /** The share sheet for the current look as a .yggtheme package, or null when the file could not be prepared. */
        fun shareIntent(name: String, settings: ThemeSettings): Intent? {
            val (def, bytes) = packageFor(name, settings)
            val uri = ThemeFiles.shareFile(context, def.id, bytes) ?: return null
            val send =
                Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, "${def.name} theme for Yggdrasil").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            return Intent.createChooser(send, "Share theme")
        }

        fun importable(): List<String> = ThemeFiles.importable().map { it.name }

        /** Imports a .yggtheme file found in Downloads or the themes folder. */
        fun importFile(fileName: String): String {
            val file = ThemeFiles.importable().firstOrNull { it.name == fileName }
            val bytes = file?.let { ThemeFiles.readBytes(it) } ?: return "Could not read $fileName"
            return importBytes(bytes, file.nameWithoutExtension)
        }

        /** Imports the file chosen in Android's file picker. */
        fun importUri(uri: Uri): String {
            val bytes =
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readNBytes(ThemePackager.MAX_PACKAGE_BYTES + 1) } }
                    .getOrNull() ?: return "Could not read that file"
            val shown =
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                }.getOrNull()
            return importBytes(bytes, shown?.substringBeforeLast('.').orEmpty())
        }

        /** Reads a package (or an old JSON-only file) the same way a theme folder is read, and only keeps it if it is usable. */
        private fun importBytes(bytes: ByteArray, baseName: String): String {
            val id = baseName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "imported" }
            val pkg =
                when (val read = ThemePackager.read(bytes)) {
                    is PackageRead.Bad -> return "Not imported: ${read.reason}"
                    is PackageRead.Ok -> read.pkg
                }
            val parsed = ThemeParser.parse(id, pkg.themeJson)
            return if (parsed is ThemeParse.Ok && ThemeFiles.writePackage(idFor(parsed.def), pkg)) {
                reload { set(ThemeSettings(preset = parsed.def.name)) }
                val n = pkg.widgets.size
                "Imported ${parsed.def.name}" + if (n == 0) "" else " with $n widget${if (n == 1) "" else "s"}"
            } else {
                "Not imported: " + ((parsed as? ThemeParse.Bad)?.reason ?: "could not write to Yggdrasil/themes")
            }
        }

        fun backup(): String {
            val n = ThemeFiles.backup(java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date()))
            return when {
                n < 0 -> "Could not write the backup"
                n == 0 -> "No theme folders to back up yet"
                else -> "Backed up $n theme${if (n == 1) "" else "s"} to Yggdrasil/Backups"
            }
        }

        private companion object {
            const val WATCH_MILLIS = 2000L
            const val HOME_W = 1240
            const val HOME_H = 1080
            const val TOP_W = 1920
            const val TOP_H = 1080
            const val PERCENT = 100f

            /** Picker colours are stored as one line, "role=#RRGGBB;role=#RRGGBB". */
            fun encodeColours(colours: Map<String, String>): String = colours.entries.joinToString(";") { "${it.key}=${it.value}" }

            fun decodeColours(text: String): Map<String, String> =
                text.split(';').mapNotNull {
                        part ->
                    part.split('=').takeIf { it.size == 2 && it[0].isNotBlank() }?.let { it[0] to it[1] }
                }.toMap()
        }
    }
