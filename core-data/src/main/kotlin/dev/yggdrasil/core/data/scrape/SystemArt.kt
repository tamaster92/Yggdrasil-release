package dev.yggdrasil.core.data.scrape

/** Which of ScreenScraper's platform pictures to use for a platform's tile (cover) and page (hero). */
object SystemArt {
    val KINDS = listOf(MediaKind.Cover, MediaKind.Hero, MediaKind.Logo)

    private val COVER_TYPES = listOf("photo", "illustration", "wheel-hd", "wheel")
    private val HERO_TYPES = listOf("background", "illustration", "fanart", "photo")
    private val LOGO_TYPES = listOf("wheel-hd", "wheel-steel", "wheel-carbon", "wheel")
    private val REGIONS = listOf("wor", "us", "eu", "ss", "jp")

    private val COVER_LABELS =
        listOf(
            "photo" to "Console photo",
            "illustration" to "Illustration",
            "BoitierConsole3D" to "Console box",
            "controller" to "Controller",
            "wheel-carbon" to "Logo, carbon",
            "wheel-steel" to "Logo, steel",
            "wheel" to "Logo",
            "support2D" to "Media",
        )
    private val HERO_LABELS =
        listOf(
            "background" to "Backdrop",
            "illustration" to "Illustration",
            "bezel-16-9" to "Bezel",
            "screenmarquee" to "Marquee",
            "fanart" to "Fan art",
        )
    private val LOGO_LABELS =
        listOf(
            "wheel-hd" to "Logo, HD",
            "wheel-steel" to "Logo, steel",
            "wheel-carbon" to "Logo, carbon",
            "wheel" to "Logo",
        )
    private const val MAX_OPTIONS = 12

    /** Every picture on offer for a platform, covers and heroes, in the order the Choose art screen lists them. */
    fun options(offered: List<SystemMedia>): List<ArtOption> =
        listOf(MediaKind.Cover to COVER_LABELS, MediaKind.Hero to HERO_LABELS, MediaKind.Logo to LOGO_LABELS).flatMap { (kind, labels) ->
            labels.flatMap { (type, name) ->
                offered.filter { it.type == type && it.url.isNotBlank() }
                    .sortedBy { REGIONS.indexOf(it.region).let { i -> if (i < 0) REGIONS.size else i } }
                    .map {
                        ArtOption(
                            kind,
                            it.url,
                            name +
                                it.region.takeIf {
                                        r ->
                                    r.isNotBlank()
                                }?.let { r -> " · ${r.uppercase()}" }.orEmpty(),
                        )
                    }
            }.distinctBy { it.url }.take(MAX_OPTIONS)
        }

    /** The best link of the wanted kind, preferring world, then US and Europe releases, or null if there is none. */
    fun pick(offered: List<SystemMedia>, kind: MediaKind): String? {
        val types =
            when (kind) {
                MediaKind.Hero -> HERO_TYPES
                MediaKind.Logo -> LOGO_TYPES
                else -> COVER_TYPES
            }
        for (type in types) {
            val ofType = offered.filter { it.type == type }
            if (ofType.isEmpty()) continue
            val best = REGIONS.firstNotNullOfOrNull { r -> ofType.firstOrNull { it.region == r } } ?: ofType.first()
            return best.url
        }
        return null
    }
}
