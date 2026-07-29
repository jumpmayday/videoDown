package com.videoplay.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.videoplay.app.domain.ResumeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class AppSettings(
    val minFileSizeMb: Int = 10,
    val minDurationSec: Int = 5,
    val defaultSpeed: Float = 3.0f,
    val seekStepSec: Int = 10,
    val resumeMode: ResumeMode = ResumeMode.ASK,
    val hardwareDecode: Boolean = true,
    val autoRotate: Boolean = true,
    /** 同时下载的文件数，默认 3，最大 15（HLS 分片多，过高易触发 CDN 断连） */
    val maxConcurrentDownloads: Int = 3,
    /** 单文件分段下载线程数，默认 3，最大 8 */
    val downloadThreadsPerFile: Int = 3,
    /** 横向拖动快进灵敏度，屏幕宽度对应的最大进度比例 */
    val seekDragSensitivity: Float = 0.25f
) {
    val minSizeBytes: Long get() = minFileSizeMb * 1024L * 1024L
    val minDurationMs: Long get() = minDurationSec * 1000L
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val minFileSizeMb = intPreferencesKey("min_file_size_mb")
        val minDurationSec = intPreferencesKey("min_duration_sec")
        val defaultSpeed = floatPreferencesKey("default_speed")
        val seekStepSec = intPreferencesKey("seek_step_sec")
        val resumeMode = stringPreferencesKey("resume_mode")
        val hardwareDecode = booleanPreferencesKey("hardware_decode")
        val autoRotate = booleanPreferencesKey("auto_rotate")
        val maxConcurrentDownloads = intPreferencesKey("max_concurrent_downloads")
        val downloadThreadsPerFile = intPreferencesKey("download_threads_per_file")
        val seekDragSensitivity = floatPreferencesKey("seek_drag_sensitivity")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            minFileSizeMb = prefs[Keys.minFileSizeMb] ?: 10,
            minDurationSec = prefs[Keys.minDurationSec] ?: 5,
            defaultSpeed = prefs[Keys.defaultSpeed] ?: 3.0f,
            seekStepSec = prefs[Keys.seekStepSec] ?: 10,
            resumeMode = runCatching {
                ResumeMode.valueOf(prefs[Keys.resumeMode] ?: ResumeMode.ASK.name)
            }.getOrDefault(ResumeMode.ASK),
            hardwareDecode = prefs[Keys.hardwareDecode] ?: true,
            autoRotate = prefs[Keys.autoRotate] ?: true,
            maxConcurrentDownloads = (prefs[Keys.maxConcurrentDownloads] ?: 3).coerceIn(1, 15),
            downloadThreadsPerFile = (prefs[Keys.downloadThreadsPerFile] ?: 3).coerceIn(1, 8),
            seekDragSensitivity = (prefs[Keys.seekDragSensitivity] ?: 0.25f).coerceIn(0.1f, 0.6f)
        )
    }

    suspend fun setMinFileSizeMb(value: Int) {
        context.dataStore.edit { it[Keys.minFileSizeMb] = value.coerceIn(0, 500) }
    }

    suspend fun setMinDurationSec(value: Int) {
        context.dataStore.edit { it[Keys.minDurationSec] = value.coerceIn(0, 300) }
    }

    suspend fun setDefaultSpeed(value: Float) {
        context.dataStore.edit { it[Keys.defaultSpeed] = value }
    }

    suspend fun setSeekStepSec(value: Int) {
        context.dataStore.edit { it[Keys.seekStepSec] = value }
    }

    suspend fun setResumeMode(mode: ResumeMode) {
        context.dataStore.edit { it[Keys.resumeMode] = mode.name }
    }

    suspend fun setHardwareDecode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.hardwareDecode] = enabled }
    }

    suspend fun setAutoRotate(enabled: Boolean) {
        context.dataStore.edit { it[Keys.autoRotate] = enabled }
    }

    suspend fun setMaxConcurrentDownloads(value: Int) {
        context.dataStore.edit {
            it[Keys.maxConcurrentDownloads] = value.coerceIn(1, 15)
        }
    }

    suspend fun setDownloadThreadsPerFile(value: Int) {
        context.dataStore.edit {
            it[Keys.downloadThreadsPerFile] = value.coerceIn(1, 8)
        }
    }

    suspend fun setSeekDragSensitivity(value: Float) {
        context.dataStore.edit {
            it[Keys.seekDragSensitivity] = value.coerceIn(0.1f, 0.6f)
        }
    }
}
