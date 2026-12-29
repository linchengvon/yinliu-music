# 心乐 XINLE · 公开版 1.7.0

[![Android CI](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml)

[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

> 本地音乐，由你掌握。**心乐 XINLE** 是一套面向 Android 8.0+ 的本地优先音乐播放器：Jetpack Compose + Material 3、Media3 / ExoPlayer、MediaSessionService、Room 与 Hilt。

本仓库是**心乐 XINLE 公开版 1.7.0** 的源码：保留本地曲库、播放、歌单与重复队列、历史、统计、主题、导入和标签编辑，包含**月记／年记、可控提示词、持久区间 AI 报告、音频筛选和 AI 标签管家、真实网页证据与系统授权写回**。公开版合并清单含 `INTERNET` 与 `ACCESS_NETWORK_STATE`，仅连接用户配置的 AI 端点及用户开启标签联网搜索时的 Apple iTunes 公开音乐目录（目录无可用命中时回退百度／必应网页摘要）；没有广告、第三方遥测、账号云同步、远程图片或在线音频下载扩展。1.7.0 的 Cookie 保存修复、下载文件名加固、歌手下拉/只读歌手判断和下载后自动识别均只属于私有完整版，本仓库与公开 APK 不含这些入口、提示词或模块；公开版本次同步版本号、共享隐私说明与文档。

## 功能一览

- **1.7.0 版本同步**：`versionName 1.7.0-public` / `versionCode 13`，合并清单仍恰为 8 项权限。公开代码与 1.6.2 的已验证功能一致；完整版的 Cookie 加密修复、文件名 UTF-8 字节加固与文件名下只读歌手判断不进入公开构建。
- **曲库与导入**：启动不自动扫描；用户点击刷新或扫描后才申请音频权限并读取 MediaStore 与应用专属 Music 目录的 `.mp3`／`.m4a`。可用「导入文件夹」经 SAF + DocumentFile 递归导入并持久化授权，按 URI 去重。
- **播放与歌单**：Media3 单一 ExoPlayer 实例、MediaSession 系统通知／锁屏控制；支持顺序、列表循环、单曲循环、随机与进度调节。同一首歌可多次加入歌单，每次出现是独立自增 `queueItemId`；当前队列可任意行长按拖动、在下方插入、复制到末尾与按出现项删除。播放记录仅在真正开始播放时写入，暂停、继续、拖动不重复计数。
- **主题与本地标签**：浅色／深色／跟随系统三种主题，默认跟随系统；原创本地 Adaptive Icon；播放页或曲库编辑 MP3 ID3 标签，先写私有缓存回读核实，再按授权写回并触发媒体扫描。内嵌封面解码缓存本地，无远程图片。
- **月记与年记（1.4.0）**：播放历史继续按日保留；每次播放同一 Room 事务内重算其本地自然月与自然年的聚合，统计页可切换查看历史月记／年记和活跃情况。数据库 schema v2 提供 `1 → 2` 非破坏性迁移，从已有历史回填。清空原始历史同时清月／年统计，但不会删掉已生成报告的独立快照。
- **区间 AI 分析报告（1.4.0）**：在「分析报告」选择整年、近半年或自定义起止年月（可跨年，最长 600 个月），本地预览该区间次数、曲目／歌手、活跃日与月分布等，再确认生成。只有成功结果才持久化到私有 Room：起止年月、区间聚合 JSON 快照、摘要、完整正文、生成时间、模型名和模板版本。多份报告共存且重复生成追加新记录；列表支持详情、区间与时间筛选、复制／系统分享纯文本，以及二次确认只删所选。重启、更新、换月、清历史、清 AI 配置不丢、不改写旧报告；无数据、无配置、失败不落空壳，失败不覆盖旧报告或模板。
- **完整内置模板与本地自定义（1.4.0）**：默认中文「私人听歌报告撰写者」模板要求仅据真实区间聚合撰写涵盖总览、月度变化、曲目／歌手／重复、作息、音乐人格关键词、亮点寄语等的小标题式报告，缺失维度写“暂无该维度数据”、不编造。默认只读并显示锁定；必须点击「编辑提示词模板」才可修改、保存或取消，可二次确认恢复默认。自定义模板仅在本机私有 SharedPreferences，重启保留，不另作为 API 字段上传；支持 `{{dateRange}}`／`{{stats}}`，即使删去占位符也强制附加所选区间聚合与固定边界。旧报告保留生成时版本。
- **AI 配置与隐私**：设置页自愿填写 OpenAI 兼容 Base URL、API Key、Model 和可选额外 JSON。配置用 Android Keystore 内 AES-256-GCM 加密，磁盘只存版本、随机 IV、密文；Key 输入遮挡、保存后不回显、日志与错误不含 Key。仅用户主动确认发送一次非流式 POST，无后台生成、自动重试、遥测或云同步。发送的聚合包含曲名、歌手、歌单名与时段等必要音乐偏好，不是音频、URI／路径或逐条历史；请仅使用可信 HTTPS 端点。详见 [隐私说明](docs/PRIVACY.md) 与 [安全策略](SECURITY.md)。
- **音频筛选（1.4.2）**：设置提供不启用／排除屏蔽／白名单模式，可按文件夹及单曲规则筛选扫描与入库，录音等可通过排除文件夹或仅选择音乐目录屏蔽；规则不删除原音频、歌单、历史或报告，重启保留。
- **AI 标签管家与联网目录证据（1.5.0 引入，1.6.2 数据源更新）**：只处理缺失或需确认的标题／歌手／专辑，默认不覆盖已有标签；模型建议需通过协议校验，高置信自动采用还要求客户端真的取得目录命中，模型自述搜索或编造来源不算。开启“联网搜索”且存在标题／歌手／文件名线索时，客户端以有限查询词查询 Apple iTunes 公开音乐目录，最多三条由标题、分 P 或文件名提取的查询词查询 JP/US，每查询最多取 5 条、合并至多 8 条结构化目录候选；仅整轮目录无命中时回退百度／必应摘要；只作为带固定边界的参考数据交给模型。标题线索完全缺失时才在设备本地比对曲库，明确标为“本地曲库”，只供人工确认，绝不提升为自动写入。修改音频前保留私有撤销备份，失败不写成功；模板与报告独立于标签。搜索失败或零结果时降级为推断待确认，不自动写入。
- **更完整的系统写回授权与可撤销（1.5.0）**：Android 11+ 对由 MediaStore 管理且非本应用创建的音频，写入前通过系统 `createWriteRequest` 请求用户同意；拒绝后不改标签、提案或备份。确认写入与撤销路径已在模拟器实测。
- **低置信识别也会展示（1.6.1，仅私有完整版）**：下载后的识别结果未达到自动写回门槛时，下载完成提示会显示候选歌名、歌手、专辑与置信百分比，并说明原下载标签未动；结果同时保存在本机 AI 标签管家待确认列表，由用户核对后决定。模型漏填或填错置信度按 0% 展示；自动写回仍需完整结果、置信度至少 85%、有依据且无需人工复核。公开版不包含该入口或相关提示词，不新增权限。
- **完整版下载后 AI 识别（1.6.1 引入，仅私有完整版）**：未保存 AI 配置时，下载保持原路径与临时标签，不发送识别请求；已配置时，用户在完整版主动下载 B 站音频并完成入库后，自动向所配端点发送视频标题、UP 主、分 P、简介（最多 4,000 字）及下载临时标签，用于识别正式歌名、歌手与专辑。仅完整、高置信且有依据且无需人工复核的结果自动替换下载临时标签；低置信、缺歌手或与真实网页候选冲突时保留原标签并转待确认。推断结果明确标为“未进行网页核验”。公开版没有下载器，因此不会发生这一自动请求；报告、模板和普通扫描标签的逻辑与完整版保持一致。

## 版本、权限与安装

- 显示名 **心乐 / XINLE**；公开版 `applicationId com.yinliu.music.public`，`versionName 1.7.0-public`（基础 `1.7.0`），`versionCode 13`，`minSdk 26`，`targetSdk 35`。包名与工程代号为兼容既有安装及历史数据保留。
- 1.7.0 公开签名包与校验值通过 [Releases](https://github.com/linchengvon/yinliu-music/releases) 发布；实际字节数、SHA-256、签名／对齐校验与验收范围以 [`docs/QA_REPORT.md`](docs/QA_REPORT.md) 对应 1.7.0 记录为准。不要下载未知来源或重签包。

公开版 1.7.0 最终合并清单仍恰为 8 项：7 项平台权限与 AndroidX 自动生成的签名级内部权限。

| 权限 | 用途 |
| --- | --- |
| `android.permission.INTERNET` | 仅连接你配置并主动使用的 AI 端点，以及开启标签联网搜索时的 Apple iTunes 公开音乐目录（无可用结果时回退百度／必应）；不用于遥测、广告或云同步。 |
| `android.permission.ACCESS_NETWORK_STATE` | 随可选 AI 网络能力声明；不用于行为分析。 |
| `android.permission.READ_MEDIA_AUDIO`（Android 13+） | 读取已授权本地音频元数据用于扫描与播放。 |
| `android.permission.READ_EXTERNAL_STORAGE`（Android 12 及以下，`maxSdkVersion=32`） | 旧版系统读取已授权本地音频。 |
| `android.permission.POST_NOTIFICATIONS`（Android 13+） | 本地播放通知。 |
| `android.permission.FOREGROUND_SERVICE` | 支持后台本地播放。 |
| `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 声明前台媒体播放服务类型。 |
| `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX 内部签名权限，仅限制其他应用访问动态接收器。 |

不含 `ACCESS_WIFI_STATE`、`WRITE_EXTERNAL_STORAGE`、`MANAGE_EXTERNAL_STORAGE`、`QUERY_ALL_PACKAGES`、位置、通讯录、相机或在线音频下载扩展权限。发布清单设置 `usesCleartextTraffic="false"` 与 `allowBackup="false"`；仅回环 HTTP 用于本地测试，正式端点须可信 HTTPS。清除 AI 配置移除密文与 Keystore 密钥信封但保留报告与自定义模板；清除应用数据或卸载删除私有数据库（包括报告）、模板与配置，不自动删除你的原始音频。

## 工程结构

```text
app/src/main/java/com/yinliu/music/
├── MainActivity.kt / YinLiuApp.kt / AppModule.kt   Hilt、Room 迁移与 Compose 入口
├── MainViewModel.kt                               UI、队列、统计、模板与报告状态
├── domain/
│   ├── QueueLogic.kt / ListeningStats.kt           纯 Kotlin 队列与日常统计
│   └── ListeningJournal.kt                        月年聚合、严格区间过滤、快照与安全 JSON
├── ai/
│   ├── AiConfig.kt / EncryptedAiConfigStore.kt     配置、校验与 Keystore 加密存储
│   ├── SummaryProtocol.kt / WoleSummaryClient.kt   OpenAI 兼容单次请求与受限响应解析
│   ├── SummaryPromptBuilder.kt                     旧版仅次数的简单总结（兼容）
│   ├── PromptTemplates.kt                          只读默认、本地自定义与渲染边界
│   └── MetadataEnrichment.kt / MetadataWebSearch.kt  标签协议、音乐目录及网页兜底证据
├── data/                  Models / Daos / MusicDatabase / Migrations / Repository 等
├── playback/              ExoPlayer 服务、会话与通知
├── ui/                    MusicApp、StatsScreen、AnalysisReportsScreen、PlayerScreen 等
extension-api/              中性的可选扩展契约，不含在线下载实现
app/schemas/                Room schema v1、v2、v3 供迁移审计
docs/PRIVACY.md             中文隐私说明
```

月年与报告数据保存在私有 Room；模板与 AI 配置在私有 SharedPreferences，仅后者加密。渲染以及报告阅读、复制、删除、分享文本不联网。公开版不编译或打包任何私有在线下载实现。

## 从源码构建

要求 JDK 17+、Android SDK Platform 35、Build-Tools 35.0.0。使用仓库 Gradle Wrapper（8.9），首次构建需联网下载 Gradle 与 Maven 依赖；这只是开发环境需求，不是 APK 运行时行为。

```bash
./gradlew :app:testPublicDebugUnitTest :app:lintPublicDebug :app:assemblePublicDebug :app:assemblePublicRelease --console=plain
```

Windows 用 `gradlew.bat`；缺少 `local.properties` 时配置 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`。Debug APK 输出在 `app/build/outputs/apk/public/debug/`。没有本地签名配置时 Release 任务仅产出未签名包；仓库不含私钥、口令或真实 API Key。签名发布与门禁见 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)。

### 自动验证

GitHub Actions 在推送 `main`、拉取请求与手动触发时运行 `testPublicDebugUnitTest`、`lintPublicDebug`、`assemblePublicDebug`、`assemblePublicRelease`，上传测试、Lint 与 APK 报告。工作流权限 `contents: read`，第三方 Action 固定提交 SHA，CI 没有发布私钥，也不调用真实 AI 端点。

## 验收、隐私与许可

- 自动化、本地回环 mock、模拟器实测范围与未覆盖边界见 [`docs/QA_REPORT.md`](docs/QA_REPORT.md)；本地 mock 不证明真实第三方模型质量。实体手机厂商导航／后台策略与极端区间性能未作泛化保证。
- 数据流见 [`docs/PRIVACY.md`](docs/PRIVACY.md)，漏洞报告与边界见 [`SECURITY.md`](SECURITY.md)，签名发布见 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)。
- 更新由维护者在审查后的干净提交发布；请勿在公开分支或历史恢复私有模块、真实密钥、签名材料或内部审计资料。
- 项目采用 [Apache License 2.0](LICENSE)。

心乐 XINLE 为本地优先音乐而设计：把音乐留在设备上，联网只在你明确发起时发生。
