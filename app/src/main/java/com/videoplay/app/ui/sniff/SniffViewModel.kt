package com.videoplay.app.ui.sniff

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.videoplay.app.data.download.DownloadService
import com.videoplay.app.data.sniff.MediaSniffer
import com.videoplay.app.data.sniff.SniffedMedia
import com.videoplay.app.VideoPlayApp
import com.videoplay.app.data.db.SniffHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class SniffUiState(
    val urlInput: String = "",
    val loadedUrl: String = "",
    val loadNonce: Int = 0,
    val pageTitle: String = "",
    val sniffResults: List<SniffedMedia> = emptyList(),
    /** 按线路分组后的有序列表：sourceName → 该线路下分集（同集去重） */
    val sniffGroups: List<SniffSourceGroup> = emptyList(),
    val activeSource: String = "",
    val selectedUrls: Set<String> = emptySet(),
    val showBottomSheet: Boolean = false,
    val showMovieDialog: Boolean = false,
    val isSniffing: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val history: List<SniffHistoryEntity> = emptyList(),
    val showHistorySheet: Boolean = false
) {
    val activeGroup: SniffSourceGroup?
        get() = sniffGroups.firstOrNull { it.sourceName == activeSource }
            ?: sniffGroups.firstOrNull()

    val selectedMedia: List<SniffedMedia>
        get() = sniffResults.filter { it.url in selectedUrls }
}

data class SniffSourceGroup(
    val sourceName: String,
    val items: List<SniffedMedia>
)

/**
 * 进程内保留 WebView，避免切到下载任务页再返回时页面被重建清空。
 */
object SniffWebViewHolder {
    @SuppressLint("StaticFieldLeak")
    @Volatile
    private var webView: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreate(context: Context): WebView {
        webView?.let { return it }
        synchronized(this) {
            webView?.let { return it }
            val appCtx = context.applicationContext
            val created = WebView(appCtx)
            webView = created
            return created
        }
    }

    fun peek(): WebView? = webView

    fun refreshNavFlags(onUpdate: (canBack: Boolean, canForward: Boolean) -> Unit) {
        val wv = webView ?: return
        onUpdate(wv.canGoBack(), wv.canGoForward())
    }
}

class SniffViewModel : ViewModel() {

    private val historyDao = VideoPlayApp.instance.database.sniffHistoryDao()

    private val _uiState = MutableStateFlow(SniffUiState())
    val uiState: StateFlow<SniffUiState> = _uiState.asStateFlow()

    val capturedMedia = ConcurrentHashMap<String, SniffedMedia>()

    init {
        viewModelScope.launch {
            historyDao.observeAll().collect { entries ->
                _uiState.update { it.copy(history = entries) }
            }
        }
    }

    fun setUrlInput(value: String) {
        _uiState.update { it.copy(urlInput = value) }
    }

    fun loadUrl(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return
        capturedMedia.clear()
        recordHistory(trimmed, _uiState.value.pageTitle)
        _uiState.update {
            it.copy(
                urlInput = trimmed,
                loadedUrl = trimmed,
                loadNonce = it.loadNonce + 1,
                sniffResults = emptyList(),
                sniffGroups = emptyList(),
                activeSource = "",
                selectedUrls = emptySet(),
                showBottomSheet = false,
                showMovieDialog = false
            )
        }
    }

    fun onUrlChanged(current: String) {
        if (current.isBlank()) return
        _uiState.update {
            it.copy(urlInput = current, loadedUrl = current)
        }
        recordHistory(current, _uiState.value.pageTitle)
        syncNavFlags()
    }

    fun showHistorySheet() {
        _uiState.update { it.copy(showHistorySheet = true) }
    }

    fun dismissHistorySheet() {
        _uiState.update { it.copy(showHistorySheet = false) }
    }

    fun loadFromHistory(entry: SniffHistoryEntity) {
        dismissHistorySheet()
        loadUrl(entry.url)
    }

