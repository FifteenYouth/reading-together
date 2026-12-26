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
  - 权限分三级：普通成员（`is_admin=0`）、普通管理员（`is_admin=1`，只能上传和管理**自己上传的**公共书籍、管理邀请码）、超级管理员（`is_admin=2`，首个注册用户自动获得，可管理全站书库、修改成员权限、删除成员）。
  - 角色授予/收回与删除用户仅超级管理员可在「我的 → 成员与权限」操作（或在服务器执行 `server/src/grant-super.ts`）。
- **书友与共读**：同一云端书房的成员默认互为书友；只有书友之间才能看到彼此的共读、加入共读轮次和互发私信。任一方屏蔽对方即双向解除书友可见与互动。

---

## 3. 设计基准与视觉资产

- **当前 Android 设计基准**：参见 [页面架构、原生 iOS 液态玻璃与本机导入的验收约定](./docs/android-design.md)。保持书架/书库/我的三项及次序；其余以书本优先、现代文学气质、全 UI 中性无衬线字体（真实正文保留读者选定字体）、「精装书页 × 液态玻璃」的柔和米白纸纤维肌理与暖墨色、居中悬浮导航、按任务构图的圆润分组和紧凑信息密度、保留自然比例、极细圆角及接触影的原图封面、真实 Mochi v0.7.0 控件及独立采样液态玻璃为准。不可只改色或缩小所有组件、不可又退回裸直线列表或每行堆一个大胶囊。默认跟随系统外观并保留手动明暗偏好；冷启动保留可跳过的三层标志折叠动效。UI 修改须优先检查实际生产 Compose 360×792dp 渲染图。个人档案自 0.2.7 起在不改变主用户名字体的前提下，使用单独字体层级和浅深墨色展示账号名与楷体/花体斜体签名，管理员标志紧邻主用户名；不在首页堆砌统计口径说明。
- **阅读排版与统计约定**：正文排版字距以真实 glyph/UTF-16 锚点计算，拖动滑块只更新即时编辑预览，松手后异步重排；旧页按旧几何持续显示，按逻辑字符位置原子换页，不因设置刷新重置进度。阅读器明暗跟随应用，无独立冲突的夜间模式；元数据用中性无衬线，不改变正文所选字体。个人档案的灯页本机读时独立历史累计；微信读书只汇总当前仍在书架的确切书目（隐藏不等于移出），移出/重加不删除历史，禁止用全局逐日微信读书总量替代书架总量，历史热力图与连续七日逐书记录不因移出书架删除；详情页连续显示七天各日，图表只定位。旧版仅有每日合计时保留未分书时长，不凭空分配；对微信读书/云端数据区分实际零值与未获取，保留成功来源，不能因部分失败覆盖已确认记录。详见 [设计及验收说明](./docs/android-design.md)。
- [早期 HTML 原型](./reader-prototype.html) 作为历史参照，不是需要逐页照搬的样式表。保留原生阅读引擎、原有账户/书库权限和显式同步边界。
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
  - **公共 `.preview3` 测试更新频道**仅在显式启用且使用既有测试签名时构建，按 [Android 测试频道与更新交付](./docs/android-preview-updates.md) 生成 GitHub Release 资产；默认本机构建保持原约定，不发布普通或随机签名的 APK。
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
├─ reader-prototype.html           # 移动端阅读器早期 HTML 原型（历史参照）
├─ docs/
│  └─ reader-evolution-notes.md    # 新阅读器演进调研、iPad 开源方案与硬盘记录
├─ android/                        # （待建）纯原生 Kotlin + Jetpack Compose 阅读器工程
└─ web/                            # 原共读网站项目归档（只读冻结，未经明确指示勿动）
```
