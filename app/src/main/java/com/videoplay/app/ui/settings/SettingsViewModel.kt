package com.videoplay.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.videoplay.app.VideoPlayApp
import com.videoplay.app.data.prefs.AppSettings
import com.videoplay.app.data.prefs.SettingsRepository
import com.videoplay.app.domain.ResumeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository = VideoPlayApp.instance.settingsRepository,
    private val clearProgress: suspend () -> Unit = {
        VideoPlayApp.instance.database.playbackProgressDao().clearAll()
    }
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun setMinFileSizeMb(value: Int) = viewModelScope.launch {
        settingsRepository.setMinFileSizeMb(value)
    }

    fun setMinDurationSec(value: Int) = viewModelScope.launch {
        settingsRepository.setMinDurationSec(value)
    }

    fun setDefaultSpeed(value: Float) = viewModelScope.launch {
        settingsRepository.setDefaultSpeed(value)
    }

    fun setSeekStepSec(value: Int) = viewModelScope.launch {
        settingsRepository.setSeekStepSec(value)
    }

    fun setSeekDragSensitivity(value: Float) = viewModelScope.launch {
        settingsRepository.setSeekDragSensitivity(value)
    }

    fun setResumeMode(mode: ResumeMode) = viewModelScope.launch {
        settingsRepository.setResumeMode(mode)
    }

    fun setMaxConcurrentDownloads(value: Int) = viewModelScope.launch {
        settingsRepository.setMaxConcurrentDownloads(value)
    }

    fun setDownloadThreadsPerFile(value: Int) = viewModelScope.launch {
        settingsRepository.setDownloadThreadsPerFile(value)
    }

    fun cycleDefaultSpeed() = viewModelScope.launch {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f, 5.0f)
        val cur = settings.value.defaultSpeed
        val idx = speeds.indexOfFirst { it == cur }.let { if (it < 0) 0 else (it + 1) % speeds.size }
        settingsRepository.setDefaultSpeed(speeds[idx])
    }

    fun cycleSeekStep() = viewModelScope.launch {
        val steps = listOf(5, 10, 15, 30)
        val cur = settings.value.seekStepSec
        val idx = steps.indexOf(cur).let { if (it < 0) 1 else (it + 1) % steps.size }
        settingsRepository.setSeekStepSec(steps[idx])
    }

    fun cycleResumeMode() = viewModelScope.launch {
        val modes = ResumeMode.entries
        val cur = settings.value.resumeMode
        val idx = (modes.indexOf(cur) + 1) % modes.size
        settingsRepository.setResumeMode(modes[idx])
    }

    fun setHardwareDecode(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setHardwareDecode(enabled)
    }

    fun setAutoRotate(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setAutoRotate(enabled)
    }

    fun cycleMaxConcurrentDownloads() = viewModelScope.launch {
        val stepped = when (settings.value.maxConcurrentDownloads) {
            1 -> 3
            3 -> 5
            5 -> 8
            8 -> 10
            10 -> 15
            else -> 1
        }
        settingsRepository.setMaxConcurrentDownloads(stepped)
    }

    fun cycleDownloadThreadsPerFile() = viewModelScope.launch {
        val stepped = when (settings.value.downloadThreadsPerFile) {
            1 -> 2
            2 -> 3
            3 -> 4
            4 -> 6
            6 -> 8
            else -> 1
        }
        settingsRepository.setDownloadThreadsPerFile(stepped)
    }

    fun clearPlaybackRecords() = viewModelScope.launch {
        clearProgress()
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel() as T
            }
        }
    }
}
