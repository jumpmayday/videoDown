package com.videoplay.app.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.videoplay.app.data.VideoLibraryRepository
import com.videoplay.app.ui.components.VideoThumb
import com.videoplay.app.ui.theme.LpBg
import com.videoplay.app.ui.theme.LpOnPrimary
import com.videoplay.app.ui.theme.LpPrimary
import com.videoplay.app.ui.theme.LpSurface
import com.videoplay.app.ui.theme.LpText
import com.videoplay.app.ui.theme.LpText2
import com.videoplay.app.ui.theme.LpText3
import com.videoplay.app.ui.util.formatDuration
import com.videoplay.app.ui.util.formatSize
import com.videoplay.app.ui.util.isCompleted
import com.videoplay.app.ui.util.progressFraction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoDetailScreen(
    videoId: Long,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    repository: VideoLibraryRepository = remember { VideoLibraryRepository() }
) {
    val video = remember(videoId) { repository.findVideo(videoId) }
    val progressList by repository.progressMap.collectAsStateWithLifecycle(initialValue = emptyList())
    val progress = remember(video, progressList) {
        video?.let { v ->
            progressList.find { it.pathKey == v.uri.toString() }
        }
    }

    Scaffold(
        containerColor = LpBg,
        topBar = {
            TopAppBar(
                title = { Text("视频详情", fontWeight = FontWeight.Bold, color = LpText) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = LpText
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LpBg)
            )
        }
    ) { padding ->
        if (video == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text("未找到该视频", color = LpText3, fontSize = 14.sp)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            VideoThumb(
                uri = video.uri,
                progress = progress?.let {
                    progressFraction(it.positionMs, it.durationMs)
                } ?: 0f,
                completed = progress?.let {
                    isCompleted(it.positionMs, it.durationMs)
                } ?: false,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = video.displayName,
                color = LpText,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            DetailInfoGroup {
                DetailRow("路径", video.relativePath ?: video.uri.toString())
                DetailRow("大小", formatSize(video.sizeBytes))
                DetailRow("时长", formatDuration(video.durationMs))
                DetailRow("分辨率", video.resolutionLabel)
                DetailRow("格式", video.extension)
                DetailRow("MIME", video.mimeType.ifBlank { "—" })
                DetailRow("修改时间", formatModified(video.dateModifiedSec))
                progress?.let {
                    DetailRow(
                        "播放进度",
                        "${formatDuration(it.positionMs)} / ${formatDuration(it.durationMs)}"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progressFraction(it.positionMs, it.durationMs) },
                        modifier = Modifier.fillMaxWidth(),
                        color = LpPrimary,
                        trackColor = LpBg
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onPlay,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LpPrimary,
                    contentColor = LpOnPrimary
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text("播放", modifier = Modifier.padding(start = 6.dp))
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DetailInfoGroup(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LpSurface, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Text(text = label, color = LpText3, fontSize = 12.sp)
        Text(text = value, color = LpText2, fontSize = 14.sp)
    }
}

private fun formatModified(sec: Long): String {
    if (sec <= 0L) return "—"
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return fmt.format(Date(sec * 1000L))
}
