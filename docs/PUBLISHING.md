# 心乐 XINLE 公开版 1.7.0 · 维护与发布

本仓库只发布心乐 XINLE 公开版的脱敏源码与公开签名 APK。它由维护者在私有完整开发仓中维护单一核心源，经过审查与脱敏后，以独立、干净的公开历史同步到这里。公开仓库不包含私有下载模块、内部审计、测试证据、签名材料、真实 API Key 或私有仓库的提交对象。

当前公开版版本：`1.7.0-public`（`versionCode 13`，`applicationId com.yinliu.music.public`）。公开版含本地播放、队列、主题适配、月记年记、可控提示词、持久区间 AI 报告、音频识别屏蔽与 AI 标签核对／真实网页证据与系统授权写回；它不是零网络权限版本，最终合并清单应恰含 8 项权限（见下文发布前清单）。完整版的加密 Cookie、下载文件名加固、文件名下只读歌手判断与下载完成后 AI 识别仅属私有完整版，不得进入公开源码、APK 或发布说明的“公开版已包含功能”表述；公开版 1.7.0 同步版本、文档与共享隐私说明，权限仍为 8 项。

## 日常变更

1. 公开版不直接承接可能夹带私有历史的合并；维护者在私有开发仓完成核心改动、测试与导出审查。
2. 同步结果必须是只包含公开内容的普通线性提交；每次都重新检查全部可达历史，而不是只检查最新树。
3. 公开 PR 可以报告问题或提出公开范围内的最小修复；维护者合入时仍须保证公开历史与 APK 隔离门禁成立。
4. 变更权限、联网行为、数据流或配置字段时，必须同步更新本仓库的 `README.md`、`SECURITY.md`、`docs/PRIVACY.md`、本发布手册与 CI/发布检查，并重新核对最终 APK，而不是沿用旧版“零网络/五项权限”描述。

## CI 门禁

`.github/workflows/android-ci.yml` 在 `main` 推送、拉取请求与手动触发时执行单测、Lint 与双构建：

```bash
chmod +x gradlew
./gradlew :app:testPublicDebugUnitTest :app:lintPublicDebug :app:assemblePublicDebug :app:assemblePublicRelease --no-daemon --console=plain
```

CI 使用 JDK 17，Action 固定到提交 SHA，权限只有 `contents: read`。测试、Lint、Debug APK 与未签名 Release APK 作为短期构建报告上传，不提交回仓库。CI 不持有发布私钥，不运行任何真实 AI 网络请求；每次推送的实际结果见本仓库 Actions 页面。

## 发布签名包

签名只在维护者的受控机器上执行。**不要**把 keystore、`keystore.properties`、口令、CI Secret 导出值、真实 API Key 或签名私钥发到公开 Issue、PR 或源码仓库。

`app/build.gradle.kts` 沿用既有 Gradle 属性 `yinliuSigningProperties` 读取仓库外部的签名属性文件（字段 `storeFile` / `storePassword` / `keyAlias` / `keyPassword` 与旧版一致）；未配置时仍可编译 Release，但产物为未签名包。属性文件字段含义：

```properties
storeFile=/absolute/path/outside/repo/release.jks
storePassword=<inject-locally>
keyAlias=<inject-locally>
keyPassword=<inject-locally>
```

在本机设置好 JDK 17+、Android SDK 35 后：

```bash
./gradlew :app:assemblePublicRelease -PyinliuSigningProperties=/absolute/path/outside/repo/signing.properties --console=plain
```

签名发行物对外命名：`xinle-public-1.7.0.apk`；校验文件命名：`SHA256SUMS-xinle-public-v1.7.0.txt`。最终 APK 的 SHA-256、字节数、签名证书验证结果须由实际发布包计算后写入 [`docs/QA_REPORT.md`](docs/QA_REPORT.md) 与 GitHub Release，不在发布前预填。

## 发布前清单（1.7.0）

