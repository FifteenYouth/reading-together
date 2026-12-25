# 灯页 · Dengye / Vreso

一款以文学阅读为核心的 **纯原生 Android 电子书阅读器**。用柔和米白纸纹、暖墨色、无衬线界面、紧凑的精装书页布局和 iOS 风格的液态玻璃组织书架、书库与阅读体验。纯净独读之外，可选择书友共读层和微信读书数据单向同步。

## 下载与持续测试

**当前测试发布：0.2.5（build 7）** · Android 8.0（API 26）及以上

[前往 GitHub 最新测试发布](https://github.com/FifteenYouth/reading-together/releases/latest)，下载 `Vreso-preview.apk`。

- 首次使用自动更新需要手动安装一次 APK。已安装 V5 或 0.2.4 的 **Vreso 预览3**，直接覆盖安装 0.2.5 即可，保留本机书架和阅读数据，无需卸载。0.2.4 启动后闪退的用户，请通过上方发布页手动安装修复包。它与正式版及其他隔离预览包并存（测试包名 `com.readingtogether.reader.preview3`）。
- 打开 **我的 → 设置 → 应用更新** 可查看当前版、最新版、下载进度，开关自动更新，或者手动检查、取消和重试。测试频道默认开启自动更新，前台空闲时检查 GitHub 正式发布（六小时周期），下载可在阅读时继续，但仅在退出阅读、编辑及导入等操作且本机写入完成后提交安装。
- 第一次更新时，Android 可能要求允许灯页作为安装来源。请在「应用更新」内主动打开系统安装权限页面。Android 12 及以上会请求原生无交互自更新；设备安全策略不允许时仍需用户在系统安装界面确认。无交互安装并非所有系统或厂商都保证支持，系统完成更新可能重启应用。
- 更新只接受指定 GitHub 仓库、严格递增版本、实际 APK 大小与 SHA-256，以及与已有测试版一致的包名和签名证书。不覆盖正式 app，不依赖 root、辅助功能或设备管理权限。

发布资产固定为 `Vreso-preview.apk`、`Vreso-preview.json`（版本、校验和与文件大小）、`Vreso-preview.apk.sha256`（手动核验）。普通开发预览包不是公共更新频道。完整[更新协议、签名约束与发布流程](./docs/android-preview-updates.md)见开发文档。

## 0.2.5：启动稳定性修复

- 修复开场结束后浏览内容与玻璃控制件使用同一自身采样源的循环依赖，保持独立的真实玻璃页头和底栏；补齐实际应用冷启动和动效结束后的回归测试。
- 增强可选更新控制器的故障隔离、启动和恢复验证，即使网络、权限或更新状态异常，应用仍可正常打开和阅读。

## 0.2.4：界面动效与阅读体验优化

- **减少重复玻璃采样**：页头和悬浮底栏共用可见页内容源，停止重复记录全屏；底栏液态镜片直接跟随手势和分页坐标，不叠加第二层弹簧。小型动作仅在滚动过程中采用轻量材质，停稳恢复光学效果。
- **启动及翻页减负**：启动标志复用背景、纸页路径和文字布局；阅读器取消过时排版，优先准备当前页，仅处理需要的邻页；仿真卷页复用渐变与矩阵，限制插图缓存并保持原有视觉效果。
- **系统更新**：新增上述测试频道。默认跟随设备深浅色，保留手动主题；既有本机数据和阅读功能保持兼容。

实际硬件帧率取决于设备性能及系统刷新策略。阅读打开、翻页、图层与手势有回归测试，物理设备流畅度仍以真机体验为准。

## 核心特性

- **现代文学界面**：书架、书库、我的三项底部导航，真实 Mochi Compose v0.7.0 光学玻璃，原比例封面、低对比度米白纸纹、圆润分组、折叠式启动动画和系统/浅色/深色主题。[设计基准及验收说明](./docs/android-design.md)。
- **私有书架与公共书库**：书架 → 导入 EPUB 或 TXT，离线解析书名、作者和封面，保留本机书目与进度，不需要登录、不自动上传。管理员发布须单独进入书库 → 上传。书籍详情集中展示简介、可折叠目录、累计阅读时长、阅读记录、短评/长评与共读。私有书评仅保存在本机；公共书库书评按账户和书籍授权，作者可编辑及删除自己的评论。
- **纯原生阅读引擎**：Kotlin 2 + Jetpack Compose + 自研 Canvas 排版 + 原生 SQLite + DataStore。中文标点光学对齐、避头尾禁则、中西文微距、两端对齐，独立正文/引言字体，自动识别书信、引言、题词及落款。仿真卷页、覆盖、平移、滚动共四种阅读模式，支持设备高刷新率。
- **选字、划线与想法**：长按自由划选，底纹/直线/波浪三种笔触和五色灯火，纸面锚定想法、全书搜索、书签与活跃读时统计。
- **微信读书数据单向同步与图书刮削**：同步阅读进度、逐日时长、划线及想法；通过双来源分桶区分本机与微信读书读时，避免同源重复计入。支持文本模糊锚定、未匹配项边注回看、进度领先提示，以及书目、高清封面、译者、出版社与简介检索。
- **可选共读**：一键显隐书友的划线、想法、双人重合标记、防剧透遮罩及回复。目录、划线、共读、书签可在阅读抽屉中切换。

> **服务器兼容说明**：新版公共书评和按书统计云端阅读时长依赖本仓库 `server/` 新增的 API。更新手机 APK 或合并代码不会自动部署服务器；旧服务端须单独升级、保留数据库和数据卷，才能获得这两项云端能力。离线书架、本机阅读与私有书评不依赖服务器。参阅[服务器部署与迁移](./server/README.md)。

## 目录结构

```text
reading together/
├─ AGENT.md                        # 项目协作边界与硬盘红线约束
├─ AGENTS.md                       # 开发入口索引
├─ reader-prototype.html           # 历史 HTML 交互原型
├─ docs/
│  ├─ android-design.md           # 当前设计基准、视觉与性能验收
│  ├─ android-preview-updates.md  # 安全更新与测试发布规范
│  └─ reader-evolution-notes.md    # 演进调研、iPad 方案与磁盘记录
├─ android/                        # 纯原生 Android 阅读器
├─ server/                         # 原生 Node.js 24 / SQLite 云端服务
└─ web/                            # 原共读网站（Next.js + SQLite）历史归档，只读冻结
```

## 开发与构建

编译平台 Android SDK 36（Build Tools 35.0.0、JDK 21、Gradle 8.13），目标 Android 15（API 35），最低 Android 8.0（API 26）。Windows 本机按 [AGENT.md](./AGENT.md) 使用 E 盘便携工具链 `E:\AndroidDev`，不要在 C 盘默认安装 SDK、Gradle 缓存或大型模拟器。

### 普通开发预览

- 编译预览包：`.\android\run-android.ps1 -Task assemblePreview`
- 一键推送安装到真机：双击 `android\双击安装到手机.bat`
- 一键编译并安装：双击 `android\双击编译并安装.bat`
- Android 回归：`cd android` 后执行 `./gradlew :app:testDebugUnitTest :app:assembleDebugAndroidTest`（Windows 用 `gradlew.bat`）。具备原生 Android 测试设备时执行 `:app:connectedDebugAndroidTest`。GitHub Actions 同时检查 Android 预览、单测与可用 KVM 的 Android 14 实际阅读打开/翻页验证。
- 服务端开发回归（Node.js 24）：`cd server && npm test`。部署与数据卷迁移应独立进行，请遵循[服务端文档](./server/README.md)。

### 公开测试 Release

发布测试频道必须保留 V5 已安装的 `.preview3` 私有签名密钥，位于仓库外。切勿把私钥加入 Git、Release 或公开 CI，也不要用随机生成的新 debug key 替代。

在配置好 SDK 和 JDK 的受控环境中，从 `android/` 执行：

```bash
./gradlew -PisolatedPreview=true -PpreviewSuffix=.preview3 -PpreviewUpdateChannel=true :app:assemblePreview
python3 tools/package-preview-release.py --apk app/build/outputs/apk/preview/app-preview.apk --tag v0.2.5 --out /path/outside/repo/v0.2.5
```

Windows 使用 `gradlew.bat`、对应的 Python 与仓库外目录。脚本使用实际 APK 的包名、版本、签名、ZIP 完整性和 SHA-256 生成三个发布文件，不自动发版。后续每次测试发布须提升 `versionCode`、设置对应的 `versionName` 与 tag，保持资产名称及原有签名。全部回归和校验通过后才发布为 GitHub 最新正式 Release。[详细发布规范](./docs/android-preview-updates.md)。
