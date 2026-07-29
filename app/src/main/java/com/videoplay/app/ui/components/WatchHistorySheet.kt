package com.videoplay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.videoplay.app.domain.VideoItem
import com.videoplay.app.ui.theme.LpBg
import com.videoplay.app.ui.theme.LpSurface
import com.videoplay.app.ui.theme.LpText
import com.videoplay.app.ui.theme.LpText2
import com.videoplay.app.ui.theme.LpText3
import com.videoplay.app.ui.theme.ListBg
import com.videoplay.app.ui.theme.ListText
import com.videoplay.app.ui.theme.ListTextSecondary
import com.videoplay.app.ui.theme.ListThumb
import com.videoplay.app.ui.util.formatWatchProgress

data class WatchHistoryEntry(
    val video: VideoItem,
    val positionMs: Long,
    val updatedAt: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchHistorySheet(
    title: String,
    entries: List<WatchHistoryEntry>,
    onSelect: (VideoItem) -> Unit,
    onDismiss: () -> Unit,
    useDarkTheme: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val bg = if (useDarkTheme) LpSurface else ListBg
    val cardBg = if (useDarkTheme) LpBg else ListThumb.copy(alpha = 0.15f)
    val titleColor = if (useDarkTheme) LpText else ListText
    val subColor = if (useDarkTheme) LpText3 else ListTextSecondary

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = bg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(title, color = titleColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            if (entries.isEmpty()) {
                Text("暂无播放记录", color = subColor, fontSize = 14.sp, modifier = Modifier.padding(vertical = 24.dp))
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    entries.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(cardBg)
                                .clickable { onSelect(entry.video) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VideoThumb(
                                uri = entry.video.uri,
                                modifier = Modifier.size(width = 72.dp, height = 40.dp),
                                corner = 4.dp,
                                showGradient = false,
                                placeholderColor = ListThumb
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.video.displayName,
                                    color = titleColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatWatchProgress(entry.positionMs, entry.video.durationMs),
                                    color = subColor,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
