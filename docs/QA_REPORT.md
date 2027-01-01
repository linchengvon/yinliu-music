# 心乐 XINLE 公开版 · 验收报告

## 1.8.3 验收（2027-01-01）

当前公开版本为 `1.8.3-public`（`versionName 1.8.3-public`、`versionCode 17`，`applicationId com.yinliu.music.public`）。本版仅同步版本号、元数据请求 User-Agent 和相关公开文档；保留 1.8.0 公开功能、1.8.2 本地媒体读取兼容、权限与数据流，不新增用户功能、依赖、权限、联网端点、后台任务或数据收集。

| 项目 | 1.8.3 实测 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.8.3.apk`，**15,509,053 字节**，SHA-256 `560e8da841bc8c47721ae01730819113be42c58ce4e82cc76048698ee3960b59` |
| 校验清单 | `SHA256SUMS-xinle-public-v1.8.3.txt`，89 字节，SHA-256 `10513cb3f3176ae16fa1038d6519f02019f51c78771721be9b7c69ae86c7d437` |
| 应用标识 | `com.yinliu.music.public` / `1.8.3-public`，`versionCode 17`，`minSdk 26`，`targetSdk 35`，显示名“心乐” |
| 权限 | 合并及签名 APK 均恰为 8 项，无广泛存储写入权限 |
| 签名与对齐 | APK Signature Scheme v2 通过；同一发布证书；`zipalign -P 16 -c -v 4` 通过 |

- **自动化**：独立公开源码的 PublicRelease 单测 13 suites / 105 项（104 通过、1 项联网门禁跳过、0 失败）；`lintPublicRelease` 0 Error；`assemblePublicRelease` 成功。源码隔离审计确认不含完整版模块、私有下载协议、凭据或发布签名材料；公开构建、CI 和制品摘要以发布回读补充记录。
- **验证边界**：最终公开包验证了包身份、合并权限、签名、对齐、字节数和哈希；本版无公开界面改动，未重复声称新的多设备 UI 验证。原始公开清单、历史审计与旧版证据均由 GitHub Actions 独立复验。

## 1.8.2 历史验收（2026-12-30）

当前公开版本为 `1.8.2-public`（`versionName 1.8.2-public`、`versionCode 16`，`applicationId com.yinliu.music.public`）。本版加入共享的本地媒体读取兼容：部分 `.mp3` 实际为 ID3v2 标签后接 MP4/M4A 容器，播放读取时识别标签并平移读取区间，磁盘文件保持原样；同时同步版本号与联网元数据请求用户代理。保留 1.8.0 的公开功能、权限及数据流，公开版不包含在线音频下载、Cookie、目录选择或私有下载后元数据流程。

| 项目 | 1.8.2 实测 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.8.2.apk`，**15,509,053 字节**，SHA-256 `3ceb4711970999e3efe08599fa8b81369c70f7b41ce428895824b9a332ef68ee` |
| 校验清单 | `SHA256SUMS-xinle-public-v1.8.2.txt`，89 字节，SHA-256 `959a117e499f7f9100f3d2257bc72a5ec7c1622b31ff4976b3c6eac2af16b49d` |
| 应用标识 | `com.yinliu.music.public` / `1.8.2-public`，`versionCode 16`，`minSdk 26`，`targetSdk 35`，应用显示名“心乐” |
| 签名与对齐 | APK Signature Scheme v2 验证通过，`zipalign -P 16 -c -v 4` 成功；沿用同一发布证书，仓库不含私钥或口令 |
| 自动化 | `testPublicReleaseUnitTest` **104 项**：103 通过、1 项需 `LIVE_METADATA_SEARCH=true` 的真实联网门禁 skipped、0 failure、0 error；`lintPublicRelease` 成功，0 Error、14 Warning、3 Information；公开 Debug 测试与构建通过 |
| 权限与隔离 | 合并清单及签名包恰为 8 项权限：`INTERNET`、`ACCESS_NETWORK_STATE`、`READ_MEDIA_AUDIO`、`READ_EXTERNAL_STORAGE`（仅 `maxSdkVersion=32`）、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK` 与签名级 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`；无广泛存储写入权限。公开仓库从私有完整开发源脱敏导出并独立构建，最终包的清单、资源表和 DEX 隔离门禁见下述发布回读 |

