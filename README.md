# 心乐 XINLE · 公开版 1.8.2

[![Android CI](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml)

[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

> 本地音乐，由你掌握。**心乐 XINLE** 是一套面向 Android 8.0+ 的本地优先音乐播放器：Jetpack Compose + Material 3、Media3 / ExoPlayer、MediaSessionService、Room 与 Hilt。

本仓库是**心乐 XINLE 公开版 1.8.2** 的源码与构建说明：保留本地曲库管理、播放、歌单与重复队列、听歌历史、月记／年记、可控提示词的区间 AI 报告、音频筛选与白名单，以及用户主动发起的人工智能标签整理。公开版不含在线音频下载器、登录 Cookie、下载后自动识别或只读歌手分析模块。没有广告、第三方分析遥测、账号系统或云同步。

## 1.8.2 更新

- **下载音频播放兼容**：部分来源的 `.mp3` 文件实际是 ID3v2 标签后接 MP4/M4A 容器。1.8.2 在播放读取时识别连续 ID3v2 标签，只把读取起点移到标签之后并保持请求字节数不变，让解码器直接读取后面的音频数据；磁盘文件保持原样，不重写、不复制。普通 MP3、普通 MP4、截断或不匹配的前缀保持原有读取路径，不新增存储或网络权限。
- **版本与身份**：公开版升级到 `1.8.2` / `versionCode 16`，联网元数据请求 UA 为 `XinleMusic/1.8.2 (Android web metadata lookup)`；保留 1.8.0／1.8.1 的本地功能、首条网页、人工优先与权限边界，没有新增网络行为、AI 请求、权限、下载或 Cookie 功能。合并权限仍恰为 8 项。当前发行物与验收以本版和 [`docs/QA_REPORT.md`](docs/QA_REPORT.md) 为准。

## 1.8.1 更新（历史基线）

- **版本同步**：公开版升级到 `1.8.1` / `versionCode 15`，同步联网元数据请求的用户代理版本。继续保留 1.8.0 的本地曲库、音频删除、首条网页查找、无置信度整理与人工优先规则；公开版没有新增网络行为、权限、下载或 Cookie 功能，合并权限仍恰为 8 项。
- **保留 1.8.0 基线**：本页下方仍保留 1.8.0 的功能说明和历史验收记录；1.8.1 的版本号与历史制品不再代表当前发行物。

## 1.8.0 更新（基线）

- **本地音乐管理**：曲库页新增「管理／完成」。进入管理后可多选歌曲并全选当前列表，确认后删除选中的本地音频。应用自己管理的文件按可访问边界处理；Android 11+ 上系统共享媒体使用系统删除确认，旧系统若无法获得系统写授权或删除被拒绝，会保留对应曲库记录并逐项提示，不伪报成功。删除成功后同步移出本地曲库、歌单引用与播放队列，若正在播放被删歌曲会停止该项。听歌历史与统计保留。删除音频不可撤销，操作前请确认所选项。
- **直接联网查找，只取首条**：移除 Apple iTunes／公开音乐目录与多候选排序。开启“联网搜索”且存在可用歌名线索时，直接请求百度公开搜索自然结果；百度失败或无自然结果才回退必应。仅第一次成功查找的第一条自然结果作为唯一网页资料交给用户配置的 AI 提取，不再比较多个网页条目。
- **取消置信度**：界面与提示词不再要求或显示置信度。模型即使返回 `confidence`、`needsReview` 等自评字段也会被忽略；已有标签、人工编辑始终最优先。普通整理默认只补缺失字段，只有用户显式允许才覆盖已有值。没有网页资料或识别缺歌名／歌手时只生成待确认项；只有完全缺少名称线索时才参考本地曲库，本地匹配不作为网页证据。
- **AI 入口与错误提示**：AI 标签管家入口移到首页。元数据、报告与配置错误统一显示为顶部悬浮提示，短暂停留后自动淡出，不阻塞操作，也不隐藏失败结果。
- **保留既有隐私边界**：音频文件、媒体 URI、API Key、听歌历史与已存报告不随网页搜索发送；搜索响应按不可信纯文本解析，不执行页面脚本或保存搜索 Cookie。公开版安装包权限仍恰为 8 项。

## 功能一览

- **曲库与导入**：启动不自动扫描；用户点击刷新或扫描后才申请音频权限，并读取 MediaStore 与应用专属 `Music` 目录的 `.mp3`／`.m4a`。可用「导入文件夹」经系统目录选择器导入并持久化授权，按 URI 去重。设置支持录音/音乐文件夹模式与白名单，规则只影响扫描，不会删除原音频、歌单、历史或报告。
- **播放与歌单**：Media3 单一 ExoPlayer 实例、MediaSession 通知／锁屏控制；支持顺序、列表循环、单曲循环、随机与进度调节。同一首歌可多次加入歌单，每次出现都有独立队列项 ID；队列可长按拖动、在下方插入、复制或按项删除。播放记录仅在真正开始播放时写入。
- **主题与标签**：浅色／深色／跟随系统主题，默认跟随系统；编辑 MP3 ID3 标签时先写私有缓存回读核实，再按授权写回并触发媒体扫描。封面只从本地媒体读取，不加载远程图片。
- **月记、年记与区间 AI 报告**：本地按日保留播放记录并在同一数据库事务中聚合自然月／年。可预览选定区间的次数、歌手／曲目与活跃日，再由用户主动发起一次非流式 OpenAI 兼容请求；只有成功结果保存到私有数据库。报告支持查看、复制／系统分享纯文本、逐份删除；失败、无数据或无配置时不生成空报告，也不改旧报告。
- **可控提示词**：内置报告模板只读并带锁定，用户点击编辑后才可修改、保存或取消，支持恢复默认。自定义模板仅保存在本机，查询区间与聚合由客户端强制附加，不依赖模型是否保留占位符。
- **标签核对与系统写回授权**：Android 11+ 对由 MediaStore 管理且非本应用创建的音频，写回标签前通过系统授权请求用户同意；拒绝不改标签。修改前留本机备份，可撤销。失败、越权或不支持的格式不伪报成功。

## 版本、权限与安装

- 显示名 **心乐 / XINLE**；公开版 `applicationId com.yinliu.music.public`，`versionName 1.8.2-public`（基础 `1.8.2`），`versionCode 16`，`minSdk 26`，`targetSdk 35`。
- 公开签名包与校验清单通过 [Releases](https://github.com/linchengvon/yinliu-music/releases) 发布；字节数、SHA-256、签名／对齐校验与验收范围以 [`docs/QA_REPORT.md`](docs/QA_REPORT.md) 当前版本记录为准。不要在非官方来源安装重签包。

公开版 1.8.2 合并清单恰为 8 项：

| 权限 | 用途 |
| --- | --- |
| `android.permission.INTERNET` | 连接用户配置并主动调用的 AI 端点，以及用户开启标签联网搜索时请求百度／必应公开网页；不用于广告、遥测或云同步。 |
| `android.permission.ACCESS_NETWORK_STATE` | 配合可选联网 AI／网页检索能力；不用于行为分析。 |
| `android.permission.READ_MEDIA_AUDIO`（Android 13+） | 读取已授权本地音频用于扫描与播放。 |
| `android.permission.READ_EXTERNAL_STORAGE`（Android 12 及以下，`maxSdkVersion=32`） | 旧版系统读取已授权本地音频。 |
| `android.permission.POST_NOTIFICATIONS`（Android 13+） | 本地播放通知。 |
| `android.permission.FOREGROUND_SERVICE` | 支持后台本地播放。 |
| `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 声明前台媒体播放服务类型。 |
| `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX 自动生成的内部签名权限，仅限制其他应用访问动态接收器。 |

不含 `ACCESS_WIFI_STATE`、广泛的 `WRITE_EXTERNAL_STORAGE`、`MANAGE_EXTERNAL_STORAGE`、`QUERY_ALL_PACKAGES`、位置、通讯录、相机或在线音频下载权限。Android 11+ 删除系统共享媒体使用系统逐次确认，不申请广泛文件管理权限；旧系统或第三方提供者拒绝时报告失败。正式网络端点须使用 HTTPS；仅本地回环 HTTP 供模拟器回环测试。卸载或清除应用数据会移除本机数据库、模板与加密 AI 配置，不自动删除原始音频。

## 工程结构

```text
app/src/main/java/com/yinliu/music/
├── MainActivity.kt / YinLiuApp.kt / AppModule.kt   Hilt、Room 与 Compose 入口
├── MainViewModel.kt                               UI、队列、统计、模板、报告与删除状态
├── domain/
│   ├── QueueLogic.kt / ListeningStats.kt           队列与日常统计
│   └── ListeningJournal.kt                        月年聚合、区间过滤、快照与安全 JSON
├── ai/
│   ├── AiConfig.kt / EncryptedAiConfigStore.kt     配置校验与 Keystore 加密存储
│   ├── SummaryProtocol.kt / WoleSummaryClient.kt   兼容端点单次请求与响应边界
│   ├── SummaryPromptBuilder.kt                     旧版简单总结（兼容）
│   ├── PromptTemplates.kt                          只读默认、本地自定义与渲染边界
│   └── MetadataEnrichment.kt / MetadataWebSearch.kt  首条网页提取、标签协议与人工确认
├── data/                  Models / Daos / MusicDatabase / Migrations / Repository 等
├── playback/              ExoPlayer 服务、会话与通知
├── ui/                    MusicApp、StatsScreen、AnalysisReportsScreen、PlayerScreen 等
extension-api/             中性的可选扩展契约，不含在线下载实现
app/schemas/               Room schema 供迁移审计
docs/PRIVACY.md             中文隐私说明
```

公开版不编译或打包任何在线音频下载功能。网页、AI 与删除操作均为用户主动触发；失败不会伪装成已完成。

## 从源码构建

要求 JDK 17+、Android SDK Platform 35、Build-Tools 35.0.0。使用仓库自带 Gradle Wrapper（8.9）；首次构建需要联网下载 Gradle 与 Maven 依赖，这不是 APK 的运行时行为。

```bash
./gradlew :app:testPublicReleaseUnitTest :app:lintPublicRelease :app:assemblePublicRelease --console=plain
```

Windows 用 `gradlew.bat`；缺少 `local.properties` 时配置 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`。没有签名配置时 Release 任务产出未签名包；仓库不含私钥、口令或真实 API Key。发布与门禁见 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)。

### 自动验证

GitHub Actions 在推送到 `main`、拉取请求及手动触发时运行公开版单元测试、Lint、Debug 构建与 Release 构建，上传测试报告与未签名 APK。工作流权限 `contents: read`，第三方 Action 固定提交 SHA，CI 不持有发布私钥，也不调用真实 AI 或搜索端点。

## 验收、隐私与许可

- 自动化、隔离审计、模拟器实测范围与未覆盖边界见 [`docs/QA_REPORT.md`](docs/QA_REPORT.md)。回环 mock 不证明第三方模型质量、公开搜索页面永久可用、所有设备厂商的删除流程或任意文件提供者边界。
- 数据流与权限说明见 [`docs/PRIVACY.md`](docs/PRIVACY.md)，威胁边界与漏洞报告见 [`SECURITY.md`](SECURITY.md)，发布门禁见 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)。
- 项目采用 [Apache License 2.0](LICENSE)。

心乐 XINLE 为本地优先音乐而设计：把音乐留在设备上，联网与删除均只在你明确发起时发生。
