package com.videoplay.app.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import androidx.compose.ui.platform.LocalContext
import com.videoplay.app.ui.theme.LpPrimary
import com.videoplay.app.ui.theme.LpSuccess
import com.videoplay.app.ui.theme.LpThumb

@Composable
fun VideoThumb(
    uri: Uri?,
    modifier: Modifier = Modifier,
    corner: Dp = 10.dp,
    progress: Float = 0f,
    completed: Boolean = false,
    showGradient: Boolean = true,
    placeholderColor: Color = LpThumb
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(placeholderColor)
    ) {
        if (uri != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(uri)
                    .videoFrameMillis(1_000)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (showGradient) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                            startY = 40f
                        )
                    )
            )
        }
        if (progress > 0f || completed) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .background(Color.White.copy(alpha = 0.15f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (completed) 1f else progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .background(if (completed) LpSuccess else LpPrimary)
                )
            }
        }
    }
}
