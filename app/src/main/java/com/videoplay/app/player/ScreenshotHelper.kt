package com.videoplay.app.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

object ScreenshotHelper {

    suspend fun capture(
        context: Context,
        playerView: View?,
        videoUri: String,
        videoTitle: String,
        positionMs: Long
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = captureFromView(playerView)
                ?: captureFromRetriever(context, videoUri, positionMs)
                ?: error("无法截取画面")
            savePng(context, bitmap, videoTitle)
        }
    }

    private suspend fun captureFromView(view: View?): Bitmap? {
        if (view == null) return null
        return when (view) {
            is TextureView -> view.bitmap
            is SurfaceView -> copySurface(view)
            else -> {
                val child = (view as? android.view.ViewGroup)?.let { findSurfaceOrTexture(it) }
                when (child) {
                    is TextureView -> child.bitmap
                    is SurfaceView -> copySurface(child)
                    else -> null
                }
            }
        }
    }

    private fun findSurfaceOrTexture(group: android.view.ViewGroup): View? {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child is TextureView || child is SurfaceView) return child
            if (child is android.view.ViewGroup) {
                findSurfaceOrTexture(child)?.let { return it }
            }
        }
        return null
    }

    private suspend fun copySurface(surfaceView: SurfaceView): Bitmap? =
        suspendCancellableCoroutine { cont ->
            val bmp = Bitmap.createBitmap(
                surfaceView.width.coerceAtLeast(1),
                surfaceView.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            try {
                PixelCopy.request(surfaceView, bmp, { result ->
                    if (result == PixelCopy.SUCCESS) cont.resume(bmp) else cont.resume(null)
                }, android.os.Handler(android.os.Looper.getMainLooper()))
            } catch (e: Exception) {
                cont.resume(null)
            }
        }

    private fun captureFromRetriever(context: Context, uri: String, positionMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, android.net.Uri.parse(uri))
            retriever.getFrameAtTime(positionMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun savePng(context: Context, bitmap: Bitmap, title: String): String {
        val safe = title.replace(Regex("""[\\/:*?"<>|]"""), "_").take(40)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "${safe}_$stamp.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/LocalPlay/Screenshots"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法写入图库")
        resolver.openOutputStream(uri)?.use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                error("PNG 压缩失败")
            }
        } ?: error("无法打开输出流")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri.toString()
    }
}
