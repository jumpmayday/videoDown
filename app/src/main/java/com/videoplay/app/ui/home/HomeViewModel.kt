package com.videoplay.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.videoplay.app.data.VideoLibraryRepository
import com.videoplay.app.domain.FolderItem
import com.videoplay.app.domain.FolderSort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import com.videoplay.app.ui.components.WatchHistoryEntry
import kotlinx.coroutines.launch

data class HomeUiState(
    val folders: List<FolderItem> = emptyList(),
    val query: String = "",
    val sort: FolderSort = FolderSort.NAME,
    val scanning: Boolean = false,
    val scanMessage: String? = null,
    val selectionMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val gridView: Boolean = false,
    val watchHistory: List<com.videoplay.app.ui.components.WatchHistoryEntry> = emptyList()
)

class HomeViewModel(
    private val library: VideoLibraryRepository = VideoLibraryRepository()
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(FolderSort.NAME)
    private val selectionMode = MutableStateFlow(false)
    private val selectedIds = MutableStateFlow<Set<String>>(emptySet())

    private val gridView = MutableStateFlow(false)

    private data class Filters(
        val query: String,
        val sort: FolderSort,
        val selectionMode: Boolean,
        val selectedIds: Set<String>,
        val gridView: Boolean
    )

    private val filters = combine(query, sort, selectionMode, selectedIds, gridView) { q, s, selMode, selected, grid ->
        Filters(q, s, selMode, selected, grid)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        combine(library.folders, library.videos, library.progressMap) { _, videos, progressList ->
            videos to progressList
        },
        combine(library.scanning, library.lastScanMessage, filters) { scanning, message, f ->
            Triple(scanning, message, f)
        }
    ) { videoData, meta ->
        val (videos, progressList) = videoData
        val (scanning, message, f) = meta
        val history = progressList
            .sortedByDescending { it.updatedAt }
            .mapNotNull { p ->
                videos.find { it.uri.toString() == p.pathKey }?.let { video ->
                    WatchHistoryEntry(video, p.positionMs, p.updatedAt)
                }
            }
            .take(30)
        HomeUiState(
            folders = library.foldersSorted(f.sort, f.query),
            query = f.query,
            sort = f.sort,
            scanning = scanning,
            scanMessage = message,
            selectionMode = f.selectionMode,
            selectedIds = f.selectedIds,
            gridView = f.gridView,
            watchHistory = history
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun onEnter() {
        viewModelScope.launch { library.refresh(manual = false) }
    }

    fun refreshManual() {
        viewModelScope.launch { library.refresh(manual = true) }
    }

    fun dismissMessage() {
        library.clearScanMessage()
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun setSort(value: FolderSort) {
        sort.value = value
    }

    fun toggleGridView() {
        gridView.update { !it }
    }

    fun toggleSelectionMode() {
        selectionMode.update { !it }
        if (!selectionMode.value) selectedIds.value = emptySet()
    }

    fun toggleSelect(bucketId: String) {
        selectedIds.update { cur ->
            val next = cur.toMutableSet()
            if (!next.add(bucketId)) next.remove(bucketId)
            next
        }
        if (selectedIds.value.isNotEmpty()) selectionMode.value = true
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HomeViewModel() as T
            }
        }
    }
}
