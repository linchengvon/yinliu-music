# 音流 YINLIU

[![Android CI](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/linchengvon/yinliu-music/actions/workflows/android-ci.yml)

公开源码仓库：[linchengvon/yinliu-music](https://github.com/linchengvon/yinliu-music)

> 本地音乐，离线自由。一个不申请网络权限的 Android 本地音乐播放器：Jetpack Compose + Material 3、Media3/ExoPlayer、MediaSessionService、Room 与 Hilt。

**音流**为本地 MP3 而设计。它不登录、不联网、不含在线音源、统计或广告；封面与播放页氛围均来自本地文件或 Compose 渐变。

## 功能

| 模块 | 已实现能力 |
| --- | --- |
| 本地扫描 | MediaStore 扫描音频（本项目测试范围为 `.mp3`）；系统文件夹选择器经 SAF + DocumentFile 递归导入，持久化目录授权；重复扫描按 URI 合并，不重复建歌曲。 |
| 曲库浏览 | 按歌曲、歌手、文件夹切换；按标题、歌手、专辑、文件夹搜索；MediaStore 优先、mp3agic 兜底读取 ID3v2/v1 标题、歌手、专辑；嵌入封面经 Coil 显示。 |
| 多歌单 | 新建、重命名、删除歌单；每个歌单是独立有序队列。同一首歌可重复加入同一歌单，每次出现是独立的自增 `queueItemId`，不是曲库行的别名。 |
| 播放队列 | 全屏播放页实时显示当前歌单队列；长按拖柄拖动排序（列表其余项实时让位）；「在下方插入」在紧邻下一行插入独立副本；「复制到末尾」把独立副本追加到队尾；删除只影响选中的那一个出现项。窄屏把三个次级操作收进行尾「⋮」菜单，为歌曲标题留出空间；宽屏直接显示快捷图标。 |
| 传输控制 | 上一首 / 播放暂停 / 下一首、进度拖动 seek、随机播放、顺序 / 列表循环 / 单曲循环；播放状态来自 MediaSession 的唯一 ExoPlayer 实例，避免界面与通知各播一份。 |
| 播放历史 | 只在真正开始播放、自然切歌（含单曲循环再次开始）时记录，时间、歌单、独立队列项、曲目信息落 Room；点历史可重建对应歌单并重播该位置；可清空；改标签同步历史快照。 |
| 标签编辑 | 播放页或曲库菜单编辑标题、歌手、专辑并写回 MP3 ID3v2.3；先私有缓存生成、回读校验，再发布到原 URI；成功调用 `MediaScannerConnection.scanFile()` 并轮询 MediaStore，同步曲库、歌单展示与历史。 |
| 系统媒体 | `MediaSessionService` 前台媒体服务、媒体通知、会话元数据（标题/歌手/专辑/时长/封面）与传输控制；仅本应用可下发私有队列同步，其他控制器仅可信系统控制器可连。 |
| 视觉与离线 | 深色靛蓝 / 紫罗兰 / 薄荷配色、本地程序化渐变、唱片氛围动效、本地封面取色；无远程图片、无遥测、无 INTERNET 权限。 |

## 关键设计：ABCBC 自定义重复队列

“ABCBC”不是把 B、C 文件复制一份，也不是靠随机算法碰巧重播，而是**把同一首歌的不同出现项作为不同队列行持久化**：

```text
曲库（songs）：每首歌一行，主键 URI，ID 不随出现次数变化
歌单（playlists）：1 ── N
队列项（queue_items）：(id 自增, playlistId, songUri, position)
                        ↑ 播放器 MediaItem.mediaId = queueItem.id
```

1. 新建歌单后添加 A、B、C，得到 `A B C`。
2. 在 B 行点“复制到末尾”，得到 `A B C B`；在 C 行点“复制到末尾”，得到 `A B C B C`。也可以在 B / C 行使用“在下方插入”后拖动排成目标顺序。
3. 将循环切换为“列表循环”（播放页右下角重复按钮），从第一行开始播放，实际顺序为 `A B C B C | A B C B C | …`。列表循环使用 Media3 的 `REPEAT_MODE_ALL`，单曲循环为 `REPEAT_MODE_ONE`，顺序播放为 `REPEAT_MODE_OFF`；没有改写播放器的重复实现。单曲循环在曲目自然播完时反复重播当前出现项；点“上一首/下一首”属于用户主动切歌，仍会前往相邻队列项。
4. 随机开关只改变播放器遍历顺序；队列仍由独立 `queueItemId` 标识，插入、删除、拖拽都操作 ID 而非曲目 URI，因此重复项不会串位。随机模式的具体访问顺序由 Media3 管理；若需要完全自定义的跨进程访问序列，应另行替换播放器包装层。
5. 服务每个播放周期观察实际播放的 `mediaId`；B 的两次出现拥有不同 `queueItemId`，历史和当前行高亮都能分辨。

核心纯逻辑在 [`QueueLogic.kt`](app/src/main/java/com/yinliu/music/domain/QueueLogic.kt)，JUnit 覆盖同曲多次出现、追加、ABCBC 展开、拖拽保持副本、拒绝缺失/重复 ID、删除一个副本保留另一个。UI 实测记录见 `qa-evidence/`（本地验收产物，不纳入版本库）。

## 工程结构

```text
app/src/main/java/com/yinliu/music/
├── MainActivity.kt / YinLiuApp.kt / AppModule.kt   Hilt 注入、Compose 入口
├── MainViewModel.kt                               UI 状态、对唯一 MediaController 下命令
├── domain/QueueLogic.kt                           纯 Kotlin 队列不变量与 ABCBC 推导
├── data/
│   ├── Models.kt / Daos.kt / MusicDatabase.kt      Room 实体、DAO、数据库
│   ├── MediaScanner.kt                             MediaStore + SAF/DocumentFile 扫描
│   ├── Mp3Tagger.kt                                mp3agic 兜底解析与受控写回
│   └── MusicRepository.kt                          曲库/歌单/历史/标签事务与偏好检查点
├── playback/
│   ├── PlaybackCommands.kt                         own-app 私有 MediaSession 命令契约
│   └── PlaybackService.kt                          ExoPlayer、前台服务、通知、历史/恢复
└── ui/                                             Compose 页面、可拖拽队列、主题与对话框
app/src/test/java/…/QueueLogicTest.kt               队列核心 JVM 单测
```

- 播放控制路径：`MainViewModel → MediaController（token 来自 PlaybackService）→ ExoPlayer`。同步队列以队列项 ID 为锚点，连同当前播放位置原子切换，避免刷新歌单时跳回第一首。
- 恢复路径：歌单修改持久化到 Room；当前歌单、队列项、位置、随机开关与重复模式存偏好，服务/重建时恢复播放模式并保持**暂停**，不擅自出声。
- 扫描路径：`MediaStore.Audio` 查询与 SAF 树遍历合并到曲库；扫描不删除用户歌单中暂时离线的项。标签写回后以真实 MediaStore 读回校验为准。
- Room schema 由 KSP 导出到 `app/schemas/`，便于审查迁移。

## 构建

要求：Windows 10/11、JDK 17 或更新（本次实际使用 JDK 21.0.7 编译到 Java 17 字节码）、Android SDK Platform 35 / Build-Tools 35.0.0。项目自带 Gradle Wrapper（Gradle 8.9）。首次构建需联网解析 Gradle 与 Maven 依赖；**编译依赖不等于运行时权限**。

```powershell
# 在工程根目录
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease --console=plain
# 调试产物：app\build\outputs\apk\debug\app-debug.apk
# 已配置本地签名时的发布产物：app\build\outputs\apk\release\app-release.apk
```

本次制作环境无法连接 Gradle 发行包下载地址，所以本机验证直接用已安装的 `C:\Android\gradle-8.9\bin\gradle.bat` 执行同名任务；仓库仍保留标准 Wrapper 供网络正常的开发者与 GitHub Actions 使用。若所在网络同样受限，可安装同版 Gradle 8.9 或为 Wrapper 配置可达的发行包镜像。Android Studio 可直接打开根目录，选择 JDK 17+ 后 Sync。`local.properties` 含本机 SDK 路径，已被忽略，不应提交。

### v1.1.0 界面适配交付校验

- 发布 APK：`YinLiu-v1.1.0-release.apk`，14,571,833 字节，`versionCode=2` / `versionName=1.1.0`，minSdk 26 / targetSdk 35。
- **APK SHA-256**：`8442d2f5d185b917cc1d760c580642280d3e92ca866c17914da3bdb0ccf5db06`。
- 同源 JVM 单测 6/6 通过，Android Lint 0 errors / 7 warnings；`apksigner` v2 验证通过，`zipalign -P 16` 验证通过。签名证书 SHA-256 仍为 `718a5b2bc747176837add5641379be7f1d2f2bac77a8db6bfca2a95b98694a2a`，已在 Android 12 AVD 上实际从 v1.0.0 覆盖升级到 v1.1.0。
- 定向验证：Android 12 AVD 1280×2560 / 480 dpi（约 427×853 dp）下核对歌单详情、返回、重命名、`⋮` 操作菜单、重复项、播放页、布局；另核对 640 dp 宽屏直显操作与 130% 字体；最终签名包完成升级、启动和歌单渲染复验。完整的系统三键导航栏视觉与实体 iQOO 15T 尚未由本机直接验收，详见 [`docs/QA_REPORT.md`](docs/QA_REPORT.md)。

### 历史 v1.0.0 交付校验

- 发布 APK：`YinLiu-v1.0.0-release.apk`，14,571,833 字节，`versionCode=1` / `versionName=1.0.0`，minSdk 26 / targetSdk 35。
- **APK SHA-256**：`590CD421EE10D9C8E1F0CF7CBA6DC0F0BD6947D8E3F5C2477FAC9AF8451CD73E`。
- 同源 JVM 单测 6/6 通过，Android Lint 0 errors / 7 warnings；`apksigner` v2 验证通过，`zipalign -P 16` 验证通过。
- 发布签名证书 SHA-256：`718a5b2bc747176837add5641379be7f1d2f2bac77a8db6bfca2a95b98694a2a`（RSA-4096，自签名发布身份；更换签名后不能覆盖升级）。
- MuMu Android 12 上完成最终候选包安装、实际音频推进、队列/重复/随机、ID3 写回、即时元数据刷新、通知与冷重启验收；范围、证据与未覆盖项见 [`docs/QA_REPORT.md`](docs/QA_REPORT.md)。

### Release APK 签名

`app/build.gradle.kts` 在根目录存在被 `.gitignore` 忽略的 `keystore.properties`，或用 `-PyinliuSigningProperties=<路径>` 指向工程外的属性文件时启用 `release` 签名。仓库不含任何签名材料或口令。`storeFile` 相对属性文件所在目录解析（也可写绝对路径）。示例字段：

```properties
storeFile=signing/release.jks
storePassword=<your-store-password>
keyAlias=<your-key-alias>
keyPassword=<your-key-password>
```

```powershell
.\gradlew.bat :app:assembleRelease --console=plain
# 输出：app\build\outputs\apk\release\app-release.apk
```

本次制作把自动生成的 RSA-4096 发布密钥与明文属性文件移到仓库外的同级 `yinliu-signing/`，并以外部属性文件构建已签名包；该目录不属于源码仓库或源码压缩包。PowerShell 中给整个属性参数加引号，例如：

```powershell
$signing = (Resolve-Path ..\yinliu-signing\keystore.properties).Path
C:\Android\gradle-8.9\bin\gradle.bat :app:assembleRelease "-PyinliuSigningProperties=$signing" --console=plain
```

该密钥是正式分发身份，仓库所有者应将其导入密码管理器并制作加密离线备份，不要发送给协作者或上传到 Actions。没有本地签名配置时仍可执行 `assembleRelease` 校验代码与资源，但只产出未签名包，不能直接分发。签名私钥丢失后无法用同一身份升级已安装版本。发布步骤与仓库安全检查见 [`docs/PUBLISHING.md`](docs/PUBLISHING.md)。

## MuMu 模拟器验收

测试环境：MuMu 安卓 12（API 32，x86_64，720×1280 竖屏）。其他版本可用 `adb devices` 选择端口（MuMu 常见 `127.0.0.1:16384`）。

```powershell
$adb = "C:\Program Files\Netease\MuMuPlayer-12.0\shell\adb.exe"
& $adb connect 127.0.0.1:16384
& $adb install -r app\build\outputs\apk\debug\app-debug.apk
& $adb shell am start -n com.yinliu.music/.MainActivity
& $adb push .\fixture.mp3 /sdcard/Music/
& $adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/fixture.mp3
```

推荐手工路径：

1. 首次进入点“扫描本机音乐”授予音频读取权限；曲库页应列出 `/sdcard/Music` 的 MP3，未知标签合理回退，嵌入封面与时长可用。
2. 歌单页新建歌单；从“添加歌曲”重复添加 A、B、C；用播放页手柄拖拽；对 B、C 各执行“复制到末尾”得到 `A B C B C`；播放全部并确认重复项为独立行、可单独删除。
3. 播放页确认标题/歌手/专辑、进度、播放暂停、上一首/下一首、seek、三种重复模式、随机开关；检查队列循环时实际切歌序列（不能只看进度动画）。
4. 查看历史是否只在真正开始播放后追加，记录时间、歌单、出现序号、标签；点历史重播。
5. 编辑标题/歌手/专辑，保存并授权系统写请求；等待 toast 后检查播放页、曲库、歌单、历史、系统媒体通知。独立用 media metadata / 重新扫描检查原 MP3 的 ID3 与系统 MediaStore 行。
6. 用系统媒体控制或 adb 检查当前会话，例如：
   ```powershell
   & $adb shell dumpsys media_session
   & $adb shell dumpsys activity services com.yinliu.music
   & $adb shell dumpsys notification --noredact | Select-String "yinliu|音乐|标题"
   ```
   预期：包名服务为前台媒体服务；会话存在；`state=PLAYING(3)`；metadata 含当前标题与歌手；actions 包含播放暂停/上一首/下一首/seek。MuMu 若无声，先确认系统媒体音量、Windows 混音与 MuMu“仅播放当前标签声音”选项。
7. 杀进程重新打开，确认上次歌单/曲库/历史保留，当前播放位置恢复为暂停；通知栏、蓝牙/车载真机连接需最终在实体设备复核。

自动化与人工验收的逐项证据（截图、uiautomator XML、数据库/媒体库快照、logcat）保存在本机 `qa-evidence/`，其中含设备日志，不纳入 Git，也不代表所有硬件场景均已验证。

## 已知限制与边界

- **仅本地 MP3**：扫描与标签写回面向本地音频文件中的 MP3；不解析 FLAC/OGG 等标签，不提供在线歌词、在线音频、均衡器或音频下载。
- **标签写回权限**：MuMu/Android 11+ 的共享存储走系统 `MediaStore.createWriteRequest()` 授权；SAF 目录需提供者可写且授权可持久化。Android 10 及以下的 MediaStore 标签写回不在已验证范围；写回失败时曲库保留旧值，错误文案区分已恢复/无法确认。
- **回滚不是存储事务**：先完整生成并校验新文件，发布阶段若 ContentProvider 半途失败会从原始字节备份恢复并做 SHA-256 核验；若系统连恢复也阻断，会保留缓存备份路径并明确报错。不要将其理解为断电安全的原子文件系统事务。
- **蓝牙/车载**：已使用 MediaSessionService 发布元数据、传输控制与通知，并在 MuMu 验证会话/通知/系统控制路径；没有真实车载 A2DP 或方向盘硬件可供本机自动验收。A2DP 音频路由本身由 Android 系统处理。
- **随机模式**：队列参与者是独立出现项；随机遍历顺序由 Media3 管理。重新启动会恢复当前项、位置、随机开关与重复模式，但不承诺跨进程复用同一随机排列；每次新播放进程由 Media3 形成新的遍历顺序。
- **界面形态**：手机竖屏自适应布局；窄屏队列使用「⋮」菜单，500 dp 以上宽度直显队列操作。在 Android 12 模拟器上核对了 427 dp 窄屏、640 dp 宽屏与 130% 字体，未在实体 iQOO 15T、平板、折叠屏或 Wear OS 上验收。
- **依赖提示**：mp3agic 0.9.1（MIT）是纯 Java 库但上游较久未更新，输入限制为本地 MP3 并仅在缓存/校验后写回；Media3 的传递依赖 Guava（Apache-2.0）在构建中强制升级到 33.7.2-android。发现安全问题请按 [`SECURITY.md`](SECURITY.md) 私下报告。

## 开源许可

本项目源代码采用 Apache License 2.0，见 [`LICENSE`](LICENSE)。第三方依赖保留各自许可；发布二进制前请按 [`docs/PUBLISHING.md`](docs/PUBLISHING.md) 核对分发说明。项目未 fork 其他播放器源码；调研仅用于架构与取舍参考，未复制其代码或资源。
