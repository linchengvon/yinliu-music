# 安全发布手册

本手册用于把通过验收的音流源码从本地私有仓库发布为公开仓库，并制作可校验的 Android Release 包。**发布者必须亲自确认测试通过、工作区干净、签名密钥不在仓库内。**

## 1. 发布门禁（全部勾选后才推送/公开）

- [x] 同源 Release 候选在 MuMu 完成全量回归，最终包 `590C…` 针对关键路径复验：扫描、浏览、歌单副本、ABCBC、播放/通知、随机/循环、历史、标签即时刷新、冷重启恢复。证据和未测项见 [`QA_REPORT.md`](QA_REPORT.md)。
- [x] Gradle 8.9 `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` 成功；JUnit `6 tests / 0 failures / 0 errors`，Android Lint `0 errors / 7 warnings`。本机用同版已安装 Gradle；Wrapper 发行包网络下载在本环境受限。
- [x] 安全审计与最终增量复核通过，无未解决发布阻断项；实际产物只含预期权限，无网络权限。
- [x] `git status --ignored` 核对 `local.properties`、外部签名目录、构建目录、验收证据、日志与内部审计未跟踪。
- [x] 对完整提交历史扫描敏感模式与路径，最终工作树/暂存树均核对；真实签名材料只在仓库外。发现真实凭据时应先撤销/轮换，再改写历史，不能只删当前文件；工具命中用户名或 `com.yinliu.music` 包名不等于秘密，应逐一核实。
- [x] 确定 Apache-2.0 原创许可证，记录第三方许可与离线分发说明。

多轮提交后复查全部历史与索引的示例：

```powershell
git grep -n -I -E "(BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY|ghp_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,}|AKIA[0-9A-Z]{16})" $(git rev-list --all)
git ls-files | Select-String -Pattern "local\.properties|keystore\.properties|\.jks$|\.keystore$|^qa-evidence/|\.log$"
```

## 2. 构建与签名 Release

以下命令仅在本机执行。随机强口令只写入密码管理器与被忽略的 `keystore.properties`，不要发到聊天、Issue、构建日志或提交。

```powershell
# 示例：先确认 keytool 来自 JDK 17；为新的发布身份生成一次密钥库
$keytool = (Get-Command keytool).Source
& $keytool -genkeypair -keystore signing\release.jks -alias yinliu-release -keyalg RSA -keysize 4096 -validity 10000 -storetype PKCS12
# 按提示设置 store/key 口令与证书主体（可用通用组织名，不必填真实住址）
# 将 storeFile / storePassword / keyAlias / keyPassword 写入根目录 keystore.properties
.\gradlew.bat clean :app:testDebugUnitTest :app:lintDebug :app:assembleRelease --console=plain
& "$env:ANDROID_HOME\build-tools\35.0.0\apksigner.bat" verify --verbose --print-certs app\build\outputs\apk\release\app-release.apk
Get-FileHash app\build\outputs\apk\release\app-release.apk -Algorithm SHA256
```

- 没有 `keystore.properties` 时 `assembleRelease` 只产出未签名包；要分发可安装的正式包，必须配置本地签名。不要为了“能安装”把私钥或口令提交到仓库。
- Release 密钥用于同一应用后续升级，必须长期安全保管；遗失后无法用新密钥覆盖安装旧版本。
- 构建可复现性受工具链/依赖缓存影响；发布页同时给出源码标签、版本号、JDK/Gradle/AGP 版本、APK SHA-256 与签名证书 SHA-256。

### 分发前依赖许可核对

本项目原创代码为 Apache-2.0。主要第三方库：AndroidX/Compose/Media3/Room/Hilt/Coil/DocumentFile/Palette（Apache-2.0），Guava（Apache-2.0），Kotlin/Coroutines（Apache-2.0），mp3agic（按其 POM/上游许可证保留声明）。发布二进制时附带本仓库 LICENSE、README、SECURITY 及相应第三方 NOTICE/许可文本，不删除依赖内的版权头。该清单是工程提示，不替代针对具体版本的法律审查。

## 3. 先私有推送

1. 在 GitHub 新建仓库（建议名 `yinliu-music`），可见性先选 **Private**；不勾选自动生成 README/LICENSE/gitignore，避免无关首次提交。
2. 认证只从终端输入、凭据管理器、SSH agent 或 CI 加密 Secret 获取。不要把 PAT 写入命令历史、remote URL、源码或 Issue。HTTPS 可用 Git Credential Manager 的浏览器授权；SSH 用仓库 Deploy key（写权限、仅此仓库）或账户已有 key。
3. 本地首次提交后推送到私有仓库主分支。确认远端只有预期提交、文件数、许可证与源码；Actions/构建日志未包含秘密。
4. 在私库中完成 Release 候选包测试。若私库套餐支持，可提前启用安全功能；很多账户要等公开后才有免费的 Secret scanning / Push protection。

