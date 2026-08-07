package com.videoplay.app.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.videoplay.app.VideoPlayApp
import com.videoplay.app.data.db.DownloadStatus
import com.videoplay.app.data.db.DownloadTaskEntity
import com.videoplay.app.data.download.DownloadService
import com.videoplay.app.ui.theme.LpBg
import com.videoplay.app.ui.theme.LpDanger
import com.videoplay.app.ui.theme.LpPrimary
import com.videoplay.app.ui.theme.LpSuccess
import com.videoplay.app.ui.theme.LpSurface
import com.videoplay.app.ui.theme.LpText
import com.videoplay.app.ui.theme.LpText2
import com.videoplay.app.ui.theme.LpText3
import com.videoplay.app.ui.util.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class TaskFilter { ACTIVE, COMPLETED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadTasksScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tasks by VideoPlayApp.instance.database.downloadTaskDao()
        .observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var filter by remember { mutableStateOf(TaskFilter.ACTIVE) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val filtered = remember(tasks, filter) {
        when (filter) {
            TaskFilter.ACTIVE -> tasks.filter {
                it.status != DownloadStatus.COMPLETED.name &&
                    it.status != DownloadStatus.CANCELED.name
            }
            TaskFilter.COMPLETED -> tasks.filter {
                it.status == DownloadStatus.COMPLETED.name
            }
        }
    }

    val selectableTasks = remember(filtered, filter) {
        if (filter == TaskFilter.ACTIVE) {
            filtered.filter { it.status != DownloadStatus.COMPLETED.name && it.status != DownloadStatus.CANCELED.name }
        } else {
            emptyList()
        }
    }

    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
    }

    fun toggleSelect(id: String) {
        selectedIds = selectedIds.toMutableSet().also { set ->
            if (!set.add(id)) set.remove(id)
        }
        if (selectedIds.isEmpty()) selectionMode = false
    }

    fun batchPause() {
        selectedIds.forEach { id ->
            val task = tasks.find { it.id == id } ?: return@forEach
            when (task.status) {
                DownloadStatus.RUNNING.name, DownloadStatus.QUEUED.name ->
                    DownloadService.sendAction(context, DownloadService.ACTION_PAUSE, id)
                else -> Unit
            }
        }
        exitSelection()
    }

    fun batchCancel() {
        selectedIds.forEach { id ->
            DownloadService.sendAction(context, DownloadService.ACTION_CANCEL, id)
        }
        exitSelection()
    }

    Scaffold(
        containerColor = LpBg,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (selectionMode) "已选 ${selectedIds.size} 项" else "下载任务",
                        fontWeight = FontWeight.Bold,
                        color = LpText
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (selectionMode) exitSelection() else onBack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (selectionMode) "取消选择" else "返回",
                            tint = LpText
                        )
                    }
                },
                actions = {
                    if (filter == TaskFilter.ACTIVE && filtered.isNotEmpty()) {
                        if (selectionMode) {
                            TextButton(onClick = {
                                selectedIds = if (selectedIds.size == selectableTasks.size) {
                                    emptySet()
                                } else {
                                    selectableTasks.map { it.id }.toSet()
                                }
                            }) {
                                Text(
                                    if (selectedIds.size == selectableTasks.size) "取消全选" else "全选",
                                    color = LpPrimary,
                                    fontSize = 13.sp
                                )
                            }
                        } else {
                            TextButton(onClick = { selectionMode = true }) {
                                Text("批量", color = LpPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                    if (filter == TaskFilter.COMPLETED && tasks.any { it.status == DownloadStatus.COMPLETED.name }) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        VideoPlayApp.instance.database.downloadTaskDao().clearCompleted()
                                    }
                                }
                            }
                        ) {
                            Text("清除已完成", color = LpDanger, fontSize = 13.sp)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LpBg)
            )
        },
        bottomBar = {
            if (selectionMode && selectedIds.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LpSurface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = ::batchPause,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("暂停", color = LpText2, fontSize = 14.sp)
                    }
                    OutlinedButton(
                        onClick = ::batchCancel,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("取消", color = LpDanger, fontSize = 14.sp)
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == TaskFilter.ACTIVE,
                    onClick = {
                        filter = TaskFilter.ACTIVE
                        exitSelection()
                    },
                    label = { Text("进行中") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LpPrimary.copy(alpha = 0.15f),
                        selectedLabelColor = LpPrimary,
                        containerColor = LpSurface,
                        labelColor = LpText2
                    )
                )
                FilterChip(
                    selected = filter == TaskFilter.COMPLETED,
                    onClick = {
                        filter = TaskFilter.COMPLETED
                        exitSelection()
                    },
                    label = { Text("已完成") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LpPrimary.copy(alpha = 0.15f),
                        selectedLabelColor = LpPrimary,
                        containerColor = LpSurface,
                        labelColor = LpText2
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (filter == TaskFilter.ACTIVE) "暂无进行中的任务" else "暂无已完成任务",
                        color = LpText3,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        bottom = if (selectionMode && selectedIds.isNotEmpty()) 72.dp else 16.dp
                    )
                ) {
                    items(filtered, key = { it.id }) { task ->
                        val isSelectable = filter == TaskFilter.ACTIVE &&
                            task.status != DownloadStatus.COMPLETED.name &&
                            task.status != DownloadStatus.CANCELED.name
                        DownloadTaskCard(
                            task = task,
                            selectionMode = selectionMode && isSelectable,
                            selected = task.id in selectedIds,
                            onSelect = { toggleSelect(task.id) },
                            onPause = {
                                DownloadService.sendAction(
                                    context,
                                    DownloadService.ACTION_PAUSE,
                                    task.id
                                )
                            },
                            onResume = {
                                DownloadService.sendAction(
                                    context,
                                    DownloadService.ACTION_RESUME,
                                    task.id
                                )
                            },
                            onCancel = {
                                DownloadService.sendAction(
                                    context,
                                    DownloadService.ACTION_CANCEL,
                                    task.id
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTaskEntity,
    selectionMode: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val isHls = task.mimeHint.contains("m3u8", ignoreCase = true) ||
        task.url.contains(".m3u8", ignoreCase = true)
    val progress = if (task.totalBytes > 0L) {
        (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val percentText = when {
        task.status == DownloadStatus.COMPLETED.name -> "100%"
        task.totalBytes > 0L -> "${(progress * 100).toInt()}%"
        task.status == DownloadStatus.QUEUED.name -> "等待中"
        else -> "准备中"
    }
    val statusLabel = statusText(task.status)
    val statusColor = statusColor(task.status)
    val sizeText = downloadSizeText(task, isHls)
    val showProgress = task.status == DownloadStatus.RUNNING.name ||
        task.status == DownloadStatus.PAUSED.name ||
        task.status == DownloadStatus.QUEUED.name

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(LpSurface, RoundedCornerShape(14.dp))
            .then(
                if (selectionMode) Modifier.clickable(onClick = onSelect) else Modifier
            )
            .padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (selectionMode) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onSelect() },
                colors = CheckboxDefaults.colors(
                    checkedColor = LpPrimary,
                    uncheckedColor = LpText3
                )
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                color = LpText,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (sizeText != null) "$statusLabel · $sizeText" else statusLabel,
                    color = statusColor,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(
                    text = percentText,
                    color = statusColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (task.errorMessage != null) {
                Text(
                    text = task.errorMessage,
                    color = LpDanger,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (showProgress) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = LpPrimary,
                    trackColor = LpBg
                )
                if (isHls && task.totalBytes > 0L) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "分片 ${task.downloadedBytes} / ${task.totalBytes}",
                        color = LpText3,
                        fontSize = 12.sp
                    )
                }
            }

            if (!selectionMode &&
                task.status != DownloadStatus.COMPLETED.name &&
                task.status != DownloadStatus.CANCELED.name
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (task.status) {
                        DownloadStatus.PAUSED.name, DownloadStatus.FAILED.name -> {
                            OutlinedButton(onClick = onResume) {
                                Text("继续", color = LpPrimary, fontSize = 13.sp)
                            }
                        }
                        DownloadStatus.RUNNING.name, DownloadStatus.QUEUED.name -> {
                            OutlinedButton(onClick = onPause) {
                                Text("暂停", color = LpText2, fontSize = 13.sp)
                            }
                        }
                    }
                    OutlinedButton(onClick = onCancel) {
                        Text("取消", color = LpDanger, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/**
 * 已完成大小 / 视频总大小。
 * HLS 进度字段存的是分片数，体积走 contentBytes；直链两者一致。
 */
private fun downloadSizeText(task: DownloadTaskEntity, isHls: Boolean): String? {
    val completed = when {
        task.contentBytes > 0L -> task.contentBytes
        !isHls && task.downloadedBytes > 0L -> task.downloadedBytes
        else -> 0L
    }
    val total = when {
        task.totalContentBytes > 0L -> task.totalContentBytes
        !isHls && task.totalBytes > 0L -> task.totalBytes
        else -> 0L
    }
    return when {
        task.status == DownloadStatus.COMPLETED.name && (completed > 0L || total > 0L) ->
            formatSize(total.coerceAtLeast(completed))
        completed > 0L && total > 0L ->
            "${formatSize(completed)} / ${formatSize(total.coerceAtLeast(completed))}"
        completed > 0L ->
            "已下载 ${formatSize(completed)}"
        total > 0L ->
            formatSize(total)
        else -> null
    }
}

private fun statusText(status: String): String = when (status) {
    DownloadStatus.QUEUED.name -> "排队中"
    DownloadStatus.RUNNING.name -> "下载中"
    DownloadStatus.PAUSED.name -> "已暂停"
    DownloadStatus.COMPLETED.name -> "已完成"
    DownloadStatus.FAILED.name -> "失败"
    DownloadStatus.CANCELED.name -> "已取消"
    else -> status
}

private fun statusColor(status: String) = when (status) {
    DownloadStatus.COMPLETED.name -> LpSuccess
    DownloadStatus.FAILED.name -> LpDanger
    DownloadStatus.RUNNING.name -> LpPrimary
    else -> LpText2
}
