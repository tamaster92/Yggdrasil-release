package dev.yggdrasil.core.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "games")
data class GameEntity(
    @PrimaryKey val id: String,
    val title: String,
    val systemId: String,
    val path: String,
    val sizeBytes: Long,
    val modified: Long,
    val favourite: Boolean = false,
    val hidden: Boolean = false,
    val playtimeMinutes: Int = 0,
    val lastPlayedAt: Long? = null,
)

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: String,
    val startedAt: Long,
    val seconds: Int,
)

@Suppress("TooManyFunctions")
/** A game id and where its file is, for deciding which games a rescan may remove. */
data class IdPath(val id: String, val path: String)

@Dao
@Suppress("TooManyFunctions")
interface GameDao {
    @Query("SELECT * FROM games")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT COUNT(*) FROM games")
    fun observeCount(): Flow<Int>

    @Query("SELECT id FROM games")
    suspend fun ids(): List<String>

    @Query("SELECT id, path FROM games")
    suspend fun idsAndPaths(): List<IdPath>

    @Query("SELECT id, path FROM games WHERE systemId = :systemId")
    suspend fun idsAndPathsFor(systemId: String): List<IdPath>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(games: List<GameEntity>)

    /** A rescan refreshes what the disk says and leaves favourites, hidden and playtime alone. */
    @Query("UPDATE games SET title = :title, path = :path, sizeBytes = :size, modified = :modified WHERE id = :id")
    suspend fun refresh(id: String, title: String, path: String, size: Long, modified: Long)

    @Query("DELETE FROM games WHERE id IN (:ids)")
    suspend fun delete(ids: List<String>)

    @Query("UPDATE games SET favourite = NOT favourite WHERE id = :id")
    suspend fun toggleFavourite(id: String)

    @Query("UPDATE games SET hidden = :hidden WHERE id = :id")
    suspend fun setHidden(id: String, hidden: Boolean)

    @Query("UPDATE games SET lastPlayedAt = :at WHERE id = :id")
    suspend fun markPlayed(id: String, at: Long)

    /** The game's total is always the sum of its sessions, so the two can never drift apart. */
    @Query("UPDATE games SET playtimeMinutes = (SELECT COALESCE(SUM(seconds), 0) / 60 FROM sessions WHERE gameId = :id) WHERE id = :id")
    suspend fun refreshPlaytime(id: String)

    @Query("SELECT * FROM sessions")
    suspend fun allSessions(): List<SessionEntity>

    /** One game per platform, for trying a scraper on a small sample. */
    @Query("SELECT id FROM games GROUP BY systemId")
    suspend fun oneEachSystem(): List<String>

    @Query("SELECT * FROM games")
    suspend fun allRows(): List<GameEntity>

    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun byId(id: String): GameEntity?

    @Insert
    suspend fun insertSession(session: SessionEntity)
}

/** A library game's RetroAchievements id. [how] is "hash", "name" or "manual". */
@Entity(tableName = "ra_matches")
data class RaMatchEntity(
    @PrimaryKey val gameId: String,
    val raGameId: Int,
    val raTitle: String,
    val how: String,
)

/** A cached copy of the person's progress in one RetroAchievements game. The achievements are kept as JSON in one column. */
@Entity(tableName = "ra_progress")
data class RaProgressEntity(
    @PrimaryKey val raGameId: Int,
    val title: String,
    val total: Int,
    val earned: Int,
    val points: Int,
    val earnedPoints: Int,
    val achievementsJson: String,
    val fetchedAt: Long,
)

@Dao
interface RaProgressDao {
    @Query("SELECT * FROM ra_progress WHERE raGameId = :id")
    suspend fun byId(id: Int): RaProgressEntity?

    @Query("SELECT * FROM ra_progress")
    fun observeAll(): Flow<List<RaProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: RaProgressEntity)

    @Query("DELETE FROM ra_progress")
    suspend fun clear()

    @Query("DELETE FROM ra_progress WHERE raGameId < 0")
    suspend fun clearSample()
}

@Dao
interface RaMatchDao {
    @Query("SELECT * FROM ra_matches")
    suspend fun all(): List<RaMatchEntity>

    @Query("SELECT * FROM ra_matches")
    fun observeAll(): Flow<List<RaMatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(match: RaMatchEntity)

    @Query("DELETE FROM ra_matches WHERE gameId = :gameId")
    suspend fun remove(gameId: String)

    @Query("DELETE FROM ra_matches")
    suspend fun clear()
}

@Database(
    entities = [
        GameEntity::class, SessionEntity::class, ScrapeEntity::class, RaMatchEntity::class, RaProgressEntity::class, GameEditEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class LibraryDb : RoomDatabase() {
    abstract fun games(): GameDao

    abstract fun raMatches(): RaMatchDao

    abstract fun raProgress(): RaProgressDao

    abstract fun scrapes(): ScrapeDao

    abstract fun edits(): GameEditDao
}

/** Sessions are kept in seconds, and time games already had before sessions were recorded becomes one session each. */
val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `sessions_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`gameId` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `seconds` INTEGER NOT NULL)",
            )
            db.execSQL("INSERT INTO sessions_new (gameId, startedAt, seconds) SELECT gameId, startedAt, minutes * 60 FROM sessions")
            db.execSQL(
                "INSERT INTO sessions_new (gameId, startedAt, seconds) " +
                    "SELECT id, COALESCE(lastPlayedAt, modified), playtimeMinutes * 60 FROM games WHERE playtimeMinutes > 0",
            )
            db.execSQL("DROP TABLE sessions")
            db.execSQL("ALTER TABLE sessions_new RENAME TO sessions")
        }
    }

/** Adds the table that holds each game's RetroAchievements match. */
val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `ra_matches` (`gameId` TEXT NOT NULL, `raGameId` INTEGER NOT NULL, " +
                    "`raTitle` TEXT NOT NULL, `how` TEXT NOT NULL, PRIMARY KEY(`gameId`))",
            )
        }
    }

/** Adds the cache of achievement progress. */
val MIGRATION_4_5 =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `ra_progress` (`raGameId` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                    "`total` INTEGER NOT NULL, `earned` INTEGER NOT NULL, `points` INTEGER NOT NULL, " +
                    "`earnedPoints` INTEGER NOT NULL, `achievementsJson` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`raGameId`))",
            )
        }
    }

/** Developer, publisher and release date kept with each scrape. */
val MIGRATION_5_6 =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `scrapes` ADD COLUMN `developer` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `scrapes` ADD COLUMN `publisher` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `scrapes` ADD COLUMN `released` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `scrapes` ADD COLUMN `detailsAt` INTEGER NOT NULL DEFAULT 0")
        }
    }

/** Edit details: what you typed for a game, kept apart from what the scrapers found so a rescrape never overwrites it. */
val MIGRATION_6_7 =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `game_edits` (`gameId` TEXT NOT NULL, `title` TEXT, `genre` TEXT, `developer` TEXT, " +
                    "`publisher` TEXT, `released` TEXT, `description` TEXT, PRIMARY KEY(`gameId`))",
            )
        }
    }
