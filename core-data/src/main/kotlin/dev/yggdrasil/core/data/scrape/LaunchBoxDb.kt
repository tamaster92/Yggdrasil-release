package dev.yggdrasil.core.data.scrape

import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.Reader

/** The downloaded LaunchBox database, kept as a small SQLite file so a title can be found without the network. */
@Suppress("TooManyFunctions", "MagicNumber")
class LaunchBoxDb(private val file: File) {
    private var open: SQLiteDatabase? = null

    /** True once a database has been built. */
    val exists: Boolean get() = file.isFile && file.length() > 0

    private fun db(): SQLiteDatabase? {
        open?.let { return it }
        if (!exists) return null
        return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).also { open = it }
    }

    /** Closes the file so it can be replaced or deleted. */
    fun close() {
        open?.close()
        open = null
    }

    fun delete() {
        close()
        file.delete()
    }

    fun gameCount(): Int =
        db()?.rawQuery("SELECT COUNT(*) FROM games", null)?.use { if (it.moveToFirst()) it.getInt(0) else 0 } ?: 0

    private fun games(sql: String, args: Array<String>): List<LbGame> =
        db()?.rawQuery(sql, args)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        LbGame(
                            c.getLong(0),
                            c.getString(1),
                            c.getString(2),
                            c.getInt(3),
                            c.getString(4),
                            c.getString(5),
                            c.getString(6),
                            c.getString(7),
                        ),
                    )
                }
            }
        }.orEmpty()

    fun byId(id: Long): LbGame? = games("SELECT $COLUMNS FROM games WHERE id = ?", arrayOf(id.toString())).firstOrNull()

    /** The game whose title or alternate title equals [norm] (a [normalizeTitle] string), on [platform] when given and known. */
    fun exact(norm: String, platform: String?): LbGame? {
        val onPlatform = platform?.let { games("SELECT $COLUMNS FROM games WHERE norm = ? AND platform = ? LIMIT 1", arrayOf(norm, it)) }
        return onPlatform?.firstOrNull()
            ?: games("SELECT $COLUMNS FROM games WHERE norm = ? LIMIT 1", arrayOf(norm)).firstOrNull()
            ?: games(
                "SELECT ${COLUMNS.split(", ").joinToString { "g.$it" }} " +
                    "FROM alt a JOIN games g ON g.id = a.game_id WHERE a.norm = ? LIMIT 1",
                arrayOf(norm),
            ).firstOrNull()
    }

    /** Games whose title contains [norm], those on [platform] first and shorter titles before longer ones. */
    fun search(norm: String, platform: String?, limit: Int): List<LbGame> =
        games(
            "SELECT $COLUMNS FROM games WHERE norm LIKE ? ORDER BY (platform = ?) DESC, length(norm) LIMIT $limit",
            arrayOf("%$norm%", platform.orEmpty()),
        )

    /** The pictures kept for a game: (kind, file name, region). */
    fun images(id: Long): List<Triple<Int, String, String>> =
        db()?.rawQuery("SELECT kind, file, region FROM images WHERE game_id = ?", arrayOf(id.toString()))?.use { c ->
            buildList { while (c.moveToNext()) add(Triple(c.getInt(0), c.getString(1), c.getString(2))) }
        }.orEmpty()

    /**
     * Builds the database from LaunchBox's Metadata.xml, keeping only the platforms asked for. The new file is written beside the old one
     * and
     * moved into place when it is complete, so a failed or cancelled import leaves the old database alone. Returns the number of games.
     */
    fun build(xml: Reader, wantPlatform: (String) -> Boolean): Int {
        close()
        val temp = File(file.path + ".tmp")
        temp.delete()
        file.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(temp, null)
        var games = 0
        try {
            db.execSQL(
                "CREATE TABLE games (id INTEGER PRIMARY KEY, name TEXT, platform TEXT, year INTEGER, overview TEXT, " +
                    "genres TEXT, developer TEXT, publisher TEXT, norm TEXT)",
            )
            db.execSQL("CREATE TABLE alt (game_id INTEGER, norm TEXT)")
            db.execSQL("CREATE TABLE images (game_id INTEGER, kind INTEGER, file TEXT, region TEXT)")
            db.beginTransaction()
            val addGame = db.compileStatement("INSERT OR REPLACE INTO games VALUES (?,?,?,?,?,?,?,?,?)")
            val addAlt = db.compileStatement("INSERT INTO alt VALUES (?,?)")
            val addImage = db.compileStatement("INSERT INTO images VALUES (?,?,?,?)")
            LaunchBoxParser.parse(
                xml,
                object : LaunchBoxSink {
                    override fun game(game: LbGame) {
                        addGame.bindLong(1, game.id)
                        addGame.bindString(2, game.name)
                        addGame.bindString(3, game.platform)
                        addGame.bindLong(4, game.year.toLong())
                        addGame.bindString(5, game.overview)
                        addGame.bindString(6, game.genres)
                        addGame.bindString(7, game.developer)
                        addGame.bindString(8, game.publisher)
                        addGame.bindString(9, normalizeTitle(game.name))
                        addGame.executeInsert()
                        games++
                    }

                    override fun alternateName(gameId: Long, name: String) {
                        addAlt.bindLong(1, gameId)
                        addAlt.bindString(2, normalizeTitle(name))
                        addAlt.executeInsert()
                    }

                    override fun image(gameId: Long, kind: Int, file: String, region: String) {
                        addImage.bindLong(1, gameId)
                        addImage.bindLong(2, kind.toLong())
                        addImage.bindString(3, file)
                        addImage.bindString(4, region)
                        addImage.executeInsert()
                    }
                },
                wantPlatform,
            )
            db.execSQL("CREATE INDEX games_norm ON games (norm)")
            db.execSQL("CREATE INDEX alt_norm ON alt (norm)")
            db.execSQL("CREATE INDEX images_game ON images (game_id)")
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
            db.close()
        }
        file.delete()
        check(temp.renameTo(file)) { "could not save the database" }
        return games
    }

    private companion object {
        const val COLUMNS = "id, name, platform, year, overview, genres, developer, publisher"
    }
}

