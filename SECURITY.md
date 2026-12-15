# 安全策略 / Security Policy

## 支持范围

当前安全维护版本为 `1.0.x`。这是纯离线本地音乐播放器；安全问题主要涉及本地文件解析、标签写回、导出组件与依赖供应链。

请通过 [GitHub 仓库](https://github.com/linchengvon/yinliu-music)的 **Security → Report a vulnerability**（私密漏洞报告 / Security Advisory）提交，不要先公开 Issue。报告请包含受影响版本/提交、Android 版本、复现步骤、最小输入样本或日志；请勿附带真实个人信息或未脱敏的完整媒体库。维护者会在确认后协调修复与披露。

## 隐私与网络边界

- **不声明 `android.permission.INTERNET`**，合并后的最终清单同样移除 `INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`。因此应用进程没有 Socket 权限，不能上传媒体库、播放历史、封面或遥测数据。
- 不集成广告、分析、崩溃上报、登录、云同步或在线音源 SDK；不申请账号、通讯录、位置、相机、麦克风权限。
- 播放页背景、默认唱片图案由 Compose Brush/Canvas 本地绘制；封面仅来自本地 URI 或本机文件缓存。Coil 仅加载本地 URI，不配置远程图片源。
- 所有曲库、歌单、历史、收藏状态均存于应用私有 Room 数据库；播放位置存私有偏好。`android:allowBackup="false"`，不参与系统云备份。
- 应用没有导出 Activity 以外的数据接口；启动 Activity 只接受 launcher Intent，不处理外部文件/URL 深度链接。应用不接收外部 Intent 的音频文件。

## 权限清单与用途

| 权限 | 用途 | 边界 |
| --- | --- | --- |
| `READ_MEDIA_AUDIO`（Android 13+） | 读取系统媒体库已索引音频及其标签/封面 URI | 仅音频；不读取图片、视频或其他文件 |
| `READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`） | 旧系统同用途回退 | 新系统不申请；不申请广泛存储管理权限 |
| `POST_NOTIFICATIONS`（Android 13+） | 显示媒体播放通知 | 拒绝通知只影响通知显示，不阻断本地播放 |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Media3 前台媒体会话服务 | 仅播放期间保活，停止播放时停止前台提升 |

不含 `WRITE_EXTERNAL_STORAGE`、`MANAGE_EXTERNAL_STORAGE`、`READ_MEDIA_IMAGES`、`READ_MEDIA_VIDEO`、`QUERY_ALL_PACKAGES`。SAF 目录由系统选择器授予访问，应用只保留用户选择目录的读取（如提供者可写则含写入）权限。

## 文件访问与 MP3 标签写回

1. **最小访问**：只处理 `.mp3`（按 MIME/扩展名识别）与用户选择目录。导入副本存应用私有目录；不遍历无关目录、不读取凭据库。
2. **不可信媒体输入**：标签与封面均视为不可信数据，不使用 `ObjectInputStream` 或 Java 原生反序列化解析媒体；mp3agic 解析失败不会阻止其他歌曲入库。
3. **先校验后发布**：标签编辑先在应用缓存生成新的 MP3，mp3agic 重新解析并核对标题/歌手/专辑，随后才对原 URI 写入。
4. **失败恢复**：发布异常时从原始字节备份覆盖恢复，并读回原 URI 计算 SHA-256 与备份比对；恢复未确认时保留缓存备份路径并在错误中明确告知，不宣称“已回滚”。文件描述符覆写不是文件系统事务，系统完全失去写权限/断电等情形仍可能中断；重要媒体请另有备份。
5. **权限模型**：共享存储的 MediaStore URI 在 Android 11+ 通过 `MediaStore.createWriteRequest()` 由用户逐项批准；SAF 文档由可写提供者及持久授权决定。Android 10 及以下 MediaStore 标签写回尚未验证。失败时曲库与历史保持旧标签，不伪造成功。
6. **刷新**：成功后 `MediaScannerConnection.scanFile()` 请求强制重扫，并轮询实际 MediaStore 标签，只有读回一致才标为已同步。

## 导出媒体服务与控制器边界

`PlaybackService` 是 `MediaSessionService`，为让 Android 系统媒体控件、通知与蓝牙/车载控制发现，必须声明响应系统 `androidx.media3.session.MediaSessionService` Intent，并在清单中导出该服务。安全边界不依赖隐藏组件，而在会话授权：

- `onGetSession` 与 `onConnect` 拒绝不受信调用者（`MediaSession.Callback` 默认不会自动把会话交给任意第三方）。
- 只有本应用同 UID/包名的控制器获得私有 `SYNC_QUEUE` 会话命令，用于替换播放列表；其他受信系统控制器仅获得标准会话/播放控制命令，不能调用私有同步。
- `onCustomCommand` 再校验调用者是否为本应用，其他调用直接返回权限拒绝。
- 媒体元数据只含本地曲目的标题、歌手、专辑、时长与本地封面，不向外部控制器暴露文件路径、歌单数据库或历史。

“受信”由 Media3/Android 的控制器信任判定（通常为系统组件、媒体按钮接收方或本应用签名身份）决定；同 UID 的恶意代码已突破 Android 应用沙箱，不在本模型可防御边界内。普通第三方应用即使绑定服务也不能操作本应用播放器。若未来支持 Android Auto 等外部应用，须逐项评估其控制器身份并做显式 allowlist，不应直接放行所有 `isTrusted` 之外的包名。

## 供应链与构建安全

- 依赖来自 Google Maven / Maven Central：AndroidX Compose、Media3 1.5.1、Room、Hilt、Coil、DocumentFile、Palette 等；ID3 兜底为 `com.mpatric:mp3agic:0.9.1`（其 POM 声明 MIT）。不引用来源不明的二进制、字体、图片或远程脚本。
- Media3 的传递依赖 Guava 在 `app/build.gradle.kts` 中强制为 `33.7.2-android`，规避 GHSA-xxph-c9ww-hj94（原生 Java 反序列化导致 OOM；应用不调用 `ObjectInputStream`，但升级可消除该已知高危组件）。升级 Media3 后应重新运行依赖报告与 APK dex 核验，确认强制版本仍生效。
- 不提交签名密钥、口令、token、`local.properties`、构建日志、设备日志或验收数据库快照；`.gitignore` 默认排除。本次生成的 Release 私钥与属性文件位于仓库外同级 `yinliu-signing/`，通过 `-PyinliuSigningProperties` 传给构建。它不在源码仓库或源码压缩包中；所有者应尽快将其放入密码管理器并做加密离线备份，不通过聊天、PR 或 Actions 传输。
- GitHub Actions 仅使用 `permissions: contents: read`，不接触签名材料或仓库 Secret；三个官方 Action 固定到 release tag 对应 commit SHA，Gradle Wrapper 固定官方发行包 SHA-256。Dependabot 配置会每周检查 Gradle 依赖与 Actions 更新，升级仍应人工审阅并跑回归。
- 发布前运行 `:app:testDebugUnitTest`、`:app:lintDebug`、`:app:assembleRelease`，核对最终合并清单、DEX 权限/敏感方法、依赖清单与 APK SHA-256；提交历史首次推送前做密钥扫描。

## 已知残余风险

- mp3agic 0.9.1 较旧且上游更新不活跃；当前 URI 临时复制及 SAF 递归尚无显式大小/数量上限，需以受控小样本、失败隔离和发布前回读降低风险，并持续关注依赖公告。
- 标签二进制写回不是文件系统事务：系统断电、强杀进程、撤销写权或缓存被清理等极端情形仍可能造成半写或恢复未确认；重新扫描会以当前真实标签为准，重要原件请另行备份。`MediaScannerConnection.scanFile()` 的完成轮询没有单独超时，系统扫描卡住时本次等待可能很长。
- 模拟器已验证 MediaSession 元数据、通知、动作和系统控制；实体蓝牙 A2DP/车机兼容性仍属真机验收范围。
- 未启用代码混淆/资源压缩，逆向与二进制分析门槛有限；本应用无服务端密钥或 DRM，不以混淆作为安全控制。
- 开源仓库的 GitHub Secret scanning / Push protection、Dependabot alerts 等平台能力取决于仓库公开状态与账户套餐，需由所有者按 [`docs/PUBLISHING.md`](docs/PUBLISHING.md) 核实开启状态，无法由源码代替证明。
