package com.videoplay.app.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playback_progress")
data class PlaybackProgressEntity(
    @PrimaryKey val pathKey: String,
    val positionMs: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val modifiedSec: Long,
    val speed: Float,
    val updatedAt: Long
)

@Dao
interface PlaybackProgressDao {
    @Query("SELECT * FROM playback_progress")
    fun observeAll(): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE pathKey = :key LIMIT 1")
    suspend fun get(key: String): PlaybackProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlaybackProgressEntity)

    @Query("DELETE FROM playback_progress WHERE pathKey = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM playback_progress")
    suspend fun clearAll()
}

enum class DownloadStatus {
    QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELED
}

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val mimeHint: String,
    val status: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val localPath: String?,
    val errorMessage: String?,
    val createdAt: Long,
    val updatedAt: Long,
    /** 下载媒体时的 Referer，CDN 常校验来源页 */
    val referer: String = "",
    /** 自动重试次数 */
    val retryCount: Int = 0
)

@Dao
interface DownloadTaskDao {
    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    suspend fun get(id: String): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE localPath = :path LIMIT 1")
    suspend fun findByLocalPath(path: String): DownloadTaskEntity?

    @Query(
        """
        SELECT * FROM download_tasks
        WHERE status = 'COMPLETED' AND title = :title
        ORDER BY updatedAt DESC
        LIMIT 1
        """
    )
    suspend fun findCompletedByTitle(title: String): DownloadTaskEntity?

    @Query(
        """
        SELECT * FROM download_tasks
        WHERE status IN ('QUEUED', 'RUNNING', 'PAUSED')
        ORDER BY createdAt ASC
        """
    )
    suspend fun getActive(): List<DownloadTaskEntity>

    @Query(
        """
        SELECT * FROM download_tasks
        WHERE status = 'FAILED' AND retryCount < :maxRetry
        ORDER BY updatedAt ASC
        """
    )
    suspend fun getRetryableFailed(maxRetry: Int): List<DownloadTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadTaskEntity)

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM download_tasks WHERE status = 'COMPLETED'")
    suspend fun clearCompleted()
}

@Entity(tableName = "sniff_history")
data class SniffHistoryEntity(
    @PrimaryKey val url: String,
    val title: String,
    val visitedAt: Long
)

@Dao
interface SniffHistoryDao {
    @Query("SELECT * FROM sniff_history ORDER BY visitedAt DESC LIMIT 50")
    fun observeAll(): Flow<List<SniffHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SniffHistoryEntity)

    @Query("DELETE FROM sniff_history WHERE url = :url")
    suspend fun delete(url: String)

    @Query("DELETE FROM sniff_history")
    suspend fun clearAll()
}

@Database(
    entities = [PlaybackProgressEntity::class, DownloadTaskEntity::class, SniffHistoryEntity::class],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun playbackProgressDao(): PlaybackProgressDao
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun sniffHistoryDao(): SniffHistoryDao
}
