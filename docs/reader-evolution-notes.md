# Reading Together · 移动端阅读器演进调研与路线记录

> 记录日期：2026-12-24  
> 状态：调研与方向沉淀（不替代现有 `docs/native-app-plan.md`，用于记录向「阅读器主体 + 共读附加」转型的关键结论）

---

## 1. 产品定位调整（核心共识）

- **主体定位**：一款有文学质感、专注阅读体验的移动端电子书阅读器（延续现有墨夜 / 宣纸双主题、`Noto Serif SC` + `Cormorant Garamond`、6 色灯火等视觉资产）。
- **附加能力**：
  - **共读功能**：在阅读器正文中看到共读书友的划线、想法、重合标记、防剧透遮罩与回复互动。
  - **微信读书数据同步入书**：**单向同步（微信读书 → 本阅读器）**，把用户在微信读书上阅读同一本书的**时长、进度、划线、想法**同步进本阅读器对应的书中。
- **启动策略**：先从 **Android 端设备**开始做起，延续从 **HTML 项目原型页**起步的开发习惯，同时保留后续平滑兼顾 **iPad** 的架构空间。

---

## 2. 阅读器 + 微信读书同步的核心技术结论

### 2.1 书源与同步边界
- 微信读书 Agent API Gateway **不提供书籍正文**，且项目开发文档第 7 节已明确记录协议禁止抓取 / 永久存储微信读书正文。
- **落地方案**：本阅读器正文来自用户**自行导入的自有电子书**（优先 **EPUB** 流式排版，TXT 次之；PDF 仅适合弱交互浏览）。
- **同步方向**：微信读书 Gateway 无写接口，因此只能做到 **微信读书 → 本阅读器** 的单向导入与汇总。

### 2.2 微信读书划线 / 想法锚定入书（核心难点）
- 微信读书返回的定位字段是 `chapterUid` + `range`（如 `"393-401"`）+ `markText` / `abstract` + `chapterTitle`，属于微信读书内部版本偏移，**不能直接套用到用户自导入的 EPUB**。
- **解法：文本模糊锚定（Text-Quote Anchoring）**：
  1. **章节粗匹配**：将 `chapterTitle` / `chapterName` 与 EPUB 目录做规范化匹配（去空白、统一数字与标点），锁定候选章节（找不到则回退全书搜索）。
  2. **正文精定位**：对 EPUB 章节纯文本归一化，先精确子串匹配 `markText` / `abstract`；遇标点或少量字词差异时用模糊滑窗匹配（可复用 `lib/sync/dedupe.ts` 里的 bigram 相似度思路），计算出 EPUB 内的 `epubCfi` 或 `(chapterHref, startOffset, endOffset)` 并缓存入库。
  3. **兜底不丢数据**：因版本/译本差异无法精准定位的条目，归入本章侧边「微信读书边注抽屉」展示，并支持后续手动重绑。

### 2.3 时长与进度的双源合并
- 现有 `daily_stats` 假设时长全来自微信读书；如果直接共用字段，下次同步微信读书 `readinfo` 时会覆盖本阅读器产生的时长。
- **时长改造**：按来源分桶——保留 `weread_seconds`（仅同步更新），新增本阅读器心跳记录 `reader_seconds`（活跃阅读时每 ~30 秒上报，切后台/静默暂停），总时长汇总为 `weread_seconds + reader_seconds`。
- **进度合并**：分别记录微信读书进度与本阅读器定位（`epubCfi` + 百分比）；展示进度取最新活跃或较大值，若微信读书进度明显领先，打开书时提示是否跳转到对应章节。

### 2.4 Web 阅读器引擎推荐
- 优先选用 **`foliate-js`**：现代开源电子书引擎（支持 EPUB / MOBI / AZW3），原生支持分页/滚动、横屏双页、CFI 定位、自定义 SVG Overlay 渲染多层划线，便于无缝接入墨夜 / 宣纸双主题与 6 色灯火。

