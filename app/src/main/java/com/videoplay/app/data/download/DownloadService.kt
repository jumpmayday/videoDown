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
import com.videoplay.app.data.sniff.HlsPlaylist
import com.videoplay.app.data.sniff.MediaSniffer
import kotlinx.coroutines.CancellationException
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
        migrateLegacyParts()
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

    /**
     * 断点数据放在 filesDir 而非 cacheDir：系统在存储紧张时会清空 cacheDir，
     * 会导致重进 App 后进度丢失、只能重头下载。
     */
    private fun partsDir(): File = File(filesDir, PARTS_DIR).apply { if (!exists()) mkdirs() }

    private fun partFileOf(taskId: String) = File(partsDir(), "$taskId.part")

    private fun segDirOf(taskId: String) = File(partsDir(), "${taskId}_segs")

    private fun chunkFileOf(taskId: String, index: Int) = File(partsDir(), "$taskId.c$index")

    private fun chunkMetaOf(taskId: String) = File(partsDir(), "$taskId.meta")

    /** 旧版本把断点数据写在 cacheDir，升级后迁移一次，避免历史任务重头下载。 */
    private fun migrateLegacyParts() {
        runCatching {
            val target = partsDir()
            cacheDir.listFiles()
                ?.filter { it.name.endsWith(".part") || it.name.endsWith("_segs") }
                ?.forEach { legacy ->
                    val dest = File(target, legacy.name)
                    if (!dest.exists()) legacy.renameTo(dest) else legacy.deleteRecursively()
                }
        }.onFailure { DownloadHttp.logWarn("migrate legacy parts failed", it) }
    }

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
        val partFile = partFileOf(activeTask.id)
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
        } catch (e: CancellationException) {
            throw e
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
        val finalBytes = downloaded.coerceAtLeast(0L)
        val finalTotal = total.coerceAtLeast(finalBytes)
        dao().upsert(
            task.copy(
                status = DownloadStatus.COMPLETED.name,
                downloadedBytes = finalBytes,
                totalBytes = finalTotal,
                contentBytes = finalBytes,
                totalContentBytes = finalTotal,
                localPath = published,
                errorMessage = null,
                durationMs = durationMs.coerceAtLeast(task.durationMs),
                updatedAt = System.currentTimeMillis()
            )
        )
        notifyProgress("${task.title} 完成", 100)
        if (durationMs > 0L) {
            // MediaStore 异步扫描常把拼接 TS 的时长扫成十几秒；多次写回，并同步到任务表
            scope.launch {
                listOf(1_000L, 3_000L, 8_000L, 20_000L).forEach { wait ->
                    delay(wait)
                    rewriteMediaDuration(published, durationMs)
                }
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
                            val totalSize = total.coerceAtLeast(downloaded)
                            dao().upsert(
                                task.copy(
                                    status = DownloadStatus.RUNNING.name,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalSize,
                                    contentBytes = downloaded,
                                    totalContentBytes = totalSize,
                                    updatedAt = now
                                )
                            )
                            val pct = if (totalSize > 0) ((downloaded * 100) / totalSize).toInt() else 0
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
        val meta = chunkMetaOf(task.id)
        val expectedMeta = "$totalSize|$threads"
        val resumeOk = meta.exists() && meta.readText().trim() == expectedMeta
        if (!resumeOk) {
            cleanupChunkFiles(task.id)
            meta.writeText(expectedMeta)
        }

        val chunk = totalSize / threads
        val downloaded = AtomicLong(0L)
        val lastEmit = AtomicLong(0L)

        // 统计已完成字节，便于续传时进度条连续
        for (i in 0 until threads) {
            val start = i * chunk
            val end = if (i == threads - 1) totalSize - 1 else (i + 1) * chunk - 1
            val expected = end - start + 1
            val existing = chunkFileOf(task.id, i).length().coerceAtMost(expected)
            downloaded.addAndGet(existing)
        }

        coroutineScope {
            (0 until threads).map { i ->
                async {
                    val start = i * chunk
                    val end = if (i == threads - 1) totalSize - 1 else (i + 1) * chunk - 1
                    val expected = end - start + 1
                    val chunkFile = chunkFileOf(task.id, i)
                    var have = chunkFile.length().coerceAtMost(expected)
                    if (have >= expected) return@async
                    if (!isActiveStatus(task.id)) return@async

                    downloadRangeToChunk(task, chunkFile, start + have, end) { written ->
                        val cur = downloaded.addAndGet(written)
                        have += written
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
                                        contentBytes = cur,
                                        totalContentBytes = totalSize,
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

        // 校验各块齐全后再合并，避免暂停中途产生残缺 part
        for (i in 0 until threads) {
            val start = i * chunk
            val end = if (i == threads - 1) totalSize - 1 else (i + 1) * chunk - 1
            val expected = end - start + 1
            val len = chunkFileOf(task.id, i).length()
            if (len < expected) error("分块不完整 chunk=$i have=$len need=$expected")
        }

        FileOutputStream(partFile, false).use { out ->
            for (i in 0 until threads) {
                chunkFileOf(task.id, i).inputStream().use { it.copyTo(out) }
            }
        }
        cleanupChunkFiles(task.id)
        downloaded.get().coerceAtLeast(totalSize)
    }

    private suspend fun downloadRangeToChunk(
        task: DownloadTaskEntity,
        chunkFile: File,
        start: Long,
        end: Long,
        onBytes: (Long) -> Unit
    ) {
        if (start > end) return
        val req = DownloadHttp.buildRequest(
            url = task.url,
            referer = task.referer,
            range = "bytes=$start-$end"
        )
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                error("HTTP ${resp.code} range=$start-$end")
            }
            // 服务端不支持 Range 时返回 200 全量，续传场景下无法安全追加
            if (resp.code == 200 && chunkFile.exists() && chunkFile.length() > 0L) {
                error("服务器不支持断点续传（HTTP 200）")
            }
            val body = resp.body ?: error("空响应 range")
            val append = chunkFile.exists() && chunkFile.length() > 0L && resp.code == 206
            FileOutputStream(chunkFile, append).use { output ->
                body.byteStream().use { input ->
                    val buf = ByteArray(DEFAULT_BUFFER)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        if (!isActiveStatus(task.id)) return
                        output.write(buf, 0, read)
                        onBytes(read.toLong())
                    }
                }
            }
        }
    }

    private fun cleanupChunkFiles(taskId: String) {
        val dir = partsDir()
        dir.listFiles()
            ?.filter { it.name == "$taskId.meta" || it.name.matches(Regex("""${Regex.escape(taskId)}\.c\d+""")) }
            ?.forEach { runCatching { it.delete() } }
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
        fun fetchText(url: String): String {
            val req = DownloadHttp.buildRequest(url, task.referer)
            return client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
        }

        val masterOrMediaUrl = task.url
        val masterText = fetchText(masterOrMediaUrl)
        val mediaUrl = HlsPlaylist.pickBestMediaPlaylistUrl(masterOrMediaUrl, masterText)
        val mediaText = if (mediaUrl == masterOrMediaUrl) masterText else fetchText(mediaUrl)
        if (HlsPlaylist.hasAes128(mediaText)) {
            throw IllegalStateException("暂不支持 AES-128 加密 HLS")
        }

        val playlist = HlsPlaylist.parseMediaPlaylist(mediaUrl, mediaText)
        val segmentUrls = playlist.segmentUrls
        val durationMs = playlist.durationMs

        if (segmentUrls.isEmpty()) {
            throw IllegalStateException("无法解析到 HLS 分片（ts）列表")
        }
        DownloadHttp.logDebug(
            "hls playlist id=${task.id} segments=${segmentUrls.size} durationMs=$durationMs"
        )

        // 保留已下载分片，暂停/重启后跳过已完成项实现续传
        val segDir = segDirOf(task.id).apply { if (!exists()) mkdirs() }
        // 清理上次中断留下的半截临时文件
        segDir.listFiles()
            ?.filter { it.name.endsWith(".tmp") }
            ?.forEach { runCatching { it.delete() } }
        val semaphore = Semaphore(threads.coerceAtLeast(1))
        var resumedContentBytes = 0L
        val done = AtomicLong(
            segmentUrls.indices.count { idx ->
                val f = File(segDir, String.format("%05d.ts", idx))
                val ready = f.exists() && f.length() > 0L
                if (ready) resumedContentBytes += f.length()
                ready
            }.toLong()
        )
        val contentBytes = AtomicLong(resumedContentBytes)
        val lastWakeTouch = AtomicLong(0L)
        val lastEmit = AtomicLong(0L)
        val segmentCount = segmentUrls.size.toLong()

        fun estimateTotalContent(finished: Long, bytes: Long): Long {
            if (finished <= 0L || bytes <= 0L) return 0L
            return ((bytes * segmentCount) / finished).coerceAtLeast(bytes)
        }

        suspend fun emitHlsProgress(finished: Long, bytes: Long, force: Boolean = false) {
            val now = System.currentTimeMillis()
            val prev = lastEmit.get()
            val shouldEmit = force ||
                (now - prev > 400 && lastEmit.compareAndSet(prev, now)) ||
                finished == segmentCount
            if (!shouldEmit) return
            val pct = ((finished * 100) / segmentCount).toInt().coerceIn(0, 99)
            dao().upsert(
                task.copy(
                    status = DownloadStatus.RUNNING.name,
                    downloadedBytes = finished,
                    totalBytes = segmentCount,
                    contentBytes = bytes,
                    totalContentBytes = estimateTotalContent(finished, bytes),
                    durationMs = durationMs,
                    updatedAt = now
                )
            )
            notifyProgress("${task.title} · $pct%", pct)
        }

        // 续传时先刷一次进度，避免 UI 从 0 跳到已完成
        if (done.get() > 0L) {
            emitHlsProgress(done.get(), contentBytes.get(), force = true)
        }

        coroutineScope {
            segmentUrls.mapIndexed { idx, url ->
                async {
                    semaphore.withPermit {
                        if (!isActiveStatus(task.id)) return@withPermit
                        val out = File(segDir, String.format("%05d.ts", idx))
                        if (out.exists() && out.length() > 0L) return@withPermit
                        downloadSegmentWithRetry(task, url, out, idx + 1)
                        if (!isActiveStatus(task.id)) return@withPermit
                        if (!out.exists() || out.length() <= 0L) return@withPermit
                        val finished = done.incrementAndGet()
                        val bytes = contentBytes.addAndGet(out.length())
                        emitHlsProgress(finished, bytes)
                        val now = System.currentTimeMillis()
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
            // 暂停/取消时保留分片目录，供下次继续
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
                // 写到临时文件，成功后再原子替换，避免暂停时留下半截分片被误判为完成
                val tmp = File(out.parentFile, "${out.name}.tmp")
                if (tmp.exists()) tmp.delete()
                val req = DownloadHttp.buildRequest(url, task.referer)
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} segment=$segmentNo")
                    val body = resp.body ?: error("空响应 segment=$segmentNo")
                    FileOutputStream(tmp).use { fos ->
                        body.byteStream().use { it.copyTo(fos) }
                    }
                }
                if (tmp.length() <= 0L) {
                    tmp.delete()
                    error("空分片 segment=$segmentNo")
                }
                if (out.exists()) out.delete()
                if (!tmp.renameTo(out)) {
                    tmp.inputStream().use { input ->
                        FileOutputStream(out).use { input.copyTo(it) }
                    }
                    tmp.delete()
                }
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                DownloadHttp.logWarn(
                    "segment retry id=${task.id} seg=$segmentNo attempt=${attempt + 1}/$SEGMENT_MAX_RETRY",
                    e
                )
                File(out.parentFile, "${out.name}.tmp").delete()
                if (attempt < SEGMENT_MAX_RETRY - 1) {
                    delay(SEGMENT_RETRY_DELAY_MS * (attempt + 1L))
                }
            }
        }
        throw lastError ?: IllegalStateException("分片下载失败 segment=$segmentNo")
    }

    private fun cleanupParts(taskId: String) {
        val dirs = listOf(partsDir(), cacheDir)
        dirs.forEach { dir ->
            dir.listFiles()
                ?.filter { it.name.startsWith(taskId) }
                ?.forEach {
                    runCatching {
                        if (it.isDirectory) it.deleteRecursively() else it.delete()
                    }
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
        /** 断点临时文件目录名（位于 filesDir，避免系统清理 cacheDir） */
        private const val PARTS_DIR = "download_parts"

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