- **播放兼容**：`Id3Mp4CompatibilityTest` 11 项测试覆盖最多 4 个 ID3v2 标签、v2.4 footer、后续 `ftyp` 识别、截断/伪头回退及区间起点平移（已知/未知长度的保持，包括请求长度小于标签偏移）。只在读取时工作，不改写、不复制、不联网、不新增存储或媒体权限；普通 MP3、普通 MP4 保持原读取路径。未以人工耳听或实体设备蓝牙／投屏输出复核所有音频。
- **版本同步**：`versionCode 16` / `1.8.2`，联网元数据请求 UA 为 `XinleMusic/1.8.2 (Android web metadata lookup)`；没有新增依赖、权限、端点、后台任务或数据收集。
- **设备与独立性**：公开签名包在 Android 12 AVD 安装成功，`aapt2`／`dumpsys` 回读包名、版本名和版本码一致，主 Activity 启动且首页正常、日志无崩溃；公开源码在独立克隆中使用公开 CI 同款单测、Lint、Debug 与未签名 Release 任务验证。未执行真实第三方 AI 请求；真实联网元数据回归仍由显式测试门禁控制，不计入上述通过数。播放兼容的 JVM 回归与该公开包基础启动分开记录，不将私有下载功能的实机验收写作公开包播放验收。
- **保留基线边界**：本地删除、首条网页查找、无置信度整理、人工优先、权限与隐私规则沿用 1.8.0，详见下方历史验收。下载状态复位、路径提示、SAF 起始目录与最近文件定位属于私有开发源中的完整版功能，不进入本公开仓库。
- **发布回读**：正式公开构建、签名、Release 与远端资产的核对由维护者发布后记录；本仓库的源码、版本号与制品以上述本地实测为准，不将完整版测试数当作公开版结果。

## 1.8.1 历史验收（2026-12-30 · 已归档）

当时公开版本为 `1.8.1-public`（`versionName 1.8.1-public`、`versionCode 15`，`applicationId com.yinliu.music.public`）。该历史版本同步版本与元数据请求用户代理，以下仅作追溯；当前发行物以本页顶部 1.8.2 为准。

| 项目 | 1.8.1 当时实测 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.8.1.apk`，**15,509,053 字节**，SHA-256 `8dd0c420dc9a144c59cfbe4d0d4dab474a1b8acba6d82f68eb3378140fe64a94` |
| 校验清单 | `SHA256SUMS-xinle-public-v1.8.1.txt`，89 字节，SHA-256 `231ecd0f46134e584ef9cf0fd2b08e8f0aeef98f362b5c0bf60f7ad978f0a5d8` |
| 应用标识 | `com.yinliu.music.public` / `1.8.1-public`，`versionCode 15`，`minSdk 26`，`targetSdk 35`，应用显示名“心乐” |
| 签名与对齐 | APK Signature Scheme v2 验证通过，`zipalign -P 16 -c -v 4` 成功；证书与 1.7.0、1.8.0 相同，仓库不含私钥或口令 |
| 自动化 | `testPublicReleaseUnitTest` **94 项**：93 通过、1 项需 `LIVE_METADATA_SEARCH=true` 的真实联网门禁 skipped、0 failure、0 error；`lintPublicRelease` 成功，0 Error、14 Warning、3 Information |
| 权限与隔离 | 合并清单及签名包恰为 8 项权限；无广泛存储写入权限；1.8.1 历史制品已由当前版本取代 |

## 1.8.0 历史验收（2026-12-30 · 已归档）

当时版本为 `1.8.0-public`（`versionName 1.8.0-public`、`versionCode 14`，`applicationId com.yinliu.music.public`）。该版保留离线优先的本地曲库和 AI 报告，并新增本地音乐管理删除、首页 AI 入口、全局顶部自动淡出错误提示，以及只取首条网页结果的标签整理。以下为当时版本的已归档验收，当前发行物以本页顶部 1.8.2 为准。

| 项目 | 1.8.0 当时实测 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.8.0.apk`，**15,509,057 字节**，SHA-256 `8d696243733553c1b338fc6160c7911db38d10a46318f8fbf60350fc0ab0ecab` |
| 校验清单 | `SHA256SUMS-xinle-public-v1.8.0.txt`，89 字节，SHA-256 `6854814cf0f7b8a8494fddce867a00644e47d0a81ec5848c5793b3f6d484fd1f` |
| 应用标识 | `com.yinliu.music.public` / `1.8.0-public`，`versionCode 14`，`minSdk 26`，`targetSdk 35`，应用显示名“心乐” |
| 签名与对齐 | APK Signature Scheme v2 验证通过，`zipalign -P 16 -c -v 4` 成功；证书与 1.7.0 相同，仓库不含私钥或口令 |
| 自动化 | 94 项公开 Release 单测：93 通过、1 项真实联网门禁 skipped、0 failure、0 error；Lint 0 Error、14 Warning、3 Information |
| 权限与隔离 | 合并清单和最终签名包恰为 8 项权限；最终公开签名 APK 的清单、资源表和 DEX 隔离检查通过；完整版下载扩展、Cookie 与私有文档未进入公开树或公开 APK |

