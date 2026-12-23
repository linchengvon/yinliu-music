# 心乐 XINLE · 公开版 1.3.0

[![Android CI](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml)

[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

> 本地音乐，由你掌握。**心乐 XINLE** 是一套面向 Android 8.0+ 的本地优先音乐播放器：Jetpack Compose + Material 3、Media3 / ExoPlayer、MediaSessionService、Room 与 Hilt。

本仓库是**心乐 XINLE 公开版 1.3.0**的源码：包含本地曲库、播放、歌单、新版队列、历史、听歌统计、主题适配、导入与标签编辑，以及**可选的 OpenAI 兼容 AI 听歌总结**。公开版不再是无网络权限的离线版：合并清单含 `INTERNET` 与 `ACCESS_NETWORK_STATE`，两项权限只用于用户主动点击生成的 AI 总结；不包含任何第三方在线音频下载/解析扩展，也没有广告、第三方遥测、云同步或远程图片。

## 公开版包含什么

| 模块 | 已实现能力 |
| --- | --- |
| 手动扫描与导入 | 启动时不自动扫描；用户点击「刷新媒体库」/曲库扫描按钮才请求音频权限并扫描 MediaStore 与应用专属 Music 目录中的 `.mp3` / `.m4a`。系统媒体库扫不到或未授权时，可用「导入文件夹」经 SAF + DocumentFile 手动选择并递归导入目录、持久化授权；按 URI 合并，不重复建歌曲。 |
| 曲库浏览 | 按歌曲、歌手、文件夹切换；按标题、歌手、专辑、文件夹搜索；优先读取 MediaStore，MP3 用 mp3agic 解析 ID3v2/v1，并缓存本地内嵌封面供 Coil 显示。 |
| 多歌单 | 新建、重命名、删除歌单；每个歌单是独立有序队列。同一首歌可重复加入，每次出现是拥有独立自增 `queueItemId` 的队列项。 |
| 新版队列 | 播放页新增队列模式按钮与底部弹层，分「当前播放 / 历史播放」；当前队列支持循环模式切换、清空、删除与切歌，进度调节为默认操作；歌曲行显示该曲在歌单内的同曲出现次数。长按任意歌曲行即可拖动排序，带抬起、阴影、占位与自动滚动；松手后提交新顺序并同步播放器。保留独立副本的「在下方插入」与「复制到末尾」、按出现项删除；窄屏次级操作收进行尾菜单，宽屏直显。 |
| 播放控制 | 默认进度调节；上一首、播放/暂停、下一首、随机播放、顺序/列表循环/单曲循环；UI 与通知通过 MediaSession 控制唯一 ExoPlayer 实例。 |
| 主题与图标 | 浅色、深色、跟随系统三种模式，默认跟随系统，全页面与弹窗同步适配并即时生效；新图标为原创二次元白毛少女蜷坐抱金色音符，Adaptive Icon 前景、单色层与背景均由本地资源绘制。 |
| 播放历史 | 实际开始播放或自然切歌时记录时间、歌单、独立队列项与曲目信息；点击历史可重建对应歌单并重播，可清空；标签更新同步历史快照。 |
| 听歌统计 | 由全量播放历史在本地计算今日、本月、本年与累计播放次数，展示按日（近 14 天）、按月（近 12 个月）、按年（近 5 年）柱状图；按设备本地时区归档，重复播放分别计数，暂停/继续与进度拖动不重复计数；清空历史会清空统计。 |
| 可选 AI 听歌总结 | 设置页自愿填写 OpenAI 兼容 Base URL、API Key、Model 与可选额外 JSON 字段；仅主动点击今日/月度/年度总结时发出单次请求，当前只发送统计周期与对应实际播放次数，不含音频、歌曲/歌手名、歌单、路径或账号信息。无配置或不点击不发请求；配置用 Android Keystore AES-256-GCM 加密仅存本机，Key 遮挡且保存后不回显；错误提示清晰且不影响播放，结果仅内存展示。详见 [隐私说明](docs/PRIVACY.md)。 |
| 标签编辑 | 在播放页或曲库菜单编辑标题、歌手、专辑；MP3 ID3v2.3 先写私有缓存、回读校验后发布回原 URI，再触发媒体扫描并刷新曲库、歌单和历史展示。 |
| 系统媒体 | 前台 `MediaSessionService`、媒体通知、锁屏/蓝牙等系统控制所需的会话元数据；仅本应用可下发私有队列同步命令。 |
| 视觉与隐私 | 浅色/深色主题、靛蓝与紫罗兰等配色、本地渐变、唱片氛围动效与封面取色；无远程图片，无第三方遥测、广告或云同步。 |

### 版本与安装

- 应用显示名：**心乐 / XINLE**；英文名 **XINLE**，内部工程代号 `YinLiu`、Java 包名 `com.yinliu.music` 与仓库名 `yinliu-music` 为兼容历史与安装升级而保留。
- 公开版 `applicationId`：`com.yinliu.music.public`；当前版本名 `1.3.0-public`（基础 `versionName 1.3.0`），`versionCode = 4`，`minSdk = 26`，`targetSdk = 35`。
- 1.3.0 公开签名发行包命名：`xinle-public-1.3.0.apk`（15,230,525 字节，SHA-256 `3931ce131a899a1811bbc6624e8a475a743691fb50ee7427d6fbf3afe4dd3361`）。在 [Releases](https://github.com/linchengvon/yinliu-music/releases) 发布公开签名 APK 与对应校验值；签名、对齐、单测与设备范围见 [`docs/QA_REPORT.md`](docs/QA_REPORT.md)。

## 权限与安全

公开版 1.3.0 的最终合并清单**恰好包含 8 项权限**（7 项平台权限 + 1 项 AndroidX 自动生成的签名级内部权限）：

| 权限 | 用途 |
| --- | --- |
| `android.permission.INTERNET` | 仅在你主动点击生成今日/月度/年度 AI 总结时，连接你在设置中填写的 HTTPS 端点；不用于广告、遥测、云同步、远程图片或后台联网。 |
| `android.permission.ACCESS_NETWORK_STATE` | 网络状态相关的系统权限，随可选 AI 总结的网络能力声明；不用于后台联网或行为分析。 |
| `android.permission.READ_MEDIA_AUDIO`（Android 13+） | 读取本机音频元数据与内容，用于本地扫描、播放与曲库展示。 |
| `android.permission.READ_EXTERNAL_STORAGE`（仅 Android 12 及以下，`maxSdkVersion=32`） | 读取旧版 Android 上的本机音频。 |
| `android.permission.POST_NOTIFICATIONS`（Android 13+） | 显示用户可见的播放通知。 |
| `android.permission.FOREGROUND_SERVICE` | 在后台继续播放本地音频。 |
| `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 声明前台服务的媒体播放类型。 |
| `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX 自动生成并声明的签名级权限，仅用于保护本应用的动态接收器；不提供网络或第三方数据访问。 |

**权限边界变化**：`app/src/main/AndroidManifest.xml` 声明 `INTERNET` 与 `ACCESS_NETWORK_STATE`，`app/src/public/AndroidManifest.xml` 仅移除 `ACCESS_WIFI_STATE`。公开版不包含 `ACCESS_WIFI_STATE`，也不声明 `WRITE_EXTERNAL_STORAGE`、`MANAGE_EXTERNAL_STORAGE`、`QUERY_ALL_PACKAGES` 等权限；发布隔离审计以最终 APK 实际权限为准。

**AI 联网边界**：没有预置端点、密钥或默认模型服务。未配置或不点击生成时不发出任何 AI 请求；保存配置仅在本机校验并加密保存，不联网。只在主动点击今日/月度/年度总结时，将统计周期与实际播放次数、你配置的 Model、可选额外 JSON 与作为 `Authorization: Bearer` 的 API Key 发往你填写的 `<Base URL>/chat/completions`。发布清单设置 `usesCleartextTraffic="false"` 与 `allowBackup="false"`，请仅填写可信 HTTPS 端点；URL 校验、Key 传输与端点信任边界见 [`SECURITY.md`](SECURITY.md)，完整数据流见 [`docs/PRIVACY.md`](docs/PRIVACY.md)。

**Keystore 与回显**：AI 配置保存在应用私有 SharedPreferences，使用 Android Keystore 内密钥进行 AES-256-GCM 加密，仅保存版本、随机 IV 与密文，无明文回退；不备份、不入库。API Key 输入时遮挡，保存后不再回显，重新打开时留空表示沿用已保存的 Key；日志与错误提示不包含明文 Key。清除 AI 配置会删除本机密文并尽力删除 Keystore 别名，不影响本地播放、历史与统计。

**无遥测/广告/云同步**：应用不接入广告或第三方分析/崩溃遥测 SDK，不加载远程图片，不提供账号或云同步；听歌统计与 AI 总结结果只在本地展示，AI 总结仅存于当前运行内存。

## 工程结构

```text
app/src/main/java/com/yinliu/music/
├── MainActivity.kt / YinLiuApp.kt / AppModule.kt   Hilt 注入与 Compose 入口
├── MainViewModel.kt                               UI 状态、队列/统计/AI 状态与 MediaController 命令
├── domain/
│   ├── QueueLogic.kt                              纯 Kotlin 队列不变量与 ABCBC 推导
│   └── ListeningStats.kt                          今日/本月/本年与日/月/年统计计算
├── ai/
│   ├── AiConfig.kt                                OpenAI 兼容配置、URL/JSON 校验规则
│   ├── AiConfigCryptoCodec.kt                     AES-GCM 配置信封编码
│   ├── AiJson.kt / SummaryProtocol.kt             受限 JSON 解析与错误协议
│   ├── EncryptedAiConfigStore.kt                  Android Keystore 加密本地存储
│   ├── SummaryPromptBuilder.kt                    仅含周期与实际播放次数的提示词
│   └── WoleSummaryClient.kt                       OpenAI 兼容单次请求客户端（无自动重试/重定向）
├── data/
│   ├── Models.kt / Daos.kt / MusicDatabase.kt      Room 实体、DAO、数据库
│   ├── MediaScanner.kt                             MediaStore + SAF/DocumentFile 扫描
│   ├── Mp3Tagger.kt                                mp3agic 兜底解析与受控写回
│   └── MusicRepository.kt                          曲库/歌单/历史/标签事务与偏好检查点
├── playback/
│   ├── PlaybackCommands.kt                         own-app 私有 MediaSession 命令契约
│   └── PlaybackService.kt                          ExoPlayer、前台服务、通知、历史/恢复
├── ui/
│   ├── theme/Theme.kt                              浅色/深色/跟随系统主题
│   ├── QueueList.kt / PlayerScreen.kt              任意行长按拖拽、队列弹层与播放页
│   ├── StatsScreen.kt / SettingsScreen.kt          听歌统计、AI 配置与主题设置
│   └── …                                           Compose 页面、组件与对话框
└── res/drawable/…                                  本地绘制的新图标前景、单色层与背景
extension-api/                                      与发行版无关的可选功能扩展接口
app/src/public/AndroidManifest.xml                 公开版权限收紧（保留 AI 两项、移除 ACCESS_WIFI_STATE）
app/src/test/java/…/                               队列、统计与相关 JVM 单测
docs/PRIVACY.md                                     中文隐私说明
```

- 播放控制路径：`MainViewModel → MediaController → ExoPlayer`；队列项 ID 是播放、历史和拖拽的锚点。
- 恢复路径：歌单修改持久化到 Room；当前歌单、队列项、位置、随机开关与重复模式存偏好，服务或界面重建时保持暂停状态并恢复播放模式。
- 统计路径：全量播放历史在本地经 `ListeningStatsCalculator` 汇总到统计页；清空历史会同步清空统计。
- AI 路径：设置页配置仅本地加密保存；主动点击总结后由客户端向用户配置的 HTTPS 端点发出单次请求，结果仅在内存展示。
- Room schema 由 KSP 导出至 `app/schemas/`，便于审计迁移。
- `extension-api` 只是中性的可选扩展契约；本公开仓库不包含任何第三方在线音频下载/解析扩展实现。

## 从源码构建

要求：JDK 17 或更新、Android SDK Platform 35、Build-Tools 35.0.0。仓库提供 Gradle Wrapper（Gradle 8.9）；首次构建需联网下载 Gradle 和 Maven 依赖。这只是构建期依赖，公开 APK 的运行时权限与联网行为以本文及最终清单为准。

```bash
git clone https://github.com/linchengvon/yinliu-music.git
cd yinliu-music
./gradlew :app:testPublicDebugUnitTest :app:lintPublicDebug :app:assemblePublicDebug :app:assemblePublicRelease --console=plain
```

Windows 使用 `gradlew.bat`；若本机缺少 `local.properties`，在 Android Studio 中打开工程或设置 `ANDROID_HOME` / `ANDROID_SDK_ROOT`。Debug APK 生成在 `app/build/outputs/apk/public/debug/`。没有签名属性文件时 Release 任务只产出未签名包；签名发布流程见 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)，**源码仓库不包含签名私钥、口令或任何 API Key**。

### 自动验证

GitHub Actions 在每次推送到 `main`、拉取请求以及手动触发时运行 `testPublicDebugUnitTest`、`lintPublicDebug`、`assemblePublicDebug`、`assemblePublicRelease`（单测、Lint、Debug 与未签名 Release 双构建），并上传测试、Lint 与 APK 报告。工作流权限限制为 `contents: read`，外部 Action 固定到提交 SHA。CI 不持有发布私钥，不执行 AI 网络请求。

## 发布验收、隐私与许可

- 1.3.0 公开签名包的版本、SHA-256、签名验证、模拟器/单测/Lint 验收范围见 [`docs/QA_REPORT.md`](docs/QA_REPORT.md)；其中区分直接执行的本地证据、CI 状态和未覆盖的实体设备/真实第三方端点。
- 隐私说明见 [`docs/PRIVACY.md`](docs/PRIVACY.md)，安全报告与 AI 端点信任边界见 [`SECURITY.md`](SECURITY.md)，发布签名与检查清单见 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)。
- 本仓库为公开版的净发布快照，更新只通过维护者审核后的新提交进入；不要在公开分支或历史中恢复任何私有模块、内部文档、测试数据、签名材料或真实 API Key。
- 项目使用 [Apache License 2.0](LICENSE)。

心乐 XINLE 为本地优先音乐而设计：把音乐留在设备上，联网只在需要时由你发起。
