# Reading Together · 双端纯原生 App 开发计划书

> 版本：v1.0 · 2026-12-22  
> 目标：**iOS / iPadOS（SwiftUI）+ Android（Kotlin / Jetpack Compose）** 100% 复刻现有 Web 端全部功能与文学质感，现有 Next.js 后端与 SQLite 数据库作为唯一数据源直接复用。

---

## 1. 目标与范围

### 1.1 目标
1. 完整复刻当前 Web 端（`reading-together`）全部功能、数据模型、深浅双主题（墨夜 / 宣纸）、6 色灯火代表色和动效质感。
2. 充分适配 **iPhone、iPad（横竖屏双栏）、Android 手机与平板**。
3. 支持后续无限扩展成员（不写死双人），保留所有注册用户默认互为书友的逻辑。
4. 现有后端 `/api/*`、微信读书 Gateway 同步服务与 SQLite 数据**零重写、直接复用**。

### 1.2 非目标（本计划首版不做）
- 不替换或迁移现有服务端数据库与定时同步服务。
- 不抓取或缓存书籍正文，不往微信读书回写任何数据。
- 首版不做离线全文编辑与复杂 CRDT 同步（可作为二期增强）。

---

## 2. 整体架构与目录规划

建议沿用同一仓库或建立清晰的子目录结构：

```text
reading-together/
├─ app/ · components/ · lib/ · styles/   # 现有 Web + 统一后端 API
├─ docs/
│  ├─ hero-prompts.md                    # 分类型首屏背景提示词库
│  └─ native-app-plan.md                 # 本计划书
├─ apps/
│  ├─ android/                           # Kotlin + Jetpack Compose（手机 & 平板）
│  └─ ios/                               # SwiftUI（iPhone & iPad 原生双栏）
└─ .github/workflows/                    # 可选：iOS macOS 云端构建工作流
```

```mermaid
flowchart LR
  AND["Android App<br/>(Kotlin + Compose)"] -- "HTTPS + Bearer Token" --> API["现有 Next.js 后端<br/>/api/*"]
  IOS["iOS / iPadOS App<br/>(SwiftUI)"] -- "HTTPS + Bearer Token" --> API
  WEB["Web 端"] -- "HTTPS + HttpOnly Cookie" --> API
  API --> DB[("SQLite<br/>(reading-together.db)")]
  API --> SYNC["SyncService"]
  SYNC --> WR["微信读书 Agent Gateway"]
```

---

## 3. 阶段 0：后端原生化适配（约 1–2 天）

在写原生端代码前，只需对现有后端做极小的兼容扩展（**不影响 Web 端**）：

1. **双模式会话鉴权（`lib/auth/session.ts`）**
   - 保持 Web 端 `HttpOnly` Cookie 逻辑不变。
   - 新增识别请求头 `Authorization: Bearer <token>`，复用同一张 `sessions` 表（库内仍存 `sha256(token)`）。
   - `POST /api/auth/login` 与 `POST /api/auth/register` 在返回 JSON 中可选附带 `token`（原生端通过 Header `X-Client: native` 声明时返回，避免暴露给 Web JS）。
2. **安全存储与永久登录态**
   - 服务端 `sessions.expires_at` 保持 10 年（永久有效）。
   - Android 使用 **EncryptedSharedPreferences / Keystore**，iOS 使用 **Keychain** 存储 Token。
3. **API 契约清单（双端共用，与现有路由 1:1 对应）**

| 分类 | 方法 & 路径 | 说明 |
| --- | --- | --- |
| 认证 | `POST /api/auth/login` | 登录（账号不区分大小写） |
| 认证 | `POST /api/auth/register` | 注册（支持选 6 色灯火） |
| 认证 | `POST /api/auth/logout` | 退出并销毁服务端会话 |
| 个人 | `PATCH /api/me/profile` | 修改昵称、头像字、签名、6 色代表色、自动导入想法开关 |
| 个人 | `POST /api/me/avatar` | 上传头像（`multipart/form-data`，≤ 4MB） |
| 个人 | `GET /api/avatars/:filename` | 获取已上传头像图片 |
| 个人 | `PUT / DELETE /api/me/weread` | 连接 / 断开微信读书 API Key |
| 个人 | `DELETE /api/me/weread/data` | 一键删除本人全部微信读书导入数据 |
| 个人 | `GET /api/me`（建议新增） | 返回当前登录用户信息与连接状态 |
| 主页 | `GET /api/users/:username`（建议新增） | 返回用户主页数据（统计、26 周灯火日历、共读足迹、近期边注、书友列表） |
| 书架 | `GET /api/books/shelf` | 拉取当前登录用户本人的微信读书书架（置顶/最近优先） |
| 书架 | `GET /api/books/search?q=` | 搜索电子书（备用） |
| 轮次 | `GET /api/rounds` | 所有轮次（书脊列表） |
| 轮次 | `POST /api/rounds` | 创建轮次（含 `plannedStart`、`plannedEnd`、`discussDay`、`heroImage`、`spineColor`） |
| 轮次 | `GET /api/rounds/:seq` | 轮次总览（动态 N 位读者、统计、章节刻度、同步状态） |
| 轮次 | `PATCH /api/rounds/:seq` | 修改书目/日期/背景图/状态（`start` / `finish` / `reopen`） |
| 轮次 | `DELETE /api/rounds/:seq` | 删除未开始且无数据的轮次 |
| 边注 | `GET /api/rounds/:seq/days?before=&limit=` | 每日边注分页、空白日折叠、旧划线折叠 |
| 边注 | `POST /api/rounds/:seq/comments` | 新增留言 / 回复（单层）/ 引用 |
| 边注 | `PATCH / DELETE /api/comments/:id` | 编辑 / 软删除自己的留言 |
| 边注 | `PATCH /api/marginalia/:type/:id` | 隐藏 / 显示自己的微信读书划线或想法 |
| 同步 | `POST /api/sync` | 手动触发同步（冷却 5 分钟） |
| 同步 | `GET /api/sync/status?seq=` | 查询同步状态与上次成功时间 |

