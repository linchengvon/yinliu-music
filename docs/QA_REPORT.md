# 心乐公开离线版 · 验收报告

版本：`1.2.0-public`（`versionCode 3`，applicationId `com.yinliu.music.public`）  
验收对象：本仓库的 `public` 产品变体与官方签名包 `xinle-public-1.2.0.apk`。

## 1. 构建与发布身份

| 项目 | 结果 |
| --- | --- |
| 编译环境 | Windows，JDK 21 编译至 Java 17 字节码；Android SDK 35 / Build-Tools 35.0.0；Gradle 8.9（仓库带 Wrapper） |
| 发布 APK | `xinle-public-1.2.0.apk`，14,588,229 字节 |
| SHA-256 | `08123d5723f742137afbabcc8aa79bab27736605e621103e56c2223dcc3bfcaf` |
| 签名校验 | `apksigner verify --verbose` 通过；`zipalign -P 16 -c -v 4` 通过 |
| 签名证书 | 与维护者历史发布一致的 RSA-4096 自签名应用身份；私钥与口令不在仓库中 |
| 安装 | Android 12（API 31）模拟器可安装并启动公开签名 Release；可与私有完整版并行安装 |

公开源码的 CI 会从本仓库干净检出后重新执行公开单测、Lint、Debug 构建与未签名 Release 构建。CI 不持有发布私钥，签名包由维护者在受控环境构建。

## 2. 自动化结果

| 检查 | 结果 |
| --- | --- |
| `:app:testPublicDebugUnitTest` | 6 / 6 通过 |
| `:app:lintPublicDebug` | 0 errors，7 warnings（仅生产源码；版本组合的测试源码不参与 Lint） |
| `:app:assemblePublicDebug` | 通过 |
| `:app:assemblePublicRelease`（注入外部签名属性） | 通过，产出可安装签名包 |

JVM 测试覆盖歌单/队列纯逻辑：同曲多次出现的独立身份、在下方插入、复制到末尾、重复队列展开、拖拽保持副本、拒绝缺失或重复 ID、删除单个副本保留其他副本、播放位置映射等不变量。

Lint 的 7 条为依赖或版本提示级告警，没有错误级问题；本报告不把“0 errors”表述为“无任何告警”。

## 3. 公开 APK 隔离验收

对最终签名包而非仅源码执行：

1. `apksigner` 与 `zipalign` 验证签名、摘要与 16 KB 对齐。
2. `aapt2 dump badging` 核对 applicationId、版本、minSdk/targetSdk 与权限。公开包只含五项平台权限 `READ_MEDIA_AUDIO`、旧版 `READ_EXTERNAL_STORAGE`（maxSdk 32）、`POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`，以及 AndroidX 自动生成的签名级内部权限 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`（仅约束本应用动态接收器）；**没有 `INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`**。
3. 检查编译后的 DEX、资源表与资源文件，不包含私有在线功能的类、字符串、入口或依赖。
4. 源码审计确认公开变体只包含 `public` 发行配置；可选扩展接口为中性契约，仓库不包含会使用网络的扩展实现。公开 Git 历史从初始净提交开始，不包含被删除的私有提交。
5. 依赖报告中公开包不包含私有下载模块或用于其签名、加密与任务调度的依赖。

公开仓库的 CI 与维护者发布前隔离审计使用相同门禁：编译期配置、源码/历史文本、依赖坐标与最终 APK 四层分别核对。

## 4. 模拟器功能验收（公开签名版）

环境：Android 12 / API 31 模拟器，竖屏 720×1280。验收使用本地音频文件。

| 场景 | 实际结果 |
| --- | --- |
| 冷启动与曲库 | 首页显示本地曲库、歌单与历史入口；扫描发现本地 MP3 并显示本地封面 |
| 离线播放 | 选择本地曲目后由单一播放器推进进度；通知/控制台播放控制有效；暂停与继续正常 |
| 多歌单与重复项 | 新建歌单、添加歌曲、复制行、拖拽重排；重开页面后顺序保持 |
| 历史与恢复 | 实际播放后生成历史记录；冷重启恢复队列但不自动发声 |
| 权限收紧 | Android 12 与 Android 13+ 合并清单的最终权限均按上表；公开构建无网络权限请求 |

### 明确未覆盖

本报告记录的是上述模拟器、构建和自动化范围内的实测结果；没有宣称对每款实体设备、厂商系统、所有音频编码或所有历史数据库升级路径逐一实机验证。用户遇到设备相关问题时请附 Android 版本、设备型号与复现步骤。

## 5. 可复现校验

```bash
./gradlew :app:testPublicDebugUnitTest :app:lintPublicDebug :app:assemblePublicDebug --console=plain
sha256sum xinle-public-1.2.0.apk
# 期望 08123d5723f742137afbabcc8aa79bab27736605e621103e56c2223dcc3bfcaf
```

签名包与源码重建的未签名包二进制不一定逐字节相同（签名块与构建元数据不同）；发布校验以官方 Release 资产、签名验证和源码版本为准。
