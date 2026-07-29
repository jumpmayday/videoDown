package com.videoplay.app.player

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ClipExporter {

    private const val MIN_CLIP_MS = 500L

    suspend fun exportRemux(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        title: String,
        onProgress: (Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val startUs = startMs.coerceAtLeast(0L) * 1000
            val endUs = endMs.coerceAtLeast(startMs + MIN_CLIP_MS) * 1000
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safe = title.replace(Regex("""[\\/:*?"<>|]"""), "_").take(40)
            val fileName = "${safe}_${stamp}_clip.mp4"

            val cacheFile = File(context.cacheDir, "clip_$stamp.mp4")
            if (cacheFile.exists()) cacheFile.delete()

            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, sourceUri, null)
                val muxer = MediaMuxer(cacheFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val indexMap = HashMap<Int, Int>()
                val buffer = ByteBuffer.allocate(1024 * 1024)
                val info = android.media.MediaCodec.BufferInfo()

                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                        extractor.selectTrack(i)
                        indexMap[i] = muxer.addTrack(format)
                    }
                }
                muxer.start()

                val durationSpan = (endUs - startUs).coerceAtLeast(1L)
                for ((srcIndex, dstIndex) in indexMap) {
                    extractor.selectTrack(srcIndex)
                    extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    while (true) {
                        val sampleSize = extractor.readSampleData(buffer, 0)
                        if (sampleSize < 0) break
                        val time = extractor.sampleTime
                        if (time > endUs) break
                        if (time >= startUs) {
                            info.offset = 0
                            info.size = sampleSize
                            info.presentationTimeUs = time - startUs
                            info.flags = extractor.sampleFlags
                            muxer.writeSampleData(dstIndex, buffer, info)
                            val pct = ((time - startUs) * 100 / durationSpan).toInt().coerceIn(0, 99)
                            onProgress(pct)
                        }
                        extractor.advance()
                    }
                    extractor.unselectTrack(srcIndex)
                }
                muxer.stop()
                muxer.release()
            } finally {
                extractor.release()
            }

            val outUri = publishToMovies(context, cacheFile, fileName)
            cacheFile.delete()
            onProgress(100)
            outUri
        }
    }

    private fun publishToMovies(context: Context, file: File, displayName: String): String {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_MOVIES + "/LocalPlay/Clips"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法写入 Movies")
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { input -> input.copyTo(out) }
        } ?: error("无法打开输出流")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri.toString()
    }
}
