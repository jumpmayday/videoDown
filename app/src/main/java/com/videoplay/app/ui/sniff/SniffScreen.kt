package com.videoplay.app.ui.sniff

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.videoplay.app.data.db.SniffFavoriteEntity
import com.videoplay.app.data.db.SniffHistoryEntity
import com.videoplay.app.data.sniff.MediaSniffer
import com.videoplay.app.data.sniff.SniffedMedia
import com.videoplay.app.ui.theme.LpBg
import com.videoplay.app.ui.theme.LpOnPrimary
import com.videoplay.app.ui.theme.LpPrimary
import com.videoplay.app.ui.theme.LpSurface
import com.videoplay.app.ui.theme.LpText
import com.videoplay.app.ui.theme.LpText2
import com.videoplay.app.ui.theme.LpText3
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SniffScreen(
    onBack: () -> Unit,
    onOpenTasks: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    // Activity 作用域：切到下载任务页再返回时保留嗅探状态
    val viewModel: SniffViewModel = viewModel(
        viewModelStoreOwner = activity,
        factory = SniffViewModel.factory()
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val historySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val favoritesSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current

    DisposableEffect(Unit) {
        viewModel.syncNavFlags()
        onDispose { }
    }

    fun enqueueAndNotify(title: String, media: SniffedMedia) {
        viewModel.enqueueDownload(context, title, media)
        scope.launch { snackbarHostState.showSnackbar("已加入下载队列：$title") }
    }

    fun enqueueBatch(items: List<SniffedMedia>, thenOpenTasks: Boolean = true) {
        if (items.isEmpty()) return
        items.forEach { viewModel.enqueueDownload(context, it.displayName, it) }
        scope.launch {
            snackbarHostState.showSnackbar("已加入下载队列：${items.size} 个任务")
        }
        viewModel.dismissBottomSheet()
        viewModel.dismissMovieDialog()
        if (thenOpenTasks) onOpenTasks()
    }

    Scaffold(
        containerColor = LpBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("网页嗅探", fontWeight = FontWeight.Bold, color = LpText) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回应用",
                            tint = LpText
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val willFavorite = !state.isCurrentFavorite
                            viewModel.toggleFavorite()
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (willFavorite) "已加入收藏" else "已取消收藏"
                                )
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (state.isCurrentFavorite) {
                                Icons.Filled.Star
                            } else {
                                Icons.Outlined.Star
                            },
                            contentDescription = if (state.isCurrentFavorite) "取消收藏" else "收藏当前页",
                            tint = if (state.isCurrentFavorite) LpPrimary else LpText
                        )
                    }
                    IconButton(onClick = viewModel::showFavoritesSheet) {
                        Icon(
                            Icons.Outlined.Bookmarks,
                            contentDescription = "收藏夹",
                            tint = LpText
                        )
                    }
                    IconButton(onClick = viewModel::showHistorySheet) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = "浏览历史",
                            tint = LpText
                        )
                    }
                    IconButton(onClick = onOpenTasks) {
                        Icon(
                            Icons.AutoMirrored.Filled.List,
                            contentDescription = "下载任务",
                            tint = LpText
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LpBg)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = { viewModel.goBack() },
                    enabled = state.canGoBack
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "网页后退",
                        tint = if (state.canGoBack) LpText else LpText3
                    )
                }
                IconButton(
                    onClick = { viewModel.goForward() },
                    enabled = state.canGoForward
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "网页前进",
                        tint = if (state.canGoForward) LpText else LpText3
                    )
                }
                BrowserAddressBar(
                    value = state.urlInput,
                    onValueChange = viewModel::setUrlInput,
                    onGo = {
                        focusManager.clearFocus()
                        viewModel.loadUrl(state.urlInput)
                    },
                    onReload = {
                        focusManager.clearFocus()
                        viewModel.reloadCurrent()
                    },
                    onClear = { viewModel.setUrlInput("") },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(LpSurface, RoundedCornerShape(12.dp))
            ) {
                if (state.loadedUrl.isNotBlank() || SniffWebViewHolder.peek() != null) {
                    SniffWebView(
                        url = state.loadedUrl,
                        loadNonce = state.loadNonce,
                        onTitleChanged = viewModel::onTitleChanged,
                        onUrlChanged = viewModel::onUrlChanged,
                        onMediaCaptured = { mediaUrl ->
                            if (MediaSniffer.isDirectMedia(mediaUrl)) {
                                viewModel.capturedMedia.putIfAbsent(
                                    mediaUrl,
                                    MediaSniffer.toMedia(mediaUrl)
                                )
                            }
                        },
                        onNavFlagsChanged = viewModel::syncNavFlags,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("输入地址后按前往 / 回车加载", color = LpText3, fontSize = 14.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    viewModel.startSniff(
                        onEmpty = {
                            snackbarHostState.showSnackbar("未嗅探到媒体链接，请先在页面中点击播放后再试")
                        },
                        onError = { msg -> snackbarHostState.showSnackbar(msg) }
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSniffing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LpPrimary,
                    contentColor = LpOnPrimary
                )
            ) {
                if (state.isSniffing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = LpOnPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                }
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(modifier = Modifier.size(6.dp))
                Text(if (state.isSniffing) "嗅探中…" else "嗅探下载")
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (state.showMovieDialog && state.sniffResults.size == 1) {
        val media = state.sniffResults.first()
        AlertDialog(
            onDismissRequest = viewModel::dismissMovieDialog,
            containerColor = LpSurface,
            title = {
                Text(viewModel.baseTitle(), color = LpText, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val sourceHint = listOf(media.sourceName, media.episodeLabel, media.label)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    Text("格式：$sourceHint", color = LpText2, fontSize = 14.sp)
                    Text(
                        text = media.url,
                        color = LpText3,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        enqueueAndNotify(media.displayName, media)
                        viewModel.dismissMovieDialog()
                        onOpenTasks()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LpPrimary,
                        contentColor = LpOnPrimary
                    )
                ) {
                    Text("下载")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissMovieDialog) {
                    Text("取消", color = LpText2)
                }
            }
        )
    }

    if (state.showBottomSheet && state.sniffResults.size > 1) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissBottomSheet,
            sheetState = bottomSheetState,
            containerColor = LpSurface
        ) {
            SniffResultPicker(
                state = state,
                onSelectSource = viewModel::setActiveSource,
                onToggle = viewModel::toggleSelect,
                onSelectAllInSource = viewModel::selectAllInActiveSource,
                onClearSelection = viewModel::clearSelection,
                onDownloadAll = { enqueueBatch(state.sniffResults) },
                onDownloadSelected = { enqueueBatch(state.selectedMedia) },
                onDownloadOne = { media ->
                    enqueueAndNotify(media.displayName, media)
                    viewModel.dismissBottomSheet()
                    onOpenTasks()
                }
            )
        }
    }

    if (state.showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissHistorySheet,
            sheetState = historySheetState,
            containerColor = LpSurface
        ) {
            SniffHistorySheet(
                history = state.history,
                onSelect = viewModel::loadFromHistory,
                onDelete = viewModel::deleteHistoryEntry,
                onClearAll = viewModel::clearHistory
            )
        }
    }

    if (state.showFavoritesSheet) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissFavoritesSheet,
            sheetState = favoritesSheetState,
            containerColor = LpSurface
        ) {
            SniffFavoritesSheet(
                favorites = state.favorites,
                onSelect = viewModel::loadFromFavorite,
                onDelete = viewModel::deleteFavorite,
                onClearAll = viewModel::clearFavorites
            )
        }
    }
}

