package com.videoplay.app.data.download

import android.util.Log
import com.videoplay.app.BuildConfig
import com.videoplay.app.data.sniff.MediaSniffer
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * 下载模块 HTTP 工具：统一客户端、URL 编码、调试日志与错误文案。
 */
object DownloadHttp {

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(45, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .followRedirects(true)
        .dispatcher(
            okhttp3.Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 4
            }
        )
        .build()

    fun encodeRequestUrl(raw: String): String {
        val sanitized = MediaSniffer.sanitizeMediaUrl(raw)
        return sanitized.toHttpUrlOrNull()?.toString() ?: sanitized
    }

    fun buildRequest(url: String, referer: String, range: String? = null): Request {
        val builder = Request.Builder()
            .url(encodeRequestUrl(url))
            .header("User-Agent", USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        if (referer.isNotBlank()) {
            builder.header("Referer", referer)
            builder.header("Origin", referer.toHttpUrlOrNull()?.let { "${it.scheme}://${it.host}" } ?: referer)
        }
        if (!range.isNullOrBlank()) builder.header("Range", range)
        return builder.build()
    }

    /** 下载前快速探测资源是否可达，避免长时间卡在无效链路上。 */
    fun probeReachable(url: String, referer: String): ProbeResult {
        val encoded = encodeRequestUrl(url)
        val host = encoded.toHttpUrlOrNull()?.host.orEmpty()
        val started = System.currentTimeMillis()
        return try {
            // 许多视频 CDN 对 HEAD 返回 405/502，但对 GET 正常；HEAD 失败时回退轻量 GET
            val head = buildRequest(encoded, referer).newBuilder().head().build()
            client.newCall(head).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 206) {
                    return ProbeResult(
                        ok = true,
                        httpCode = resp.code,
                        host = host,
                        elapsedMs = System.currentTimeMillis() - started,
                        error = null
                    )
                }
                logDebug("probe HEAD id host=$host code=${resp.code}, fallback GET")
            }
            val getReq = buildRequest(encoded, referer, range = "bytes=0-0")
            client.newCall(getReq).execute().use { resp ->
                // 丢弃 body，只验证可达
                resp.body?.close()
                val ok = resp.isSuccessful || resp.code == 206
                ProbeResult(
                    ok = ok,
                    httpCode = resp.code,
                    host = host,
                    elapsedMs = System.currentTimeMillis() - started,
                    error = if (ok) null else "HTTP ${resp.code}"
                )
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - started
            ProbeResult(
                ok = false,
                httpCode = null,
                host = host,
                elapsedMs = elapsed,
                error = formatError(e, host)
            )
        }
    }

    data class ProbeResult(
        val ok: Boolean,
        val httpCode: Int?,
        val host: String,
        val elapsedMs: Long,
        val error: String?
    )

    fun formatError(e: Throwable, host: String = ""): String {
        return when (e) {
            is SocketTimeoutException -> {
                val phase = if (e.message?.contains("connect", true) == true) "连接" else "读取"
                if (host.isNotBlank()) "${phase}超时: $host" else "${phase}超时"
            }
            is UnknownHostException -> "DNS 解析失败: ${host.ifBlank { e.message ?: "未知主机" }}"
            is SSLException -> "SSL 握手失败: ${host.ifBlank { e.message ?: "未知" }}"
            is IOException -> {
                val msg = e.message.orEmpty()
                when {
                    msg.equals("timeout", ignoreCase = true) ->
                        if (host.isNotBlank()) "连接超时: $host" else "连接超时"
                    msg.isNotBlank() -> msg
                    else -> "网络错误"
                }
            }
            else -> e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
        }
    }

    fun logDebug(message: String, throwable: Throwable? = null) {
        if (!BuildConfig.DEBUG) return
        if (throwable == null) {
            Log.d(TAG, message)
        } else {
            Log.d(TAG, message, throwable)
        }
    }

    fun logWarn(message: String, throwable: Throwable? = null) {
        if (throwable == null) {
            Log.w(TAG, message)
        } else {
            Log.w(TAG, message, throwable)
        }
    }

    private const val TAG = "DownloadService"
}
