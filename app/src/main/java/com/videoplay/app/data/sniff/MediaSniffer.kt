package com.videoplay.app.data.sniff

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class SniffedMedia(
    val url: String,
    val label: String,
    val isHls: Boolean,
    /** 影片/剧集标题，如「某人的房间」 */
    val title: String = "",
    /** 线路/节点名，如「最大云」「无尽」 */
    val sourceName: String = "",
    /** 分集或清晰度，如「HD」「第01集」 */
    val episodeLabel: String = "",
    /** 分集播放页，用作下载 Referer */
    val pageUrl: String = ""
) {
    val displayName: String
        get() {
            val main = title.ifBlank { sourceName.ifBlank { label } }
            val sub = when {
                sourceName.isNotBlank() && title.isNotBlank() && episodeLabel.isNotBlank() ->
                    "$sourceName · $episodeLabel"
                sourceName.isNotBlank() && title.isNotBlank() -> sourceName
                episodeLabel.isNotBlank() && title.isNotBlank() -> episodeLabel
                sourceName.isNotBlank() && title.isBlank() -> sourceName
                else -> label
            }
            return if (title.isNotBlank() && sub.isNotBlank() && sub != title) {
                "$main · $sub"
            } else {
                main
            }
        }
}

data class PlaySourceLink(
    val sourceName: String,
    val playPageUrl: String,
    val episodeLabel: String
)

object MediaSniffer {

    private const val SNIFF_SOURCE_CONCURRENCY = 6

    /** 解码失败时 JDK 填充的替换字符，用于判定编码猜错 */
    private const val REPLACEMENT_CHAR = '\uFFFD'

