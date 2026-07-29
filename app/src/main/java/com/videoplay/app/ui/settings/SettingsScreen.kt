package com.videoplay.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.videoplay.app.domain.ResumeMode
import com.videoplay.app.ui.theme.LpBg
import com.videoplay.app.ui.theme.LpDanger
import com.videoplay.app.ui.theme.LpOnPrimary
import com.videoplay.app.ui.theme.LpPrimary
import com.videoplay.app.ui.theme.LpSurface
import com.videoplay.app.ui.theme.LpText
import com.videoplay.app.ui.theme.LpText3

private data class PickerOption<T>(
    val value: T,
    val label: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory())
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var activePicker by remember { mutableStateOf<SettingsPicker?>(null) }

    Scaffold(
        containerColor = LpBg,
        topBar = {
            TopAppBar(
                title = { Text("设置", fontWeight = FontWeight.Bold, color = LpText) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = LpText
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LpBg)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SectionTitle("播放")
            SettingsGroup {
                SettingRow(
                    label = "默认倍速",
                    value = "${settings.defaultSpeed}x",
                    onClick = { activePicker = SettingsPicker.DEFAULT_SPEED }
                )
                SettingRow(
                    label = "快进 / 快退",
                    value = "${settings.seekStepSec} 秒",
                    onClick = { activePicker = SettingsPicker.SEEK_STEP }
                )
                SettingRow(
                    label = "拖动快进灵敏度",
                    value = seekDragLabel(settings.seekDragSensitivity),
                    onClick = { activePicker = SettingsPicker.SEEK_DRAG }
                )
                SettingRow(
                    label = "续播方式",
                    value = when (settings.resumeMode) {
                        ResumeMode.ASK -> "弹窗询问"
                        ResumeMode.ALWAYS_RESUME -> "始终续播"
                        ResumeMode.ALWAYS_START -> "始终从头"
                    },
                    onClick = { activePicker = SettingsPicker.RESUME_MODE }
                )
                SwitchRow(
                    label = "硬件解码",
                    checked = settings.hardwareDecode,
                    onCheckedChange = viewModel::setHardwareDecode
                )
                SwitchRow(
                    label = "自动旋转",
                    checked = settings.autoRotate,
                    onCheckedChange = viewModel::setAutoRotate
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            SectionTitle("扫描过滤")
            SettingsGroup {
                SettingRow(
                    label = "最小文件",
                    value = "${settings.minFileSizeMb} MB",
                    onClick = { activePicker = SettingsPicker.MIN_FILE_SIZE }
                )
                SettingRow(
                    label = "最短时长",
                    value = "${settings.minDurationSec} 秒",
                    onClick = { activePicker = SettingsPicker.MIN_DURATION }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            SectionTitle("下载")
            SettingsGroup {
                SettingRow(
                    label = "同时下载数量",
                    value = "${settings.maxConcurrentDownloads} 个",
                    onClick = { activePicker = SettingsPicker.MAX_CONCURRENT }
                )
                SettingRow(
                    label = "单文件下载线程",
                    value = "${settings.downloadThreadsPerFile} 线程",
                    onClick = { activePicker = SettingsPicker.DOWNLOAD_THREADS }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            SectionTitle("数据")
            SettingsGroup {
                SettingRow(
                    label = "清除播放记录",
                    value = "",
                    labelColor = LpDanger,
                    onClick = viewModel::clearPlaybackRecords
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    activePicker?.let { picker ->
        SettingsPickerDialog(
            picker = picker,
            settings = settings,
            onDismiss = { activePicker = null },
            onSelectSpeed = {
                viewModel.setDefaultSpeed(it)
                activePicker = null
            },
            onSelectSeekStep = {
                viewModel.setSeekStepSec(it)
                activePicker = null
            },
            onSelectSeekDrag = {
                viewModel.setSeekDragSensitivity(it)
                activePicker = null
            },
            onSelectResumeMode = {
                viewModel.setResumeMode(it)
                activePicker = null
            },
            onSelectMinFileSize = {
                viewModel.setMinFileSizeMb(it)
                activePicker = null
            },
            onSelectMinDuration = {
                viewModel.setMinDurationSec(it)
                activePicker = null
            },
            onSelectMaxConcurrent = {
                viewModel.setMaxConcurrentDownloads(it)
                activePicker = null
            },
            onSelectDownloadThreads = {
                viewModel.setDownloadThreadsPerFile(it)
                activePicker = null
            }
        )
    }
}

private enum class SettingsPicker {
    DEFAULT_SPEED, SEEK_STEP, SEEK_DRAG, RESUME_MODE,
    MIN_FILE_SIZE, MIN_DURATION, MAX_CONCURRENT, DOWNLOAD_THREADS
}

@Composable
private fun SettingsPickerDialog(
    picker: SettingsPicker,
    settings: com.videoplay.app.data.prefs.AppSettings,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectSeekStep: (Int) -> Unit,
    onSelectSeekDrag: (Float) -> Unit,
    onSelectResumeMode: (ResumeMode) -> Unit,
    onSelectMinFileSize: (Int) -> Unit,
    onSelectMinDuration: (Int) -> Unit,
    onSelectMaxConcurrent: (Int) -> Unit,
    onSelectDownloadThreads: (Int) -> Unit
) {
    when (picker) {
        SettingsPicker.DEFAULT_SPEED -> OptionPickerDialog(
            title = "默认倍速",
            options = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f, 5.0f)
                .map { PickerOption(it, "${it}x") },
            selected = settings.defaultSpeed,
            onDismiss = onDismiss,
            onSelect = onSelectSpeed
        )
        SettingsPicker.SEEK_STEP -> OptionPickerDialog(
            title = "快进 / 快退",
            options = listOf(5, 10, 15, 30).map { PickerOption(it, "$it 秒") },
            selected = settings.seekStepSec,
            onDismiss = onDismiss,
            onSelect = onSelectSeekStep
        )
        SettingsPicker.SEEK_DRAG -> OptionPickerDialog(
            title = "拖动快进灵敏度",
            options = listOf(0.15f, 0.25f, 0.35f, 0.5f).map {
                PickerOption(it, seekDragLabel(it))
            },
            selected = settings.seekDragSensitivity,
            onDismiss = onDismiss,
            onSelect = onSelectSeekDrag
        )
        SettingsPicker.RESUME_MODE -> OptionPickerDialog(
            title = "续播方式",
            options = listOf(
                PickerOption(ResumeMode.ASK, "弹窗询问"),
                PickerOption(ResumeMode.ALWAYS_RESUME, "始终续播"),
                PickerOption(ResumeMode.ALWAYS_START, "始终从头")
            ),
            selected = settings.resumeMode,
            onDismiss = onDismiss,
            onSelect = onSelectResumeMode
        )
        SettingsPicker.MIN_FILE_SIZE -> OptionPickerDialog(
            title = "最小文件",
            options = listOf(0, 5, 10, 20, 50).map { PickerOption(it, "$it MB") },
            selected = settings.minFileSizeMb,
            onDismiss = onDismiss,
            onSelect = onSelectMinFileSize
        )
        SettingsPicker.MIN_DURATION -> OptionPickerDialog(
            title = "最短时长",
            options = listOf(0, 3, 5, 10, 30).map { PickerOption(it, "$it 秒") },
            selected = settings.minDurationSec,
            onDismiss = onDismiss,
            onSelect = onSelectMinDuration
        )
        SettingsPicker.MAX_CONCURRENT -> OptionPickerDialog(
            title = "同时下载数量",
            options = listOf(1, 3, 5, 8, 10, 15).map { PickerOption(it, "$it 个") },
            selected = settings.maxConcurrentDownloads,
            onDismiss = onDismiss,
            onSelect = onSelectMaxConcurrent
        )
        SettingsPicker.DOWNLOAD_THREADS -> OptionPickerDialog(
            title = "单文件下载线程",
            options = listOf(1, 2, 3, 4, 6, 8).map { PickerOption(it, "$it 线程") },
            selected = settings.downloadThreadsPerFile,
            onDismiss = onDismiss,
            onSelect = onSelectDownloadThreads
        )
    }
}

@Composable
private fun <T> OptionPickerDialog(
    title: String,
    options: List<PickerOption<T>>,
    selected: T,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LpSurface,
        title = { Text(title, color = LpText, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = option.value == selected,
                                onClick = { onSelect(option.value) },
                                role = Role.RadioButton
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = option.value == selected,
                            onClick = { onSelect(option.value) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = LpPrimary,
                                unselectedColor = LpText3
                            )
                        )
                        Text(option.label, color = LpText, fontSize = 14.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = LpText3)
            }
        }
    )
}

private fun seekDragLabel(value: Float): String = when (value) {
    0.15f -> "低"
    0.25f -> "较低"
    0.35f -> "标准"
    0.5f -> "较高"
    else -> "${(value * 100).toInt()}%"
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        color = LpText3,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LpSurface, RoundedCornerShape(14.dp))
    ) {
        content()
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
    labelColor: androidx.compose.ui.graphics.Color = LpText,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (value.isNotEmpty()) {
            Text(text = value, color = LpText3, fontSize = 12.sp)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = LpText3
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = LpText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LpOnPrimary,
                checkedTrackColor = LpPrimary,
                uncheckedThumbColor = LpText2Safe(),
                uncheckedTrackColor = LpText3
            )
        )
    }
}

@Composable
private fun LpText2Safe() = com.videoplay.app.ui.theme.LpText2
