package com.videoplay.app.data

import com.videoplay.app.VideoPlayApp
import com.videoplay.app.data.db.PlaybackProgressEntity
import com.videoplay.app.data.download.HlsDurationResolver
import com.videoplay.app.data.prefs.AppSettings
import com.videoplay.app.domain.FolderItem
import com.videoplay.app.domain.FolderSort
import com.videoplay.app.domain.VideoItem
import com.videoplay.app.domain.VideoSort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class VideoLibraryRepository(
    private val app: VideoPlayApp = VideoPlayApp.instance
) {
    private val scanner get() = app.mediaStoreScanner
    private val settingsRepo get() = app.settingsRepository
    private val progressDao get() = app.database.playbackProgressDao()

    /**
     * 关键点：Home/Folders 使用了不同的 `VideoLibraryRepository()` 实例。
     * 如果扫描结果只保存在实例字段里，Folder 页面永远拿不到数据（状态为空列表）。
     * 因此这里把 MediaStore 扫描/聚合后的列表改为全局共享状态。
     */
    companion object {
        private val sharedVideos = MutableStateFlow<List<VideoItem>>(emptyList())
        private val sharedFolders = MutableStateFlow<List<FolderItem>>(emptyList())
        private val sharedScanning = MutableStateFlow(false)
        private val sharedLastScanMessage = MutableStateFlow<String?>(null)
    }

    val videos: StateFlow<List<VideoItem>> get() = sharedVideos.asStateFlow()
    val folders: StateFlow<List<FolderItem>> get() = sharedFolders.asStateFlow()
    val scanning: StateFlow<Boolean> get() = sharedScanning.asStateFlow()
    val lastScanMessage: StateFlow<String?> get() = sharedLastScanMessage.asStateFlow()

    val progressMap: Flow<List<PlaybackProgressEntity>> = progressDao.observeAll()

    suspend fun refresh(manual: Boolean = false): ScanDelta {
        sharedScanning.value = true
        return try {
            val settings: AppSettings = settingsRepo.settings.first()
            val previousIds = sharedVideos.value.map { it.id }.toSet()
            // 先按 0 时长阈值扫描，避免拼接 TS 被 MediaStore 误扫成十几秒后被误过滤
            val scanned = scanner.scanVideos(
                minSizeBytes = settings.minSizeBytes,
                minDurationMs = 0L
            )
            val withTrustedDuration = applyTrustedDurations(scanned)
                .filter { it.durationMs >= settings.minDurationMs }
            val newIds = withTrustedDuration.map { it.id }.toSet()
            val added = (newIds - previousIds).size
            val removed = (previousIds - newIds).size
            sharedVideos.value = withTrustedDuration
            sharedFolders.value = scanner.aggregateFolders(withTrustedDuration)
            val msg = if (manual) {
                "手动刷新完成 · 新增 $added · 移除 $removed"
            } else {
                "进入已自动扫描 · 新增 $added · 移除 $removed"
            }
            sharedLastScanMessage.value = msg
            ScanDelta(added, removed, msg)
        } finally {
            sharedScanning.value = false
        }
    }

    fun clearScanMessage() {
        sharedLastScanMessage.value = null
    }

    fun foldersSorted(sort: FolderSort, query: String): List<FolderItem> {
        val filtered = if (query.isBlank()) {
            sharedFolders.value
        } else {
            sharedFolders.value.filter { it.bucketName.contains(query, ignoreCase = true) }
        }
        return scanner.sortFolders(filtered, sort)
    }

    fun videosInFolder(bucketId: String, sort: VideoSort, query: String): List<VideoItem> {
        val filtered = sharedVideos.value.filter { it.bucketId == bucketId }.let { list ->
            if (query.isBlank()) list
            else list.filter { it.displayName.contains(query, ignoreCase = true) }
        }
        return scanner.sortVideos(filtered, sort)
    }

    fun folderName(bucketId: String): String {
        return sharedFolders.value.find { it.bucketId == bucketId }?.bucketName ?: "文件夹"
    }

    fun findVideo(videoId: Long): VideoItem? = sharedVideos.value.find { it.id == videoId }

    /**
     * MediaStore 对拼接 TS（video/mp2t）常把整片扫成十几秒。
     * 用下载任务里记录的 EXTINF 总时长覆盖；缺失时按文件大小启发式回查 m3u8。
     */
    private suspend fun applyTrustedDurations(videos: List<VideoItem>): List<VideoItem> {
        val dao = app.database.downloadTaskDao()
        val completed = dao.getCompletedWithPath()
        if (completed.isEmpty()) return videos
        val byPath = completed
            .filter { !it.localPath.isNullOrBlank() }
            .associateBy { it.localPath!! }

        return videos.map { video ->
            val key = video.uri.toString()
            val task = byPath[key] ?: return@map video
            var trusted = task.durationMs
            if (trusted <= 0L && looksLikeBrokenDuration(video) &&
                (task.url.contains("m3u8", true) || task.mimeHint.contains("m3u8", true))
            ) {
                trusted = HlsDurationResolver.resolveMs(task.url, task.referer)
                if (trusted > 0L) {
                    dao.upsert(
                        task.copy(
                            durationMs = trusted,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            if (trusted > video.durationMs) {
                video.copy(durationMs = trusted)
            } else {
                video
            }
        }
    }

    private fun looksLikeBrokenDuration(video: VideoItem): Boolean {
        // 大文件却只有极短时长：几乎一定是 MediaStore 误扫拼接 TS
        val short = video.durationMs in 1L until 60_000L
        val large = video.sizeBytes >= 80L * 1024L * 1024L
        val tsLike = video.mimeType.contains("mp2t", true) ||
            video.displayName.endsWith(".ts", true)
        return short && (large || tsLike)
    }

    fun siblings(video: VideoItem): List<VideoItem> {
        return scanner.sortVideos(
            sharedVideos.value.filter { it.bucketId == video.bucketId },
            VideoSort.EPISODE
        )
    }

    suspend fun saveProgress(
        video: VideoItem,
        positionMs: Long,
        durationMs: Long,
        speed: Float
    ) {
        progressDao.upsert(
            PlaybackProgressEntity(
                pathKey = video.uri.toString(),
                positionMs = positionMs,
                durationMs = durationMs,
                sizeBytes = video.sizeBytes,
                modifiedSec = video.dateModifiedSec,
                speed = speed,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getProgress(pathKey: String): PlaybackProgressEntity? = progressDao.get(pathKey)

    suspend fun deleteVideos(ids: Collection<Long>): Int {
        var deleted = 0
        for (id in ids) {
            val video = findVideo(id) ?: continue
            val deletedRows = app.contentResolver.delete(video.uri, null, null)
            if (deletedRows > 0) {
                progressDao.delete(video.uri.toString())
                deleted++
            }
        }
        if (deleted > 0) refresh(manual = true)
        return deleted
    }

    suspend fun clearProgress() {
        progressDao.clearAll()
    }

    suspend fun deleteProgress(pathKey: String) {
        progressDao.delete(pathKey)
    }
}

data class ScanDelta(
    val added: Int,
    val removed: Int,
    val message: String
)