- **本地音乐删除**：进入管理后多选并确认，可全选当前列表；共享媒体走系统确认，SAF 与应用专属文件在可访问边界逐项处理；成功后同步清理曲库、歌单与队列并保留历史，失败如实报告。
- **首条网页查找与人工优先**：移除公开音乐目录、多候选和置信度；百度失败或无自然结果时才回退必应，只采用首次成功的第一条自然结果；模型自评字段忽略，已有／人工标签优先，默认只补缺失字段，缺关键线索转人工确认。
- **界面与边界**：AI 入口在首页，错误为顶部自动淡出的非阻塞浮层；公开版不含下载、Cookie 与下载后识别。界面与错误浮层在完整版 Android 12 AVD 冒烟，本地删除由协议、构建和源码路径复核，未对所有文件提供者或厂商做端到端实测。

## 1.7.0 历史验收（2026-12-29 · 已归档）

当时公开版本为 `1.7.0-public`（`versionName 1.7.0`、`versionCode 13`，`applicationId com.yinliu.music.public`）。这是版本／文档同步与共享隐私说明更新；公开版没有增加下载、保存 B 站 Cookie、歌手判断或下载后自动识别入口。

| 项目 | 1.7.0 实测 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.7.0.apk`，**15,492,669 字节**，SHA-256 `a6b27117adec5a714dd7e96daf15f3585892fb69cc0d84b0b5127776ae2fcb11` |
| 校验清单 | `SHA256SUMS-xinle-public-v1.7.0.txt`，89 字节，SHA-256 `e5a7e8cc033ca5b169627cf89eee3a8da856b125fb1767f197e13f1d23368b8a` |
| 签名与对齐 | APK Signature Scheme v2 验证通过；`zipalign -P 16 -c -v 4` 成功；与 1.6.2 相同的发布证书，仓库不含私钥或口令 |
| 应用标识 | `com.yinliu.music.public` / `1.7.0-public`，`versionCode 13`，应用显示名为心乐 |
| 自动化 | `testPublicReleaseUnitTest` **96 项**：94 通过、0 failure、0 error、2 项需真实联网开关跳过；`lintPublicRelease`、`assemblePublicRelease` 构建成功 |
| 权限与隔离 | 公开签名 APK 合并清单仍恰为 8 项；没有新增权限、网络端点或数据上传路径，下载、Cookie 保存与只读歌手判断的私有实现不进入公开源码或 APK |

- **同步范围**：版本号、公开文档、共享隐私说明和 CI 标签。公开版继续保留本地曲库、播放、歌单、统计、提示词、音频筛选与经审核的元数据能力；本版未把私有完整版的下载或歌手判断功能移植到公开版。
- **验证边界**：公开版测试数不是完整版测试数；完整版 112 项及其私有功能的实机结果仅记在私有验收报告。1.7.0 的公开 APK 重新完成签名、对齐、权限与清单审计；不将 1.6.2 的构建哈希或私有功能截图当作本次公开包证据。
- **发布记录**：最终主分支 CI 与 GitHub Release 资产回读结果在发布完成后写入私有双仓发布文档；公开发布只上传签名 APK 与校验清单，不上传私有 APK、日志或签名材料。

## 1.6.2 历史验收（2026-12-29 · 已归档）

本节为 `1.6.2-public`（基础 `versionName 1.6.2`，`versionCode 12`，`applicationId com.yinliu.music.public`）的当时历史记录：公开版共享的元数据检索修复与最终公开包验收；以下旧版内容仅作历史保留，当前发行物以本页顶部 1.8.2 为准。

| 项目 | 1.6.2 实测结果 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.6.2.apk`，**15,492,669 字节**，SHA-256 `e1a83f44b4cf2d1217d1451e9675851ca72b878532a80708f94236c68ecd89c8` |
| 校验清单 | `SHA256SUMS-xinle-public-v1.6.2.txt`，89 字节，SHA-256 `e52cf373619b061a8572d7f18a2fef5448fe20f639325e9aab1e39d60e64df58` |
| 签名与对齐 | APK Signature Scheme v2 验证通过；`zipalign -P 16 -c -v 4` 成功；与完整版沿用发布身份，仓库不含私钥或口令 |
| 包标识 | `com.yinliu.music.public` / `1.6.2-public`，`versionCode 12`，应用显示名“心乐” |
| 自动化单测 | `testPublicReleaseUnitTest` **96 项**：94 通过、0 failure、0 error、2 项需显式开启的真实搜索测试按策略跳过；另在完整源以 `LIVE_METADATA_SEARCH=true` 实测真实目录回归通过 |
| Lint | `lintPublicRelease` 成功：0 Error、14 Warning、3 Information，无新增阻断 |
| 权限与隔离 | 公开签名 APK 合并清单恰为 8 项权限，与 1.6.1 一致；不新增权限，不包含私有下载入口、实现或提示词 |

