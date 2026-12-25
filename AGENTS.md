# AGENTS.md

开始任何工作前，请先阅读并严格遵守根目录下的 [`AGENT.md`](./AGENT.md)。

要点速览：
- `web/` 是原有共读网站项目的归档，**未经用户明确指示，严禁修改或受其旧定位影响**。
- 当前唯一主线是**纯原生 Android（Kotlin + Jetpack Compose + 自研原生 Canvas 排版引擎）文学电子书阅读器**，视觉与交互基准为 [`reader-prototype.html`](./reader-prototype.html)。
- 本机 **C 盘空间极度紧张（约 21 GB）**，所有 Android SDK / Gradle 缓存必须放到 **E 盘或 D 盘**，优先真机调试。
- **真机测试交付约定**：每次改完 Android 代码后，交付前必须跑 `android/run-android.ps1 -Task assemblePreview` 更新 `app-preview.apk`，确保用户直接双击 `android/双击安装到手机.bat` 即可推送测试最新版本。
