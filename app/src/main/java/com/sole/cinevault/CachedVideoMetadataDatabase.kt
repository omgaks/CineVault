package com.sole.cinevault.metadata

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.sole.cinevault.CastEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val AUTOMATIC_ARTWORK_RETRY_COOLDOWN_MS = 24L * 60L * 60L * 1000L

@Entity(tableName = "artwork_preferences")
data class ArtworkPreference(
    @PrimaryKey val videoPath: String,
    val manualPosterUrl: String? = null,
    val manualBackdropUrl: String? = null,
    val lastAutomaticAttemptAt: Long = 0L,
    val fileName: String? = null
)

@Dao
interface CachedVideoMetadataDao {
    @Query("SELECT * FROM cached_video_metadata WHERE videoPath = :videoPath")
    suspend fun getByPath(videoPath: String): CachedVideoMetadata?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: CachedVideoMetadata)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(metadata: List<CachedVideoMetadata>)
    @Query("SELECT * FROM cached_video_metadata")
    suspend fun getAll(): List<CachedVideoMetadata>
    @Query("DELETE FROM cached_video_metadata")
    suspend fun clearAll()
    @Query("DELETE FROM cached_video_metadata WHERE videoPath = :videoPath")
    suspend fun deleteByPath(videoPath: String)
}

@Dao
interface ArtworkPreferenceDao {
    @Query("SELECT * FROM artwork_preferences WHERE videoPath = :videoPath")
    suspend fun getByPath(videoPath: String): ArtworkPreference?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preference: ArtworkPreference)
    @Query("SELECT * FROM artwork_preferences WHERE fileName = :fileName AND (manualPosterUrl IS NOT NULL OR manualBackdropUrl IS NOT NULL) LIMIT 2")
    suspend fun getByFileName(fileName: String): List<ArtworkPreference>
    @Query("SELECT * FROM artwork_preferences WHERE manualPosterUrl IS NOT NULL OR manualBackdropUrl IS NOT NULL")
    suspend fun getAllManual(): List<ArtworkPreference>

    @Query("DELETE FROM artwork_preferences WHERE videoPath = :videoPath")
    suspend fun deleteByPath(videoPath: String)
    @Query("DELETE FROM artwork_preferences")
    suspend fun clearAll()
    @Query("UPDATE artwork_preferences SET lastAutomaticAttemptAt = 0")
    suspend fun resetAutomaticAttemptTimestamps()
}

suspend fun canAttemptAutomaticArtwork(context: Context, videoPath: String): Boolean =
    withContext(Dispatchers.IO) {
        val saved = CachedVideoMetadataDatabase.getInstance(context).artworkPreferenceDao().getByPath(videoPath)
        saved == null || System.currentTimeMillis() - saved.lastAutomaticAttemptAt >= AUTOMATIC_ARTWORK_RETRY_COOLDOWN_MS
    }

suspend fun recordAutomaticArtworkAttempt(context: Context, videoPath: String) =
    withContext(Dispatchers.IO) {
        val dao = CachedVideoMetadataDatabase.getInstance(context).artworkPreferenceDao()
        val existing = dao.getByPath(videoPath)
        dao.upsert((existing ?: ArtworkPreference(videoPath = videoPath)).copy(lastAutomaticAttemptAt = System.currentTimeMillis()))
    }

suspend fun loadArtworkPreference(context: Context, videoPath: String, fileName: String? = null): ArtworkPreference? =
    withContext(Dispatchers.IO) {
        val dao = CachedVideoMetadataDatabase.getInstance(context).artworkPreferenceDao()
        val byPath = dao.getByPath(videoPath)
        if (byPath != null && (byPath.manualPosterUrl != null || byPath.manualBackdropUrl != null)) return@withContext byPath
        // The same file reached by a new address: reuse the choice saved under its (unique) name.
        if (fileName != null && fileName.length >= 12) {
            val byName = dao.getByFileName(fileName)
            if (byName.size == 1) {
                val healed = byName[0].copy(videoPath = videoPath)
                dao.upsert(healed)
                return@withContext healed
            }
        }
        byPath
    }

suspend fun clearManualArtworkChoices(context: Context, videoPath: String) =
    withContext(Dispatchers.IO) {
        CachedVideoMetadataDatabase.getInstance(context).artworkPreferenceDao().deleteByPath(videoPath)
    }