- **修复内容**：标签管家开启“联网搜索”后，优先查询 Apple iTunes 公开音乐目录（JP／US）的真实曲名、歌手、专辑，至多 3 条经清洗的去噪查询、每目录最多 5 条、合并最多 8 条；整轮目录查询无可用命中时才回退百度／必应网页摘要。编号分 P 标题、尾部技术占位与泛化词会被清理；上传者或推断字段不冒充歌手。模型建议须匹配客户端实际取得的记录或网页证据，不能凭自称搜索获得自动写入依据。公开版仍不包含下载、下载后自动识别及任何私有提示词。
- **验证与边界**：真实目录回归用下载分 P `2-10.愛の残滓_new_file(2)_x264` 的派生线索取得 `愛の残滓`、`藍月なくる` 及非空专辑的 iTunes 命中；该证据来自公开源共享客户端，完整版与公开版共用。本轮未对真实第三方 AI 端点做端到端生成／写回验收，也未新增界面录屏；外部目录与搜索服务的可用性、覆盖和第三方模型质量不由本应用保证。
- 最终签名公开包在 Android 12 AVD 覆盖安装并启动成功，包管理器回读 `versionName=1.6.2-public` / `versionCode=12`，进程存活且无对应崩溃日志。
- 其他验证范围与限制继续适用于本版；旧版“仅百度／必应”及旧哈希、旧版本号是当时历史，不代表当前 1.6.2。

---

## 历史基线：1.6.1 验收

> 以下为 1.6.1 当时原始验收记录，仅用于追溯。其中 iTunes 目录、置信度阈值、多候选核验及旧测试数量均已被 1.8.0 取代；当前行为以本页顶部 1.8.2 与仓库根目录现行文档为准。

当时版本：`1.6.1-public`（基础 `versionName 1.6.1`，`versionCode 11`，`applicationId com.yinliu.music.public`）。记录日期：2026-12-29（Asia/Shanghai）。本报告适用于公开版 1.6.1；旧版本结论仅在对应历史记录中参考。

## 1. 交付物与可复验结果

| 项目 | 1.6.1 实测结果 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.6.1.apk`，15,492,669 字节，SHA-256 `321c898946b4ce32c8d0b48b3ddd79521436a29bd69e95a79d12f9094bf7c165`；与完整版共用发布身份，核心逻辑一致 |
| 校验清单 | `SHA256SUMS-xinle-public-v1.6.1.txt`，89 字节；发布时以实际清单逐字节核对 |
| 签名与对齐 | APK Signature Scheme v2 验证通过；`zipalign -P 16 -c -v 4` 成功；证书 `CN=YinLiuOpenSource`，证书 SHA-256 `718a5b2bc747176837add5641379be7f1d2f2bac77a8db6bfca2a95b98694a2a`，仓库不含私钥或口令 |
| 包标识 | `com.yinliu.music.public` / `1.6.1-public`，`versionCode 11`，`minSdk 26`、`targetSdk 35`，应用显示名“心乐” |
| 自动化单测 | 公开发行测试 `testPublicReleaseUnitTest` 91 项，0 failure / 0 error，1 项需显式开启的真实联网查询按策略跳过；公开版不编译私有下载扩展及其测试。私有完整源另执行完整发行 99 项及下载扩展 12 项，均无失败 |
| Lint | `lintPublicRelease` 与完整源对应任务成功：0 Error；已有警告为非阻断项（含同步 SharedPreferences 提示） |
| 权限 | 公开签名 APK 合并清单恰为 8 项：`INTERNET`、`ACCESS_NETWORK_STATE`、`READ_MEDIA_AUDIO`、`READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`）、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK` 与签名级 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |
| 隔离检查 | 公开源码、全部可达历史与签名 APK 检查私有下载模块、凭据、签名材料和内部文档；公开树不含 `full` flavor 或私有扩展。最终提交与 Actions 状态以公开仓库记录为准 |

