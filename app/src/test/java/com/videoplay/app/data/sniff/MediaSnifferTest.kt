package com.videoplay.app.data.sniff

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSnifferTest {

    @Test
    fun parseHtml_playerAaaaWithoutSemicolon_extractsM3u8() {
        val html = """
            <html><body>
            <script type="text/javascript">
            var player_aaaa={"flag":"play","encrypt":0,"url":"https:\/\/v14.zuidazym3u8.com\/yyv14\/202607\/26\/gedBMHxG5527\/video\/index.m3u8","url_next":"","from":"zuidam3u8"}
            </script>
            </body></html>
        """.trimIndent()

        val results = MediaSniffer.parseHtml(html, "https://www.huanyuxing.com/p/id-206202-2-1.html")
        assertEquals(1, results.size)
        assertTrue(results[0].isHls)
        assertEquals(
            "https://v14.zuidazym3u8.com/yyv14/202607/26/gedBMHxG5527/video/index.m3u8",
            results[0].url
        )
    }

    @Test
    fun parseHtml_playerAaaaWithSemicolon_stillWorks() {
        val html = """player_aaaa={"url":"https:\/\/cdn.example.com\/a\/index.m3u8"};"""
        val results = MediaSniffer.parseHtml(html)
        assertEquals(1, results.size)
        assertEquals("https://cdn.example.com/a/index.m3u8", results[0].url)
    }

    @Test
    fun parseHtml_escapedMp4InPage_extracts() {
        val html = """var x = "https:\/\/cdn.example.com\/film.mp4?token=1";"""
        val results = MediaSniffer.parseHtml(html)
        assertEquals(1, results.size)
        assertEquals("https://cdn.example.com/film.mp4?token=1", results[0].url)
    }

    @Test
    fun sanitizeMediaUrl_decodesUnicodePathInM3u8() {
        val raw =
            "https://c1.rrcdnbf2.com/video/juemingdushidisiji/\\u7b2c10\\u96c6/index.m3u8"
        val sanitized = MediaSniffer.sanitizeMediaUrl(raw)
        assertEquals(
            "https://c1.rrcdnbf2.com/video/juemingdushidisiji/第10集/index.m3u8",
            sanitized
        )
    }

    @Test
    fun parseHtml_unicodeEscapedM3u8Path_decodesUrl() {
        val html = """
            player_aaaa={"url":"https:\/\/c1.rrcdnbf2.com\/video\/juemingdushidisiji\/\u7b2c10\u96c6\/index.m3u8","from":"bf"}
        """.trimIndent()
        val results = MediaSniffer.parseHtml(html)
        assertEquals(1, results.size)
        assertEquals(
            "https://c1.rrcdnbf2.com/video/juemingdushidisiji/%E7%AC%AC10%E9%9B%86/index.m3u8",
            results[0].url
        )
    }
}