```powershell
git status --short
git remote -v
git push -u origin main
```

## 4. 切公开前的 Security 设置

GitHub 的界面名称可能随版本调整，以仓库 **Settings → Code security / Security & analysis** 实际显示为准：

| 功能 | 建议 | 说明 |
| --- | --- | --- |
| Private vulnerability reporting | 开启 | 让研究者通过 Security Advisory 私密报告，与 SECURITY.md 对应 |
| Dependabot alerts | 开启 | 依赖有公告时告警；配合仓库内 `.github/dependabot.yml` 的 Gradle 周检查 |
| Dependabot security updates | 开启 | 自动创建安全升级 PR，合并前仍跑测试与 lint |
| Secret scanning | 开启 | 公开仓库一般免费；若账户/仓库类型有差异，以界面/API实际状态为准 |
| Push protection | 开启 | 在推送前阻止已知 token 模式；不要把绕过记录当作正常流程 |
| CodeQL / Actions 权限 | 按需 | 若启用工作流，设置最小 `permissions: contents: read`，不执行不受信 PR 的签名步骤 |

命令行可用于核实登录账户与仓库状态（按实际 owner/repo 替换；输出只含状态，不打印 token）：

```powershell
gh auth status
gh repo view OWNER/yinliu-music --json visibility,isPrivate,url
gh api repos/OWNER/yinliu-music --jq '{visibility, private, security_and_analysis}'
gh api --method PATCH repos/OWNER/yinliu-music -f 'security_and_analysis[secret_scanning][status]=enabled' -f 'security_and_analysis[secret_scanning_push_protection][status]=enabled'
```

至少确认 Dependabot alerts 与 Secret scanning 状态为 enabled；若套餐/API 返回不支持，界面明确记录，不要在公开仓库未开启时虚称已启用。启用后再扫描一次私库全部历史与已上传 Release 资产。

## 5. 切换公开与发布 Release

1. 最后核对私有仓库测试/审计门禁；确认没有真实密钥、隐私数据或带个人路径的日志。
2. Settings → General → Danger Zone → **Change repository visibility → Make public**，按 GitHub 要求确认仓库名。
3. 立即复查 Code security：Dependabot alerts、Secret scanning、Push protection 都为启用；检查默认分支保护/标签保护（禁止随意覆盖 Release tag）。
4. 在 **Releases → Draft a new release** 创建 `v1.0.0` 标签；正文列功能、验证环境、已知限制、安装说明与升级签名指纹。先保存草稿，不上传调试签名/未核验包。
5. 上传最终 Release APK、对应源码（GitHub 自动的 tag archive 即可）与 `SHA256SUMS.txt`；下载附件重新计算校验和，与本地一致后发布。`app-debug.apk` 仅作调试验收产物，不作为正式安全分发包。
6. 发布后从干净目录克隆公开仓库，按 README 重新构建/测试，核对 `git log`、许可证、SECURITY.md 及 Release 校验和。发现问题先下架资产/私密处理，不在公开 Issue 贴敏感日志。

## 6. 本机执行状态记录

本次实际状态（2026-12-15）：

- **已完成**：签名 Release 构建及 v2 校验、JUnit/Lint、MuMu 最终候选实测、源码安全与发布卫生检查、本地 Git 提交。最终 APK SHA-256 为 `590CD421EE10D9C8E1F0CF7CBA6DC0F0BD6947D8E3F5C2477FAC9AF8451CD73E`。
- **尚未执行**：本环境没有 GitHub 登录凭据，未创建远端、未推送、未上传 Release 资产、未实际切换仓库公开，也未在 GitHub 平台开启 Dependabot alerts / Secret scanning / Push protection。三个工作流 Action 已固定经官方标签接口核验的完整 SHA，但未在 GitHub 云端运行过；本机 Wrapper 下载失败，实际使用同版 Gradle 8.9 验证。
- 仓库所有者完成认证后，按第 3–5 节先私有推送并在平台核对安全开关，再公开；不要把本地 `.git`、`qa-evidence/`、`app/build/` 或外部 `yinliu-signing/` 打入源码分发。