/** LaunchBox as a source: found by title in the downloaded database, with its pictures from LaunchBox's image server. */
class LaunchBoxSource(private val db: LaunchBoxDb) : MetaSource {
    override val id = "launchbox"

    override fun ready(a: ScraperAccounts) = a.launchBoxLoaded

    override fun findGame(title: String, system: dev.yggdrasil.core.data.scan.SystemDef?): ScrapeOutcome {
        val hit = db.exact(normalizeTitle(title), LaunchBoxPlatforms.of(system?.id)) ?: return ScrapeOutcome.NotFound
        return ScrapeOutcome.Found(match(hit))
    }

    private fun match(g: LbGame): ScrapeMatch {
        val pictures = pictures(g.id)

        fun first(vararg kinds: Int) = kinds.asList().firstNotNullOfOrNull { k -> pictures.firstOrNull { it.first == k }?.second }
        return ScrapeMatch(
            provider = id,
            providerGameId = g.id.toString(),
            title = g.name,
            year = g.year,
            genre = g.genres.substringBefore(';').trim(),
            description = g.overview,
            developer = g.developer,
            publisher = g.publisher,
            media =
                MediaLinks(
                    cover = first(LbImageKind.BOX_FRONT, LbImageKind.BOX_FRONT_RECONSTRUCTED),
                    hero = first(LbImageKind.BACKGROUND, LbImageKind.BANNER),
                    logo = first(LbImageKind.LOGO),
                    screenshot = first(LbImageKind.SCREENSHOT),
                ),
        )
    }

    /** The pictures of a game as (kind, link), North American and world pictures first. */
    private fun pictures(gameId: Long): List<Pair<Int, String>> =
        db.images(gameId).sortedBy { regionRank(it.third) }.map { it.first to IMAGES + it.second }

    private fun regionRank(region: String) =
        when (region) {
            "North America", "United States", "World", "" -> 0
            "Europe", "United Kingdom" -> 1
            else -> 2
        }

    override fun searchGames(query: String, system: dev.yggdrasil.core.data.scan.SystemDef?): List<ScrapeCandidate> {
        val norm = normalizeTitle(query)
        if (norm.isEmpty()) return emptyList()
        return db.search(norm, LaunchBoxPlatforms.of(system?.id), SEARCH_LIMIT).map {
            ScrapeCandidate(it.id.toString(), it.name, it.year, id, it.platform)
        }
    }

    override fun artFor(providerGameId: String, anyShape: Boolean): List<ArtOption> {
        val kinds =
            mapOf(
                LbImageKind.BOX_FRONT to MediaKind.Cover,
                LbImageKind.BOX_FRONT_RECONSTRUCTED to MediaKind.Cover,
                LbImageKind.BACKGROUND to MediaKind.Hero,
                LbImageKind.BANNER to MediaKind.Hero,
                LbImageKind.LOGO to MediaKind.Logo,
                LbImageKind.SCREENSHOT to MediaKind.Screenshot,
            )
        val id = providerGameId.toLongOrNull() ?: return emptyList()
        return pictures(id).mapNotNull { (kind, url) -> kinds[kind]?.let { ArtOption(it, url, "LaunchBox") } }
    }

    override fun matchGame(providerGameId: String, title: String): ScrapeOutcome {
        val game = providerGameId.toLongOrNull()?.let { db.byId(it) } ?: return ScrapeOutcome.NotFound
        return ScrapeOutcome.Found(match(game))
    }

    private companion object {
        const val IMAGES = "https://images.launchbox-app.com/"
        const val SEARCH_LIMIT = 8
    }
}
