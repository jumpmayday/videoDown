package com.videoplay.app.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.videoplay.app.VideoPlayApp
import com.videoplay.app.data.VideoLibraryRepository
import com.videoplay.app.data.db.DownloadTaskEntity
import com.videoplay.app.data.db.PlaybackProgressEntity
import com.videoplay.app.domain.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerUiState(
    val video: VideoItem? = null,
    val siblings: List<VideoItem> = emptyList(),
    /** 嗅探下载任务（含原始下载地址）；非嗅探视频为 null */
    val sniffDownload: DownloadTaskEntity? = null
)

class PlayerViewModel(
    private val initialVideoId: Long,
    private val library: VideoLibraryRepository = VideoLibraryRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var lastSaveAt = 0L

    init {
        open(initialVideoId)
    }

    fun open(videoId: Long) {
        val video = library.findVideo(videoId) ?: return
        _uiState.value = PlayerUiState(
            video = video,
            siblings = library.siblings(video),
            sniffDownload = null
        )
        resolveSniffDownload(video)
    }

    private fun resolveSniffDownload(video: VideoItem) {
        viewModelScope.launch {
            val dao = VideoPlayApp.instance.database.downloadTaskDao()
            val path = video.uri.toString()
            val matched = dao.findByLocalPath(path)
                ?: dao.findCompletedByTitle(video.displayName)
            _uiState.update { it.copy(sniffDownload = matched) }
        }
    }

    fun previous(): VideoItem? {
        val state = _uiState.value
        val video = state.video ?: return null
        val idx = state.siblings.indexOfFirst { it.id == video.id }
        return state.siblings.getOrNull(idx - 1)?.also { open(it.id) }
    }

    fun next(): VideoItem? {
        val state = _uiState.value
        val video = state.video ?: return null
        val idx = state.siblings.indexOfFirst { it.id == video.id }
        return state.siblings.getOrNull(idx + 1)?.also { open(it.id) }
    }

    suspend fun loadProgress(): PlaybackProgressEntity? {
        val video = _uiState.value.video ?: return null
        return library.getProgress(video.uri.toString())
    }

    fun saveProgress(positionMs: Long, durationMs: Long, speed: Float) {
        val video = _uiState.value.video ?: return
        viewModelScope.launch {
            library.saveProgress(video, positionMs, durationMs.coerceAtLeast(1), speed)
        }
    }

    fun maybeAutosave(positionMs: Long, durationMs: Long, speed: Float) {
        val now = System.currentTimeMillis()
        if (now - lastSaveAt < AUTOSAVE_INTERVAL_MS) return
        lastSaveAt = now
        saveProgress(positionMs, durationMs, speed)
    }

    companion object {
        private const val AUTOSAVE_INTERVAL_MS = 5000L

        fun factory(videoId: Long): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return PlayerViewModel(videoId) as T
                }
            }
    }
}
