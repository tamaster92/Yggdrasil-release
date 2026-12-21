@file:Suppress("MagicNumber", "LongParameterList", "MaxLineLength", "ktlint:standard:max-line-length")

package dev.yggdrasil.core.data

import dev.yggdrasil.core.model.CoverPalette
import dev.yggdrasil.core.model.Game
import dev.yggdrasil.core.model.GameSystem
import dev.yggdrasil.core.model.SessionRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.random.Random

/** In-memory invented library. Resets on restart. [size] is 40, 400 (default) or 2,500 games. */
class FakeLibraryRepository(size: Int = DEFAULT_SIZE, private val persistence: ContentPersistence? = null) : LibraryRepository {
    override val systems: List<GameSystem> = SystemSeeds.all

    private val state = MutableStateFlow(withFavourites(FakeGames.generate(systems, size)))

    private fun withFavourites(list: List<Game>): List<Game> {
        val saved = persistence?.load()?.favourites ?: return list
        return list.map { it.copy(favourite = it.id in saved) }
    }

    override val games: StateFlow<List<Game>> = state.asStateFlow()

    override fun gamesFor(systemId: String): List<Game> =
        if (systemId == GameSystem.ALL_ID) state.value else state.value.filter { it.systemId == systemId }

    override fun game(id: String): Game? = state.value.firstOrNull { it.id == id }

    override fun continuePlaying(): Game? = state.value.firstOrNull { it.id == FakeGames.ASHEN_ID }

    override fun setHidden(id: String, hidden: Boolean) {
        state.update { list -> list.map { if (it.id == id) it.copy(hidden = hidden) else it } }
    }

    override fun toggleFavourite(id: String) {
        state.update { list ->
            list.map {
                if (it.id == id) {
                    it.copy(
                        favourite = !it.favourite,
                    )
                } else {
                    it
                }
            }
        }
        persistence?.let { p -> p.save(p.load().copy(favourites = state.value.filter { it.favourite }.map { it.id }.toSet())) }
    }

    /** Invented history: each played game gets three sessions that add up to its playtime. */
    override suspend fun sessions(): List<SessionRow> {
        val now = System.currentTimeMillis()
        return state.value.filter { it.playtimeMinutes > 0 && it.lastPlayedDaysAgo != null }.flatMap { g ->
            val seconds = g.playtimeMinutes * SECONDS_PER_MINUTE
            val ago = g.lastPlayedDaysAgo ?: 0
            listOf(ago to HALF, ago + 1 to THIRD, ago + 3 to REST).map { (days, share) ->
                SessionRow(g.id, now - days * MILLIS_PER_DAY, (seconds * share).toInt())
            }
        }
    }

    override fun setSize(size: Int) {
        state.value = withFavourites(FakeGames.generate(systems, size))
    }

    companion object {
        const val DEFAULT_SIZE = 400
        const val SMALL_SIZE = 40
        const val LARGE_SIZE = 2500
        private const val SECONDS_PER_MINUTE = 60
        private const val MILLIS_PER_DAY = 86_400_000L
        private const val HALF = 0.5
        private const val THIRD = 0.3
        private const val REST = 0.2
    }
}

internal object FakeGames {
    const val ASHEN_ID = "g-ashen-meridian"

    private val first =
        listOf("Ashen", "Hollow", "Starfall", "Iron", "Void", "Verdant", "Night", "Gilded", "Paper", "Crimson", "Silent", "Ember")
    private val second =
        listOf("Meridian", "Crown", "Chronicle", "Circuit", "Drifter", "Rift", "Glass", "Arena", "Sails", "Tide", "Garden", "Oath")
    private val genres =
        listOf("Action RPG", "JRPG", "Racing", "Platformer", "Shooter", "Horror", "Fighting", "Adventure", "Puzzle", "Strategy")

    /** Hand-written hero games from the mockups, placed on their systems. */
    private val heroes =
        listOf(
            Hero(ASHEN_ID, "Ashen Meridian", "ps2", "Action RPG", 2004, "A scorched pilgrimage across a dying world.", 760, 2, true, 18, 42, 0xFF3A2358, 0xFFC26A3D, 0xFFF6D58E),
            Hero("g-hollow-crown", "Hollow Crown", "switch", "Action", 2019, "A throne with no king.", 195, 5, false, 4, 28, 0xFF4A2A2A, 0xFFB0553A, 0xFFE8B65C),
            Hero("g-starfall-chronicle", "Starfall Chronicle", "gamecube", "JRPG", 2003, "Chase a falling star to the edge of the map.", 1865, 9, false, 24, 50, 0xFF0E3A4F, 0xFF2A8FA0, 0xFFE8F0FF),
            Hero("g-iron-circuit", "Iron Circuit", "snes", "Racing", 1994, "Neon highways and no speed limit.", 380, 4, true, 9, 30, 0xFF2B1245, 0xFFD0407A, 0xFFFFD1E8),
            Hero("g-warden-slayer", "Warden Slayer", "psp", "Action", 2007, "Hunt the last warden.", 540, 3, false, 11, 34, 0xFF1F2A55, 0xFF4A5AA8, 0xFF9FB0FF),
            Hero("g-tidebreaker", "Tidebreaker", "ps2", "Adventure", 2005, "A single-screen voyage with a guide on the other screen.", 90, 1, false, 2, 24, 0xFF1F3A5C, 0xFF7AB8D8, 0xFFFFF4D8),
        )

