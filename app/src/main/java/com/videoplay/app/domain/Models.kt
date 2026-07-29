package com.videoplay.app.domain

import android.net.Uri

data class VideoItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val bucketId: String,
    val bucketName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val dateModifiedSec: Long,
    val relativePath: String?
) {
    val extension: String
        get() = displayName.substringAfterLast('.', "").uppercase().ifBlank { "VIDEO" }

    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else "—"

    /** 列表角标：1080P / 720P … */
    val qualityLabel: String
        get() = when {
            height >= 2160 || width >= 3840 -> "2160P"
            height >= 1440 || width >= 2560 -> "1440P"
            height >= 1080 || width >= 1920 -> "1080P"
            height >= 720 || width >= 1280 -> "720P"
            height >= 480 || width >= 854 -> "480P"
            height > 0 -> "${height}P"
            else -> "SD"
        }
}

data class FolderItem(
    val bucketId: String,
    val bucketName: String,
    val videoCount: Int,
    val coverUri: Uri?,
    val totalSizeBytes: Long = 0L,
    val totalDurationMs: Long = 0L,
    val latestModifiedSec: Long = 0L
)

enum class FolderSort {
    NAME, SIZE, DURATION, MODIFIED
}

enum class VideoSort {
    NAME, EPISODE, SIZE, DURATION, MODIFIED
}

enum class ResumeMode {
    ASK, ALWAYS_RESUME, ALWAYS_START
}
