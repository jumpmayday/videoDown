package com.videoplay.app.ui.folder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.videoplay.app.data.VideoLibraryRepository
import com.videoplay.app.data.db.PlaybackProgressEntity
import com.videoplay.app.domain.VideoItem
import com.videoplay.app.domain.VideoSort
import com.videoplay.app.ui.util.isCompleted
import com.videoplay.app.ui.util.progressFraction
import com.videoplay.app.ui.components.WatchHistoryEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class VideoRowUi(
    val video: VideoItem,
    val progress: Float,
    val resume: Boolean,
    val completed: Boolean,
    val positionMs: Long = 0L
)

data class FolderUiState(
    val title: String = "",
    val videos: List<VideoRowUi> = emptyList(),
    val query: String = "",
    val sort: VideoSort = VideoSort.EPISODE,
    val gridView: Boolean = false,
    val watchHistory: List<com.videoplay.app.ui.components.WatchHistoryEntry> = emptyList()
)

class FolderViewModel(
    private val bucketId: String,
    private val library: VideoLibraryRepository = VideoLibraryRepository()
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(VideoSort.EPISODE)
    private val gridView = MutableStateFlow(false)

    private val progressByKey = library.progressMap.map { list ->
        list.associateBy { it.pathKey }
    }

    private data class Filters(val query: String, val sort: VideoSort, val gridView: Boolean)

    private val filters = combine(query, sort, gridView) { q, s, g -> Filters(q, s, g) }

    val uiState: StateFlow<FolderUiState> = combine(
        library.videos,
        library.progressMap,
        filters
    ) { videos, progressList, f ->
        val progressMap = progressList.associateBy { it.pathKey }
        val rows = library.videosInFolder(bucketId, f.sort, f.query).map { video ->
            val key = video.uri.toString()
            val p: PlaybackProgressEntity? = progressMap[key]
            val fraction = if (p != null) progressFraction(p.positionMs, p.durationMs) else 0f
            val done = p != null && isCompleted(p.positionMs, p.durationMs)
            val resume = p != null && p.positionMs > 3_000 && !done
            VideoRowUi(
                video = video,
                progress = fraction,
                resume = resume,
                completed = done,
                positionMs = p?.positionMs ?: 0L
            )
        }
        val history = progressList
            .sortedByDescending { it.updatedAt }
            .mapNotNull { p ->
                videos.find { it.uri.toString() == p.pathKey && it.bucketId == bucketId }?.let { video ->
                    WatchHistoryEntry(video, p.positionMs, p.updatedAt)
                }
            }
            .take(30)
        FolderUiState(
            title = library.folderName(bucketId),
            videos = rows,
            query = f.query,
            sort = f.sort,
            gridView = f.gridView,
            watchHistory = history
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FolderUiState())

    fun setQuery(value: String) {
        query.value = value
    }

    fun setSort(value: VideoSort) {
        sort.value = value
    }

    fun toggleGridView() {
        gridView.update { !it }
    }

    companion object {
        fun factory(bucketId: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return FolderViewModel(bucketId) as T
                }
            }
    }
}
