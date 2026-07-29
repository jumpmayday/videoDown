package com.videoplay.app.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Build
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.videoplay.app.VideoPlayApp
import com.videoplay.app.data.db.PlaybackProgressEntity
import com.videoplay.app.data.prefs.AppSettings
import com.videoplay.app.domain.ResumeMode
import com.videoplay.app.player.ClipExporter
import com.videoplay.app.player.ScreenshotHelper
import com.videoplay.app.ui.theme.LpBg
import com.videoplay.app.ui.theme.LpPrimary
import com.videoplay.app.ui.theme.LpSurface
import com.videoplay.app.ui.theme.LpText
import com.videoplay.app.ui.theme.LpText2
import com.videoplay.app.ui.util.formatDuration
import com.videoplay.app.ui.util.isCompleted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private val SPEED_OPTIONS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f, 5f)
private val ControlWhite = Color.White
private val OverlayTop = Color.Black.copy(alpha = 0.55f)
private val OverlayBottom = Color.Black.copy(alpha = 0.65f)

private const val PIP_MAX_ASPECT = 2.39f
private const val PIP_MIN_ASPECT = 1f / 2.39f

private enum class PlayerGestureZone { LEFT, CENTER, RIGHT }

@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
fun PlayerScreen(
    videoId: Long,
    onBack: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    viewModel: PlayerViewModel = viewModel(factory = PlayerViewModel.factory(videoId))
) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by VideoPlayApp.instance.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val video = uiState.video
    val sniffDownload = uiState.sniffDownload

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(settings.defaultSpeed) }
    var showControls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var hintText by remember { mutableStateOf<String?>(null) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showClipSheet by remember { mutableStateOf(false) }
    var showResumeDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var pendingProgress by remember { mutableStateOf<PlaybackProgressEntity?>(null) }
    var reverseLandscape by remember { mutableStateOf(false) }
    var clipPointA by remember { mutableLongStateOf(-1L) }
    var clipPointB by remember { mutableLongStateOf(-1L) }
    var clipExportProgress by remember { mutableIntStateOf(-1) }
    var loadedVideoId by remember { mutableLongStateOf(-1L) }
    var inPipMode by remember { mutableStateOf(false) }
    val speedSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val audioManager = remember {
        context.getSystemService(AudioManager::class.java)
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }

    val controlsVisible = showControls && !locked && !inPipMode

    BackHandler(enabled = !inPipMode) { onBack() }

    DisposableEffect(activity) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            inPipMode = info.isInPictureInPictureMode
            if (info.isInPictureInPictureMode) {
                showControls = false
            }
        }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            activity.removeOnPictureInPictureModeChangedListener(listener)
        }
    }

    DisposableEffect(activity) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            viewModel.saveProgress(positionMs, durationMs.coerceAtLeast(1), playbackSpeed)
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            exoPlayer.release()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    updatePipParams(activity, video?.width ?: 0, video?.height ?: 0)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    LaunchedEffect(Unit) {
        inPipMode = activity.isInPictureInPictureMode
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition
            val dur = exoPlayer.duration
            if (dur > 0) durationMs = dur
            viewModel.maybeAutosave(positionMs, durationMs.coerceAtLeast(1), playbackSpeed)
            delay(500L)
        }
    }

    LaunchedEffect(hintText) {
        if (hintText != null) {
            delay(1500L)
            hintText = null
        }
    }

    LaunchedEffect(video?.id, settings.resumeMode) {
        val current = video ?: return@LaunchedEffect
        if (loadedVideoId == current.id) return@LaunchedEffect
        loadedVideoId = current.id

        clipPointA = -1L
        clipPointB = -1L
        showResumeDialog = false
        pendingProgress = null

        exoPlayer.stop()
        exoPlayer.setMediaItem(MediaItem.fromUri(current.uri))
        exoPlayer.prepare()
        updatePipParams(activity, current.width, current.height)

        val progress = viewModel.loadProgress()
        when (settings.resumeMode) {
            ResumeMode.ALWAYS_START -> {
                playbackSpeed = settings.defaultSpeed
                exoPlayer.setPlaybackSpeed(playbackSpeed)
                exoPlayer.seekTo(0L)
                exoPlayer.playWhenReady = true
            }

            ResumeMode.ALWAYS_RESUME -> {
                if (progress != null && !isCompleted(progress.positionMs, progress.durationMs)) {
                    playbackSpeed = progress.speed
                    exoPlayer.setPlaybackSpeed(playbackSpeed)
                    exoPlayer.seekTo(progress.positionMs)
                } else {
                    playbackSpeed = settings.defaultSpeed
                    exoPlayer.setPlaybackSpeed(playbackSpeed)
                }
                exoPlayer.playWhenReady = true
            }

            ResumeMode.ASK -> {
                if (progress != null && !isCompleted(progress.positionMs, progress.durationMs)) {
                    pendingProgress = progress
                    showResumeDialog = true
                    exoPlayer.playWhenReady = false
                } else {
                    playbackSpeed = settings.defaultSpeed
                    exoPlayer.setPlaybackSpeed(playbackSpeed)
                    exoPlayer.playWhenReady = true
                }
            }
        }
    }

    fun showHint(text: String) {
        hintText = text
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun seekBy(deltaSec: Int) {
        val target = (exoPlayer.currentPosition + deltaSec * 1000L)
            .coerceIn(0L, durationMs.coerceAtLeast(1L))
        exoPlayer.seekTo(target)
        showHint("${if (deltaSec >= 0) "+" else ""}${deltaSec}s")
    }

    fun reopenCurrentVideo() {
        loadedVideoId = -1L
    }

    fun adjustBrightness(deltaY: Float, zoneHeight: Float) {
        val attrs = activity.window.attributes
        val current = attrs.screenBrightness.takeIf { it >= 0f } ?: 0.5f
        val next = (current - deltaY / zoneHeight * 0.6f).coerceIn(0.05f, 1f)
        attrs.screenBrightness = next
        activity.window.attributes = attrs
        showHint("亮度 ${(next * 100).toInt()}%")
    }

    fun adjustVolume(deltaY: Float, zoneHeight: Float) {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val delta = (-deltaY / zoneHeight * maxVolume * 0.8f).toInt()
        val next = (current + delta).coerceIn(0, maxVolume)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        showHint("音量 ${next * 100 / maxVolume.coerceAtLeast(1)}%")
    }

    fun enterPipMode() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            showHint("当前系统不支持小窗")
            return
        }
        updatePipParams(activity, video?.width ?: 0, video?.height ?: 0)
        try {
            val entered = activity.enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(pipAspect(video?.width ?: 0, video?.height ?: 0))
                    .build()
            )
            if (!entered) showHint("无法进入小窗")
        } catch (_: IllegalStateException) {
            showHint("无法进入小窗")
        }
    }

    fun copyDownloadUrl() {
        val url = sniffDownload?.url ?: return
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("download_url", url))
        showHint("已复制下载地址")
    }

    fun openDownloadPage() {
        onOpenDownloads()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    playerViewRef = this
                }
            },
            update = { view ->
                view.player = exoPlayer
                playerViewRef = view
            },
            modifier = Modifier.fillMaxSize()
        )

        if (!locked && !inPipMode) {
            Row(modifier = Modifier.fillMaxSize()) {
                PlayerGestureZone.entries.forEach { zone ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .pointerInput(
                                zone,
                                video?.id,
                                settings.seekStepSec,
                                settings.seekDragSensitivity,
                                durationMs
                            ) {
                                var totalDrag = Offset.Zero
                                var seekStart = 0L
                                var cumulativeX = 0f
                                detectDragGestures(
                                    onDragStart = {
                                        totalDrag = Offset.Zero
                                        seekStart = exoPlayer.currentPosition
                                        cumulativeX = 0f
                                    },
                                    onDragEnd = { },
                                    onDragCancel = { },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        totalDrag += Offset(dragAmount.x, dragAmount.y)
                                        when (zone) {
                                            PlayerGestureZone.LEFT -> {
                                                if (abs(totalDrag.y) >= abs(totalDrag.x)) {
                                                    adjustBrightness(dragAmount.y, size.height.toFloat())
                                                }
                                            }
                                            PlayerGestureZone.CENTER -> {
                                                if (abs(totalDrag.x) >= abs(totalDrag.y)) {
                                                    cumulativeX += dragAmount.x
                                                    val span = durationMs.coerceAtLeast(1L)
                                                    val target = (
                                                        seekStart +
                                                            (cumulativeX / size.width * span * settings.seekDragSensitivity).toLong()
                                                        ).coerceIn(0L, span)
                                                    exoPlayer.seekTo(target)
                                                    showHint(
                                                        "${formatDuration(target)} / ${formatDuration(span)}"
                                                    )
                                                }
                                            }
                                            PlayerGestureZone.RIGHT -> {
                                                if (abs(totalDrag.y) >= abs(totalDrag.x)) {
                                                    adjustVolume(dragAmount.y, size.height.toFloat())
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            .pointerInput(zone, settings.seekStepSec) {
                                detectTapGestures(
                                    onTap = { showControls = !showControls },
                                    onDoubleTap = {
                                        when (zone) {
                                            PlayerGestureZone.LEFT -> seekBy(-settings.seekStepSec)
                                            PlayerGestureZone.CENTER -> togglePlayPause()
                                            PlayerGestureZone.RIGHT -> seekBy(settings.seekStepSec)
                                        }
                                    }
                                )
                            }
                    )
                }
            }
        } else if (!inPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { /* locked: ignore */ })
                    }
            )
        }

        if (!inPipMode) {
            SideActionButton(
                icon = if (locked) Icons.Default.Lock else Icons.Default.LockOpen,
                label = if (locked) "解锁" else "锁屏",
                onClick = { locked = !locked },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
            )
        }

        if (!locked && !inPipMode) {
            SideActionButton(
                icon = Icons.Default.CameraAlt,
                label = "截图",
                onClick = {
                    val v = video ?: return@SideActionButton
                    scope.launch {
                        val result = ScreenshotHelper.capture(
                            context = context,
                            playerView = playerViewRef,
                            videoUri = v.uri.toString(),
                            videoTitle = v.displayName,
                            positionMs = exoPlayer.currentPosition
                        )
                        result.fold(
                            onSuccess = { showHint("截图已保存") },
                            onFailure = { showHint("截图失败") }
                        )
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to OverlayTop,
                                0.22f to Color.Transparent,
                                0.72f to Color.Transparent,
                                1f to OverlayBottom
                            )
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = ControlWhite
                        )
                    }
                    Text(
                        text = video?.displayName.orEmpty(),
                        color = ControlWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (sniffDownload != null) {
                        IconButton(onClick = { copyDownloadUrl() }) {
                            Icon(Icons.Default.Link, "复制下载地址", tint = ControlWhite)
                        }
                        IconButton(onClick = { openDownloadPage() }) {
                            Icon(Icons.Default.Download, "下载任务", tint = ControlWhite)
                        }
                    }
                    IconButton(onClick = { enterPipMode() }) {
                        Icon(
                            Icons.Default.PictureInPictureAlt,
                            contentDescription = "小窗模式",
                            tint = ControlWhite
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Default.MoreVert, "更多", tint = ControlWhite)
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = LpSurface
                        ) {
                            DropdownMenuItem(
                                text = { Text("截取片段", color = LpText) },
                                leadingIcon = {
                                    Icon(Icons.Default.ContentCut, null, tint = LpText)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showClipSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("上一集", color = LpText) },
                                leadingIcon = {
                                    Icon(Icons.Default.SkipPrevious, null, tint = LpText)
                                },
                                enabled = uiState.siblings.isNotEmpty(),
                                onClick = {
                                    showMoreMenu = false
                                    viewModel.previous()
                                    reopenCurrentVideo()
                                }
                            )
                            if (sniffDownload != null) {
                                DropdownMenuItem(
                                    text = { Text("跳转下载页", color = LpText) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Download, null, tint = LpText)
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        openDownloadPage()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("复制下载地址", color = LpText) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Link, null, tint = LpText)
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        copyDownloadUrl()
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Slider(
                            value = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f,
                            onValueChange = { fraction ->
                                val target = (fraction * durationMs).toLong()
                                exoPlayer.seekTo(target)
                                positionMs = target
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(12.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = ControlWhite,
                                activeTrackColor = ControlWhite,
                                inactiveTrackColor = ControlWhite.copy(alpha = 0.28f)
                            )
                        )
                        Text(
                            text = "${formatDuration(positionMs)}/${formatDuration(durationMs)}",
                            color = ControlWhite.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 0.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { togglePlayPause() }) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "暂停" else "播放",
                                tint = ControlWhite,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.next()
                                reopenCurrentVideo()
                            },
                            enabled = uiState.siblings.isNotEmpty()
                        ) {
                            Icon(
                                Icons.Default.SkipNext,
                                contentDescription = "下一集",
                                tint = ControlWhite,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            if (sniffDownload != null) {
                                openDownloadPage()
                            }
                        }) {
                            Text(
                                text = if (sniffDownload != null) "嗅探下载" else "本地视频",
                                color = ControlWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        TextButton(onClick = { showSpeedSheet = true }) {
                            Text(
                                text = "倍速",
                                color = ControlWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        IconButton(onClick = {
                            reverseLandscape = !reverseLandscape
                            activity.requestedOrientation = if (reverseLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                        }) {
                            Icon(
                                Icons.Default.ScreenRotation,
                                contentDescription = "旋转",
                                tint = ControlWhite
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = hintText != null && !inPipMode,
            modifier = Modifier.align(Alignment.Center)
        ) {
            Text(
                text = hintText.orEmpty(),
                color = ControlWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .background(LpBg.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }
    }

    if (showResumeDialog && pendingProgress != null && !inPipMode) {
        val progress = pendingProgress!!
        AlertDialog(
            onDismissRequest = {
                showResumeDialog = false
                playbackSpeed = settings.defaultSpeed
                exoPlayer.setPlaybackSpeed(playbackSpeed)
                exoPlayer.playWhenReady = true
            },
            containerColor = LpSurface,
            title = { Text("继续播放？", color = LpText) },
            text = {
                Text(
                    "上次看到 ${formatDuration(progress.positionMs)}",
                    color = LpText2
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    playbackSpeed = progress.speed
                    exoPlayer.setPlaybackSpeed(playbackSpeed)
                    exoPlayer.seekTo(progress.positionMs)
                    showResumeDialog = false
                    exoPlayer.playWhenReady = true
                }) {
                    Text("继续播放", color = LpPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showResumeDialog = false
                    playbackSpeed = settings.defaultSpeed
                    exoPlayer.setPlaybackSpeed(playbackSpeed)
                    exoPlayer.playWhenReady = true
                }) {
                    Text("从头播放", color = LpText2)
                }
            }
        )
    }

    if (showSpeedSheet && !inPipMode) {
        ModalBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            sheetState = speedSheetState,
            containerColor = LpSurface
        ) {
            Text(
                "播放倍速",
                color = LpText,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            SPEED_OPTIONS.forEach { speed ->
                TextButton(
                    onClick = {
                        playbackSpeed = speed
                        exoPlayer.setPlaybackSpeed(speed)
                        showSpeedSheet = false
                        showHint("倍速 ${speed}x")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${speed}x",
                        color = if (speed == playbackSpeed) LpPrimary else LpText,
                        fontWeight = if (speed == playbackSpeed) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }

    if (showClipSheet && video != null && !inPipMode) {
        val v = video
        ModalBottomSheet(
            onDismissRequest = { showClipSheet = false },
            sheetState = clipSheetState,
            containerColor = LpSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text("片段截取", color = LpText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "当前 ${formatDuration(positionMs)}",
                    color = LpText2,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = {
                        clipPointA = positionMs
                        showHint("A 点 ${formatDuration(clipPointA)}")
                    }) {
                        Text(
                            "设为 A (${if (clipPointA >= 0) formatDuration(clipPointA) else "--:--"})",
                            color = LpPrimary
                        )
                    }
                    TextButton(onClick = {
                        clipPointB = positionMs
                        showHint("B 点 ${formatDuration(clipPointB)}")
                    }) {
                        Text(
                            "设为 B (${if (clipPointB >= 0) formatDuration(clipPointB) else "--:--"})",
                            color = LpPrimary
                        )
                    }
                }
                if (clipExportProgress >= 0) {
                    LinearProgressIndicator(
                        progress = { clipExportProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        color = LpPrimary,
                        trackColor = LpBg
                    )
                    Text(
                        "导出中 $clipExportProgress%",
                        color = LpText2,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                TextButton(
                    onClick = {
                        if (clipPointA < 0 || clipPointB < 0) {
                            showHint("请先设置 A、B 点")
                            return@TextButton
                        }
                        val start = minOf(clipPointA, clipPointB)
                        val end = maxOf(clipPointA, clipPointB)
                        if (end - start < 500) {
                            showHint("片段至少 0.5 秒")
                            return@TextButton
                        }
                        scope.launch {
                            clipExportProgress = 0
                            ClipExporter.exportRemux(
                                context = context,
                                sourceUri = v.uri,
                                startMs = start,
                                endMs = end,
                                title = v.displayName
                            ) { pct -> clipExportProgress = pct }
                                .fold(
                                    onSuccess = {
                                        showHint("导出成功")
                                        Toast.makeText(
                                            context,
                                            "已保存到 Movies/LocalPlay/Clips",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onFailure = { showHint("导出失败") }
                                )
                            clipExportProgress = -1
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                    enabled = clipExportProgress < 0
                ) {
                    if (clipExportProgress >= 0) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = LpPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("导出片段", color = LpPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SideActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = ControlWhite,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = ControlWhite.copy(alpha = 0.9f),
            fontSize = 10.sp
        )
    }
}

private fun pipAspect(width: Int, height: Int): Rational {
    if (width <= 0 || height <= 0) return Rational(16, 9)
    var w = width.toFloat()
    var h = height.toFloat()
    val ratio = w / h
    when {
        ratio > PIP_MAX_ASPECT -> {
            w = 239f
            h = 100f
        }
        ratio < PIP_MIN_ASPECT -> {
            w = 100f
            h = 239f
        }
    }
    return Rational(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
}

private fun updatePipParams(activity: Activity, width: Int, height: Int) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    try {
        activity.setPictureInPictureParams(
            PictureInPictureParams.Builder()
                .setAspectRatio(pipAspect(width, height))
                .build()
        )
    } catch (_: IllegalStateException) {
        // Activity 尚未就绪时忽略
    }
}
