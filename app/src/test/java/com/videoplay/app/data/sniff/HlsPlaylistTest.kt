package com.videoplay.app.data.sniff

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsPlaylistTest {

    @Test
    fun parseMediaPlaylist_sumsExtinfDuration() {
        val text = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXTINF:6.006,
            seg0.ts
            #EXTINF:5.5,
            seg1.ts
            #EXTINF:6.0,
            seg2.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        val playlist = HlsPlaylist.parseMediaPlaylist(
            "https://cdn.example.com/video/index.m3u8",
            text
        )
        assertEquals(3, playlist.segmentUrls.size)
        assertEquals(17506L, playlist.durationMs)
        assertTrue(playlist.segmentUrls[0].endsWith("seg0.ts"))
    }

    @Test
    fun pickBestMediaPlaylistUrl_selectsHighestBandwidth() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000
            low.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2500000
            high.m3u8
        """.trimIndent()
        val picked = HlsPlaylist.pickBestMediaPlaylistUrl(
            "https://cdn.example.com/master.m3u8",
            master
        )
        assertEquals("https://cdn.example.com/high.m3u8", picked)
    }
}