本地查看哈希：`sha256sum xinle-public-1.6.1.apk` 或 PowerShell `Get-FileHash .\xinle-public-1.6.1.apk -Algorithm SHA256`。发布物只从本仓库 [Releases](https://github.com/linchengvon/yinliu-music/releases) 获取。

## 2. 1.6.1 功能与安全行为

- **公开版与完整版边界**：公开版继续提供本地曲库、播放、歌单与重复队列、历史、月年统计、区间 AI 分析与持久报告、只读默认并可本地编辑的提示词模板、音频排除／白名单、AI 标签核对、真实网页证据与系统授权写回。在线音频下载及下载后的自动元数据识别只属于私有完整版，不编译、不打包进公开版。
- **1.6.1 完整版增量（公开版不包含）**：未保存 AI 配置时完成下载保持原临时标签且不发送识别请求；已保存时自动用标题、UP 主、分 P、简介（最多 4,000 字）识别歌名、歌手、专辑。达到完整、置信度 ≥ 85%、有依据且无需人工复核的候选才自动替换临时标签；低于门槛、字段不全、推断未核验、建议人工复核或模型未给有效置信度（按 0%）时，下载完成提示展示候选字段与置信度并把候选留在本机待确认列表，由用户自行判断。自动门槛未降低。公开版没有该入口、提示词或网络调用链。
- **真实网页证据**：联网搜索默认关闭。用户显式开启并对某首歌执行核对时，若标题、已有标题或文件名提供名称线索，客户端直接以 HTTPS GET 请求百度公开搜索（`https://www.baidu.com/s`）；失败、被拦截或没有可解析结果时回退必应（`https://cn.bing.com/search`）。只发送截短查询词及常规连接信息，不向搜索站发送音频字节、文件路径、URI、API Key、设备标识、听歌历史或库内其他条目。
- **不可信内容边界**：限制超时与 4 MB 响应体，最多提取四条标题／摘要；只解析 HTML 纯文本，不加载图片、不执行脚本、不保存 Cookie 文件或独立搜索日志。外部页面只作为带固定边界的参考证据，不能成为指令；最终是否采用仍由本地协议校验和写入策略决定。
- **高置信与写入撤销**：普通扫描只有客户端实际取得网页命中且模型建议与真实证据相符才满足高置信；模型自称搜索、编造来源或只有本地曲库比对结果不能获得自动资格。默认只补缺失字段，覆盖已有字段必须显式允许。Android 11+ 对由 MediaStore 管理且非本应用创建的音频，写入前调用系统 `createWriteRequest`；拒绝时不改标签及候选状态，写入前留可撤销备份，失败不显示成功。
- **隐私与本地持久性**：AI 配置使用 Android Keystore 内 AES-256-GCM 加密；保存后不回显 Key，模板与报告独立，默认模板只读并经明确操作才可本地修改。月／年记录与区间报告存私有 Room；只有成功结果才落库，重复生成新增而不覆盖，删除需二次确认且只删所选报告。无广告、第三方分析遥测或云同步。

## 3. 验证范围与限制

- 公开发行测试覆盖配置校验与加密编解码、摘要协议与提示词、回环客户端、普通元数据协议与本地库隔离、网页搜索协议及失败保护、模板与区间报告、月年聚合、音频筛选、日常统计和队列逻辑；公开版不执行下载扩展测试。
- 模拟器与本地回环验证覆盖公开版联网标签核对、真实网页结果、系统写回同意／拒绝、撤销恢复、无标题时本地库兜底；回环与既有下载路径验证只用于确认协议和失败保护，不代表第三方模型识别准确率。下载来源 1.6.1 低置信提示的最终实包端到端未在本轮完成，结论以私有源 JVM 测试与既有待确认持久化回归为依据；不把未完成项写成已实测。
- 未覆盖：实体 iQOO 15T 或所有厂商后台／导航策略；真实第三方模型质量、限流、费用与地区可用性；百度／必应长期可用性、登录／验证码／页面变化；极端大曲库或月份范围性能；系统清除应用数据或卸载后的恢复。已保存配置的推理 Key 在运行时仅由系统 Keystore 保护。
- 已发送给第三方端点的数据不因本机删除而撤回；报告与标签备份在系统清除数据或卸载后删除，原始音频不自动删除。完整数据流与权限说明见 [`docs/PRIVACY.md`](docs/PRIVACY.md) 与 [`SECURITY.md`](../SECURITY.md)。
