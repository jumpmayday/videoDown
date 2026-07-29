package com.videoplay.app.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.provider.MediaStore
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.videoplay.app.MainActivity
import com.videoplay.app.VideoPlayApp
import com.videoplay.app.data.db.DownloadStatus
import com.videoplay.app.data.db.DownloadTaskEntity
import com.videoplay.app.data.prefs.AppSettings
import com.videoplay.app.data.sniff.MediaSniffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 前台下载服务：多文件并发 + 单文件多线程分段 + 低频率守护重试。
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pumpMutex = Mutex()
    private var pumpJob: Job? = null
    private var watchdogJob: Job? = null
    private val runningJobs = ConcurrentHashMap<String, Job>()
    private var wakeLock: PowerManager.WakeLock? = null

    private val client get() = DownloadHttp.client

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        startForeground(NOTIFY_ID, buildNotification("下载服务运行中", 0))
        startWatchdog()
        pump()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> scope.launch {
                intent.getStringExtra(EXTRA_ID)?.let { id ->
                    setStatus(id, DownloadStatus.PAUSED)
                    runningJobs[id]?.cancel()
                    runningJobs.remove(id)
                }
            }
            ACTION_RESUME -> scope.launch {
                intent.getStringExtra(EXTRA_ID)?.let { setStatus(it, DownloadStatus.QUEUED) }
                pump()
            }
            ACTION_CANCEL -> scope.launch {
                intent.getStringExtra(EXTRA_ID)?.let { id ->
                    runningJobs[id]?.cancel()
                    runningJobs.remove(id)
                    setStatus(id, DownloadStatus.CANCELED)
                    dao().delete(id)
                    cleanupParts(id)
                }
                pump()
            }
            else -> pump()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        watchdogJob?.cancel()
        pumpJob?.cancel()
        runningJobs.values.forEach { it.cancel() }
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    private fun dao() = VideoPlayApp.instance.database.downloadTaskDao()

    private fun settingsRepo() = VideoPlayApp.instance.settingsRepository

    private fun pump() {
        if (pumpJob?.isActive == true) return
        pumpJob = scope.launch {
            pumpMutex.withLock {
                while (isActive) {
                    runningJobs.entries.removeIf { !it.value.isActive }
                    val settings = runCatching { settingsRepo().settings.first() }
                        .getOrDefault(AppSettings())
                    val maxConcurrent = settings.maxConcurrentDownloads.coerceIn(1, 15)
                    val threads = settings.downloadThreadsPerFile.coerceIn(1, 8)
                    val slots = maxConcurrent - runningJobs.size
                    if (slots > 0) {
                        val candidates = dao().getActive().filter {
                            it.status == DownloadStatus.QUEUED.name ||
                                (it.status == DownloadStatus.RUNNING.name &&
                                    !runningJobs.containsKey(it.id))
                        }
                        candidates.take(slots).forEach { task ->
                            if (runningJobs.containsKey(task.id)) return@forEach
                            acquireWakeLock()
                            runningJobs[task.id] = scope.launch {
                                try {
                                    runTask(task, threads)
                                } finally {
                                    runningJobs.remove(task.id)
                                    if (runningJobs.isEmpty()) releaseWakeLock()
                                }
                            }
                        }
                    }

                    val stillBusy = runningJobs.isNotEmpty() ||
                        dao().getActive().any {
                            it.status == DownloadStatus.QUEUED.name ||
                                it.status == DownloadStatus.RUNNING.name
                        }
                    if (!stillBusy) break
                    delay(PUMP_IDLE_MS)
                }
            }
            val still = dao().getActive().any {
                it.status == DownloadStatus.QUEUED.name ||
                    it.status == DownloadStatus.RUNNING.name
            }
            if (!still && runningJobs.isEmpty()) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    /** 守护：低频巡检失败任务并自动重试；低电量时拉长间隔、暂缓重试以省电。 */
    private fun startWatchdog() {
        if (watchdogJob?.isActive == true) return
        watchdogJob = scope.launch {
            while (isActive) {
                val lowBattery = isBatteryLow()
                val interval = if (lowBattery) WATCHDOG_LOW_BATTERY_MS else WATCHDOG_NORMAL_MS
                try {
                    if (!lowBattery) {
                        recoverStaleRunning()
                        retryFailedTasks()
                    }
                    pump()
                } catch (e: Exception) {
                    DownloadHttp.logWarn("watchdog tick failed", e)
                }
                delay(interval)
            }
        }
    }

    private suspend fun recoverStaleRunning() {
        val now = System.currentTimeMillis()
        dao().getActive()
            .filter { it.status == DownloadStatus.RUNNING.name }
            .filter { now - it.updatedAt > STALE_RUNNING_MS }
            .filter { !runningJobs.containsKey(it.id) }
            .forEach { task ->
                dao().upsert(
                    task.copy(
                        status = DownloadStatus.QUEUED.name,
                        errorMessage = "任务中断，已重新排队",
                        updatedAt = now
                    )
                )
            }
    }

    private suspend fun retryFailedTasks() {
        val failed = dao().getRetryableFailed(MAX_AUTO_RETRY)
        val now = System.currentTimeMillis()
        failed.forEach { task ->
            val backoff = retryBackoffMs(task.retryCount)
            if (now - task.updatedAt < backoff) return@forEach
            dao().upsert(
                task.copy(
                    status = DownloadStatus.QUEUED.name,
                    retryCount = task.retryCount + 1,
                    errorMessage = "自动重试 ${task.retryCount + 1}/$MAX_AUTO_RETRY",
                    updatedAt = now
                )
            )
        }
    }

    private fun retryBackoffMs(retryCount: Int): Long {
        val base = 30_000L
        return base * (1L shl retryCount.coerceIn(0, 4))
    }

    private fun isBatteryLow(): Boolean {
        return try {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val battery = registerReceiver(null, filter) ?: return false
            val status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if (charging) return false
            val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val pct = if (scale > 0) level * 100 / scale else 100
            pct in 0 until LOW_BATTERY_PERCENT
        } catch (_: Exception) {
            false
        }
    }

    private fun acquireWakeLock() {
        touchWakeLock()
    }

    /** 下载过程中续租，避免超过超时后设备休眠导致读超时。 */
    private fun touchWakeLock() {
        val pm = getSystemService(PowerManager::class.java) ?: return
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (_: Exception) {
            // ignore release race
        }
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VideoPlay:Download").apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (_: Exception) {
            // ignore
        }
        wakeLock = null
    }

    private suspend fun runTask(task: DownloadTaskEntity, threads: Int) {
        val normalizedUrl = DownloadHttp.encodeRequestUrl(MediaSniffer.sanitizeMediaUrl(task.url))
        val activeTask = if (normalizedUrl != task.url) {
            task.copy(url = normalizedUrl, updatedAt = System.currentTimeMillis())
        } else {
            task
        }
        DownloadHttp.logDebug(
            "runTask start id=${activeTask.id} host=${hostOf(activeTask.url)} referer=${activeTask.referer}"
        )
        dao().upsert(
            activeTask.copy(status = DownloadStatus.RUNNING.name, updatedAt = System.currentTimeMillis())
        )
        val partFile = File(cacheDir, "${activeTask.id}.part")
        try {
            val probe = DownloadHttp.probeReachable(activeTask.url, activeTask.referer)
            DownloadHttp.logDebug(
                "probe id=${activeTask.id} ok=${probe.ok} code=${probe.httpCode} elapsed=${probe.elapsedMs}ms error=${probe.error}"
            )
            if (!probe.ok) {
                if (!isActiveStatus(activeTask.id)) return
                dao().upsert(
                    activeTask.copy(
                        status = DownloadStatus.FAILED.name,
                        errorMessage = probe.error ?: "资源不可达",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                notifyProgress("${activeTask.title} 失败", 0)
                return
            }

            val isHls = activeTask.url.contains(".m3u8", ignoreCase = true) ||
                activeTask.mimeHint.contains("m3u8", ignoreCase = true)
            if (isHls) {
                if (partFile.exists()) partFile.delete()
                // HLS 限流：多分片 + 多文件并发易触发 CDN 断连/超时
                val hlsThreads = threads.coerceIn(1, HLS_MAX_SEGMENT_THREADS)
                val hlsResult = downloadHls(activeTask, partFile, hlsThreads)
                if (hlsResult == null) return
                finishSuccess(
                    task = activeTask,
                    partFile = partFile,
                    downloaded = hlsResult.bytes,
                    total = hlsResult.bytes,
                    durationMs = hlsResult.durationMs
                )
                return
            }

            val downloaded = downloadFile(activeTask, partFile, threads)
            if (downloaded < 0L) return
            finishSuccess(
                activeTask,
                partFile,
                downloaded,
                downloaded.coerceAtLeast(activeTask.totalBytes)
            )
        } catch (e: Exception) {
            DownloadHttp.logWarn("task failed id=${activeTask.id} url=${activeTask.url}", e)
            if (!isActiveStatus(activeTask.id)) return
            dao().upsert(
                activeTask.copy(
                    status = DownloadStatus.FAILED.name,
                    errorMessage = DownloadHttp.formatError(e, hostOf(activeTask.url)),
                    updatedAt = System.currentTimeMillis()
                )
            )
            notifyProgress("${activeTask.title} 失败", 0)
        }
    }

    private fun hostOf(url: String): String =
        DownloadHttp.encodeRequestUrl(url).substringAfter("://").substringBefore('/')

    private suspend fun finishSuccess(
        task: DownloadTaskEntity,
        partFile: File,
        downloaded: Long,
        total: Long,
        durationMs: Long = 0L
    ) {
        if (!isActiveStatus(task.id)) return
        val published = publishFile(partFile, task.title, task.mimeHint, durationMs)
        partFile.delete()
        cleanupParts(task.id)
        dao().upsert(
            task.copy(
                status = DownloadStatus.COMPLETED.name,
                downloadedBytes = downloaded,
                totalBytes = total.coerceAtLeast(downloaded),
                localPath = published,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
        )
        notifyProgress("${task.title} 完成", 100)
        if (durationMs > 0L) {
            // MediaStore 异步扫描常把拼接 TS 的时长扫成十几秒，延迟再写回 EXTINF 总时长
            scope.launch {
                delay(DURATION_REWRITE_DELAY_MS)
                rewriteMediaDuration(published, durationMs)
                delay(DURATION_REWRITE_DELAY_MS)
                rewriteMediaDuration(published, durationMs)
            }
        }
    }

    private fun rewriteMediaDuration(uriString: String, durationMs: Long) {
        try {
            val uri = Uri.parse(uriString)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DURATION, durationMs)
            }
            val updated = contentResolver.update(uri, values, null, null)
            DownloadHttp.logDebug("rewrite duration uri=$uriString durationMs=$durationMs updated=$updated")
        } catch (e: Exception) {
            DownloadHttp.logWarn("rewrite duration failed uri=$uriString", e)
        }
    }

    private data class HlsDownloadResult(val bytes: Long, val durationMs: Long)

    private suspend fun isActiveStatus(id: String): Boolean {
        val current = dao().get(id) ?: return false
        return current.status != DownloadStatus.PAUSED.name &&
            current.status != DownloadStatus.CANCELED.name
    }

    private suspend fun downloadFile(
        task: DownloadTaskEntity,
        partFile: File,
        threads: Int
    ): Long {
        val probe = probeRangeSupport(task)
        return if (probe.acceptRanges && probe.contentLength > MIN_MULTI_THREAD_BYTES && threads > 1) {
            downloadMultiThread(task, partFile, probe.contentLength, threads)
        } else {
            downloadSingle(task, partFile)
        }
    }

    private data class RangeProbe(val contentLength: Long, val acceptRanges: Boolean)

    private fun probeRangeSupport(task: DownloadTaskEntity): RangeProbe {
        return try {
            // 优先 Range GET：部分 CDN HEAD 恒返回 502
            val rangeReq = DownloadHttp.buildRequest(task.url, task.referer, range = "bytes=0-0")
            client.newCall(rangeReq).execute().use { resp ->
                resp.body?.close()
                if (resp.code == 206) {
                    val total = resp.header("Content-Range")
                        ?.substringAfter("/")
                        ?.toLongOrNull()
                        ?: -1L
                    return RangeProbe(total, total > 0)
                }
                val length = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val accept = resp.header("Accept-Ranges")?.contains("bytes", true) == true
                RangeProbe(length, accept && length > 0)
            }
        } catch (_: Exception) {
            RangeProbe(-1L, false)
        }
    }

    private suspend fun downloadSingle(task: DownloadTaskEntity, partFile: File): Long {
        var downloaded = if (partFile.exists()) partFile.length() else 0L
        val range = if (downloaded > 0) "bytes=$downloaded-" else null
        val request = DownloadHttp.buildRequest(task.url, task.referer, range)

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 206) {
                error("HTTP ${response.code}")
            }
            val body = response.body ?: error("空响应")
            val total = when {
                response.code == 206 -> {
                    response.header("Content-Range")
                        ?.substringAfter("/")
                        ?.toLongOrNull()
                        ?: (downloaded + body.contentLength())
                }
                body.contentLength() > 0 -> body.contentLength()
                else -> task.totalBytes
            }
            if (response.code == 200 && partFile.exists()) {
                partFile.delete()
                downloaded = 0L
            }
            val append = downloaded > 0 && response.code == 206
            FileOutputStream(partFile, append).use { output ->
                body.byteStream().use { input ->
                    val buf = ByteArray(DEFAULT_BUFFER)
                    var read: Int
                    var lastEmit = 0L
                    while (input.read(buf).also { read = it } != -1) {
                        if (!isActiveStatus(task.id)) return -1L
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 400) {
                            lastEmit = now
                            dao().upsert(
                                task.copy(
                                    status = DownloadStatus.RUNNING.name,
                                    downloadedBytes = downloaded,
                                    totalBytes = total.coerceAtLeast(downloaded),
                                    updatedAt = now
                                )
                            )
                            val pct = if (total > 0) ((downloaded * 100) / total).toInt() else 0
                            notifyProgress("${task.title} · $pct%", pct)
                        }
                    }
                }
            }
            return downloaded
        }
    }

    private suspend fun downloadMultiThread(
        task: DownloadTaskEntity,
        partFile: File,
        totalSize: Long,
        threads: Int
    ): Long = withContext(Dispatchers.IO) {
        if (partFile.exists()) partFile.delete()
        RandomAccessFile(partFile, "rw").use { it.setLength(totalSize) }

        val chunk = totalSize / threads
        val downloaded = AtomicLong(0L)
        val lastEmit = AtomicLong(0L)

        coroutineScope {
            (0 until threads).map { i ->
                async {
                    val start = i * chunk
                    val end = if (i == threads - 1) totalSize - 1 else (i + 1) * chunk - 1
                    downloadRangeToFile(task, partFile, start, end) { written ->
                        val cur = downloaded.addAndGet(written)
                        val now = System.currentTimeMillis()
                        val prev = lastEmit.get()
                        if (now - prev > 500 && lastEmit.compareAndSet(prev, now)) {
                            scope.launch {
                                if (!isActiveStatus(task.id)) return@launch
                                dao().upsert(
                                    task.copy(
                                        status = DownloadStatus.RUNNING.name,
                                        downloadedBytes = cur,
                                        totalBytes = totalSize,
                                        updatedAt = now
                                    )
                                )
                                val pct = ((cur * 100) / totalSize).toInt().coerceIn(0, 99)
                                notifyProgress("${task.title} · $pct%", pct)
                            }
                        }
                    }
                }
            }.awaitAll()
        }
        if (!isActiveStatus(task.id)) return@withContext -1L
        downloaded.get().coerceAtLeast(totalSize)
    }

    private fun downloadRangeToFile(
        task: DownloadTaskEntity,
        partFile: File,
        start: Long,
        end: Long,
        onBytes: (Long) -> Unit
    ) {
        val req = DownloadHttp.buildRequest(
            url = task.url,
            referer = task.referer,
            range = "bytes=$start-$end"
        )
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                error("HTTP ${resp.code} range=$start-$end")
            }
            val body = resp.body ?: error("空响应 range")
            RandomAccessFile(partFile, "rw").use { raf ->
                raf.seek(start)
                body.byteStream().use { input ->
                    val buf = ByteArray(DEFAULT_BUFFER)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        raf.write(buf, 0, read)
                        onBytes(read.toLong())
                    }
                }
            }
        }
    }

    private fun publishFile(
        part: File,
        title: String,
        mimeHint: String,
        durationMs: Long = 0L
    ): String {
        val safe = title.replace(Regex("""[\\/:*?"<>|]"""), "_").take(60)
        val isHls = mimeHint.contains("m3u8", ignoreCase = true)
        val ext = if (isHls) ".ts" else ".mp4"
        val name = if (safe.contains('.')) safe else "$safe$ext"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, if (isHls) "video/mp2t" else "video/mp4")
            if (durationMs > 0L) {
                put(MediaStore.Video.Media.DURATION, durationMs)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_MOVIES + "/LocalPlay"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("无法写入 MediaStore")
        resolver.openOutputStream(uri)?.use { out ->
            part.inputStream().use { it.copyTo(out) }
        } ?: error("无法写入文件")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            if (durationMs > 0L) {
                // 扫描器可能覆盖错误时长，发布完成时再写回 EXTINF 汇总时长
                values.put(MediaStore.Video.Media.DURATION, durationMs)
            }
            resolver.update(uri, values, null, null)
        } else if (durationMs > 0L) {
            val fix = ContentValues().apply {
                put(MediaStore.Video.Media.DURATION, durationMs)
            }
            resolver.update(uri, fix, null, null)
        }
        return uri.toString()
    }

    private suspend fun downloadHls(
        task: DownloadTaskEntity,
        partFile: File,
        threads: Int
    ): HlsDownloadResult? {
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

        fun fetchText(url: String): String {
            val req = DownloadHttp.buildRequest(url, task.referer)
            return client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
        }

        val masterOrMediaUrl = task.url
        val masterText = fetchText(masterOrMediaUrl).replace("\r", "")
        val mediaUrl = if (masterText.contains("#EXT-X-STREAM-INF")) {
            val lines = masterText.split('\n')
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
            bestUrl ?: masterOrMediaUrl
        } else {
            masterOrMediaUrl
        }

        val mediaText = fetchText(mediaUrl).replace("\r", "")
        if (mediaText.contains("#EXT-X-KEY", ignoreCase = true) &&
            mediaText.contains("AES-128", ignoreCase = true)
        ) {
            throw IllegalStateException("暂不支持 AES-128 加密 HLS")
        }

        val segmentUrls = ArrayList<String>()
        var durationMs = 0L
        var pendingExtinfSec = 0.0
        mediaText.split('\n').forEach { rawLine ->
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

        if (segmentUrls.isEmpty()) {
            throw IllegalStateException("无法解析到 HLS 分片（ts）列表")
        }
        DownloadHttp.logDebug(
            "hls playlist id=${task.id} segments=${segmentUrls.size} durationMs=$durationMs"
        )

        val segDir = File(cacheDir, "${task.id}_segs").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val semaphore = Semaphore(threads.coerceAtLeast(1))
        val done = AtomicLong(0L)
        val lastWakeTouch = AtomicLong(0L)

        coroutineScope {
            segmentUrls.mapIndexed { idx, url ->
                async {
                    semaphore.withPermit {
                        if (!isActiveStatus(task.id)) return@withPermit
                        val out = File(segDir, String.format("%05d.ts", idx))
                        downloadSegmentWithRetry(task, url, out, idx + 1)
                        val finished = done.incrementAndGet()
                        val pct = ((finished * 100) / segmentUrls.size).toInt().coerceIn(0, 99)
                        val now = System.currentTimeMillis()
                        dao().upsert(
                            task.copy(
                                status = DownloadStatus.RUNNING.name,
                                downloadedBytes = finished,
                                totalBytes = segmentUrls.size.toLong(),
                                updatedAt = now
                            )
                        )
                        if (finished % 3L == 0L || finished == segmentUrls.size.toLong()) {
                            notifyProgress("${task.title} · $pct%", pct)
                        }
                        val prevWake = lastWakeTouch.get()
                        if (now - prevWake > WAKE_LOCK_RENEW_MS &&
                            lastWakeTouch.compareAndSet(prevWake, now)
                        ) {
                            touchWakeLock()
                        }
                    }
                }
            }.awaitAll()
        }

        if (!isActiveStatus(task.id)) {
            segDir.deleteRecursively()
            return null
        }

        var writtenBytes = 0L
        FileOutputStream(partFile, false).use { out ->
            for (idx in segmentUrls.indices) {
                val seg = File(segDir, String.format("%05d.ts", idx))
                if (!seg.exists() || seg.length() <= 0L) error("缺少分片 $idx")
                seg.inputStream().use { it.copyTo(out) }
                writtenBytes += seg.length()
            }
        }
        segDir.deleteRecursively()
        return HlsDownloadResult(bytes = writtenBytes, durationMs = durationMs)
    }

    private suspend fun downloadSegmentWithRetry(
        task: DownloadTaskEntity,
        url: String,
        out: File,
        segmentNo: Int
    ) {
        var lastError: Exception? = null
        repeat(SEGMENT_MAX_RETRY) { attempt ->
            if (!isActiveStatus(task.id)) return
            try {
                if (out.exists()) out.delete()
                val req = DownloadHttp.buildRequest(url, task.referer)
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} segment=$segmentNo")
                    val body = resp.body ?: error("空响应 segment=$segmentNo")
                    FileOutputStream(out).use { fos ->
                        body.byteStream().use { it.copyTo(fos) }
                    }
                }
                if (out.length() > 0L) return
                error("空分片 segment=$segmentNo")
            } catch (e: Exception) {
                lastError = e
                DownloadHttp.logWarn(
                    "segment retry id=${task.id} seg=$segmentNo attempt=${attempt + 1}/$SEGMENT_MAX_RETRY",
                    e
                )
                if (out.exists()) out.delete()
                if (attempt < SEGMENT_MAX_RETRY - 1) {
                    delay(SEGMENT_RETRY_DELAY_MS * (attempt + 1L))
                }
            }
        }
        throw lastError ?: IllegalStateException("分片下载失败 segment=$segmentNo")
    }

    private fun cleanupParts(taskId: String) {
        cacheDir.listFiles()
            ?.filter { it.name.startsWith(taskId) }
            ?.forEach {
                runCatching {
                    if (it.isDirectory) it.deleteRecursively() else it.delete()
                }
            }
    }

    private suspend fun setStatus(id: String, status: DownloadStatus) {
        val cur = dao().get(id) ?: return
        dao().upsert(cur.copy(status = status.name, updatedAt = System.currentTimeMillis()))
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "下载进度", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(text: String, progress: Int): Notification {
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("VideoPlay 下载")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
        if (progress in 1..99) builder.setProgress(100, progress, false)
        return builder.build()
    }

    private fun notifyProgress(text: String, pct: Int) {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr.notify(NOTIFY_ID, buildNotification(text, pct))
    }

    companion object {
        private const val TAG = "DownloadService"
        const val CHANNEL_ID = "download_channel"
        const val NOTIFY_ID = 1001
        const val ACTION_PAUSE = "com.videoplay.app.DOWNLOAD_PAUSE"
        const val ACTION_RESUME = "com.videoplay.app.DOWNLOAD_RESUME"
        const val ACTION_CANCEL = "com.videoplay.app.DOWNLOAD_CANCEL"
        const val EXTRA_ID = "id"
        private const val DEFAULT_BUFFER = 64 * 1024
        private const val MIN_MULTI_THREAD_BYTES = 2L * 1024L * 1024L
        private const val MAX_AUTO_RETRY = 3
        private const val PUMP_IDLE_MS = 800L
        private const val WATCHDOG_NORMAL_MS = 45_000L
        private const val WATCHDOG_LOW_BATTERY_MS = 180_000L
        private const val STALE_RUNNING_MS = 120_000L
        private const val LOW_BATTERY_PERCENT = 15
        /** HLS 单文件分片并发上限，避免同 CDN 被打爆 */
        private const val HLS_MAX_SEGMENT_THREADS = 2
        private const val SEGMENT_MAX_RETRY = 4
        private const val SEGMENT_RETRY_DELAY_MS = 1_000L
        private const val WAKE_LOCK_TIMEOUT_MS = 30L * 60L * 1000L
        private const val WAKE_LOCK_RENEW_MS = 8L * 60L * 1000L
        private const val DURATION_REWRITE_DELAY_MS = 2_500L

        fun enqueue(
            context: Context,
            title: String,
            url: String,
            mimeHint: String = "",
            referer: String = ""
        ) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                val db = VideoPlayApp.instance.database.downloadTaskDao()
                val id = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val normalizedUrl = DownloadHttp.encodeRequestUrl(url)
                db.upsert(
                    DownloadTaskEntity(
                        id = id,
                        title = title,
                        url = normalizedUrl,
                        mimeHint = mimeHint,
                        status = DownloadStatus.QUEUED.name,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        localPath = null,
                        errorMessage = null,
                        createdAt = now,
                        updatedAt = now,
                        referer = referer,
                        retryCount = 0
                    )
                )
                start(app)
            }
        }

        fun sendAction(context: Context, action: String, id: String) {
            val intent = Intent(context, DownloadService::class.java).apply {
                this.action = action
                putExtra(EXTRA_ID, id)
            }
            startWith(context, intent)
        }

        fun restore(context: Context) {
            CoroutineScope(Dispatchers.IO).launch {
                val dao = VideoPlayApp.instance.database.downloadTaskDao()
                dao.getActive()
                    .filter { it.status == DownloadStatus.RUNNING.name }
                    .forEach {
                        dao.upsert(
                            it.copy(
                                status = DownloadStatus.QUEUED.name,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                val active = dao.getActive()
                if (active.isNotEmpty() || dao.getRetryableFailed(MAX_AUTO_RETRY).isNotEmpty()) {
                    start(context)
                }
            }
        }

        private fun start(context: Context) {
            startWith(context, Intent(context, DownloadService::class.java))
        }

        private fun startWith(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
