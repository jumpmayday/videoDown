package com.videoplay.app.ui.sniff

import com.videoplay.app.data.sniff.SniffedMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SniffGroupTest {

    @Test
    fun groupBySource_keepsSourcesSeparateAndDedupsEpisode() {
        val results = listOf(
            SniffedMedia("http://a/1.m3u8", "m3u8", true, "剧", "百度云", "第01集"),
            SniffedMedia("http://b/1.m3u8", "m3u8", true, "剧", "暴风云", "第01集"),
            SniffedMedia("http://a/1-dup.mp4", "mp4", false, "剧", "百度云", "第01集"),
            SniffedMedia("http://a/2.m3u8", "m3u8", true, "剧", "百度云", "第02集")
        )

        val groups = SniffViewModel.groupBySource(results)

        assertEquals(listOf("百度云", "暴风云"), groups.map { it.sourceName })
        assertEquals(2, groups[0].items.size)
        assertEquals(1, groups[1].items.size)
        assertTrue(groups[0].items.any { it.isHls && it.episodeLabel == "第01集" })
        assertEquals("第02集", groups[0].items[1].episodeLabel)
    }

    @Test
    fun groupBySource_blankSourceGoesToOther() {
        val results = listOf(
            SniffedMedia("http://x.m3u8", "m3u8", true, episodeLabel = "HD")
        )
        val groups = SniffViewModel.groupBySource(results)
        assertEquals(SniffViewModel.SOURCE_OTHER, groups.single().sourceName)
    }
}
