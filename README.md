# VideoPlay

面向 Android 的**网页嗅探下载 + 本地视频播放**应用：把在线视频落到本地后离线观看，并提供专业级播放手势、进度记忆、截图与片段截取。不上传用户视频，不接入广告。

| 项 | 说明 |
| :--- | :--- |
| 包名 | `com.videoplay.app` |
| 版本 | `1.0.0`（versionCode 1） |
| 最低系统 | Android 8.0（API 26） |
| 目标系统 | Android 15（API 35） |
| 语言 / UI | Kotlin + Jetpack Compose Material 3 |

---

## 核心能力

- **本地库扫描**：基于 MediaStore 扫描外置视频，按文件夹两级导航；支持搜索、排序（含剧集自然序）、多选删除
- **专业播放**：Media3 ExoPlayer；横屏沉浸、倍速（最高 5x）、手势亮度/音量/Seek、锁屏、上一集/下一集
- **进度记忆**：Room 持久化续播进度；列表续播角标与进度条；可配置续播策略
- **截图 / 截取**：播放中截图至 `Pictures/LocalPlay/Screenshots/`；A/B 点无损 remux 导出至 `Movies/LocalPlay/Clips/`
- **网页嗅探下载**：粘贴列表/详情页 URL，启发式提取直链 / m3u8；剧集批量与电影下载；前台服务队列 + HTTP Range 断点续传
- **隐私优先**：无账号、无云同步、无广告/统计 SDK；网络仅用于用户主动嗅探与下载

---

## 技术栈

| 层级 | 技术 | 用途 |
| :--- | :--- | :--- |
| 构建 | AGP 8.7 / Gradle Kotlin DSL / KSP | Android 构建 |
| UI | Jetpack Compose + Material 3 + Navigation | 全界面 |
| 播放 | Media3 ExoPlayer 1.5.x | 本地硬解播放 |
| 缩略图 | Coil + coil-video | 视频帧解码 |
| 存储 | Room / DataStore Preferences | 进度、下载任务、设置 |
| 网络 | OkHttp | 嗅探与下载 |
| 后台 | Foreground Service（`dataSync`） | 下载队列 |
| 权限 | Accompanist Permissions | 运行时门闸 |

---

## 工程结构

```
videoDown/
├── app/                          # 唯一应用模块
│   └── src/main/java/com/videoplay/app/
│       ├── MainActivity.kt
│       ├── VideoPlayApp.kt
│       ├── data/                 # 数据层
│       │   ├── db/               # Room：播放进度、下载任务
│       │   ├── download/         # HTTP 下载、Foreground Service
│       │   ├── mediastore/       # MediaStore 扫描
│       │   ├── prefs/            # DataStore 设置
│       │   ├── sniff/            # 网页媒体嗅探
│       │   └── VideoLibraryRepository.kt
│       ├── domain/               # 模型、剧集排序等
│       ├── player/               # 截图、片段导出
│       └── ui/                   # Compose 界面
│           ├── home/             # 文件夹列表
│           ├── folder/           # 文件夹内视频
│           ├── player/           # 播放器
│           ├── sniff/            # 嗅探页
│           ├── download/         # 下载队列
│           ├── settings/         # 设置
│           ├── detail/           # 视频详情
│           ├── permission/       # 权限引导
│           └── navigation/       # NavHost
├── doc/
│   ├── 产品需求文档（PRD）.md    # 完整需求与验收标准
│   └── prototype/index.html      # 可交互高保真原型
├── gradle/libs.versions.toml     # 版本目录
└── build.gradle.kts
```

---

## 页面与导航

```
PermissionGate
  └─ HomeScreen（文件夹平铺）
       ├─ FolderScreen → PlayerScreen / DetailScreen
       ├─ SniffScreen → DownloadTasksScreen
       └─ SettingsScreen
```

| 路由 | 说明 |
| :--- | :--- |
| `home` | 文件夹列表，进入自动扫描 |
| `folder/{bucketId}/{bucketName}` | 文件夹内视频列表 |
| `player/{videoId}` | 横屏播放器 |
| `detail/{videoId}` | 视频详情 |
| `sniff` | 网页嗅探 |
| `tasks` | 下载任务队列 |
| `settings` | 应用设置 |

---

## 环境要求

- **JDK 17**
- **Android Studio** Ladybug 或更新（建议 AGP 8.7 兼容版本）
- Android SDK：`compileSdk` / `targetSdk` **35**，`minSdk` **26**
- 真机或模拟器（嗅探/下载需可访问目标站点的网络）

首次打开工程时，Android Studio 会根据 `local.properties` 写入本机 `sdk.dir`（该文件已加入 `.gitignore`，勿提交）。

---

## 构建与运行

### Android Studio

1. File → Open，选择本仓库根目录
2. 等待 Gradle Sync 完成
3. 选择设备，运行 `app` 配置

### 命令行

```bash
# Windows
.\gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

```bash
# 安装到已连接设备
.\gradlew.bat :app:installDebug

# 单元测试
.\gradlew.bat :app:testDebugUnitTest
```

---

## 主要权限

| 权限 | 用途 |
| :--- | :--- |
| `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE` | 扫描与播放本地视频 |
| `INTERNET` / `ACCESS_NETWORK_STATE` | 嗅探与下载 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` | 后台下载 |
| `POST_NOTIFICATIONS` | 下载进度通知（Android 13+） |
| `VIBRATE` | 截图 / 导出反馈 |

未授权存储权限时停留在引导页，不进入主功能。

---

## 默认路径

| 类型 | 路径 |
| :--- | :--- |
| 下载 | MediaStore `Movies/LocalPlay/`（可在设置中经 SAF 自定义） |
| 截图 | `Pictures/LocalPlay/Screenshots/` |
| 片段 | `Movies/LocalPlay/Clips/` |

---

## 架构概览

```
UI (Compose + ViewModel)
        │
        ▼
Repository / Settings / Sniffer
        │
   ┌────┼────┐
   ▼    ▼    ▼
MediaStore  Room  OkHttp
            │
            ▼
      DownloadService（前台队列）
```

- **扫描**：`MediaStoreScanner` 查询系统媒体库，过滤过小/过短文件（阈值可配）
- **播放**：`PlayerScreen` + ExoPlayer；进度写入 Room `playback_progress`
- **嗅探**：`MediaSniffer` 解析页面/直链；结果入下载队列
- **下载**：`DownloadService` + `download_tasks`；`.part` + Range / HLS 分片续传

---

## 文档

| 文档 | 说明 |
| :--- | :--- |
| [产品需求文档（PRD）](doc/产品需求文档（PRD）.md) | 功能细则、非功能需求、验收标准、风险对策 |
| [交互原型](doc/prototype/index.html) | 浏览器打开，左侧切换各屏高保真预览 |

---

## 合规说明

嗅探与下载仅面向用户有权访问的内容；目标站点可能因 IP / 反爬返回 403，HTML 结构因站而异，解析为启发式，不保证全站成功。版权与合规由使用者自行负责。

---

## License

本项目为学习 / 内部用途工程，未声明开源许可证前请勿擅自商用或再分发。
