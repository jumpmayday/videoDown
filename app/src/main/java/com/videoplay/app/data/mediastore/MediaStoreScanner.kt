package com.videoplay.app.data.mediastore

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.videoplay.app.domain.FolderItem
import com.videoplay.app.domain.FolderSort
import com.videoplay.app.domain.VideoItem
import com.videoplay.app.domain.VideoSort
import com.videoplay.app.domain.EpisodeSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreScanner(private val context: Context) {

    suspend fun scanVideos(
        minSizeBytes: Long,
        minDurationMs: Long
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.BUCKET_ID)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val videos = ArrayList<VideoItem>()
        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
            val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
            val relativeCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val size = cursor.getLong(sizeCol)
                val duration = cursor.getLong(durationCol)
                if (size < minSizeBytes || duration < minDurationMs) continue

                val dataPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                val relativePath = if (relativeCol >= 0) cursor.getString(relativeCol) else null
                if (shouldExclude(dataPath, relativePath)) continue

                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)
                val bucketId = cursor.getString(bucketIdCol) ?: "unknown"
                val bucketName = cursor.getString(bucketNameCol)?.ifBlank { null } ?: "未分类"

                videos += VideoItem(
                    id = id,
                    uri = uri,
                    displayName = cursor.getString(nameCol) ?: "video_$id",
                    bucketId = bucketId,
                    bucketName = bucketName,
                    sizeBytes = size,
                    durationMs = duration,
                    width = cursor.getInt(widthCol),
                    height = cursor.getInt(heightCol),
                    mimeType = cursor.getString(mimeCol).orEmpty(),
                    dateModifiedSec = cursor.getLong(modifiedCol),
                    relativePath = relativePath
                )
            }
        }
        videos
    }

    fun aggregateFolders(videos: List<VideoItem>): List<FolderItem> {
        return videos.groupBy { it.bucketId }.map { (bucketId, items) ->
            val first = items.first()
            FolderItem(
                bucketId = bucketId,
                bucketName = first.bucketName,
                videoCount = items.size,
                coverUri = items.maxByOrNull { it.dateModifiedSec }?.uri,
                totalSizeBytes = items.sumOf { it.sizeBytes },
                totalDurationMs = items.sumOf { it.durationMs },
                latestModifiedSec = items.maxOf { it.dateModifiedSec }
            )
        }
    }

    fun sortFolders(folders: List<FolderItem>, sort: FolderSort): List<FolderItem> {
        return when (sort) {
            FolderSort.NAME -> folders.sortedWith { a, b ->
                EpisodeSort.naturalCompare(a.bucketName, b.bucketName)
            }
            FolderSort.SIZE -> folders.sortedByDescending { it.totalSizeBytes }
            FolderSort.DURATION -> folders.sortedByDescending { it.totalDurationMs }
            FolderSort.MODIFIED -> folders.sortedByDescending { it.latestModifiedSec }
        }
    }

    fun sortVideos(videos: List<VideoItem>, sort: VideoSort): List<VideoItem> {
        return when (sort) {
            VideoSort.NAME -> videos.sortedWith { a, b ->
                EpisodeSort.naturalCompare(a.displayName, b.displayName)
            }
            VideoSort.EPISODE -> videos.sortedWith { a, b ->
                EpisodeSort.compare(a.displayName, b.displayName)
            }
            VideoSort.SIZE -> videos.sortedByDescending { it.sizeBytes }
            VideoSort.DURATION -> videos.sortedByDescending { it.durationMs }
            VideoSort.MODIFIED -> videos.sortedByDescending { it.dateModifiedSec }
        }
    }

    private fun shouldExclude(absolutePath: String, relativePath: String?): Boolean {
        val path = (relativePath ?: absolutePath).lowercase()
        if (path.contains("android/data") || path.contains("android/obb")) return true
        val segments = path.split('/', '\\')
        return segments.any { it.startsWith('.') && it.length > 1 }
    }
}