---

## 4. 全功能 1:1 复刻清单

| 模块 | 必须复刻的细节 |
| --- | --- |
| **设计系统** | 墨夜（深色）+ 宣纸（浅色）双主题手动切换与持久化；纸张颗粒质感；思源宋体 + Cormorant Garamond 字体 |
| **6 色灯火** | 枫红 `#E0745A`、灯黄 `#EBBE74`、松绿 `#79B496`、霁青 `#6DA7C9`、暮紫 `#A88BC4`、胭脂 `#D48096`（全站光环、曲线、进度条、热力图联动） |
| **品牌 Logo** | 「翻开的书页化作河流 + 两岸双灯」矢量徽标 |
| **登录 / 注册** | 同屏切换登录/注册、不区分大小写登录、选择 6 色灯火、永久保持登录 |
| **空书架引导** | 检测真实微信读书连接状态；未连接引导设置，已连接引导「开启第一轮」或「我的主页」 |
| **轮次页 Hero** | 分类型背景插画（支持按轮次切换并持久化）、缓慢推拉缩放动画、竖排书名逐字洇开、起止日期进度圆点、**Discuss Day**、**简介折叠/展开**、大号「第 N 日 / 共 M 日」、开始/完结操作 |
| **共读灯火区** | 动态 N 位读者卡片（无假 `读者 B`）、真实头像、进度环动画 + 数字滚动、累计时长（优先 `readingTime` / `totalReadingTime`）、划线/想法数、最近翻页时间、当前章节 |
| **书页之河** | 曲线路径绘制动画、章节刻度、按实际人数渲染光点与各自颜色 |
| **日日边注** | 统计条、动态图例、1 人单列 / 2 人中线双栏 / 多人兼容布局、**微信读书导出卡片虚线外框 + 来源徽章**、超过 120 字**折叠与展开全文**、防剧透遮罩、划线重合标记、回复（单层）/引用/编辑/收回/隐藏、空白日折叠、旧划线折叠、分页加载、常驻「落笔」输入框 |
| **旧书架** | 竖排书脊、悬停/按压抬起反馈、进行中/待开始标记、切换轮次平滑转场 |
| **开启新一轮** | 自动加载**本人**微信读书书架并按书名/作者筛选、自动导出书目/章节/简介、选择 **开始日期 / 结束日期 / Discuss Day**、**16:9 首屏背景缩略图选择器**、书脊配色 |
| **个人主页** | 点击头像直接**上传图片（相册/裁剪）**、代表色光环、统计条、**书友列表**（所有成员互通，点击跳转对方主页）、26 周灯火日历热力图、共读足迹卡片、近来的边注 |
| **设置页** | 资料与 6 色代表色编辑、自动展示微信读书想法开关、微信读书 API Key 校验与加密连接/断开、一键删除导入数据、最近 20 次同步记录、深浅模式、退出登录 |

---

## 5. 阶段 1：Android 纯原生（Kotlin + Jetpack Compose）

> 优势：可在当前 **Windows 开发机**直接编写、编译、调试、安装真机并打包 APK。

### 5.1 技术选型
- **语言 / UI**：Kotlin 2.x + Jetpack Compose + Material 3（关闭默认材质色，全量映射自定义墨夜/宣纸 Tokens）
- **架构**：MVVM + Clean Repository + Kotlin Coroutines / Flow
- **网络 / 解析**：OkHttp 4 + Retrofit 2 + Kotlinx Serialization
- **图片加载**：Coil 3（缓存首屏背景与头像）
- **本地存储**：DataStore Preferences（主题/缓存）+ Android Keystore / EncryptedSharedPreferences（Token）
- **动效 / 绘图**：Compose Animation + `Canvas`（进度环、书页之河贝塞尔路径生长、纸纹噪点叠加）
- **平板适配**：`WindowSizeClass`（`Compact` 手机单列 / `Medium & Expanded` 平板双栏或宽屏居中）

