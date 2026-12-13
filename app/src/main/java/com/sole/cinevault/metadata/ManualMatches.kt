package com.sole.cinevault.metadata

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.sole.cinevault.VideoWithMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A match the person chose by hand (Fix Match, Metadata Studio). It lives in its own table,
 * apart from the downloaded matches, so no automatic lookup, repair or cache refresh can replace
 * it. It is applied on top of everything else and removed only when the film is deleted.
 * [subtitle] is null for series episodes: each episode keeps its own "S01E02 • name" line.
 */
@Entity(tableName = "manual_matches")
data class ManualMatch(
    @PrimaryKey val videoPath: String,
    val fileName: String,
    val tmdbId: Int,
    val type: String,
    val title: String,
    val subtitle: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val overview: String?,
    val rating: Double?,
    val imdbRating: String?,
    val rottenTomatoesRating: String?,
)

@Dao
interface ManualMatchDao {
    @Query("SELECT * FROM manual_matches WHERE videoPath = :videoPath")
    suspend fun getByPath(videoPath: String): ManualMatch?

    @Query("SELECT * FROM manual_matches WHERE fileName = :fileName LIMIT 2")
    suspend fun getByFileName(fileName: String): List<ManualMatch>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(match: ManualMatch)

    @Query("SELECT * FROM manual_matches")
    suspend fun getAll(): List<ManualMatch>

    @Query("DELETE FROM manual_matches WHERE videoPath = :videoPath")
    suspend fun deleteByPath(videoPath: String)
}

/** Names this short are shared by many unrelated files ("E01.mp4"), so they are never matched by name. */
private const val MIN_NAME_LENGTH_FOR_NAME_LOOKUP = 12

/**
 * The manual match for a file. Found by its path; if the path is new (the app reached the same
 * file by a different address) a match saved under the same, unique file name is found and
 * saved under the new path too.
 */
suspend fun findManualMatch(context: Context, videoPath: String, fileName: String): ManualMatch? =
    withContext(Dispatchers.IO) {
        val dao = CachedVideoMetadataDatabase.getInstance(context).manualMatchDao()
        dao.getByPath(videoPath)?.let { return@withContext it }
        if (fileName.length < MIN_NAME_LENGTH_FOR_NAME_LOOKUP) return@withContext null
        val byName = dao.getByFileName(fileName)
        if (byName.size != 1) return@withContext null
        val healed = byName[0].copy(videoPath = videoPath)
        dao.upsert(healed)
        healed
    }

/** Remembers [item]'s current match as the person's own choice. */
suspend fun saveManualMatch(context: Context, item: VideoWithMetadata) =
    withContext(Dispatchers.IO) {
        val tmdbId = item.tmdbId ?: return@withContext
        if (tmdbId <= 0) return@withContext
        CachedVideoMetadataDatabase.getInstance(context).manualMatchDao().upsert(
            ManualMatch(
                videoPath = item.video.path,
                fileName = item.video.name,
                tmdbId = tmdbId,
                type = item.type,
                title = item.title,
                subtitle = if (item.type == "tv") null else item.subtitle,
                posterUrl = item.posterUrl,
                backdropUrl = item.backdropUrl,
                overview = item.overview,
                rating = item.rating,
                imdbRating = item.imdbRating,
                rottenTomatoesRating = item.rottenTomatoesRating,
            )
        )
    }

suspend fun deleteManualMatch(context: Context, videoPath: String) =
    withContext(Dispatchers.IO) {
        CachedVideoMetadataDatabase.getInstance(context).manualMatchDao().deleteByPath(videoPath)
    }

/** Puts the person's own choice over [item]. Anything the choice does not carry stays as it was. */
internal fun applyManualMatchTo(item: VideoWithMetadata, manual: ManualMatch): VideoWithMetadata =
    item.copy(
        tmdbId = manual.tmdbId,
        type = manual.type,
        title = manual.title,
        subtitle = manual.subtitle ?: item.subtitle,
        posterUrl = manual.posterUrl ?: item.posterUrl,
        backdropUrl = manual.backdropUrl ?: item.backdropUrl,
        overview = manual.overview ?: item.overview,
        rating = manual.rating ?: item.rating,
        imdbRating = manual.imdbRating ?: item.imdbRating,
        rottenTomatoesRating = manual.rottenTomatoesRating ?: item.rottenTomatoesRating,
    )
