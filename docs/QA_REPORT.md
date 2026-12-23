# 心乐 XINLE 公开版 · 验收报告

当前版本：`1.3.0-public`（基础 `versionName 1.3.0`，`versionCode 4`，`applicationId com.yinliu.music.public`）  
当前验收对象：本仓库的 `public` 产品变体与公开签名包 `xinle-public-1.3.0.apk`。

## 1. 1.3.0 本地验收与发布记录（2026-12-23）

以下是最终签名包的本地实测结果；远端 `main` 的 CI 运行状态以本仓库 Actions 页面为准。实体手机、厂商系统导航栏和真实第三方 HTTPS 服务未在本机直接验收。

| 发布记录项 | 1.3.0 状态 |
| --- | --- |
| 公开签名 APK | `xinle-public-1.3.0.apk`，15,230,525 字节，SHA-256 `3931ce131a899a1811bbc6624e8a475a743691fb50ee7427d6fbf3afe4dd3361` |
| 签名与对齐验证 | APK Signature Scheme v2 验证通过，`zipalign -P 16 -c -v 4` 成功；证书 SHA-256 `718a5b2bc747176837add5641379be7f1d2f2bac77a8db6bfca2a95b98694a2a` |
| 自动化单测与 Lint | `testPublicDebugUnitTest` 53/53；公开 `lintPublicDebug` 0 error / 12 warning |
| Debug / 未签名 Release 双构建 | 本地 successful；公开 GitHub Actions 结果以该次 push 的 run 记录与实际输出为准 |
| 安装、功能与 AI 边界验收 | Android 12 AVD 上安装正式公开签名包并核对首页“心乐”、统计入口及无在线下载入口；完整版承担下载及其他实体范围见私有报告 |
| 公开与私有 commit、Release URL、CI run | 通过私有发布记录维护，避免在公开源码中嵌入内部开发历史 |

本仓库的 `docs/DUAL_REPO_RELEASE.md` 为私有发布记录，不进入公开仓库。

## 2. 1.3.0 发布验收范围

以下为 1.3.0 的发布验收范围和本地证据；未直接执行的部分单列。

