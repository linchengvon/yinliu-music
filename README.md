# 心乐 XINLE · 公开离线版

[![Android CI](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml)

[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

> 本地音乐，离线自由。心乐是一套面向 Android 8.0+ 的本地音乐播放器：Jetpack Compose + Material 3、Media3 / ExoPlayer、MediaSessionService、Room 与 Hilt。

本仓库是心乐的**公开离线版**源码：只包含本地曲库、离线播放、歌单、队列、历史、导入与标签编辑。公开变体在构建时明确移除网络权限，不声明在线账号或在线音乐服务，也没有遥测、广告、统计 SDK 或远程图片。

## 公开版包含什么

| 模块 | 已实现能力 |
| --- | --- |
| 本地扫描与导入 | MediaStore 扫描音频（`.mp3` / `.m4a`）；应用专属 Music 目录自动入库；系统文件夹选择器经 SAF + DocumentFile 递归导入并持久化授权；按 URI 合并，不重复建歌曲。 |
| 曲库浏览 | 按歌曲、歌手、文件夹切换；按标题、歌手、专辑、文件夹搜索；优先读取 MediaStore，MP3 用 mp3agic 解析 ID3v2/v1，并缓存本地内嵌封面供 Coil 显示。 |
| 多歌单 | 新建、重命名、删除歌单；每个歌单是独立有序队列。同一首歌可重复加入，每次出现是拥有独立自增 `queueItemId` 的队列项。 |
| 拖拽队列 | 播放页显示当前歌单；长按右侧手柄拖拽，其余项实时让位；「在下方插入」或「复制到末尾」创建独立副本；删除只影响选中的出现项。窄屏将次级操作收进行尾菜单，宽屏直接显示图标。 |
| 播放控制 | 上一首、播放/暂停、下一首、进度 seek、随机播放、顺序/列表循环/单曲循环；UI 与通知通过 MediaSession 控制唯一 ExoPlayer 实例。 |
| 播放历史 | 实际开始播放或自然切歌时记录时间、歌单、独立队列项与曲目信息；点击历史可重建对应歌单并重播，可清空；标签更新同步历史快照。 |
| 标签编辑 | 在播放页或曲库菜单编辑标题、歌手、专辑；MP3 ID3v2.3 先写私有缓存、回读校验后发布回原 URI，再触发媒体扫描并刷新曲库、歌单和历史展示。 |
| 系统媒体 | 前台 `MediaSessionService`、媒体通知、锁屏/蓝牙等系统控制所需的会话元数据；仅本应用可下发私有队列同步命令。 |
| 视觉与隐私 | 深色靛蓝、紫罗兰与薄荷配色，本地渐变、唱片氛围动效与封面取色；所有应用数据保存在设备本地。 |

### 版本与安装

- 应用显示名：**心乐 / XINLE**。
- 公开版 `applicationId`：`com.yinliu.music.public`，版本名带 `-public` 后缀，可与维护者私有的完整版并行安装。
- 工程代号 `YinLiu` 与 Java 包名 `com.yinliu.music` 为兼容历史而保留。
- 当前版本 `1.2.0`，`versionCode = 3`，`minSdk = 26`，`targetSdk = 35`。
- 发布包：在 [Releases](https://github.com/linchengvon/yinliu-music/releases) 仅发布公开签名 APK 与对应校验值。

## 权限与安全

公开变体的合并后清单只保留五项本地平台权限：

| 权限 | 用途 |
| --- | --- |
| `READ_MEDIA_AUDIO`（Android 13+） | 读取本机音频元数据与内容 |
| `READ_EXTERNAL_STORAGE`（仅 Android 12 及以下） | 读取旧版系统上的本机音频 |
| `POST_NOTIFICATIONS`（Android 13+） | 显示用户可见的播放通知 |
| `FOREGROUND_SERVICE` | 在后台继续播放本地音频 |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 声明前台服务的媒体播放类型 |

此外，AndroidX 会为公开包自动生成并声明签名级权限 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`，仅用于保护本应用的动态接收器；其他应用无法获得该签名权限，它不提供网络或第三方数据访问。

`INTERNET`、`ACCESS_NETWORK_STATE` 与 `ACCESS_WIFI_STATE` 即使在通用依赖声明中出现，也由 `app/src/public/AndroidManifest.xml` 在清单合并时移除。应用还设置 `allowBackup="false"` 与 `usesCleartextTraffic="false"`。详细边界见 [`SECURITY.md`](SECURITY.md)。

## 工程结构

```text
app/src/main/java/com/yinliu/music/
├── MainActivity.kt / YinLiuApp.kt / AppModule.kt   Hilt 注入与 Compose 入口
├── MainViewModel.kt                               UI 状态、对唯一 MediaController 下命令
├── domain/QueueLogic.kt                           纯 Kotlin 队列不变量与 ABCBC 推导
├── data/
│   ├── Models.kt / Daos.kt / MusicDatabase.kt      Room 实体、DAO、数据库
│   ├── MediaScanner.kt                             MediaStore + SAF/DocumentFile 扫描
│   ├── Mp3Tagger.kt                                mp3agic 兜底解析与受控写回
│   └── MusicRepository.kt                          曲库/歌单/历史/标签事务与偏好检查点
├── playback/
│   ├── PlaybackCommands.kt                         own-app 私有 MediaSession 命令契约
│   └── PlaybackService.kt                          ExoPlayer、前台服务、通知、历史/恢复
└── ui/                                             Compose 页面、可拖拽队列、主题与对话框
extension-api/                                      与发行版无关的可选功能扩展接口
app/src/public/AndroidManifest.xml                 公开版权限收紧
app/src/test/java/…/QueueLogicTest.kt               队列核心 JVM 单测
```

- 播放控制路径：`MainViewModel → MediaController → ExoPlayer`；队列项 ID 是播放、历史和拖拽的锚点。
- 恢复路径：歌单修改持久化到 Room；当前歌单、队列项、位置、随机开关与重复模式存偏好，服务或界面重建时保持暂停状态并恢复播放模式。
- Room schema 由 KSP 导出至 `app/schemas/`，便于审计迁移。
- `extension-api` 只是中性的可选扩展契约；本公开仓库不包含任何需要网络或第三方在线服务的扩展实现。

## 从源码构建

要求：JDK 17 或更新、Android SDK Platform 35、Build-Tools 35.0.0。仓库提供 Gradle Wrapper（Gradle 8.9）；首次构建需联网下载 Gradle 和 Maven 依赖。这只是构建期依赖，公开 APK 的运行时权限以上表为准。

```bash
git clone https://github.com/linchengvon/yinliu-music.git
cd yinliu-music
./gradlew :app:testPublicDebugUnitTest :app:lintPublicDebug :app:assemblePublicDebug :app:assemblePublicRelease --console=plain
```

Windows 使用 `gradlew.bat`；若本机缺少 `local.properties`，在 Android Studio 中打开工程或设置 `ANDROID_HOME` / `ANDROID_SDK_ROOT`。Debug APK 生成在 `app/build/outputs/apk/public/debug/`。没有签名属性文件时 Release 任务只产出未签名包；签名发布流程见 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)，**源码仓库不包含签名私钥或口令**。

### 自动验证

GitHub Actions 在每次推送到 `main` 与拉取请求时运行 `testPublicDebugUnitTest`、`lintPublicDebug`、`assemblePublicDebug`、`assemblePublicRelease`，并上传测试、Lint 与 APK 报告。工作流权限限制为 `contents: read`，外部 Action 固定到提交 SHA。

## 发布验收与许可

- 公开签名包的版本、SHA-256、模拟器/单测/Lint 验收范围见 [`docs/QA_REPORT.md`](docs/QA_REPORT.md)。
- 安全报告流程见 [`SECURITY.md`](SECURITY.md)。
- 本仓库为公开离线版的净发布快照，更新只通过维护者审核后的新提交进入；不要在公开分支或历史中恢复任何私有模块、内部文档、测试数据或签名材料。
- 项目使用 [Apache License 2.0](LICENSE)。

心乐为本地音乐而设计：把音乐留在设备上，把网络权限留在安装包之外。
