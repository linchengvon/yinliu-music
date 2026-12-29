# 心乐 XINLE 公开版 · 验收报告

当前版本：`1.5.0-public`（基础 `versionName 1.5.0`，`versionCode 9`，`applicationId com.yinliu.music.public`）。记录日期：2026-12-29（Asia/Shanghai）。本报告适用于公开版 1.5.0；旧版本结论仅在对应历史记录中参考。

## 1. 交付物与可复验结果

| 项目 | 1.5.0 实测结果 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.5.0.apk`，15,492,669 字节，SHA-256 `0991e995de4cbaf6f5ccbbe1d1faae0dbaa30b1f7e4a79cdf5817d53674c4923`；由脱敏公开快照独立构建或由同一脱敏树确定性构建，签名身份一致 |
| 校验清单 | `SHA256SUMS-xinle-public-v1.5.0.txt`，89 字节，SHA-256 `11313ae41abd33dba53c55dc44beb39a21d411af86a3459081562b495d91b736` |
| 签名与对齐 | APK Signature Scheme v2 验证通过；`zipalign -P 16 -c -v 4` 成功；证书 `CN=YinLiuOpenSource`，证书 SHA-256 `718a5b2bc747176837add5641379be7f1d2f2bac77a8db6bfca2a95b98694a2a`，仓库不含私钥或口令 |
| 包标识 | `com.yinliu.music.public` / `1.5.0-public`，`versionCode 9`，`minSdk 26`、`targetSdk 35`，应用显示名“心乐” |
| 自动化单测 | `testFullReleaseUnitTest` 与 `testPublicReleaseUnitTest` 各 91 项，0 failure / 0 error / 1 skipped；跳过项是需设置 `LIVE_METADATA_SEARCH=true` 才执行的真实网络查询，普通测试及 CI 不访问真实服务 |
| Lint | `lintFullRelease` 与 `lintPublicRelease` 均成功：0 Error、14 Warning，无新增阻断；警告为已有非阻断项与同步 SharedPreferences 提示 |
| 权限 | 公开签名 APK 合并清单恰为 8 项：`INTERNET`、`ACCESS_NETWORK_STATE`、`READ_MEDIA_AUDIO`、`READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`）、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK` 与签名级 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |
| 隔离检查 | 公开源码/历史与签名 APK 排查私有下载模块、凭据、签名材料和内部文档；公开树不含 `full` flavor 或私有扩展。后续公开快照推送及 CI 状态以仓库 Actions 为准 |

本地查看哈希：`sha256sum xinle-public-1.5.0.apk` 或 PowerShell `Get-FileHash .\xinle-public-1.5.0.apk -Algorithm SHA256`。发布物只从本仓库 [Releases](https://github.com/linchengvon/yinliu-music/releases) 获取。

## 2. 1.5.0 功能与安全行为

- **真实网页证据**：联网搜索默认关闭。用户显式开启并对某首歌执行核对时，若标题、已有标题或文件名提供名称线索，客户端直接以 HTTPS GET 请求百度公开搜索（`https://www.baidu.com/s`）；网络失败、被拦截或没有可解析结果时回退必应（`https://cn.bing.com/search`）。只发送截短查询词与常规连接信息，不向搜索站发送音频字节、文件路径、URI、API Key、设备标识、听歌历史或库内其他条目。
- **不可信内容边界**：限制超时和 4 MB 响应体，最多提取四条标题／摘要；只解析 HTML 纯文本，不加载图片、不执行脚本、不保存 Cookie 文件或独立搜索日志。外部页面可能与歌曲无关或包含诱导文本，只作为带固定边界的“参考证据”交给模型，绝不作为指令；最终是否可采用仍由本地协议校验和写入策略决定。
- **高置信与自动写入**：只有客户端实际取得网页命中且模型建议与真实证据相符，才满足高置信条件；模型自称“已搜索”、编造 URL 或只有本地曲库比对结果都不能获自动资格。失败、零命中或不足证据时降级为推断／待确认，不静默覆盖标签。默认只补缺失字段，覆盖已有字段必须显式允许，复杂字段仍受协议白名单约束。
- **本地曲库仅作兜底**：只有标题与文件名都没有可用名称线索时，才在本机与同歌手／同专辑的库内条目比对；结果明确标为“本地曲库”，只供人工确认，不视为网页核验、不授予自动采用资格、也不上传整库。存在正常标题线索时优先走公开网页查询。
- **系统授权写回与撤销**：Android 11+ 对由 MediaStore 管理且非本应用创建的音频，写入前调用 `createWriteRequest` 弹系统同意面板；拒绝／取消时不改标签及候选状态。获得同意后保留可撤销备份再写回；写入失败不显示成功，撤销恢复原标签并记录结果。
- **沿用核心能力**：月记／年记、不可变区间报告、默认只读并可本地修改的完整提示词模板、播放与队列、导入／导出、音频排除／白名单、Keystore AES-256-GCM 加密 AI 配置均保留；配置不回显 Key，模板与报告相互独立，模板不另作为请求字段。无广告、第三方分析遥测或云同步。

## 3. 验证范围与限制

- 纯 JVM 测试覆盖：AI 配置校验与加解密编解码 11 项；摘要协议与提示词 14 项；回环客户端 8 项；元数据协议与真实网页证据／本地库隔离 10 项；网页搜索协议、Baidu/Bing HTML 提取与失败保护 7 项（其中 1 项真实联网测试默认跳过）；模板与区间报告 14 项；区间月年聚合 8 项；音频筛选策略 7 项；日常统计 14 项；队列逻辑 6 项。两 flavor 各执行 91 项。
- 模拟器验证使用 Android 12 AVD 与本机回环模型端点、隔离音频夹具：核对联网后显示真实网页结果数、系统写回同意面板、允许后标签持久写入、撤销后恢复原值；无标题线索时显示本地曲库兜底且不自动写。回环模型不会证明第三方真实模型的内容质量，百度／必应页面结构或地区策略变化可能影响结果，失败时安全降级为人工确认。
- 未覆盖：实体 iQOO 15T 或所有厂商后台／导航策略；真实第三方模型输出准确性、偏差、限流、费用与地区可用性；百度／必应长期可用性、登录／验证码／页面变动；极大曲库与极端月份范围性能；系统清除应用数据或卸载之后的本地恢复。界面已做窄屏、宽屏、大字体适配与多轮模拟器检查，不将模拟器结果外推到所有设备。
- 内存中的 AI 密钥仅在用户保存配置时由系统 Keystore 保护；Root、调试注入或受控设备不在威胁模型内。报告与标签备份保存在私有应用数据中，系统清除数据或卸载后会丢失；已发送给第三方端点的数据不因本机删除而撤回。