1. **版本与身份**：`applicationId=com.yinliu.music.public`、`versionName=1.3.0-public`、`versionCode=4`、`minSdk=26`、`targetSdk=35`；桌面与首页显示名为“心乐 / XINLE”；发行文件命名为 `xinle-public-1.3.0.apk`；签名配置字段沿用 `yinliuSigningProperties` / `storeFile` / `storePassword` / `keyAlias` / `keyPassword`。
2. **最终权限（8 项）**：从最终签名 APK 读取合并清单，必须恰好为 7 项平台权限 `INTERNET`、`ACCESS_NETWORK_STATE`、`READ_MEDIA_AUDIO`、`READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`）、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`，以及 AndroidX 自动生成的签名级 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。**必须不包含 `ACCESS_WIFI_STATE`**，也不包含 `WRITE_EXTERNAL_STORAGE`、`MANAGE_EXTERNAL_STORAGE`、`QUERY_ALL_PACKAGES` 等权限。
3. **公开隔离**：对最终 APK 的 DEX、资源与公开仓库全部可达历史执行门禁，确认不包含私有下载模块的类、字符串、入口、依赖或权限；1.3.0 新增的 `INTERNET`、`ACCESS_NETWORK_STATE` 白名单不放宽私有功能隔离。
4. **外观与主题**：核对原创二次元白毛少女蜷坐抱金色音符图标（Adaptive Icon 前景、单色层、背景均为本地资源）；浅色、深色、跟随系统三模式默认跟随系统，全页面及弹窗即时适配并持久化。
5. **新版队列**：核对播放页队列模式按钮与底部弹层「当前播放 / 历史播放」、循环模式切换/清空/删除/切歌、默认进度调节；歌曲行显示歌单内同曲出现次数；长按任意歌曲行拖动排序具备抬起、阴影、占位与自动滚动，松手后顺序持久化并同步播放器。
6. **听歌统计**：核对今日/本月/本年/累计次数与按日/按月/按年图表来自本地全量播放历史；真实播放与自然切歌累计、重复播放分别计数，暂停/继续/seek 不重复计数；清空历史后统计归零。
7. **可选 AI 总结与 Keystore**：无配置或不点击不发起 AI 请求，保存/清除配置不联网；仅主动点击今日/月度/年度总结时向用户配置的可信 HTTPS 端点发起单次请求，当前只发送周期与对应实际播放次数及用户配置字段，不含音频/曲名/歌单/路径；配置使用 Android Keystore AES-256-GCM 加密仅存本机，Key 遮挡且保存后不回显，错误提示不泄漏 Key 且不影响播放，AI 结果仅内存展示。
8. **本地回归与设备范围**：核对不自动扫描的冷启动、「刷新媒体库」手动扫描和「导入文件夹」系统目录选择器；播放、歌单/历史、ID3 写回、通知/重启边界及实际覆盖的模拟器、系统版本与未覆盖项见完整验收记录。

**实际执行边界**：JVM 单测 53 项包括 AI 配置加密/脱敏/URL 校验、提示词最小化、协议解析、本地回环 HTTP 成功/401/429/500/超时/取消/禁止重定向，以及 14 项统计与 6 项队列回归。模拟器调用使用本机回环假端点验证成功、无效 Key 和取消/超时等服务端错误分支，未向网络发送真实 API Key；生产配置仍要求 HTTPS。公开包在 Android 12 AVD（720×1280，240 dpi）冷启动并截图核对；完整版的 B 站下载不属于公开构建。原版离线 MP3 标签写回、真实车载/蓝牙会话及实体机型分界是历史或后续范围，不把未重测项目写成 1.3.0 新实测。

## 3. 历史验收记录 · 1.2.0（公开离线版）

> **历史记录，不等于 1.3.0 验收结果。** 1.2.0 时应用显示名为“心乐 / XINLE”，公开版是零网络权限的离线版，仅含五项本地平台权限及 AndroidX 动态接收器权限；1.3.0 已新增可选 AI 总结、`INTERNET` 与 `ACCESS_NETWORK_STATE` 并更改品牌、图标、主题、队列、统计等功能，以下数字与结论不得套用于 1.3.0。

### 3.1 构建与发布身份

| 项目 | 1.2.0 历史实测结果 |
| --- | --- |
| 编译环境 | Windows，JDK 21 编译至 Java 17 字节码；Android SDK 35 / Build-Tools 35.0.0；Gradle 8.9（仓库带 Wrapper） |
| 历史发布 APK | `xinle-public-1.2.0.apk`，14,588,229 字节 |
| 历史 SHA-256 | `08123d5723f742137afbabcc8aa79bab27736605e621103e56c2223dcc3bfcaf` |
| 历史签名校验 | `apksigner verify --verbose` 通过；`zipalign -P 16 -c -v 4` 通过 |
| 历史签名证书 | 与维护者当时历史发布一致的 RSA-4096 自签名应用身份；私钥与口令不在仓库中 |
| 历史安装 | Android 12（API 31）模拟器可安装并启动公开签名 Release；可与私有完整版并行安装 |

### 3.2 当时自动化结果

| 检查 | 1.2.0 历史实测结果 |
| --- | --- |
| `:app:testPublicDebugUnitTest` | 6 / 6 通过 |
| `:app:lintPublicDebug` | 0 errors，7 warnings（仅生产源码；版本组合的测试源码不参与 Lint） |
| `:app:assemblePublicDebug` | 通过 |
| `:app:assemblePublicRelease`（注入外部签名属性） | 通过，产出当时可安装签名包 |

当时 JVM 测试覆盖歌单/队列纯逻辑：同曲多次出现的独立身份、在下方插入、复制到末尾、重复队列展开、拖拽保持副本、拒绝缺失或重复 ID、删除单个副本保留其他副本、播放位置映射等不变量。Lint 的 7 条为依赖或版本提示级告警，没有错误级问题；历史报告不把“0 errors”表述为“无任何告警”。

### 3.3 当时公开 APK 隔离验收（仅 1.2.0）

对当时最终签名包而非仅源码执行：

1. `apksigner` 与 `zipalign` 验证签名、摘要与 16 KB 对齐。
2. `aapt2 dump badging` 核对 applicationId、版本、minSdk/targetSdk 与权限。1.2.0 公开包只含五项平台权限 `READ_MEDIA_AUDIO`、旧版 `READ_EXTERNAL_STORAGE`（maxSdk 32）、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`，以及 AndroidX 自动生成的签名级内部权限 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`；当时没有 `INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`。这是 1.2.0 的历史权限边界，1.3.0 已按本文第 2 节变更。
3. 检查编译后的 DEX、资源表与资源文件，不包含私有在线下载功能的类、字符串、入口或依赖。
4. 源码审计确认当时公开变体只包含 `public` 发行配置；可选扩展接口为中性契约，仓库不包含会使用网络的扩展实现。公开 Git 历史从初始净提交开始，不包含被删除的私有提交。
5. 依赖报告中当时公开包不包含私有下载模块或用于其签名、加密与任务调度的依赖。

### 3.4 当时模拟器功能验收（公开签名版）

环境：Android 12 / API 31 模拟器，竖屏 720×1280；验收使用本地音频文件。

| 场景 | 1.2.0 历史实测结果 |
| --- | --- |
| 冷启动与曲库 | 首页显示本地曲库、歌单与历史入口；冷启动不自动扫描，手动扫描发现本地 MP3，系统扫不到的目录可经「导入文件夹」手选并显示本地封面 |
| 离线播放 | 选择本地曲目后由单一播放器推进进度；通知/控制台播放控制有效；暂停与继续正常 |
| 多歌单与重复项 | 新建歌单、添加歌曲、复制行、拖拽重排；重开页面后顺序保持 |
| 历史与恢复 | 实际播放后生成历史记录；冷重启恢复队列但不自动发声 |
| 权限收紧 | Android 12 与 Android 13+ 合并清单的最终权限均按当时清单；1.2.0 公开构建无网络权限请求 |

### 3.5 明确未覆盖（历史说明）

历史报告记录的是 1.2.0 上述模拟器、构建和自动化范围内的实测结果；没有宣称对每款实体设备、厂商系统、所有音频编码或所有历史数据库升级路径逐一实机验证。这些范围与结论仅对应 1.2.0，不覆盖 1.3.0 的新功能、新权限或新 UI。

### 3.6 1.2.0 可复现历史校验

```bash
./gradlew :app:testPublicDebugUnitTest :app:lintPublicDebug :app:assemblePublicDebug --console=plain
sha256sum xinle-public-1.2.0.apk
# 1.2.0 历史期望值 08123d5723f742137afbabcc8aa79bab27736605e621103e56c2223dcc3bfcaf
```

以上命令与校验值仅复现 1.2.0 历史记录。签名包与源码重建的未签名包二进制不一定逐字节相同（签名块与构建元数据不同）；发布校验以官方 Release 资产、签名验证和源码版本为准。