### 5.2 里程碑与耗时（约 3–4 周）
1. **W1（5 天）**：工程骨架、设计 Tokens、双主题、6 色动态主题、字体、网络层 + Token 鉴权、登录/注册、空书架、设置页。
2. **W2（5–6 天）**：轮次页 Hero（竖排书名组件 `VerticalInkTitle`、背景慢缩放、简介展开、Discuss Day）、动态灯火卡片 + 进度环 + `Canvas` 书页之河、旧书架。
3. **W3（5–6 天）**：日日边注（`LazyColumn` 性能调优、虚线微信读书卡片、长文折叠、回复/引用/编辑/收回/防剧透、软键盘适配「落笔」输入框）、开启新一轮（书架筛选 + 背景选择器）。
4. **W4（3–5 天）**：个人主页（`ActivityResultContracts.PickVisualMedia` 头像上传、26 周灯火日历、书友列表）、平板横竖屏精修、真机测试与签名 APK 打包。

---

## 6. 阶段 2：iOS / iPadOS 纯原生（SwiftUI）

> 说明：**代码可在 Windows 完整编写**，但编译、签名、真机安装与 TestFlight 分发需在 **macOS + Xcode**（本地 Mac 或 GitHub Actions `macos-latest` / Codemagic 云端构建）执行。

### 6.1 技术选型
- **最低系统**：iOS / iPadOS 17.0+（直接使用 `@Observable` 宏与现代 Navigation API）
- **架构**：SwiftUI + Observation + Swift Concurrency（`async/await`）
- **网络 / 图片**：`URLSession` + `Codable` + Kingfisher 或 `AsyncImage`（带磁盘缓存）
- **安全存储**：Keychain Services（永久登录 Token）+ `@AppStorage`（深浅模式）
- **动效 / 绘图**：SwiftUI `Canvas` / `Shape` + `.trim(from:to:)`（书页之河与进度环）、`.matchedGeometryEffect`（书脊与轮次切换）、`UIImpactFeedbackGenerator`（轻微触觉反馈）
- **媒体选择**：`PhotosPicker`（原生相册选图并压缩上传头像）
- **iPad 适配**：`NavigationSplitView`（左侧旧书架/书友/导航栏，右侧轮次详情/个人主页）+ `@Environment(\.horizontalSizeClass)` 动态切换单/双栏布局。

### 6.2 里程碑与耗时（约 3–4 周）
1. **W1（5 天）**：XcodeGen / SwiftPM 工程结构、Design Tokens、字体与双主题、Keychain 鉴权、登录/注册、设置页。
2. **W2（5–6 天）**：轮次页 Hero、竖排书名动效、背景切换与简介展开、灯火卡片 + 进度环 + 书页之河动画、旧书架。
3. **W3（5–6 天）**：日日边注（微信读书导出卡片、折叠展开、回复/引用/编辑/收回/防剧透、输入法安全区）、开启新一轮（本人书架 + Discuss Day + 背景选择器）。
4. **W4（3–5 天）**：个人主页（头像上传、灯火日历、书友列表）、iPad 横竖屏双栏适配、云端 macOS 打包、TestFlight 实机测试。

---

## 7. 构建、签名与分发

| 平台 | 开发与编译 | 分发方式 | 成本 |
| --- | --- | --- | --- |
| **Android** | Windows 本机 Android Studio / Gradle | 直接签名导出 APK 分发 | **免费** |
| **iOS / iPadOS** | Mac 或 GitHub Actions `macos-latest` / Codemagic | TestFlight（内部测试每版 90 天）或 Ad-Hoc | Apple Developer **\$99/年** |

---

## 8. 风险与注意事项

1. **竖排书名与中文字体体积**：思源宋体完整包较大，两端均需对字体按常用字集子集化（或按需加载），避免安装包过大。
2. **微信读书合规约束**：继续遵守官方协议——每人各自粘贴自己的 API Key（加密托管于后端，不落盘于他人设备）、不做公开社区推广、不永久存储正文。
3. **并发同步与冷却**：App 端「同步」按钮严格复用后端 5 分钟冷却与轮询状态（`GET /api/sync/status`），避免频繁调用微信读书网关。
4. **环境前置确认**：正式开工 Android 前需确认本机已安装 JDK 17+ 与 Android SDK；开工 iOS 打包前需准备 Apple Developer 账号与 macOS 构建环境。

---

## 9. 验收标准

- [ ] 阶段 0：Web 端 Cookie 登录无回归；`curl` 带 Bearer Token 可正常调用全部 `/api/*`。
- [ ] Android 与 iOS 各自在手机、平板/iPad 横竖屏下完成全链路验收：注册（6 色）→ 连接微信读书 → 书架选书创建轮次（含背景与 Discuss Day）→ 同步时长与进度 → 划线/想法虚线卡片与折叠 → 留言/回复/引用/收回 → 上传头像 → 查看书友主页与 26 周灯火日历 → 切换墨夜/宣纸双主题 → 完结归档。
- [ ] 退出杀进程后重开仍保持永久登录；切换 1 人 / 2 人 / 3+ 人轮次无假占位符。
