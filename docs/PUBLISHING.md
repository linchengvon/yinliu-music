# 心乐 XINLE 公开版 1.8.2 · 维护与发布

本仓库发布心乐 XINLE 公开版的脱敏源码与公开签名 APK。公开源以独立、干净的线性历史维护，不包含完整版的在线下载模块、登录 Cookie、下载后识别／歌手分析实现、内部审计证据、测试日志、签名材料、真实 API Key 或凭据。

当前公开版：`1.8.2-public`（基础 `versionName 1.8.2`，`versionCode 16`，`applicationId com.yinliu.music.public`）。它包含本地音乐播放与管理、歌单、历史统计、可控提示词的区间 AI 报告、音频筛选、只读人工编辑模板，以及联网标签整理和本地音乐删除；不是零网络权限版本。公开包合并清单恰含 8 项权限。1.8.2 增加共享的本地媒体读取兼容（识别以 ID3v2 标签开头、随后为 MP4/M4A 容器的音频并在读取时平移区间），并同步版本号和元数据请求的用户代理；保留 1.8.0 的公开功能、权限与数据流。公开版不提供在线下载或 Cookie 登录，完整版的目录选择、下载状态界面与下载后元数据流程不进入公开构建。

## 日常变更

1. 公开版不直接承接可能夹带私有历史的合并；维护者在私有完整开发源完成核心改动、测试与脱敏导出，再以独立快照提交同步。
2. 每次导出都检查完整可达历史和最终 APK，而不是只检查最新树。
3. 公开 Issue／PR 可报告公开范围内的问题；合入时仍须保持公开历史与 APK 隔离门禁成立。
4. 变更权限、联网行为、数据流、版本或配置字段时，必须同步更新 `README.md`、`SECURITY.md`、`docs/PRIVACY.md`、本手册、验收报告与 CI，不沿用旧版口径。

## CI 门禁

[`android-ci.yml`](../.github/workflows/android-ci.yml) 在 `main` 推送、拉取请求和手动触发时执行公开单测、Lint、Debug 与未签名 Release 构建：

```bash
chmod +x gradlew
./gradlew :app:testPublicDebugUnitTest :app:lintPublicDebug :app:assemblePublicDebug :app:assemblePublicRelease --no-daemon --console=plain
```

CI 使用 JDK 17，第三方 Action 固定到提交 SHA，权限仅 `contents: read`。测试、Lint 与构建报告作为短期 Actions 制品上传；CI 不持有签名私钥，也不运行真实 AI 请求或真实联网搜索测试。具体结果以对应提交的 Actions 页面为准。

## 发布签名包

签名只在维护者受控机器执行。**不要**把 keystore、`keystore.properties`、口令、CI Secret、真实 API Key 或签名私钥提交到仓库、Issue、PR 或 Release 文本。

