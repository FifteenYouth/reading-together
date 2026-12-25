# AGENT.md · 项目协作与边界约束

> **接手本仓库的 AI 助手请最先完整阅读本文件。**

---

## 1. 严禁触碰区（最高优先级）

- **`web/` 目录是原有共读网站项目的只读归档**（Next.js + SQLite 旧站及其旧文档 `web/docs/`）。
- **除非用户在本轮对话中明确指示，否则严禁修改、重构、升级或删除 `web/` 内的任何文件。**
- **不要以 `web/` 的旧产品形态（纯共读伴侣网站）来主导或带偏新项目设计。**
- 仅当用户明确要求查阅旧后端接口 / 微信读书同步协议（例如 `web/lib/weread/*`、`web/lib/sync/*`）或明确要求扩展后端 API 时，才按指示进入 `web/` 查看或改动。

---

## 2. 当前唯一主线项目定位

- **核心主体**：一款追求极致体验、不妥协手感的**纯原生 Android 文学电子书阅读器**。
  - 技术栈：**Kotlin 2 + Jetpack Compose + 自研原生 Canvas 排版引擎**（搭配 Room / FTS5 / DataStore / Hilt / WorkManager / Coil 3）。
  - 起步平台：**先从 Android 端设备做起**，未来再按需规划 iPad / iOS 端（调研结论见 `docs/reader-evolution-notes.md`）。
- **附加能力**（服务于阅读器主体，不喧宾夺主）：
  1. **共读层**：在阅读器正文中可一键显隐书友的划线、想法、双人重合标记、防剧透遮罩与回复互动。
  2. **微信读书数据单向同步入书**（微信读书 → 本阅读器）：同步同一本书的时长（双源分桶汇总，不互相覆盖）、进度（领先时轻提示跳转）、划线与想法（文本模糊锚定入书，未匹配项进入边注抽屉兜底）。
- **书库权限体系**：
  - 公共书库中的电子书**全部由管理员上传**。
  - 管理员是一种**用户权限**，可由管理员在「我的 → 成员与权限」中动态授予或收回。

---

## 3. 设计基准与视觉资产

- **唯一视觉与交互基准原型**：[`reader-prototype.html`](./reader-prototype.html)
  - 方向：**「墨纸透霜 · macOS Liquid Glass 文学阅读器」**
  - 质感要求：高度还原 macOS 毛玻璃层次、简约、高级、克制、文艺气质；默认宣纸浅色，一键切换墨夜深色；延续 `Noto Serif SC` + `LXGW WenKai` + `Cormorant Garamond`（等高衬线数字）与 6 色灯火代表色。
  - 核心 5 页面：书架页、书库页（含管理员上传权限）、书籍详情页、正文阅读页（含点击屏幕中央呼出的 macOS 毛玻璃设置 UI）、用户主页（含权限管理面板）。
- **调研与路线记录**：[`docs/reader-evolution-notes.md`](./docs/reader-evolution-notes.md)

---

## 4. 本机环境与硬盘红线（2026-12-24 实测）

- 本机磁盘剩余空间：**C 盘仅剩 ~21 GB（极度紧张）**、D 盘 ~141 GB、E 盘 ~587 GB。
- **严禁在 C 盘默认安装 Android SDK、Android 模拟器（AVD）、Gradle 缓存或 WSL2。**
- 所有开发工具与缓存（`ANDROID_HOME`、`GRADLE_USER_HOME`、`JAVA_HOME` 等）必须放置于 **E 盘或 D 盘**。
- **已完成阶段 0 便携工具链部署（2026-12-24）**：
  - `JAVA_HOME` = `E:\AndroidDev\jdk-21`
  - `ANDROID_HOME` / `ANDROID_SDK_ROOT` = `E:\AndroidDev\sdk`（含 `platform-tools`、`platforms/android-35`、`build-tools/35.0.0`）
  - `ANDROID_USER_HOME` = `E:\AndroidDev\.android`
  - `GRADLE_USER_HOME` = `E:\AndroidDev\gradle-home`
  - 全部编译与装机统一调用 `android/run-android.ps1`（默认直连 `settings.gradle.kts` 中的阿里云/腾讯云国内镜像；如需本地代理加 `-UseProxy`；安装并启动真机加 `-Install`）。
- **版本交付与真机测试铁律（必做）**：
  - 用户每次测试版本时，习惯直接双击 [`android/双击安装到手机.bat`](./android/双击安装到手机.bat)（调用 [`android/install-only.ps1`](./android/install-only.ps1)）推送 APK 到真机。
  - **每次完成 Android 代码改动后，交付前必须执行 `android/run-android.ps1 -Task assemblePreview` 刷新 `app-preview.apk`**，确保用户双击推送脚本即可直接测试最新版本（勿只编 `assembleDebug` 而把 `app-preview.apk` 留在旧版本）。
  - 若用户需要直接一键重编并推送，对应脚本为 [`android/双击编译并安装.bat`](./android/双击编译并安装.bat)（`run-android.ps1 -Task assemblePreview -Install`）。
  - `install-only.ps1` 应自动比较 `app-preview.apk` 与 `app-debug.apk` 的修改时间并推送**最新**构建产物，防止误推旧包。
- 优先使用**实体安卓手机 USB 调试**，不安装重型 Android 模拟器（既省 15–20 GB 空间，也能验证真实 120Hz 手感）。
  - **基准测试真机（已跑通阶段 0 直装启动）**：vivo S15 Pro（`vivo V2207A` / `PD2207`）· Android 14（API 34）· OriginOS 4 · `1080×2376` / `480 dpi`（**逻辑视口 `360 × 792 dp`**，120Hz E5 3D 曲面 AMOLED）——阶段 1/2 排版与 3 列封面需按 **`360 dp` 宽度**精细适配，阅读正文左右留白默认 ≥ `22 dp` 以避开曲边反光。

---

## 5. 目录规划约定

```text
reading together/
├─ AGENT.md                        # 本文件：项目边界与开发约束（必读）
├─ AGENTS.md                       # 入口索引（指向 AGENT.md）
├─ reader-prototype.html           # 移动端阅读器高保真 HTML 原型（唯一视觉/交互基准）
├─ docs/
│  └─ reader-evolution-notes.md    # 新阅读器演进调研、iPad 开源方案与硬盘记录
├─ android/                        # （待建）纯原生 Kotlin + Jetpack Compose 阅读器工程
└─ web/                            # 原共读网站项目归档（只读冻结，未经明确指示勿动）
```