@Composable
private fun BrowserAddressBar(
    value: String,
    onValueChange: (String) -> Unit,
    onGo: () -> Unit,
    onReload: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val isHttps = value.startsWith("https://", ignoreCase = true)
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(LpSurface)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            tint = if (isHttps) LpPrimary.copy(alpha = 0.85f) else LpText3,
            modifier = Modifier.size(14.dp)
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
            singleLine = true,
            textStyle = TextStyle(
                color = LpText,
                fontSize = 13.sp
            ),
            cursorBrush = SolidColor(LpPrimary),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go
            ),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isBlank()) {
                        Text("搜索或输入网址", color = LpText3, fontSize = 13.sp)
                    }
                    inner()
                }
            }
        )
        if (value.isNotBlank()) {
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "清除",
                    tint = LpText3,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        IconButton(
            onClick = onReload,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = "刷新",
                tint = LpText2,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SniffFavoritesSheet(
    favorites: List<SniffFavoriteEntity>,
    onSelect: (SniffFavoriteEntity) -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("收藏夹", color = LpText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (favorites.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text("清空", color = LpText2, fontSize = 13.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (favorites.isEmpty()) {
            Text(
                "暂无收藏，浏览页面时点星标即可收藏",
                color = LpText3,
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 24.dp)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                favorites.forEach { entry ->
                    BookmarkRow(
                        title = entry.title,
                        url = entry.url,
                        onSelect = { onSelect(entry) },
                        onDelete = { onDelete(entry.url) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SniffHistorySheet(
    history: List<SniffHistoryEntity>,
    onSelect: (SniffHistoryEntity) -> Unit,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("浏览历史", color = LpText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (history.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text("清空", color = LpText2, fontSize = 13.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (history.isEmpty()) {
            Text("暂无浏览记录", color = LpText3, fontSize = 14.sp, modifier = Modifier.padding(vertical = 24.dp))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                history.forEach { entry ->
                    BookmarkRow(
                        title = entry.title,
                        url = entry.url,
                        onSelect = { onSelect(entry) },
                        onDelete = { onDelete(entry.url) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarkRow(
    title: String,
    url: String,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(LpBg)
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = LpText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = url,
                color = LpText3,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        TextButton(onClick = onDelete) {
            Text("删除", color = LpText2, fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SniffResultPicker(
    state: SniffUiState,
    onSelectSource: (String) -> Unit,
    onToggle: (String) -> Unit,
    onSelectAllInSource: () -> Unit,
    onClearSelection: () -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadSelected: () -> Unit,
    onDownloadOne: (SniffedMedia) -> Unit
) {
    val activeGroup = state.activeGroup
    val selectedCount = state.selectedUrls.size
    val totalCount = state.sniffResults.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp)
    ) {
        Text(
            "嗅探结果 ($totalCount)",
            color = LpText,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
        Text(
            "按线路分组，点选集可多选批量下载",
            color = LpText3,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (state.sniffGroups.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.sniffGroups.forEach { group ->
                    val selected = group.sourceName == state.activeSource
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectSource(group.sourceName) },
                        label = {
                            Text(
                                "${group.sourceName} (${group.items.size})",
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = LpBg,
                            labelColor = LpText2,
                            selectedContainerColor = LpPrimary.copy(alpha = 0.25f),
                            selectedLabelColor = LpPrimary
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        } else if (activeGroup != null) {
            Text(
                activeGroup.sourceName,
                color = LpText2,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (selectedCount > 0) "已选 $selectedCount 集" else "点击分集进行多选",
                color = LpText3,
                fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onSelectAllInSource) {
                    Text("本源全选", color = LpPrimary, fontSize = 13.sp)
                }
                if (selectedCount > 0) {
                    TextButton(onClick = onClearSelection) {
                        Text("清空", color = LpText2, fontSize = 13.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (activeGroup == null || activeGroup.items.isEmpty()) {
                Text("该线路暂无分集", color = LpText3, fontSize = 13.sp)
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    activeGroup.items.forEach { media ->
                        val selected = media.url in state.selectedUrls
                        val epLabel = media.episodeLabel.ifBlank { media.label.ifBlank { "视频" } }
                        EpisodeSelectChip(
                            label = epLabel,
                            formatHint = media.label,
                            selected = selected,
                            onClick = { onToggle(media.url) },
                            onLongClickDownload = { onDownloadOne(media) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDownloadAll,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LpPrimary)
            ) {
                Text("下载全部")
            }
            Button(
                onClick = onDownloadSelected,
                enabled = selectedCount > 0,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LpPrimary,
                    contentColor = LpOnPrimary,
                    disabledContainerColor = LpPrimary.copy(alpha = 0.35f),
                    disabledContentColor = LpOnPrimary.copy(alpha = 0.7f)
                )
            ) {
                Text(if (selectedCount > 0) "下载选中 ($selectedCount)" else "下载选中")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeSelectChip(
    label: String,
    formatHint: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClickDownload: () -> Unit
) {
    val bg = if (selected) LpPrimary.copy(alpha = 0.28f) else LpBg
    val fg = if (selected) LpPrimary else LpText
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClickDownload
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (formatHint.isNotBlank() && formatHint != label) {
            Text(
                text = formatHint,
                color = if (selected) LpPrimary.copy(alpha = 0.8f) else LpText3,
                fontSize = 10.sp,
                maxLines = 1
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SniffWebView(
    url: String,
    loadNonce: Int,
    onTitleChanged: (String) -> Unit,
    onUrlChanged: (String) -> Unit,
    onMediaCaptured: (String) -> Unit,
    onNavFlagsChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    val callbacks = remember {
        object {
            var onTitle: (String) -> Unit = {}
            var onUrl: (String) -> Unit = {}
            var onMedia: (String) -> Unit = {}
            var onNav: () -> Unit = {}
        }
    }
    callbacks.onTitle = onTitleChanged
    callbacks.onUrl = onUrlChanged
    callbacks.onMedia = onMediaCaptured
    callbacks.onNav = onNavFlagsChanged

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SniffWebViewHolder.getOrCreate(ctx).apply {
                (parent as? ViewGroup)?.removeView(this)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                settings.loadsImagesAutomatically = true
                settings.mediaPlaybackRequiresUserGesture = false
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                        pageUrl?.takeIf { it.isNotBlank() }?.let(callbacks.onUrl)
                        callbacks.onNav()
                    }

                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                        pageUrl?.takeIf { it.isNotBlank() }?.let(callbacks.onUrl)
                        callbacks.onNav()
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val next = request?.url?.toString().orEmpty()
                        if (next.isNotBlank()) callbacks.onUrl(next)
                        callbacks.onNav()
                        return false
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): android.webkit.WebResourceResponse? {
                        val mediaUrl = request?.url?.toString().orEmpty()
                        if (mediaUrl.isNotBlank()) callbacks.onMedia(mediaUrl)
                        return super.shouldInterceptRequest(view, request)
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        title?.let(callbacks.onTitle)
                    }
                }
            }
        },
        update = { webView ->
            val prevNonce = webView.tag as? Int
            if (prevNonce != loadNonce && url.isNotBlank()) {
                webView.tag = loadNonce
                if (webView.url != url) {
                    webView.loadUrl(url)
                }
            }
            callbacks.onNav()
        },
        onRelease = {
            (it.parent as? ViewGroup)?.removeView(it)
        }
    )
}