    fun deleteHistoryEntry(url: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { historyDao.delete(url) }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { historyDao.clearAll() }
        }
    }

    private fun recordHistory(url: String, title: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                historyDao.upsert(
                    SniffHistoryEntity(
                        url = url,
                        title = title.ifBlank { url },
                        visitedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun onTitleChanged(title: String) {
        _uiState.update { it.copy(pageTitle = title) }
        val url = _uiState.value.loadedUrl
        if (url.isNotBlank() && title.isNotBlank()) {
            recordHistory(url, title)
        }
    }

    fun syncNavFlags() {
        SniffWebViewHolder.refreshNavFlags { back, forward ->
            _uiState.update { it.copy(canGoBack = back, canGoForward = forward) }
        }
    }

    fun goBack() {
        SniffWebViewHolder.peek()?.takeIf { it.canGoBack() }?.goBack()
        syncNavFlags()
    }

    fun goForward() {
        SniffWebViewHolder.peek()?.takeIf { it.canGoForward() }?.goForward()
        syncNavFlags()
    }

    fun dismissMovieDialog() {
        _uiState.update { it.copy(showMovieDialog = false, selectedUrls = emptySet()) }
    }

    fun dismissBottomSheet() {
        _uiState.update {
            it.copy(showBottomSheet = false, selectedUrls = emptySet())
        }
    }

    fun setActiveSource(sourceName: String) {
        _uiState.update { it.copy(activeSource = sourceName) }
    }

    fun toggleSelect(url: String) {
        _uiState.update { state ->
            val next = state.selectedUrls.toMutableSet()
            if (!next.add(url)) next.remove(url)
            state.copy(selectedUrls = next)
        }
    }

    fun selectAllInActiveSource() {
        val group = _uiState.value.activeGroup ?: return
        _uiState.update { state ->
            state.copy(selectedUrls = state.selectedUrls + group.items.map { it.url })
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedUrls = emptySet()) }
    }

    fun presentResults(results: List<SniffedMedia>) {
        val groups = groupBySource(results)
        val flat = groups.flatMap { it.items }
        _uiState.update {
            it.copy(
                sniffResults = flat,
                sniffGroups = groups,
                activeSource = groups.firstOrNull()?.sourceName.orEmpty(),
                selectedUrls = emptySet(),
                showMovieDialog = flat.size == 1,
                showBottomSheet = flat.size > 1
            )
        }
    }

    fun startSniff(onEmpty: suspend () -> Unit, onError: suspend (String) -> Unit) {
        val target = _uiState.value.loadedUrl.ifBlank { _uiState.value.urlInput.trim() }
        if (target.isBlank()) {
            viewModelScope.launch { onError("请输入网页地址") }
            return
        }
        _uiState.update { it.copy(isSniffing = true) }
        viewModelScope.launch {
            try {
                val live = capturedMedia.values.toList()
                val htmlResults = withContext(Dispatchers.IO) {
                    runCatching { MediaSniffer.sniff(target) }.getOrDefault(emptyList())
                }
                val merged = LinkedHashMap<String, SniffedMedia>()
                live.forEach { merged[it.url] = it }
                htmlResults.forEach { merged[it.url] = it }
                val results = merged.values.toList()
                if (results.isEmpty()) {
                    onEmpty()
                } else {
                    presentResults(results)
                }
            } catch (e: Exception) {
                val raw = e.message.orEmpty()
                onError(
                    when {
                        raw.contains("403") -> "可能受 IP/地区限制"
                        raw.isNotBlank() -> raw
                        else -> "嗅探失败"
                    }
                )
            } finally {
                _uiState.update { it.copy(isSniffing = false) }
            }
        }
    }

    fun enqueueDownload(context: android.content.Context, title: String, media: SniffedMedia) {
        val referer = media.pageUrl.ifBlank { _uiState.value.loadedUrl }
        DownloadService.enqueue(
            context = context,
            title = title,
            url = media.url,
            mimeHint = media.label,
            referer = referer
        )
    }

    fun baseTitle(): String {
        val s = _uiState.value
        return s.pageTitle.ifBlank {
            s.loadedUrl.substringAfterLast('/').ifBlank { "视频" }
        }
    }

    companion object {
        const val SOURCE_OTHER = "其他"

        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SniffViewModel() as T
            }
        }

        fun groupBySource(results: List<SniffedMedia>): List<SniffSourceGroup> {
            val orderedSources = LinkedHashMap<String, LinkedHashMap<String, SniffedMedia>>()
            for (media in results) {
                val source = media.sourceName.ifBlank { SOURCE_OTHER }
                val episodeKey = media.episodeLabel.ifBlank { media.url }
                val bucket = orderedSources.getOrPut(source) { LinkedHashMap() }
                val existing = bucket[episodeKey]
                if (existing == null || preferMedia(media, existing)) {
                    bucket[episodeKey] = media
                }
            }
            return orderedSources.map { (name, episodes) ->
                SniffSourceGroup(name, episodes.values.toList())
            }
        }

        /** 同集多链时优先 HLS / 更短 URL（通常更干净） */
        private fun preferMedia(candidate: SniffedMedia, existing: SniffedMedia): Boolean {
            if (candidate.isHls && !existing.isHls) return true
            if (!candidate.isHls && existing.isHls) return false
            return candidate.url.length < existing.url.length
        }
    }
}
