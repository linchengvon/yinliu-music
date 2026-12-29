# 安全策略 · 心乐 XINLE 公开版

## 支持范围与报告方式

本仓库维护 **心乐 XINLE 公开版** `1.4.3`（`versionName 1.4.3-public`，`versionCode 8`，`applicationId com.yinliu.music.public`）。旧版本仅在核对相应历史报告时参考。请通过本仓库 **Security → Report a vulnerability** 私密报告，附受影响版本、Android 版本、简要复现、最小样本与脱敏日志。不要公开粘贴 API Key、签名材料、token、Cookie、真实媒体库路径或个人数据。若 Key 可能泄露，先在对应 AI 服务吊销并轮换，再清除本机配置。

本应用本地优先，无账号、云同步、广告、远程封面或第三方遥测。它有可选的 OpenAI 兼容 AI 报告与 AI 标签核对能力，因而非零网络权限包；模型请求只连接用户自选端点，标签核对开启“联网搜索”时由客户端查询 Apple iTunes Search API。不含第三方在线音频下载实现。

## 权限与触发边界

- 合并清单恰为 8 项：`INTERNET`、`ACCESS_NETWORK_STATE`、`READ_MEDIA_AUDIO`、`READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`）、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK` 与 AndroidX 内部签名级 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。不含 `ACCESS_WIFI_STATE`、广泛存储写入、`QUERY_ALL_PACKAGES`、位置、通讯录或相机；实际发布以最终 APK 合并清单和权限表为准。
- 不内置端点、Key、Model 或第三方服务。启动、播放、统计、查看或编辑模板、读取配置不发 AI 请求；只有用户主动选择区间并确认生成才向 `<Base URL>/chat/completions` 发一次非流式 POST，无后台生成、自动重试或重定向。无数据、无配置或失败不发空报告。
- 请求携带 Bearer Key、Model、渲染后的 system（默认或用户本地自定义模板及固定数据边界）、user 中选定区间的聚合 JSON 与可选用户额外字段。聚合包含播放次数、曲目名、歌手名、歌单名、月年分布、重复与时段等音乐偏好，用于生成报告；不包含音频、URI／路径、逐条历史或区间外记录。自定义模板或额外 JSON 若被用户写入其他信息，会随请求发出。
- 端点由用户选择，运营方可收到 Key 与上述内容并按其政策留存；开发者不代理、不控制也不代删。请只用可信 HTTPS 服务，不复用高权限 Key。正式清单 `usesCleartextTraffic="false"`、`allowBackup="false"`；只有回环 HTTP 供测试，URL 校验拒绝 userinfo／query／fragment／点段，传输走系统 TLS 且不跟随重定向。
- **AI 标签核对**：只由用户主动核对或明确开启的下载后自动识别触发；默认只补缺失字段，覆盖已有字段需显式允许，低置信或没有真实搜索证据时仅待确认。标签建议、备份与撤销记录存私有 Room 数据库；写入音频前建立本地备份，失败不谎报成功。未开启“联网搜索”不访问搜索服务。
- **可选 iTunes 搜索**：开启后，客户端以歌名／歌手／文件名构造查询，直接 HTTPS GET `https://itunes.apple.com/search`（`media=music&entity=song&limit=3`）。仅发送查询词及常规连接信息，不发送音频、文件 URI、Key、历史或库内其他条目。禁重定向、限时与限长；结果视为不可信外部文本，只做候选证据，不经开发者服务器。搜索失败或零结果按推断降级，模型自称搜索不构成高置信依据。
- **音频筛选**：设置中的排除屏蔽／文件夹白名单仅过滤可见与入库范围，规则保存在应用私有 SharedPreferences；不移动、删除或改写音频文件，不清历史、歌单、报告或标签备份。

## 本地数据与模板

- **加密配置**：AI Base URL、Key、Model、可选额外 JSON 存于私有 SharedPreferences `yinliu_ai_config_encrypted`，用 Android Keystore 别名 `yinliu_ai_config_key_v1` 的 AES-256-GCM 密钥加密，磁盘只存版本、随机 IV、密文，无明文回退。Key 输入遮挡、保存后不回显；错误截断脱敏，日志不含 Key／正文。清除配置删密文并尽力删密钥别名，不影响报告、模板或历史。Root、调试注入或受控设备不在保护范围。
- **持久报告**：只有成功正文通过校验并写入私有 Room `analysis_reports` 才展示保存完成；保存区间、快照 JSON、摘要、正文、时间、模型名、模板版本。重启、更新、打开／复制、筛选、重生成、清历史、清 AI 配置不自动删或覆盖旧报告。只有用户二次确认删除单份才按 ID 删除该条，不动其他条目与原始统计；清空历史只清原始记录和月／年日常统计，不改报告快照。系统清除应用数据或卸载会删除数据库，不自动删原始音频；端点已收到的请求不因本机删除撤回。
- **提示词本地保存**：默认模板只读；需明确点击编辑才可修改，保存到私有 SharedPreferences，取消不写，恢复默认需确认。模板不是秘密也不参与系统备份／云同步，不另作为请求字段。占位符缺失时仍强制附加区间与聚合，渲染防闭合标记；模型输出只当纯文本展示，不执行脚本或自动访问链接。
- **本地文本操作**：详情复制与系统分享纯文本由用户主动操作，若选用第三方接收方则其隐私政策适用；阅读、模板管理和删除本身不联网。

## 供应链、依赖与发布门禁

- 依赖来自 Google Maven／Maven Central，第三方 CI Action 固定提交 SHA，工作流权限 `contents: read`，不持发布私钥、不调用真实 AI 服务。公开源码以干净线性历史发布，由私有开发源脱敏导出、审计并独立重建；公开历史不得含私有扩展、真实密钥、签名材料或内部审计证据。
- 发布物只从本仓库 Releases 获取。每个版本需经私有单测、Lint、双版构建、签名与对齐验证、公开清单／历史隔离审计；具体已完成证据及剩余风险见 [`docs/QA_REPORT.md`](docs/QA_REPORT.md) 与 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)。历史版本结论不自动覆盖 1.4.3。

## 已知风险与未覆盖范围

第三方模型输出可能不准确、误配同名歌曲或不遵循模板，不能作为事实记录或专业建议；端点留存与可用性不受本应用控制。用户模板／额外 JSON 可改变输出或携带敏感内容，需自行审查。iTunes 搜索结果由 Apple 提供，可用性与匹配质量可能变化；查询词可能包含曲名／歌手／文件名。同设备保存的旧报告与标签备份会在系统应用数据被清除后消失；应用不提供密码锁或隐藏相册保护。模拟器与本地 mock 验证不等同于实际手机厂商软件、真实端点、极端 600 个月区间或设备失窃测试。完整数据流见 [`docs/PRIVACY.md`](docs/PRIVACY.md)。