---

## 3. iPad 端兼容方案（无 Mac、无 \$99 Apple Developer 账号）

### 方案对比

| 方案 | 技术组合 | 优势 | 限制 / 成本 |
| --- | --- | --- | --- |
| **方案 A：离线优先 PWA**（最省心） | 现有 Next.js（已有 `app/manifest.ts` `standalone` 与 `viewportFit: "cover"`）+ `foliate-js` + IndexedDB / Service Worker | \$0 成本、永不过期、零配对；iPad Safari「添加到主屏幕」即独立全屏 App，支持横屏双页、离线缓存及 iOS 16.4+ Web Push；一套代码通吃手机 / iPad / 桌面 | 依赖 HTTPS 部署；需细调 WebKit 长按选字与翻页防误触 |
| **方案 B：Web 核心 + Capacitor 原生壳 + SideStore** | 同一套 Web 阅读器代码 → Capacitor 打包 Android APK；iOS 由 GitHub Actions `macos-latest` 打未签名 `.ipa` → SideStore 私有源 | 保留单套前端代码，同时获得原生文件导入与沙盒持久化（不怕 Safari 回收缓存）；同样可并存 PWA 入口 | iPad 首次需配置 SideStore + StosVPN；私有仓库 Actions macOS 分钟数受 10x 计费限制 |
| **方案 C：纯原生 SwiftUI + `xtool` / Actions + SideStore** | SwiftUI + `Readium Swift Toolkit`，开发期用 `xtool` 或云端 Actions 出 `.ipa` → SideStore 续签 | 最强原生手势、排版与选字体验 | 需维护多套 UI，调试与环境成本最高 |

### 3.1 跨平台 iOS 构建工具：`xtool`（`xtool-org/xtool`）
- **定位**：开源跨平台 Xcode 替代 CLI，可在 **Linux 或 Windows（WSL2）** 上用 SwiftPM 编译、签名并通过 USB（Windows 下需 `usbipd-win` + `usbmuxd`）直接部署到实体 iPhone / iPad。
- **前提**：`xtool` 不自带闭源 SDK，需用户自行用 Apple ID 下载官方 `Xcode.xip`，运行 `xtool setup` 流式提取构建出 `darwin.artifactbundle`。
- **相比 GitHub Actions（`macos-latest`）的优势**：
  - **本地增量编译与 USB 直装**：改代码到真机验证秒级/十几秒，远快于 Actions 的 5–10 分钟/次；
  - **免费且无次数限制**：GitHub 免费账号私有仓库每月 2000 分钟 Linux 额度，但 **macOS 按 10 倍计费（实际仅约 200 分钟/月）**；
  - **实时类型检查**：本地有真实 iOS SDK，VS Code + SourceKit-LSP 可即时补全与报错。
- **局限**：无 iOS Simulator 与 Xcode Preview（必须连真机）；仅支持 SwiftPM 工程，不支持 `SwiftData` 等闭源宏，复杂 `.xcassets` 支持较弱。

### 3.2 免开发者账号全自动自签生态
- **`SideStore`（`SideStore/SideStore`）+ `StosVPN` + iOS 快捷指令**：
  - 仅首次安装需电脑导入一次配对文件（`.devicepairing`），之后完全脱离电脑。
  - 通过本地回环 VPN（`StosVPN`，已替代早期 WireGuard）在设备内完成签名通信。
  - 配合 iOS「快捷指令」定时自动化（开启 `StosVPN` → 等待 5–10 秒 → 执行 SideStore 刷新所有应用 → 关闭 `StosVPN`），实现 7 天签名无感自动续签。
  - 支持自定义 **私有源 JSON（`source.json`）**，可结合 GitHub Releases + Actions 自动更新清单，在 SideStore 内一键更新 App。
