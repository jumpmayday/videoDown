package com.videoplay.app.data.download

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.concurrent.TimeUnit

class DownloadUrlEncodingTest {

  private val client = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .build()

  @Test
  fun okhttp_parsesUnicodePath_inM3u8Url() {
    val raw = "https://c1.rrcdnbf2.com/video/juemingdushidisiji/第01集/index.m3u8"
    val parsed = raw.toHttpUrlOrNull()
    assertNotNull(parsed)
    println("parsed=$parsed")
  }

  @Test
  fun headRequest_rrcdnbf2_returnsQuickly() {
    val raw = "https://c1.rrcdnbf2.com/video/juemingdushidisiji/第01集/index.m3u8"
    val req = Request.Builder()
      .url(raw)
      .head()
      .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36")
      .header("Referer", "https://www.huanyuxing.com/p/id-65870-5-1.html")
      .build()
    client.newCall(req).execute().use { resp ->
      println("code=${resp.code} url=${req.url}")
    }
  }
}
