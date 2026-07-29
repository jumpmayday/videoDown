package com.videoplay.app.ui.home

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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.videoplay.app.domain.FolderItem
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewList
import com.videoplay.app.domain.FolderSort
import com.videoplay.app.ui.components.WatchHistorySheet
import com.videoplay.app.ui.components.VideoThumb
import com.videoplay.app.ui.theme.ListBg
import com.videoplay.app.ui.theme.ListFab
import com.videoplay.app.ui.theme.ListIcon
import com.videoplay.app.ui.theme.ListText
import com.videoplay.app.ui.theme.ListTextSecondary
import com.videoplay.app.ui.theme.ListThumb
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenFolder: (bucketId: String, bucketName: String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSniff: () -> Unit,
    onOpenVideo: (videoId: Long) -> Unit = {},
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory())
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var showSearch by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var menuForBucket by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onEnter()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.scanMessage) {
        if (state.scanMessage != null) {
            delay(2200)
            viewModel.dismissMessage()
        }
    }

    Scaffold(
        containerColor = ListBg,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "视频",
                        fontWeight = FontWeight.Bold,
                        color = ListText,
                        fontSize = 20.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Menu, contentDescription = "菜单", tint = ListIcon)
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
                            FolderSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            when (sort) {
                                                FolderSort.NAME -> "名称"
                                                FolderSort.SIZE -> "大小"
                                                FolderSort.DURATION -> "时长"
                                                FolderSort.MODIFIED -> "修改时间"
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
                                text = { Text("刷新媒体库") },
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.refreshManual()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Refresh, contentDescription = null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("嗅探下载") },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenSniff()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("设置") },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenSettings()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Settings, contentDescription = null)
                                }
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
                    state.folders.firstOrNull()?.let {
                        onOpenFolder(it.bucketId, it.bucketName)
                    }
                },
                containerColor = ListFab,
                contentColor = androidx.compose.ui.graphics.Color.White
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
                    placeholder = { Text("搜索文件夹…", color = ListTextSecondary) },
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

            AnimatedVisibility(visible = state.scanMessage != null) {
                Text(
                    text = state.scanMessage.orEmpty(),
                    color = ListFab,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .background(ListFab.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            when {
                state.scanning && state.folders.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ListFab)
                    }
                }
                state.folders.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "暂无视频文件夹", color = ListTextSecondary)
                    }
                }
                else -> {
                    if (state.gridView) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 88.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.folders, key = { it.bucketId }) { folder ->
                                FolderGridCard(
                                    folder = folder,
                                    onClick = { onOpenFolder(folder.bucketId, folder.bucketName) }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            items(state.folders, key = { it.bucketId }) { folder ->
                                FolderRow(
                                    folder = folder,
                                    menuExpanded = menuForBucket == folder.bucketId,
                                    onMenuExpandChange = { open ->
                                        menuForBucket = if (open) folder.bucketId else null
                                    },
                                    onClick = { onOpenFolder(folder.bucketId, folder.bucketName) },
                                    onOpenSniff = onOpenSniff
                                )
                            }
                        }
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
}

@Composable
private fun FolderGridCard(
    folder: FolderItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        VideoThumb(
            uri = folder.coverUri,
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp),
            corner = 6.dp,
            showGradient = false,
            placeholderColor = ListThumb
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = folder.bucketName,
            color = ListText,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${folder.videoCount}个视频",
            color = ListTextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun FolderRow(
    folder: FolderItem,
    menuExpanded: Boolean,
    onMenuExpandChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onOpenSniff: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VideoThumb(
            uri = folder.coverUri,
            modifier = Modifier.size(width = 120.dp, height = 68.dp),
            corner = 4.dp,
            showGradient = false,
            placeholderColor = ListThumb
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.bucketName,
                color = ListText,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${folder.videoCount}个视频",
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
                    text = { Text("打开") },
                    onClick = {
                        onMenuExpandChange(false)
                        onClick()
                    }
                )
                DropdownMenuItem(
                    text = { Text("嗅探下载") },
                    onClick = {
                        onMenuExpandChange(false)
                        onOpenSniff()
                    }
                )
            }
        }
    }
}
