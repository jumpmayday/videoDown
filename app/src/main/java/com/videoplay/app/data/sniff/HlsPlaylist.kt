package com.videoplay.app.data.sniff

/**
 * HLS 播放列表解析：汇总 #EXTINF 得到可信总时长（MediaStore 对拼接 TS 常扫错）。
 */
object HlsPlaylist {

    data class MediaPlaylist(
        val segmentUrls: List<String>,
        val durationMs: Long
    )

    fun resolveUrl(baseUrl: String, raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (trimmed.startsWith("//")) return "https:$trimmed"
        return try {
            java.net.URI(baseUrl).resolve(trimmed).toString()
        } catch (_: Exception) {
            trimmed
        }
    }

    /** 从 master 中选 BANDWIDTH 最高的 media playlist URL；若本身是 media 则原样返回。 */
    fun pickBestMediaPlaylistUrl(masterOrMediaUrl: String, text: String): String {
        val normalized = text.replace("\r", "")
        if (!normalized.contains("#EXT-X-STREAM-INF")) return masterOrMediaUrl
        val lines = normalized.split('\n')
        var bestUrl: String? = null
        var bestBw = -1L
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val bw = Regex("""BANDWIDTH=(\d+)""")
                    .find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: -1L
                var j = i + 1
                while (j < lines.size && lines[j].trim().isEmpty()) j++
                if (j < lines.size) {
                    val candidate = lines[j].trim()
                    if (bw > bestBw && candidate.isNotBlank() && !candidate.startsWith("#")) {
                        bestBw = bw
                        bestUrl = resolveUrl(masterOrMediaUrl, candidate)
                    }
                }
                i = j
            } else {
                i++
            }
        }
        return bestUrl ?: masterOrMediaUrl
    }

    fun parseMediaPlaylist(mediaUrl: String, mediaText: String): MediaPlaylist {
        val segmentUrls = ArrayList<String>()
        var durationMs = 0L
        var pendingExtinfSec = 0.0
        mediaText.replace("\r", "").split('\n').forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.startsWith("#EXTINF:") -> {
                    pendingExtinfSec = line
                        .removePrefix("#EXTINF:")
                        .substringBefore(',')
                        .toDoubleOrNull()
                        ?: 0.0
                }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    segmentUrls += resolveUrl(mediaUrl, line)
                    durationMs += (pendingExtinfSec * 1000.0).toLong()
                    pendingExtinfSec = 0.0
                }
            }
        }
        return MediaPlaylist(segmentUrls = segmentUrls, durationMs = durationMs)
    }

    fun hasAes128(mediaText: String): Boolean {
        return mediaText.contains("#EXT-X-KEY", ignoreCase = true) &&
            mediaText.contains("AES-128", ignoreCase = true)
    }
}
