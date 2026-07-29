package com.videoplay.app.ui.folder

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.filled.ViewList
import com.videoplay.app.data.VideoLibraryRepository
import com.videoplay.app.domain.VideoSort
import com.videoplay.app.ui.components.VideoThumb
import com.videoplay.app.ui.components.WatchHistorySheet
import com.videoplay.app.ui.theme.ListBg
import com.videoplay.app.ui.theme.ListFab
import com.videoplay.app.ui.theme.ListIcon
import com.videoplay.app.ui.theme.ListText
import com.videoplay.app.ui.theme.ListTextSecondary
import com.videoplay.app.ui.theme.ListThumb
import com.videoplay.app.ui.theme.LpDanger
import com.videoplay.app.ui.util.formatSize
import com.videoplay.app.ui.util.formatWatchProgress
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(
    bucketId: String,
    onBack: () -> Unit,
    onOpenVideo: (videoId: Long) -> Unit,
    onOpenDetail: (videoId: Long) -> Unit = {},
    viewModel: FolderViewModel = viewModel(factory = FolderViewModel.factory(bucketId))
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var menuForId by remember { mutableStateOf<Long?>(null) }
    var deleteTarget by remember { mutableStateOf<VideoRowUi?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library = remember { VideoLibraryRepository() }

    Scaffold(
        containerColor = ListBg,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.title,
                        fontWeight = FontWeight.Bold,
                        color = ListText,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = ListIcon
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showHistory = true }) {
                        Icon(Icons.Default.History, contentDescription = "播放历史", tint = ListIcon)
                    }
                    IconButton(onClick = { showSearch = !showSearch }) {
                        Icon(Icons.Default.Search, contentDescription = "搜索", tint = ListIcon)
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.Default.Sort, contentDescription = "排序", tint = ListIcon)
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            VideoSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            when (sort) {
                                                VideoSort.NAME -> "名称"
                                                VideoSort.EPISODE -> "剧集模式"
                                                VideoSort.SIZE -> "大小"
                                                VideoSort.DURATION -> "时长"
                                                VideoSort.MODIFIED -> "修改时间"
                                            }
                                        )
                                    },
                                    onClick = {
                                        viewModel.setSort(sort)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = viewModel::toggleGridView) {
                        Icon(
                            if (state.gridView) Icons.Default.ViewList else Icons.Default.GridView,
                            contentDescription = if (state.gridView) "列表视图" else "网格视图",
                            tint = ListIcon
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多", tint = ListIcon)
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("播放第一个") },
                                onClick = {
                                    showMoreMenu = false
                                    state.videos.firstOrNull()?.let { onOpenVideo(it.video.id) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("播放最近观看") },
                                onClick = {
                                    showMoreMenu = false
                                    state.watchHistory.firstOrNull()?.let { onOpenVideo(it.video.id) }
                                },
                                enabled = state.watchHistory.isNotEmpty()
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ListBg,
                    titleContentColor = ListText
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    state.videos.firstOrNull()?.let { onOpenVideo(it.video.id) }
                },
                containerColor = ListFab,
                contentColor = Color.White
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "播放")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(ListBg)
        ) {
            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    placeholder = { Text("搜索文件名…", color = ListTextSecondary) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = ListTextSecondary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ListBg,
                        unfocusedContainerColor = ListBg,
                        focusedBorderColor = ListTextSecondary.copy(alpha = 0.4f),
                        unfocusedBorderColor = ListTextSecondary.copy(alpha = 0.25f),
                        focusedTextColor = ListText,
                        unfocusedTextColor = ListText,
                        cursorColor = ListFab
                    )
                )
            }

            if (state.videos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("此文件夹暂无视频", color = ListTextSecondary)
                }
            } else if (state.gridView) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.videos, key = { it.video.id }) { row ->
                        VideoGridCard(
                            row = row,
                            onClick = { onOpenVideo(row.video.id) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    items(state.videos, key = { it.video.id }) { row ->
                        VideoRow(
                            row = row,
                            menuExpanded = menuForId == row.video.id,
                            onMenuExpandChange = { open ->
                                menuForId = if (open) row.video.id else null
                            },
                            onClick = { onOpenVideo(row.video.id) },
                            onDetail = { onOpenDetail(row.video.id) },
                            onDelete = { deleteTarget = row }
                        )
                    }
                }
            }
        }
    }

    if (showHistory) {
        WatchHistorySheet(
            title = "播放历史",
            entries = state.watchHistory,
            onSelect = { video ->
                showHistory = false
                onOpenVideo(video.id)
            },
            onDismiss = { showHistory = false }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除视频？") },
            text = {
                Text("${target.video.displayName}\n${formatSize(target.video.sizeBytes)} · 此操作不可恢复")
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val n = library.deleteVideos(listOf(target.video.id))
                        Toast.makeText(
                            context,
                            if (n > 0) "已删除" else "删除失败（可能需要系统确认）",
                            Toast.LENGTH_SHORT
                        ).show()
                        deleteTarget = null
                    }
                }) {
                    Text("删除", color = LpDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun VideoGridCard(
    row: VideoRowUi,
    onClick: () -> Unit
) {
    val video = row.video
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        VideoThumb(
            uri = video.uri,
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp),
            corner = 6.dp,
            progress = row.progress,
            completed = row.completed,
            showGradient = false,
            placeholderColor = ListThumb
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = video.displayName,
            color = ListText,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 17.sp
        )
        Text(
            text = formatWatchProgress(row.positionMs, video.durationMs),
            color = ListTextSecondary,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun VideoRow(
    row: VideoRowUi,
    menuExpanded: Boolean,
    onMenuExpandChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onDetail: () -> Unit,
    onDelete: () -> Unit
) {
    val video = row.video
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box {
            VideoThumb(
                uri = video.uri,
                modifier = Modifier.size(width = 120.dp, height = 68.dp),
                corner = 4.dp,
                progress = row.progress,
                completed = row.completed,
                showGradient = false,
                placeholderColor = ListThumb
            )
            Text(
                text = video.qualityLabel,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp)
        ) {
            Text(
                text = video.displayName,
                color = ListText,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 20.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formatWatchProgress(row.positionMs, video.durationMs),
                color = ListTextSecondary,
                fontSize = 13.sp
            )
        }
        Box {
            IconButton(onClick = { onMenuExpandChange(true) }) {
                Icon(Icons.Default.MoreVert, contentDescription = "更多", tint = ListIcon)
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onMenuExpandChange(false) }
            ) {
                DropdownMenuItem(
                    text = { Text("播放") },
                    onClick = {
                        onMenuExpandChange(false)
                        onClick()
                    }
                )
                DropdownMenuItem(
                    text = { Text("详情") },
                    onClick = {
                        onMenuExpandChange(false)
                        onDetail()
                    }
                )
                DropdownMenuItem(
                    text = { Text("删除") },
                    onClick = {
                        onMenuExpandChange(false)
                        onDelete()
                    }
                )
            }
        }
    }
}