- **`LiveContainer`（内嵌 SideStore 整合版）**：用于突破免费 Apple ID 每台设备最多 3 个自签 App 的上限。
- **易混淆工具区分**：
  - **`AltStore`**：SideStore 上游，但必须依赖同局域网内常开的电脑端 `AltServer` 才能自动续签。
  - **`Feather`**：现代设备端签名器，主要面向已有付费/企业 P12 证书的用户，免费 Apple ID 下不支持类似 SideStore 的自动 7 天续签。

---

## 4. 本机硬盘现状与避坑记录（2026-12-24 实测）

| 盘符 | 已用 | 剩余 | 备注 |
| --- | --- | --- | --- |
| **C 盘** | 131.50 GB | **21.18 GB** | **非常紧张，严禁默认存放 WSL2 / SDK / 模拟器** |
| **D 盘** | 159.05 GB | 140.95 GB | 可用于开发环境与 SDK |
| **E 盘** | 344.06 GB | 587.44 GB | 最充裕，首选存放大体积环境与缓存 |

- **`xtool` 磁盘账单**：
  - 安装峰值需 **≥ 25–30 GB**（WSL2 Ubuntu ~1.5–2 GB + Swift 工具链与 `xtool` ~2–3 GB + `Xcode.xip` ~10–12 GB + 解压临时缓存 + `.build` 缓存）。
  - `xtool setup` 成功生成 `darwin.artifactbundle`（~2–4 GB）后，**可安全删除原始 `Xcode.xip`**，常驻约 **7–12 GB**。
- **硬约束与避坑**：
  - WSL2 虚拟磁盘 `ext4.vhdx` 默认在 C 盘且**只涨不缩**，C 盘 21 GB 直接跑 `xtool setup` 必爆盘。
  - 若未来启用 WSL2 或 Android SDK，必须全部放至 **D 盘或 E 盘**（例如 `wsl --manage <Distro> --move E:\WSL\<Distro>`，`Xcode.xip` 下载到 E/D 盘经 `/mnt/e/...` 读取；Android SDK 也通过环境变量指向 D/E 盘，且尽量用真机调试避免占空间的重型模拟器）。

---

## 5. 安卓端起步路线：继续从 HTML 项目原型页开始

### 5.1 核心思路
- **完全可行，且最稳妥、最省 C 盘**：延续现有 `reading-together.html` 的单文件原型开发习惯，新建移动端尺寸优先的阅读器原型页（如后续规划的 `reader-prototype.html`）。
- **原型结构**：主体是阅读器（书架、沉浸式正文阅读、排版/主题/翻页设置、选字划线、章节目录），附加可开关的「共读」层（书友划线与想法浮层、重合标记、防剧透、回复）以及「微信读书同步」状态与跳转提示入口。

### 5.2 调试与打包衔接路线
1. **原型设计与调试阶段（零安卓环境依赖）**：
   - 在电脑 Chrome / Edge 开启移动端设备视图（DevTools）调试布局与交互；
   - 通过局域网地址（同 Wi-Fi）在实体安卓手机浏览器上直接真机体验触控、字号、翻页手势与深浅主题。
2. **落地打包阶段（二选一）**：
   - **路线 1（推荐）：HTML 原型 → Web / Next.js + Capacitor 打包 APK**
     - 原型不是一次性废稿，可逐步演进为真实应用（接 `foliate-js` + 后端 API / IndexedDB）。
     - 可直接使用 **GitHub Actions 免费 Linux Runner（每月 2000 分钟、1x 计费）云端自动构建 APK**，本机甚至无需安装 Android Studio 与 SDK，下载 `.apk` 传到手机即可安装。
     - 同一套代码天然兼顾未来的 iPad 端（PWA 或 Capacitor + SideStore）。
   - **路线 2（备选）：纯原生 Kotlin + Jetpack Compose**
     - HTML 原型作为视觉与交互基准稿，照着原型实现 Compose UI。
     - 调试使用实体安卓机 USB 调试（不用模拟器），Android SDK 安装至 D / E 盘。