    /** meta charset 一般在 <head> 开头，扫描前 4KB 足够 */
    private const val META_SCAN_BYTES = 4096

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .dispatcher(
            okhttp3.Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 8
            }
        )
        .build()

    private val urlPattern = Pattern.compile(
        """https?://[^\s"'<>\\]+?\.(?:mp4|m3u8|mkv|webm|mov)(?:\?[^\s"'<>\\]*)?""",
        Pattern.CASE_INSENSITIVE
    )

    private val playerJson = Pattern.compile(
        """player_aaaa\s*=\s*(\{.*?\})\s*(?:;|(?=</script>)|$)""",
        Pattern.DOTALL or Pattern.CASE_INSENSITIVE
    )

    private val urlField = Pattern.compile(
        """"(?:url|url_next)"\s*:\s*"([^"]+)""""
    )

    private val fromField = Pattern.compile(
        """"from"\s*:\s*"([^"]+)""""
    )

    private val vodNameField = Pattern.compile(
        """"vod_name"\s*:\s*"([^"]+)""""
    )

    private val playTabList = Pattern.compile(
        """<ul[^>]*id\s*=\s*["']play["'][^>]*>(.*?)</ul>""",
        Pattern.DOTALL or Pattern.CASE_INSENSITIVE
    )

    private val playTabItem = Pattern.compile(
        """<li[^>]*>(.*?)</li>""",
        Pattern.DOTALL or Pattern.CASE_INSENSITIVE
    )

    private val videoListBlock = Pattern.compile(
        """<div[^>]*class\s*=\s*["'][^"']*videolist[^"']*["'][^>]*>(.*?)</div>""",
        Pattern.DOTALL or Pattern.CASE_INSENSITIVE
    )

    private val playHref = Pattern.compile(
        """href\s*=\s*["']([^"']*/p/[^"']+)["'][^>]*>([^<]*)""",
        Pattern.CASE_INSENSITIVE
    )

    /** 同时匹配 <meta charset="gbk"> 与 <meta http-equiv=... content="text/html; charset=gbk"> */
    private val metaCharset = Pattern.compile(
        """<meta[^>]+charset\s*=\s*["']?\s*([a-zA-Z0-9_\-]+)""",
        Pattern.CASE_INSENSITIVE
    )

    private val h1Pattern = Pattern.compile(
        """<h1[^>]*>(.*?)</h1>""",
        Pattern.DOTALL or Pattern.CASE_INSENSITIVE
    )

    fun isDirectMedia(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.startsWith("blob:")) return false
        // 避免域名里带 m3u8 字样误判（如 zuidazym3u8.com 路径无扩展名）
        val path = lower.substringAfter("://").substringAfter('/')
        return path.contains(".m3u8") || path.contains(".mp4") ||
            path.contains(".mkv") || path.contains(".webm") ||
            path.contains(".mov")
    }

    suspend fun sniff(pageUrl: String): List<SniffedMedia> = withContext(Dispatchers.IO) {
        if (isDirectMedia(pageUrl)) {
            return@withContext listOf(toMedia(pageUrl))
        }
        val html = fetch(pageUrl)
        val pageTitle = extractPageTitle(html)
        val sources = extractPlaySources(html, pageUrl)
        if (sources.isNotEmpty()) {
            val found = ConcurrentHashMap<String, SniffedMedia>()
            // 当前页若已有 player，优先解析，避免空等全集爬取
            parsePlayerMedia(
                html = html,
                pageUrl = pageUrl,
                fallbackTitle = pageTitle,
                sourceName = "",
                episodeLabel = "",
                refererPageUrl = pageUrl
            ).forEach { media ->
                found.putIfAbsent(normalizeUrlKey(media.url), media)
            }
            coroutineScope {
                val semaphore = Semaphore(SNIFF_SOURCE_CONCURRENCY)
                sources.map { source ->
                    async {
                        semaphore.withPermit {
                            try {
                                val playHtml = fetch(source.playPageUrl)
                                parsePlayerMedia(
                                    html = playHtml,
                                    pageUrl = source.playPageUrl,
                                    fallbackTitle = pageTitle,
                                    sourceName = source.sourceName,
                                    episodeLabel = source.episodeLabel,
                                    refererPageUrl = source.playPageUrl
                                ).forEach { media ->
                                    found.putIfAbsent(normalizeUrlKey(media.url), media)
                                }
                            } catch (e: Exception) {
                                android.util.Log.w(
                                    "MediaSniffer",
                                    "play source failed: ${source.playPageUrl}",
                                    e
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
            if (found.isNotEmpty()) return@withContext found.values.toList()
        }
        parseHtml(html, pageUrl, pageTitle)
    }

    /** 仅解析已拿到的 HTML（WebView 当前页），不做额外网络请求。 */
    fun sniffLoadedHtml(html: String, pageUrl: String): List<SniffedMedia> {
        if (html.isBlank()) return emptyList()
        val pageTitle = extractPageTitle(html)
        val fromPlayer = parsePlayerMedia(
            html = html,
            pageUrl = pageUrl,
            fallbackTitle = pageTitle,
            sourceName = "",
            episodeLabel = "",
            refererPageUrl = pageUrl
        )
        if (fromPlayer.isNotEmpty()) return fromPlayer
        return parseHtml(html, pageUrl, pageTitle)
    }

    fun parseHtml(
        html: String,
        pageUrl: String = "",
        fallbackTitle: String = ""
    ): List<SniffedMedia> {
        val title = extractVodName(html).ifBlank { fallbackTitle }.ifBlank { extractPageTitle(html) }
        return parsePlayerMedia(
            html = html,
            pageUrl = pageUrl,
            fallbackTitle = title,
            sourceName = "",
            episodeLabel = "",
            refererPageUrl = pageUrl
        )
    }

    fun extractPlaySources(html: String, pageUrl: String): List<PlaySourceLink> {
        val sourceNames = mutableListOf<String>()
        val tabMatcher = playTabList.matcher(html)
        if (tabMatcher.find()) {
            val block = tabMatcher.group(1).orEmpty()
            val itemMatcher = playTabItem.matcher(block)
            while (itemMatcher.find()) {
                val name = stripTags(itemMatcher.group(1).orEmpty()).trim()
                if (name.isNotBlank()) sourceNames += name
            }
        }

        val lists = mutableListOf<List<Pair<String, String>>>()
        val listMatcher = videoListBlock.matcher(html)
        while (listMatcher.find()) {
            val chunk = listMatcher.group(1).orEmpty()
            val links = mutableListOf<Pair<String, String>>()
            val hrefMatcher = playHref.matcher(chunk)
            while (hrefMatcher.find()) {
                val href = hrefMatcher.group(1).orEmpty()
                val ep = stripTags(hrefMatcher.group(2).orEmpty()).trim().ifBlank { "HD" }
                links += resolveUrl(pageUrl, href) to ep
            }
            if (links.isNotEmpty()) lists += links
        }

        if (lists.isEmpty()) return emptyList()

        val result = mutableListOf<PlaySourceLink>()
        lists.forEachIndexed { index, links ->
            val sourceName = sourceNames.getOrNull(index)
                ?: sourceNames.singleOrNull()
                ?: "线路${index + 1}"
            links.forEach { (url, ep) ->
                result += PlaySourceLink(sourceName, url, ep)
            }
        }
        return result.distinctBy { it.playPageUrl to it.episodeLabel }
    }

    fun extractEpisodeCandidates(htmlOrTitle: String): List<String> {
        val eps = mutableListOf<String>()
        Regex("""第?\s*(\d{1,3})\s*集""").findAll(htmlOrTitle).forEach {
            eps += "第${it.groupValues[1]}集"
        }
        return eps.distinct()
    }

    /**
     * 规范化嗅探/下载用媒体 URL：解码 JS 中的 `\uXXXX`、反转义 `\/` 等。
     * 部分站点在 player_aaaa 里用 Unicode 转义中文路径，不处理会导致下载 404。
     */
    fun sanitizeMediaUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('\\', '"', '\'')
        return decodeJsString(trimmed)
    }

    fun toMedia(
        url: String,
        title: String = "",
        sourceName: String = "",
        episodeLabel: String = "",
        pageUrl: String = ""
    ): SniffedMedia {
        val normalized = encodeUrlForHttp(sanitizeMediaUrl(url))
        val hls = normalized.contains("m3u8", ignoreCase = true)
        return SniffedMedia(
            url = normalized,
            label = if (hls) "m3u8" else "mp4",
            isHls = hls,
            title = title,
            sourceName = sourceName,
            episodeLabel = episodeLabel,
            pageUrl = pageUrl
        )
    }

    /** 将路径中的中文等非 ASCII 字符编码为合法 HTTP URL。 */
    fun encodeUrlForHttp(raw: String): String {
        val sanitized = sanitizeMediaUrl(raw)
        return sanitized.toHttpUrlOrNull()?.toString() ?: sanitized
    }

    fun normalizeUrlKey(url: String): String {
        return url.trim()
            .substringBefore('#')
            .substringBefore('?')
            .trimEnd('/')
            .lowercase()
    }

    private fun parsePlayerMedia(
        html: String,
        pageUrl: String,
        fallbackTitle: String,
        sourceName: String,
        episodeLabel: String,
        refererPageUrl: String = pageUrl
    ): List<SniffedMedia> {
        val found = LinkedHashMap<String, SniffedMedia>()
        val normalized = html.replace("\\/", "/")
        val title = extractVodName(normalized).ifBlank { fallbackTitle }.ifBlank { extractPageTitle(normalized) }
        val fromName = extractFrom(normalized)

        var hasPlayerBlock = false
        val jm = playerJson.matcher(normalized)
        while (jm.find()) {
            hasPlayerBlock = true
            val block = jm.group(1).orEmpty()
            val blockTitle = extractVodNameFromBlock(block).ifBlank { title }
            val blockFrom = extractFromFromBlock(block).ifBlank { fromName }
            val resolvedSource = sourceName.ifBlank { mapFromToSource(blockFrom) }
            val fm = urlField.matcher(block)
            while (fm.find()) {
                val raw = fm.group(1).orEmpty().replace("\\/", "/")
                add(
                    found,
                    resolveUrl(pageUrl, raw),
                    title = blockTitle,
                    sourceName = resolvedSource,
                    episodeLabel = episodeLabel,
                    pageUrl = refererPageUrl
                )
            }
        }

        // 只有在页面里找不到 player_aaaa 时，才退回扫描直链（避免“有 player_aaaa 的页面仍扫出额外 m3u8”）
        if (!hasPlayerBlock) {
            val um = urlPattern.matcher(normalized)
            while (um.find()) {
                add(
                    found,
                    um.group(),
                    title = title,
                    sourceName = sourceName.ifBlank { mapFromToSource(fromName) },
                    episodeLabel = episodeLabel,
                    pageUrl = refererPageUrl
                )
            }
        }
        return found.values.toList()
    }

    private fun mapFromToSource(from: String): String {
        return when (from.lowercase()) {
            "zuidam3u8", "zuida" -> "最大云"
            "wjm3u8", "wujin" -> "无尽"
            "bfzym3u8", "bfzy" -> "暴风云"
            else -> from
        }
    }

    private fun add(
        map: LinkedHashMap<String, SniffedMedia>,
        raw: String,
        title: String,
        sourceName: String,
        episodeLabel: String,
        pageUrl: String = ""
    ) {
        val url = encodeUrlForHttp(sanitizeMediaUrl(raw))
        if (url.length < 8) return
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        if (!isDirectMedia(url)) return
        val key = normalizeUrlKey(url)
        if (map.containsKey(key)) return
        map[key] = toMedia(url, title, sourceName, episodeLabel, pageUrl)
    }

    private fun extractVodName(html: String): String {
        val m = vodNameField.matcher(html.replace("\\/", "/"))
        if (m.find()) return decodeJsString(m.group(1).orEmpty())
        return ""
    }

    private fun extractVodNameFromBlock(block: String): String {
        val m = vodNameField.matcher(block)
        return if (m.find()) decodeJsString(m.group(1).orEmpty()) else ""
    }

    private fun extractFrom(html: String): String {
        val m = fromField.matcher(html.replace("\\/", "/"))
        return if (m.find()) m.group(1).orEmpty() else ""
    }

    private fun extractFromFromBlock(block: String): String {
        val m = fromField.matcher(block)
        return if (m.find()) m.group(1).orEmpty() else ""
    }

    private fun extractPageTitle(html: String): String {
        val h1 = h1Pattern.matcher(html)
        if (h1.find()) {
            val text = stripTags(h1.group(1).orEmpty())
                .replace("HD高清在线播放", "")
                .replace("在线播放", "")
                .trim()
            if (text.isNotBlank()) return text
        }
        val titleTag = Pattern.compile(
            """<title[^>]*>(.*?)</title>""",
            Pattern.DOTALL or Pattern.CASE_INSENSITIVE
        ).matcher(html)
        if (titleTag.find()) {
            return stripTags(titleTag.group(1).orEmpty())
                .substringBefore('-')
                .substringBefore('_')
                .replace("HD高清在线播放", "")
                .trim()
        }
        return ""
    }

    private fun stripTags(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()

    private fun decodeJsString(raw: String): String {
        return Regex("""\\u([0-9a-fA-F]{4})""").replace(raw) { match ->
            match.groupValues[1].toInt(16).toChar().toString()
        }.replace("\\/", "/")
    }

    private fun resolveUrl(pageUrl: String, raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (trimmed.startsWith("//")) return "https:$trimmed"
        if (pageUrl.isBlank()) return trimmed
        return try {
            java.net.URI(pageUrl).resolve(trimmed).toString()
        } catch (_: Exception) {
            trimmed
        }
    }

    private fun fetch(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .header("Referer", url)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("页面请求失败 HTTP ${resp.code}")
            val body = resp.body ?: return ""
            val headerCharset = runCatching { body.contentType()?.charset() }.getOrNull()
            return decodeHtml(body.bytes(), headerCharset)
        }
    }

    /**
     * 按 响应头 charset → HTML meta charset → UTF-8 的优先级解码页面。
     * 影视站点大量使用 GBK/GB2312 且不在响应头声明 charset，若固定按 UTF-8 解码，
     * 抓到的片名会变成乱码并被带进下载任务名。
     */
    private fun decodeHtml(bytes: ByteArray, headerCharset: Charset?): String {
        if (bytes.isEmpty()) return ""
        val charset = headerCharset ?: detectMetaCharset(bytes) ?: Charsets.UTF_8
        val decoded = String(bytes, charset).removePrefix("\uFEFF")
        if (!decoded.contains(REPLACEMENT_CHAR)) return decoded
        // 声明的编码与实际内容不符时，退回中文站点最常见的 GBK 再试一次
        val fallback = runCatching { Charset.forName("GBK") }.getOrNull()
        if (fallback == null || fallback == charset) return decoded
        val retried = String(bytes, fallback).removePrefix("\uFEFF")
        return if (retried.contains(REPLACEMENT_CHAR)) decoded else retried
    }

    private fun detectMetaCharset(bytes: ByteArray): Charset? {
        val head = String(bytes, 0, minOf(bytes.size, META_SCAN_BYTES), Charsets.ISO_8859_1)
        val matcher = metaCharset.matcher(head)
        if (!matcher.find()) return null
        val name = matcher.group(1).orEmpty().trim().trim('"', '\'')
        if (name.isBlank()) return null
        return runCatching { Charset.forName(name) }.getOrNull()
    }
}
