# 安全策略 · 心乐 XINLE 公开版

## 支持范围

本仓库只维护和发布**心乐 XINLE 公开版**（`applicationId com.yinliu.music.public`，版本名带 `-public` 后缀）。当前安全支持版本为 `1.3.0`（`versionName 1.3.0-public`，`versionCode 4`）；旧版本仅在复核历史报告时参考。

公开版是本地优先音乐播放器。1.3.0 起它包含**可选的 OpenAI 兼容 AI 听歌总结**：应用不再是无网络权限的纯离线应用，但只在用户主动点击生成总结时向用户自己填写的 HTTPS 端点发出一次请求。它不提供账号、云同步、远程封面、广告或第三方遥测，也不包含第三方在线音频下载/解析扩展。

## 公开版安全边界

- **权限：共 8 项，仅主动 AI 总结使用网络**：合并清单保留 `INTERNET` 与 `ACCESS_NETWORK_STATE` 服务可选 AI 总结，`app/src/public/AndroidManifest.xml` 仍移除 `ACCESS_WIFI_STATE`。最终 APK 恰好包含 7 项平台权限（上述两项网络权限，以及 `READ_MEDIA_AUDIO`、旧版 `READ_EXTERNAL_STORAGE`、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`）与 AndroidX 自动生成的签名级 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。不声明 `WRITE_EXTERNAL_STORAGE`、`MANAGE_EXTERNAL_STORAGE`、`QUERY_ALL_PACKAGES` 等权限；发布验收从签名 APK 实际读取权限，而不是只检查源码。
- **AI 仅主动触发**：应用不内置任何端点、API Key、Model 或默认第三方服务。未配置或未点击今日/月度/年度总结时不发起任何 AI 请求；启动、扫描、播放、统计、保存配置、清除配置均不联网。只有主动点击生成时才向用户填写的地址发起一次 `POST <Base URL>/chat/completions`，无后台任务、自动重试、备用端点或遥测。
- **发送数据最小化**：当前提示词只将统计周期（按设备本地时区的日/月/年与日期）和该周期实际播放次数作为汇总统计文本发送，不发送音频文件、歌曲/歌手/专辑名、歌单、文件路径、账号信息或设备标识。请求同时发送用户配置的 Model、可选额外 JSON 字段与提示模板；Key 作为 `Authorization: Bearer` 请求头发送给该端点。
- **端点由用户选择，必须信任该端点**：应用没有维护者运营的代理或服务端转发，端点由用户在设置页自愿填写。端点运营方能够收到 API Key 与汇总统计文本，并按其自身规则留存或处理；请使用可信 HTTPS 服务，不要在 Base URL、Model 或额外 JSON 中放置敏感信息，不要复用高权限 API Key。额外 JSON 不得覆盖 `model`、`messages`、`stream` 核心字段，应用不会审查其自定义内容。
- **URL 校验、明文流量与 SSRF 边界**：配置校验要求 HTTPS（仅 `localhost` / `127.0.0.1` 的 HTTP 为源码本地测试校验例外），拒绝 userinfo、query、fragment、点段与非 ASCII，固定拼接 `/chat/completions`；运行时禁止重定向，设置连接 10 秒/读取 30 秒超时，响应体上限 1 MiB、错误体上限 8 KiB。发布版清单 `usesCleartextTraffic="false"` 禁止明文流量，实际端点须为可信 HTTPS。该功能由用户设备直连用户填写的 URL，**格式校验不是 SSRF 网关或出站白名单**：不阻止用户主动填写指向本机或内网的 HTTPS 地址，也不能验证对端身份或可信度；请勿把不可信来源提供的 URL 填入配置。若未来引入配置导入、云同步或服务端代发，须重新评审 SSRF/出站边界；当前版本无这些能力。
- **Keystore 加密与不回显**：AI 配置保存在应用私有 SharedPreferences `yinliu_ai_config_encrypted`，用 Android Keystore 别名 `yinliu_ai_config_key_v1` 的 AES-256-GCM 密钥加密；仅保存版本、每次保存新生成的 12 字节 IV 与密文，AAD 固定为 `yinliu.ai.config.v1`，无明文回退。Key 输入时遮挡，保存后不回显，重新打开留空即沿用已保存 Key；日志与错误提示不记录或回显明文 Key，服务端错误摘要会被截断并脱敏。清除配置会删除密文并尽力删除 Keystore 别名。`allowBackup="false"`，配置不进入 Android 备份、不入库、不上传云端。
- **错误隔离与本地数据**：认证失败、限流、HTTP 错误、超时、网络异常与无效响应转为清晰中文提示，仅影响本次总结，不影响本地播放。AI 总结结果仅在当前运行内存展示，不写入数据库或磁盘。曲库、歌单、队列、历史、封面缓存与偏好保存在设备本地；听歌统计由全量播放历史在本地计算，清空历史同时清空统计。
- **无私有功能**：公开仓库源码、Git 历史、依赖与编译后的 APK 不包含第三方在线音频下载、解析或账户凭据模块，也没有对应模块目录或配置。发布门禁会核对公开历史与最终 APK，禁止私有在线下载模块的类、字符串、入口或权限进入。
- **导入与编辑**：文件夹通过系统 SAF 授权；标签写回前先在应用私有缓存生成并回读校验，随后发布到用户选择的媒体 URI 并刷新扫描。请只编辑你有权修改的本地文件。
- **依赖与发布**：依赖锁定在工程构建脚本中（Media3 的 Guava 传递依赖固定为 `33.7.2-android`）；公开 CI 仅授予 `contents: read`，第三方 Action 固定到提交 SHA。签名私钥、口令、真实 API Key、构建机路径、内部测试素材和验收日志均不进入仓库。

## 报告漏洞

请优先使用本仓库 GitHub 的 **Security → Report a vulnerability** 私密漏洞报告通道，说明受影响版本、复现步骤、设备/Android 版本与影响。请同时附上已脱敏的堆栈或概念验证；不要在公开 Issue 中粘贴个人音乐文件、真实 API Key、真实设备路径或未修复的利用细节。

公开版的问题范围包括：本地文件/应用组件/构建依赖问题，以及 AI 功能的应用侧安全缺陷（例如意外联网、URL 校验绕过、Key 明文回显或写入日志、Keystore 使用问题）。**用户自选端点本身的可用性、生成内容准确性与端点侧数据留存**由该端点运营方负责；若问题仅源于端点服务，请联系对应端点服务方。维护者会先在私密报告中确认范围与复现，再协调修复和公开披露。

## 供应链与发布校验

- 只从本仓库的 [Releases](https://github.com/linchengvon/yinliu-music/releases) 下载公开签名 APK（1.3.0 发行命名 `xinle-public-1.3.0.apk`）；使用同页公布的 SHA-256 校验文件，历史版本校验值仅适用于对应旧版本。
- 发布包使用维护者保存在离线环境的应用签名证书；签名配置字段沿用 `yinliuSigningProperties` 及 `storeFile` / `storePassword` / `keyAlias` / `keyPassword`。源码构建产物未签名，不能冒充官方发布包。
- 公开源码是经过脱敏与隔离检查的快照；其历史从公开初始提交开始，不共享私有开发历史。详细隐私数据流见 [`docs/PRIVACY.md`](docs/PRIVACY.md)，发布检查清单见 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)。