suspend fun saveManualArtworkChoice(context: Context, videoPath: String, kind: ArtworkKind, url: String?, fileName: String? = null) =
    withContext(Dispatchers.IO) {
        val dao = CachedVideoMetadataDatabase.getInstance(context).artworkPreferenceDao()
        val existing = dao.getByPath(videoPath) ?: ArtworkPreference(videoPath = videoPath)
        val previous = when (kind) {
            ArtworkKind.POSTER -> existing.manualPosterUrl
            ArtworkKind.BACKDROP -> existing.manualBackdropUrl
        }
        val updated = when (kind) {
            ArtworkKind.POSTER -> existing.copy(manualPosterUrl = url, fileName = fileName ?: existing.fileName)
            ArtworkKind.BACKDROP -> existing.copy(manualBackdropUrl = url, fileName = fileName ?: existing.fileName)
        }
        dao.upsert(updated)
        // Never a one-way door: the choice just replaced stays restorable.
        rememberReplacedArtwork(context, videoPath, kind, previous, url)
    }

suspend fun applyManualArtworkPreference(
    context: Context,
    item: com.sole.cinevault.VideoWithMetadata
): com.sole.cinevault.VideoWithMetadata = withContext(Dispatchers.IO) {
    // The person's own match first, then their own poster and backdrop on top of it.
    val matched = findManualMatch(context, item.video.path, item.video.name)
        ?.let { applyManualMatchTo(item, it) } ?: item
    val preference = loadArtworkPreference(context, item.video.path, item.video.name) ?: return@withContext matched
    matched.copy(
        posterUrl = preference.manualPosterUrl ?: matched.posterUrl,
        backdropUrl = preference.manualBackdropUrl ?: matched.backdropUrl
    )
}

class MetadataTypeConverters {
    private val gson = Gson()

    @TypeConverter
    fun fromStringList(value: List<String>?): String? = value?.let { gson.toJson(it) }

    @TypeConverter
    fun toStringList(value: String?): List<String>? {
        if (value == null) return null
        return try { gson.fromJson(value, object : TypeToken<List<String>>() {}.type) }
        catch (_: Exception) { null }
    }

    @TypeConverter
    fun fromCastEntryList(value: List<CastEntry>?): String? = value?.let { gson.toJson(it) }

    @TypeConverter
    fun toCastEntryList(value: String?): List<CastEntry>? {
        if (value == null) return null
        return try { gson.fromJson(value, object : TypeToken<List<CastEntry>>() {}.type) }
        catch (_: Exception) { null }
    }
}

@Database(
    entities = [CachedVideoMetadata::class, ArtworkPreference::class, AnimationMetadata::class, ManualMatch::class],
    version = 4,
    exportSchema = false
)
@TypeConverters(MetadataTypeConverters::class)
abstract class CachedVideoMetadataDatabase : RoomDatabase() {
    abstract fun cachedVideoMetadataDao(): CachedVideoMetadataDao
    abstract fun artworkPreferenceDao(): ArtworkPreferenceDao
    abstract fun animationMetadataDao(): AnimationMetadataDao
    abstract fun manualMatchDao(): ManualMatchDao

    companion object {
        @Volatile private var INSTANCE: CachedVideoMetadataDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `artwork_preferences` (
                        `videoPath` TEXT NOT NULL,
                        `manualPosterUrl` TEXT,
                        `manualBackdropUrl` TEXT,
                        `lastAutomaticAttemptAt` INTEGER NOT NULL,
                        PRIMARY KEY(`videoPath`)
                    )
                """.trimIndent())
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `animation_metadata` (
                        `videoPath` TEXT NOT NULL,
                        `tmdbId` INTEGER,
                        `originalLanguage` TEXT,
                        `keywords` TEXT,
                        `subtype` TEXT,
                        `confidence` REAL,
                        `source` TEXT,
                        `evidence` TEXT,
                        `classifierVersion` INTEGER NOT NULL DEFAULT 0,
                        `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`videoPath`)
                    )
                """.trimIndent())
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `artwork_preferences` ADD COLUMN `fileName` TEXT")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `manual_matches` (
                        `videoPath` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `tmdbId` INTEGER NOT NULL,
                        `type` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `subtitle` TEXT,
                        `posterUrl` TEXT,
                        `backdropUrl` TEXT,
                        `overview` TEXT,
                        `rating` REAL,
                        `imdbRating` TEXT,
                        `rottenTomatoesRating` TEXT,
                        PRIMARY KEY(`videoPath`)
                    )
                """.trimIndent())
            }
        }

        fun getInstance(context: Context): CachedVideoMetadataDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CachedVideoMetadataDatabase::class.java,
                    "cinevault_metadata.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
