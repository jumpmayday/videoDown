package com.videoplay.app.data.download

import com.videoplay.app.data.sniff.HlsPlaylist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 从 HLS 地址解析可信总时长（#EXTINF 汇总），用于修正 MediaStore 误扫。
 */
object HlsDurationResolver {

    suspend fun resolveMs(url: String, referer: String): Long = withContext(Dispatchers.IO) {
        if (!url.contains("m3u8", ignoreCase = true)) return@withContext 0L
        runCatching {
            fun fetch(target: String): String {
                val req = DownloadHttp.buildRequest(target, referer)
                return DownloadHttp.client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    resp.body?.string().orEmpty()
                }
            }
            val masterText = fetch(url)
            val mediaUrl = HlsPlaylist.pickBestMediaPlaylistUrl(url, masterText)
            val mediaText = if (mediaUrl == url) masterText else fetch(mediaUrl)
            HlsPlaylist.parseMediaPlaylist(mediaUrl, mediaText).durationMs
        }.getOrDefault(0L)
    }
}
