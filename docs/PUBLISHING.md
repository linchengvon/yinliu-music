# 公开离线版 · 维护与发布

本仓库只发布心乐的公开离线版。它由维护者在私有完整开发仓中维护单一核心源，经过审查与脱敏后，以独立、干净的公开历史同步到这里。公开仓库不包含私有模块、内部审计、测试证据、签名材料或私有仓库的提交对象。

## 日常变更

1. 公开离线版不直接承接可能夹带私有历史的合并；维护者在私有开发仓完成核心改动、测试与导出审查。
2. 同步结果必须是只包含公开离线内容的普通线性提交；每次都重新检查全部历史，而不是只检查最新树。
3. 公开 PR 可以报告问题或提出公开范围内的最小修复；维护者合入时仍须保证公开历史与 APK 隔离门禁成立。

## CI 门禁

`.github/workflows/android-ci.yml` 在 `main` 推送和拉取请求上执行：

```bash
chmod +x gradlew
./gradlew :app:testPublicDebugUnitTest :app:lintPublicDebug :app:assemblePublicDebug :app:assemblePublicRelease --no-daemon --console=plain
```

CI 使用 JDK 17，Action 固定到提交 SHA，权限只有 `contents: read`。测试、Lint 和 APK 作为短期构建报告上传，不提交回仓库。

## 发布签名包

签名只在维护者的受控机器上执行。**不要**把 keystore、`keystore.properties`、口令、CI Secret 导出值或签名私钥发到公开 Issue、PR 或源码仓库。

`app/build.gradle.kts` 通过 Gradle 属性 `yinliuSigningProperties` 读取仓库外部的签名属性文件；未配置时仍可编译 Release，但产物为未签名包。属性文件字段含义：

```properties
storeFile=/absolute/path/outside/repo/release.jks
storePassword=<inject-locally>
keyAlias=<inject-locally>
keyPassword=<inject-locally>
```

在本机设置好 JDK、Android SDK 35 后：

```bash
./gradlew :app:assemblePublicRelease -PyinliuSigningProperties=/absolute/path/outside/repo/signing.properties --console=plain
```

发布前清单：

- [ ] 确认工作树与公开远端 `main` 干净一致，CI 全部通过。
- [ ] 使用外部签名属性构建公开 Release；核对 `applicationId=com.yinliu.music.public`、`versionCode`、`versionName`。
- [ ] 运行 `apksigner verify --verbose --print-certs` 与 `zipalign -P 16 -c -v 4`。
- [ ] 用 `aapt2 dump badging` / `aapt2 dump permissions` 确认权限仅五项本地平台权限与 AndroidX 自动生成的签名级 `com.yinliu.music.public.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`，无任何网络权限；再检查 DEX/资源中无私有在线功能残留。
- [ ] 在模拟器或实体设备安装并执行公开版冒烟：冷启动、扫描、播放、歌单、历史、无网络权限。
- [ ] 生成 `SHA256SUMS-xinle-public-v<版本>.txt`，仅把公开签名 APK 与该校验文件上传至 GitHub Release。

公开 Release 只发布公开签名 APK、校验值和公开变更说明；私有构建、内部日志、签名材料与离线开发历史不进入 Release 资产或公开仓库。
