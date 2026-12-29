# 心乐 XINLE 公开版 · 验收报告

当前版本：`1.4.3-public`（基础 `versionName 1.4.3`，`versionCode 8`，`applicationId com.yinliu.music.public`）。记录日期：2026-12-29（Asia/Shanghai）。本报告仅适用于 1.4.3；1.3.0 及更早记录是历史结果，可在仓库历史中查看。

## 1. 1.4.3 本地验收与交付

| 项目 | 1.4.3 实测结果 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.4.3.apk`，15,476,289 字节，SHA-256 `c7a728890bc040464ff2ac65b78be5618cd365615f5fc8b42fd76595130bf11d`；由脱敏公开快照独立构建 |
| 同源完整版签名 APK（不进入公开资产） | `xinle-full-1.4.3.apk`，15,771,969 字节，SHA-256 `b9354240613ab0fd7e1a3ed2b1fc97de68ad8246f23e58da422f4e8c4dfecb13` |
| 签名与对齐 | APK Signature Scheme v2 验证通过，`zipalign -P 16 -c -v 4` 成功；沿用 `CN=YinLiuOpenSource` 本地发布证书，密钥和口令不在仓库 |
| 包标识 | 公开 `com.yinliu.music.public` / `1.4.3-public`，完整 `com.yinliu.music` / `1.4.3-full`；均 `versionCode 8`、`minSdk 26`、`targetSdk 35`，应用标签“心乐” |
| 自动化单测 | Full 与 Public 各自 85 项，0 failure / 0 error / 1 skipped；跳过项为需显式启用的真实 iTunes 查询测试，普通测试不访问该外部服务 |
| Lint | `lintFullDebug` 与 `lintPublicDebug` 均成功：0 Error、14 Warning、3 Information；新增均为同步 SharedPreferences 提交提示，无阻断错误 |
| 公开快照隔离审计 | 导出快照与公开签名 APK 的权限、文本、DEX、资源表扫描通过，公开树无私有下载实现、密钥或私有版本历史 |
| 正式公开包安装 | Android 12 x86_64 模拟器上从 `1.4.2-public`（versionCode 7）执行 `adb install -r` 升级至 `1.4.3-public`（versionCode 8）成功；冷启动 `Status: ok`，首页显示“心乐”与本地曲库，无立即崩溃 |

本报告不将本地模拟器、回环假端点或 JVM 测试表述为实体真机、真实第三方 AI 模型质量或外部搜索稳定性验收。

## 2. 1.4.3 功能与安全边界

- **音频识别与屏蔽**：设置可切换“排除屏蔽”或“文件夹白名单”，按文件夹或指定单曲过滤扫描、曲库展示与入库。规则仅保存在本机私有偏好，不删除或修改原音频，不清历史、歌单、报告。文件夹键包含发现来源，避免不同来源同名目录误合并。
- **AI 标签管家**：只在你主动选择歌曲、扫描补全或允许的下载后处理时运行。配置仍由 Android Keystore AES-256-GCM 加密，界面不回显 Key。建议必须通过标题／歌手／专辑字段数量、长度与危险内容协议校验；默认只补缺失字段，只有显式允许覆盖才写已有值；选用低置信结果只进入待确认状态。写回前保存可撤销备份，失败不标记成功。
- **真实搜索证据**：未开启联网搜索时不调用搜索服务，只发送有限标签线索让模型推断且标为低置信。开启后客户端直接查询 `https://itunes.apple.com/search`，仅发送歌名／歌手等查询词，不发送音频、文件、Key 或设备信息；只有客户端确实取得结果且模型建议字段有一致命中时，才允许按用户设置自动采用。模型自称搜索过或自行编造链接不构成证据；无命中、超时、服务失败或畸形响应按推断／低置信处理，不自动写入。
- **权限**：公开签名包合并清单恰为 8 项：`INTERNET`、`ACCESS_NETWORK_STATE`、`READ_MEDIA_AUDIO`、`READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`）、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`，以及 AndroidX 自动生成的 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。网络两项仅用于用户主动的 AI 报告／标签核对及开启后的 iTunes 核验，无广告、遥测、云同步或后台自动报告。公开包不含在线音频下载扩展的代码、依赖或权限。
- **已有本地能力**：保留本地播放队列、听歌统计、月记／年记、只读默认模板与本地可编辑自定义模板、区间 AI 报告、报告二次确认单删与本地文本复制分享。报告仅在成功落库后出现；无配置、无数据或请求失败不保存空报告，旧报告和模板不变。AI 配置、自定义模板、音频筛选规则、标签候选和报告均在应用私有目录；卸载或系统清除应用数据会一并清除。

## 3. 验证范围与限制

- 纯 JVM 测试覆盖：月年聚合、闰年与严格区间隔离、JSON 定界与模板渲染（14）；AI 配置规则与加密编解码（11）；旧提示词／协议／本机回环（22）；Meta 协议验证、无客户端证据不自动采用、搜索结果匹配（7）、搜索结果解析与失败保护（3，另1项真实联网 opt-in 跳过）；音频筛选策略（7）；日常统计与队列逻辑（20）。
- 本机验证包括两层构建、测试、Lint、签名、对齐、清单、哈希、公开快照构建和模拟器升级冷启动；私有仓与公开仓的 GitHub Actions、标签、Release 和合并后隔离审计状态由维护者的私有发布记录留档。
- 未覆盖：实体 iQOO 15T 及各厂商极端字体／后台策略；真实第三方模型回答质量、偏差、限流、费用和地区可用性；iTunes Search API 的实时可用性、排序、地区库差异与未来字段变化；带真实用户大型曲库的长期性能和极端月份范围耗时。界面已做窄屏／大字体／宽屏的自适应处理并保留测试记录，但不将模拟器结论外推到所有设备。
