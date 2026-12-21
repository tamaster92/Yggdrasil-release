package dev.yggdrasil.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** What the scrapers found for one game. A row with status "notfound" records that a lookup was made and found nothing. */
@Entity(tableName = "scrapes")
data class ScrapeEntity(
    @PrimaryKey val gameId: String,
    val provider: String,
    val providerGameId: String,
    val title: String,
    val year: Int,
    val genre: String,
    val description: String,
    val coverUrl: String?,
    val heroUrl: String?,
    val logoUrl: String?,
    val screenshotUrl: String?,
    val videoUrl: String?,
    val status: String,
    val scrapedAt: Long,
    @ColumnInfo(defaultValue = "''") val developer: String = "",
    @ColumnInfo(defaultValue = "''") val publisher: String = "",
    @ColumnInfo(defaultValue = "''") val released: String = "",
    /** When the developer, publisher and release date were last looked for; 0 for a game scraped before they were kept. */
    @ColumnInfo(defaultValue = "0") val detailsAt: Long = 0,
)

@Dao
interface ScrapeDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(scrape: ScrapeEntity)

    @Query("SELECT * FROM scrapes")
    fun observeAll(): Flow<List<ScrapeEntity>>

    @Query("SELECT * FROM scrapes WHERE gameId = :id")
    suspend fun get(id: String): ScrapeEntity?

    /** Games with no lookup yet, or found but not yet downloaded (a run that was stopped half way). */
    @Query(
        "SELECT g.id FROM games g LEFT JOIN scrapes s ON s.gameId = g.id " +
            "WHERE s.gameId IS NULL OR s.status = 'found' ORDER BY g.systemId, g.title",
    )
    suspend fun pending(): List<String>

    @Query("SELECT COUNT(*) FROM scrapes WHERE status = 'ready'")
    suspend fun readyCount(): Int

    @Query("SELECT COUNT(*) FROM scrapes WHERE status IN ('ready', 'notfound')")
    fun observeDone(): Flow<Int>

    @Query("UPDATE scrapes SET developer = :developer, publisher = :publisher, released = :released, detailsAt = :at WHERE gameId = :id")
    suspend fun setDetails(id: String, developer: String, publisher: String, released: String, at: Long)

    @Query("UPDATE scrapes SET status = :status WHERE gameId = :id")
    suspend fun setStatus(id: String, status: String)

    /** After the media cache is cleared, found games need their art fetched again. */
    @Query("UPDATE scrapes SET status = 'found' WHERE status = 'ready'")
    suspend fun markAllNeedDownload()

    /** Lets the next run try games that found no match, for example after a new key or a ScreenScraper update. */
    @Query("DELETE FROM scrapes WHERE status = 'notfound'")
    suspend fun forgetMisses()
}

/** Adds the scrapes table without touching favourites, playtime or sessions. */
val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `scrapes` (`gameId` TEXT NOT NULL, `provider` TEXT NOT NULL, " +
                    "`providerGameId` TEXT NOT NULL, `title` TEXT NOT NULL, `year` INTEGER NOT NULL, `genre` TEXT NOT NULL, " +
                    "`description` TEXT NOT NULL, `coverUrl` TEXT, `heroUrl` TEXT, `logoUrl` TEXT, `screenshotUrl` TEXT, " +
                    "`videoUrl` TEXT, `status` TEXT NOT NULL, `scrapedAt` INTEGER NOT NULL, PRIMARY KEY(`gameId`))",
            )
        }
    }

/** What was typed on Edit details. A null field is not overridden and shows what the scrapers found. */
@Entity(tableName = "game_edits")
data class GameEditEntity(
    @PrimaryKey val gameId: String,
    val title: String?,
    val genre: String?,
    val developer: String?,
    val publisher: String?,
    val released: String?,
    val description: String?,
)

@Dao
interface GameEditDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(edit: GameEditEntity)

    @Query("SELECT * FROM game_edits")
    fun observeAll(): Flow<List<GameEditEntity>>

    @Query("SELECT * FROM game_edits WHERE gameId = :id")
    suspend fun get(id: String): GameEditEntity?

    @Query("DELETE FROM game_edits WHERE gameId = :id")
    suspend fun delete(id: String)
}