`app/build.gradle.kts` 通过仓库外 Gradle 属性 `yinliuSigningProperties` 指向的签名属性文件读取 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`。未配置时 Release 为未签名包，仅作构建验证，不作为发行物。字段示意：

```properties
storeFile=/absolute/path/outside/repo/release.jks
storePassword=<inject-locally>
keyAlias=<inject-locally>
keyPassword=<inject-locally>
```

本机 JDK 17+、Android SDK 35 下：

```bash
./gradlew :app:assemblePublicRelease -PyinliuSigningProperties=/absolute/path/outside/repo/signing.properties --console=plain
```

公开发行物命名：`xinle-public-1.8.2.apk`；校验文件：`SHA256SUMS-xinle-public-v1.8.2.txt`。最终哈希与字节数以实际签名包和 Release 回读为准，记录在 [`docs/QA_REPORT.md`](docs/QA_REPORT.md)。本版公开签名包为 **15,509,053 字节**，SHA-256 `3ceb4711970999e3efe08599fa8b81369c70f7b41ce428895824b9a332ef68ee`；校验清单为 89 字节，SHA-256 `959a117e499f7f9100f3d2257bc72a5ec7c1622b31ff4976b3c6eac2af16b49d`。只发布公开签名 APK 与校验文件，不上传完整版 APK、内部日志、签名材料或私有开发历史。

## 发布前清单（1.8.2）

- [ ] 公开仓库工作树与远端 `main` 一致；核对对应提交的 CI 单测、Lint、Debug 与未签名 Release 构建。CI 的 Debug 单测与下方 Release 签名包验收是不同任务，不互相替代。
- [ ] 使用仓库外签名属性执行公开 Release 构建；核对 `applicationId=com.yinliu.music.public`、`versionCode=16`、`versionName=1.8.2-public`、`minSdk=26`、`targetSdk=35`、显示名“心乐”。
- [ ] 运行 `apksigner verify --verbose --print-certs` 与 `zipalign -P 16 -c -v 4`；沿用证书 SHA-256 `718a5b2bc747176837add5641379be7f1d2f2bac77a8db6bfca2a95b98694a2a`，核对签名 v2 与最终 SHA-256。
- [ ] 用 `aapt2 dump badging` / `aapt2 dump permissions` 核对签名 APK **恰含 8 项权限**：平台 `INTERNET`、`ACCESS_NETWORK_STATE`、`READ_MEDIA_AUDIO`、`READ_EXTERNAL_STORAGE`（仅 `maxSdkVersion=32`）、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`，以及 AndroidX 签名级 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。确认没有 `ACCESS_WIFI_STATE`、`WRITE_EXTERNAL_STORAGE`、`MANAGE_EXTERNAL_STORAGE`、`QUERY_ALL_PACKAGES`、`FOREGROUND_SERVICE_DATA_SYNC`、`WAKE_LOCK` 或 `RECEIVE_BOOT_COMPLETED`。本地删除共享媒体依靠系统授权，不申请广泛存储写入。
- [ ] 审计公开全部可达历史、最终树与签名 APK：不含私有下载扩展／类、入口字符串或依赖。DEX、资源表、清单和资产均通过隔离检查；公开树不含签名材料及私有文档。
- [ ] 核对公开自动化：`testPublicReleaseUnitTest` 共 **104 项**，103 通过、1 项真实联网门禁 skipped、0 failure、0 error；`lintPublicRelease` 0 Error（14 Warning、3 Information）；公开 Debug 测试与构建由 CI 单独执行。完整版测试数不写入公开验收作为公开通过证据。
- [ ] 核对公开行为：保留 1.8.0 基线，联网整理默认只补缺失字段、已有／人工标签优先、忽略模型自评置信度；标题／歌手／文件名线索才直连网页，百度首次成功只取首条自然结果，失败或无结果回退必应；无网页候选或关键字段缺失进入人工待确认，本地曲库仅在没有名称线索时参考且不当网页证据。真正取回首条网页才由客户端标记来源，模型自称搜索无效。1.8.2 用户代理版本为 `XinleMusic/1.8.2 (Android web metadata lookup)`，未增加权限或端点。
- [ ] 核对播放兼容：`Id3Mp4CompatibilityTest` 的 11 项前缀识别与读取区间起点平移测试通过；识别最多 4 个 ID3v2 标签并确认后续 `ftyp`，仅在播放读取时将起点平移到载荷并保持请求字节数，不重写或复制磁盘文件；普通 MP3、普通 MP4、截断或不匹配输入保持原读取路径。不将该回归当作实体扬声器、蓝牙输出或所有第三方音频的完整验收。
- [ ] 核对本地删除：曲库“管理”进入多选、删除需确认、只删选中音频；MediaStore 共享媒体走系统删除请求，SAF 在授权范围逐项处理，失败如实报告；文件删除后同步清理曲库／歌单／队列状态，不删除历史统计，不宣称存在回收站。
- [ ] 在可用模拟器／真机对签名包做基础冒烟：1.8.2 公开包安装、包标识与新版本号回读、主界面启动；1.8.0 基线界面冒烟及其未覆盖项保存在历史验收中。未实际验证的设备、系统厂商和第三方端点写明边界。
- [ ] 将本版真实测试、构建、签名、权限、隔离与模拟器结果记入验收报告；私有发布记录保存两仓提交、tag、Release ID、CI 和资产摘要回读。
- [ ] 生成 `SHA256SUMS-xinle-public-v1.8.2.txt`，只上传公开签名 APK 与校验文件至 GitHub Release；核对 Release 非草稿、非预发布，资产大小／摘要与本地一致。
