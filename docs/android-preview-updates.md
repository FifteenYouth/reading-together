# Android 测试频道与更新交付

## 与正式安装分开

公开测试频道只用于 `com.readingtogether.reader.preview3`（V5 测试版的同一应用身份），用于手机持续验收。普通 `debug`、`preview`、`release` 构建默认不启用自动更新，也不声明安装其他 APK 的权限。正式应用 `com.readingtogether.reader` 和此前其他隔离预览包不受影响。

首次启用更新的版本为 `0.2.4`（versionCode 6）；`0.2.5`（versionCode 7）是保持同一包名/签名的启动稳定性修复，必须由 V5 相同的测试签名私钥打包。因此已经安装 V5 `.preview3` 的手机可以不卸载、保留本机书架和阅读数据，直接安装该版本；下一次才可由应用自己取得更新。0.2.8 起桌面名称为 Verso，更新资产沿用原文件名，原 `.preview3` 包名、安装数据与签名身份保持不变。旧 `.preview` 或正式版不会被这个频道覆盖。私钥仅保存在受控的仓库外位置，不能加入 Git、GitHub Release、公开 CI，也不应以新生成的 debug 证书替代。发布脚本会严格核对已安装测试频道的证书指纹。

## 从 GitHub 获取更新

更新源固定于公开仓库 `FifteenYouth/reading-together` 的 GitHub 最新正式 Release（非草稿、非 GitHub prerelease、非任意地址，无 GitHub 私人令牌）。每个 Release 包含同一组资产：

- `Vreso-preview.apk`：确切构建的签名 APK。
- `Vreso-preview.json`：用于设备端判定版本与内容的 UTF-8 JSON；见下文。
- `Vreso-preview.apk.sha256`：可供手工检查的 SHA-256 校验文件。

JSON 格式固定：`schemaVersion` 为 `1`，`assetName` 为 `Vreso-preview.apk`，`packageName` 为上述包名，`versionCode` 为严格递增的整数，`versionName` 为显示版本，`size` 为字节数，`sha256` 为完整 APK 的 64 位十六进制摘要。Release tag 必须匹配 APK 内 `versionName`（例如 `v0.2.4`）。不得覆盖或重新使用旧版本号：安全更新必须发布新 tag 和更大的 `versionCode`；旧版签名和版本检查不允许降级。

设置 → 应用更新提供当前版、发现的新版、下载进度、自动更新开关以及手动检查、重试和取消。测试频道默认启用，应用前台空闲时检查，按六小时周期寻找更新；下载在后台 I/O 执行，不因阅读中的普通触控弹出安装页面。实际提交给安装器前需要退出阅读、关闭编辑/模态界面、保持短暂空闲，并等待原先已经发起的本机阅读进度、划线和偏好写入结束。如果系统要求交互，等待用户进入设置页面主动打开系统权限/确认。自动流程不使用 Accessibility、ADB、root 或设备管理权限。关闭开关不阻止手动检查与更新。

安全验证不是仅看 GitHub tag：设备端检查固定仓库 HTTPS 下载地址及可信资产跳转、资产元信息和摘要、清单和 APK 实际字节、APK 包名/版本以及签名证书均与当前安装的测试应用匹配，再交给 Android `PackageInstaller` 自身的签名验证。验证失败时不能安装；不会发送书籍、用户账户、服务器 URL 或 API Key 至 GitHub。

Android 31+ 使用系统支持的 `PackageInstaller.SessionParams.setRequireUserAction(USER_ACTION_NOT_REQUIRED)` 请求无交互**自更新**，而不是模拟用户点击或取得设备管理权限。Android 版本、当前安装来源权限、目标 SDK、系统及厂商的安全策略均能影响最终结果；仍可能要求在系统安装界面确认，或先开启本应用的未知来源安装权限。用户应在系统界面明确授权，应用不得规避、反复强制弹层，也不能在读书中突然重启。参阅 [Android PackageInstaller.SessionParams](https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams#setRequireUserAction(int))、[GitHub Releases API](https://docs.github.com/en/rest/releases/assets)。

## 发布测试包

1. 在现有 PR 完成 Android、原生测试、server 回归；合并后在测试签名仍可用的受控开发环境，用准确的合并树构建。无需从用户手机取得证书，也不向测试签名私钥以外的任何服务提供密钥。
2. 在 `android/` 内运行（SDK/JDK/Gradle/AVD 缓存按 `AGENT.md` 放置于 D/E 或云工作区；`ANDROID_USER_HOME/debug.keystore` 必须是原有且位于仓库外）：

   ```bash
   ./gradlew -PisolatedPreview=true -PpreviewSuffix=.preview3 -PpreviewUpdateChannel=true :app:assemblePreview
   ```

   如密钥位于另一个受控的仓库外路径，可显式传入 `-PpreviewSigningStore=<绝对路径>`，不可提供随机生成的新密钥。Windows 对应使用 `gradlew.bat` 或设置好便携 SDK 环境再调用 Gradle。原有的 `run-android.ps1 -Task assemblePreview` 仍然用于一般本机预览，不默认启动发布测试频道。
3. 用 SDK Build Tools 35.0.0 的 `apksigner` 和 `aapt2` 验证签名、包名、versionCode/tag、权限和 APK 完整性，并原子生成上述资产（需要 Python 3.11+）：

   ```bash
   python3 tools/package-preview-release.py \
     --apk app/build/outputs/apk/preview/app-preview.apk \
     --tag v0.2.8 --out /path/outside/repo/v0.2.8
   ```

   不接受原有正式/普通预览包、签名不同的 APK、旧版本、调试包、损坏包或已存在的目标目录。CI 使用独立生成的普通预览证书，只做回归和构建，不能生成正式更新资产。脚本仅校验及生成文件，绝不上传、发版、部署服务器。
4. 从已验收合并树创建 `v0.2.8` 对应的 GitHub Release，先上传三件文件并核对远端资源名称、字节数与 SHA-256，再公开（GitHub 的 `latest` 需指向此正式 Release）。版本号更新时相同流程。服务端新书评等接口若需部署，应单独实施；APK Release 不会更新服务器。
5. 手机上确认一次应用版本、同一签名覆盖安装及数据保留、开启设置中的自动更新。 下一版本实际发布后，测试无交互自更新及系统要求交互时的确认路径（两种结果都应明确记录）。无真实手机时，不能从模拟器测试声称完全静默或通过厂商所有策略。