    private class Hero(
        val id: String,
        val title: String,
        val systemId: String,
        val genre: String,
        val year: Int,
        val tagline: String,
        val minutes: Int,
        val daysAgo: Int,
        val favourite: Boolean,
        val unlocked: Int,
        val total: Int,
        val c1: Long,
        val c2: Long,
        val sun: Long,
    )

    fun generate(systems: List<GameSystem>, size: Int): List<Game> {
        val real = systems.filter { !it.isAllGames }
        val random = Random(SEED)
        val result =
            heroes.take(size).map { h ->
                Game(
                    id = h.id, title = h.title, systemId = h.systemId, genre = h.genre, year = h.year, tagline = h.tagline,
                    description = DESCRIPTION, rating = 4.2f, playtimeMinutes = h.minutes, lastPlayedDaysAgo = h.daysAgo,
                    favourite = h.favourite, hidden = false, trophiesUnlocked = h.unlocked, trophiesTotal = h.total,
                    palette = palette(h.c1, h.c2, h.sun, h.title.hashCode()),
                )
            }.toMutableList()
        val used = result.map { it.title }.toMutableSet()
        var n = 0
        while (result.size < size) {
            val title = "${first[random.nextInt(first.size)]} ${second[random.nextInt(second.size)]}"
            val unique = if (title in used) "$title ${n + 1}" else title
            used += unique
            val system = real[random.nextInt(real.size)]
            val played = random.nextInt(PLAYED_ONE_IN) == 0
            val total = TROPHY_MIN + random.nextInt(TROPHY_SPAN)
            result +=
                Game(
                    id = "g-$n", title = unique, systemId = system.id, genre = genres[random.nextInt(genres.size)],
                    year = maxOf(system.year, MIN_YEAR) + random.nextInt(YEAR_SPAN), tagline = "Chapter ${n % CHAPTERS + 1} of a long story.",
                    description = DESCRIPTION, rating = 3f + random.nextFloat() * 2f,
                    playtimeMinutes = if (played) random.nextInt(MAX_MINUTES) + 1 else 0,
                    lastPlayedDaysAgo = if (played) random.nextInt(MAX_DAYS_AGO) else null,
                    favourite = random.nextInt(FAV_ONE_IN) == 0, hidden = false,
                    trophiesUnlocked = if (played) random.nextInt(total + 1) else 0, trophiesTotal = total,
                    palette = palette(null, null, null, unique.hashCode()),
                )
            n++
        }
        return result
    }

    /** Generated cover colours, hue seeded from the id. Explicit colours win for hand-written games. */
    internal fun palette(c1: Long?, c2: Long?, sun: Long?, seed: Int): CoverPalette {
        val hue = ((seed.toLong() and 0x7fffffff) % HUES).toFloat() * (DEGREES / HUES)
        return CoverPalette(
            cover1 = c1 ?: hsv(hue, 0.55f, 0.30f),
            cover2 = c2 ?: hsv((hue + HUE_SHIFT) % DEGREES, 0.60f, 0.80f),
            sky1 = hsv(hue, 0.60f, 0.16f),
            sky2 = hsv((hue + HUE_SHIFT) % DEGREES, 0.55f, 0.40f),
            sky3 = hsv((hue + 2 * HUE_SHIFT) % DEGREES, 0.50f, 0.75f),
            sun = sun ?: hsv((hue + 2 * HUE_SHIFT) % DEGREES, 0.30f, 0.98f),
            shape = (seed and 0x7fffffff) % SHAPES,
        )
    }

    /** HSV to ARGB without android.graphics so it runs in plain unit tests. */
    internal fun hsv(h: Float, s: Float, v: Float): Long {
        val c = v * s
        val x = c * (1 - kotlin.math.abs((h / HEX_SECTOR) % 2 - 1))
        val m = v - c
        val (r, g, b) =
            when ((h / HEX_SECTOR).toInt()) {
                0 -> Triple(c, x, 0f)
                1 -> Triple(x, c, 0f)
                2 -> Triple(0f, c, x)
                3 -> Triple(0f, x, c)
                4 -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }

        fun ch(f: Float) = ((f + m) * MAX_CHANNEL).toInt().toLong()
        return (ARGB_OPAQUE shl ALPHA_SHIFT) or (ch(r) shl RED_SHIFT) or (ch(g) shl GREEN_SHIFT) or ch(b)
    }

    private const val SEED = 20_041_216
    private const val DESCRIPTION = "An invented game for testing the launcher. Nothing here is real."
    private const val PLAYED_ONE_IN = 4
    private const val FAV_ONE_IN = 12
    private const val TROPHY_MIN = 10
    private const val TROPHY_SPAN = 31
    private const val MIN_YEAR = 1985
    private const val YEAR_SPAN = 6
    private const val CHAPTERS = 9
    private const val MAX_MINUTES = 6000
    private const val MAX_DAYS_AGO = 120
    private const val HUES = 360L
    private const val DEGREES = 360f
    private const val HUE_SHIFT = 35f
    private const val SHAPES = 3
    private const val HEX_SECTOR = 60f
    private const val MAX_CHANNEL = 255
    private const val ARGB_OPAQUE = 0xFFL
    private const val ALPHA_SHIFT = 24
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
}