- [ ] 核对公开仓库工作树与远端 `main` 干净一致；公开 CI 单测、Lint、Debug 与未签名 Release 双构建结果见 Actions 实际运行。
- [ ] 使用仓库外签名属性构建公开 Release；核对 `applicationId=com.yinliu.music.public`、`versionCode=13`、`versionName=1.7.0-public`、`minSdk=26`、`targetSdk=35`、应用显示名“心乐”。
- [ ] 运行 `apksigner verify --verbose --print-certs` 与 `zipalign -P 16 -c -v 4`；将实际输出与最终 SHA-256 记入验收记录。
- [ ] 用 `aapt2 dump badging` / `aapt2 dump permissions` 核对最终签名 APK **恰好包含 8 项权限**：
  - 平台权限 7 项：`android.permission.INTERNET`、`android.permission.ACCESS_NETWORK_STATE`、`android.permission.READ_MEDIA_AUDIO`、`android.permission.READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`）、`android.permission.POST_NOTIFICATIONS`、`android.permission.FOREGROUND_SERVICE`、`android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK`；
  - AndroidX 自动生成的签名级权限 1 项：`com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。
  - 确认没有 `ACCESS_WIFI_STATE`、`WRITE_EXTERNAL_STORAGE`、`MANAGE_EXTERNAL_STORAGE`、`QUERY_ALL_PACKAGES` 等多余权限；`INTERNET` 与 `ACCESS_NETWORK_STATE` 仅服务可选 AI。
- [ ] 检查 DEX、资源表与资源文件，确保公开包不包含私有下载实现的类、字符串、入口、依赖或权限；隔离审计对公开全部可达历史与最终 APK 均通过。
- [ ] 核对公开文档、隐私说明与权限一致：README、SECURITY、PRIVACY 写明 public 最终仅上述 8 项权限、AI 仅主动确认触发、无后台遥测／广告／云同步、Keystore AES-GCM 加密与 Key 不回显；报告正文与区间聚合快照持久化私有 Room，直到用户确认删除单份或清除应用数据；自定义提示词仅存本机 SharedPreferences，模板不另作为 API 字段；发送的数据是生成所需的区间音乐偏好聚合（可能含曲名、歌手、歌单名、时段），不是音频、路径或逐条历史。文档不含真实密钥或 token。
- [ ] 在 Android 12 AVD 或可用的真机／模拟器安装正式公开签名包，核对启动首页、品牌、统计入口、月记／年记、只读模板解锁／保存／取消／恢复默认、区间生成成功与失败保护、多报告共存、删除单份不删其他、重启后报告和模板保留；未直接验证的设备与第三方服务不写成通过。
- [ ] 验证联网边界：AI 报告／标签只由用户主动操作触发；开启标签联网搜索时才访问 Apple iTunes 公开音乐目录（整轮无可用命中时回退百度／必应），仅发送由标题／分 P／文件名等派生的有限查询词；无法取得真实目录或网页候选时不得把模型自称的搜索或本地曲库兜底当作高置信自动写入依据；保存 AI 配置仅本地加密，测试不发送真实 Key。
- [ ] 验证公开包不含完整版下载模块及下载后自动识别入口；完整版验证（未配置不发请求保原标签、配置后高置信自动替换且实读、失败不改标签）与私有证据只保存在完整版仓库，不进入公开树。
- [ ] 将 1.7.0 的自动化结果、最终 SHA-256、签名验证、模拟器证据与剩余边界写入 [`docs/QA_REPORT.md`](docs/QA_REPORT.md)；私有发布记录保存两仓提交、Release 与 CI 链接。
- [ ] 生成 `SHA256SUMS-xinle-public-v1.7.0.txt`，仅把公开签名 APK 与校验文件上传至 GitHub Release；不上传私有构建、内部日志、签名材料、真实 API Key 或开发历史。

公开 Release 只发布公开签名 APK、校验值和公开变更说明；私有构建、内部日志、签名材料与离线开发历史不进入 Release 资产或公开仓库。
