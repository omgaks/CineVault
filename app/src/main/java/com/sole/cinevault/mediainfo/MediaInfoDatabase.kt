package com.sole.cinevault.mediainfo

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

/**
 * B12-18: one inspected record per file, keyed by path like every other per-file store. A new
 * database of its own, so no existing data is migrated or touched. The record is a JSON blob:
 * a later reader version is re-inspected (see [MediaInfoRecord.matches]) instead of migrated.
 */
@Entity(tableName = "media_info")
data class MediaInfoEntity(@PrimaryKey val videoPath: String, val json: String)

@Dao
interface MediaInfoDao {
    @Query("SELECT * FROM media_info")
    suspend fun getAll(): List<MediaInfoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MediaInfoEntity)

    @Query("DELETE FROM media_info WHERE videoPath = :path")
    suspend fun delete(path: String)
}

@Database(entities = [MediaInfoEntity::class], version = 1, exportSchema = false)
abstract class MediaInfoDatabase : RoomDatabase() {
    abstract fun mediaInfoDao(): MediaInfoDao

    companion object {
        @Volatile private var INSTANCE: MediaInfoDatabase? = null

        fun getInstance(context: Context): MediaInfoDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, MediaInfoDatabase::class.java, "cinevault_media_info.db")
                .build().also { INSTANCE = it }
        }
    }
}
