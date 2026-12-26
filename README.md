# Verso

Verso 是一款原生 Android 文学阅读器。导入书籍后即可离线阅读，流式正文支持划线和写想法。读到注释时，点正文里的「注」即可在原处查看，收起气泡后接着读。

**当前源码为 0.2.9（build 11），支持 Android 8.0 及以上。** [GitHub 测试发布页](https://github.com/FifteenYouth/reading-together/releases/latest)列出已发布的版本，可能与源码进度不同。

## 从一本书开始

1. 在「书架」点「导入」，从系统文件选择器打开电子书或文档。本机导入无需登录，文件留在设备上。
2. 点封面查看书目、目录和阅读记录。长按封面可以多选并移动到分组。每组在书架上只占一个书位，最多展示四张小封面。点组名或拼图进入分组，点左上角「书架」返回。搜索框也能查组名。
3. 进入正文，点屏幕中央打开阅读工具。可以调整正文与引言字体、字号、字距、行距和页边距，切换仿真卷页、覆盖、平移或滚动。长按正文划线，在侧栏回看划线、想法和书签。
4. 在「我的」查看阅读日历和最近七天的逐书记录。应用默认跟随系统明暗，也可以手动选择浅色或深色。

## 支持的文件

- EPUB、TXT、Markdown、HTML、DOCX、FB2（含 .fb2.zip）、RTF、无 DRM 的 MOBI 和 AZW3 使用流式排版。点击正文插图可放大。单文件导入不会自动读取旁边的图片目录，建议将图片嵌入文件。
- PDF 保留原版页面，可在单页和滚动之间切换，支持裁白边和纸色滤镜。加密 PDF 暂不支持。
- CBZ 按文件名自然排序，支持条漫滚动、左翻和右翻。PDF 和 CBZ 按页保存进度和书签。

## 导入微信读书记录

在「我的」连接微信读书，进入「书目详情 → 阅读记录 → 从微信读书导入记录」。优先查看「个人记录」，根据作者、封面、笔记数量和版本 ID 选择实际读过的版本。书城检索只能帮你找版本。正文仍来自本机文件或有访问权限的书库。

- **同名书选错了**，在目标版本旁点「导入」，再点「确认切换并导入」。成功后，所选版本的微信读书时长、进度和笔记替换旧版本的导入记录。本机阅读时长、阅读位置和自己写的笔记保留。
- **没有找到可导入的记录**，原关联保持不变。网络失败或笔记不完整时请查看导入面板的具体提示。同一版本重复同步不会累加同一份时长。
- **译本不同**，Verso 会先按章节和引文定位，无法定位的内容保留为边注。数据从微信读书单向导入，不会向微信读书回写。
- **统计口径**，书目详情分开显示本机和微信读书的读时。个人页累计本机历史，微信读书只统计仍在书架的已导入书目，按版本去重。隐藏的书仍在书架中。

## 书库、权限、书友与私信

登录后可以访问服务端书库，加入共读，查看书友的划线和想法，或随时收起共读层。权限分为三级：普通成员可正常阅读和同步自己的记录；普通管理员可上传书库书籍并管理**自己上传的**书，也能管理注册邀请码；超级管理员可管理全站书库、调整用户权限（普通成员 / 管理员 / 超级管理员）和删除测试账号。首个注册的用户自动成为超级管理员。

同一云端书房的成员默认互为书友，只有书友之间才能看到彼此发起的共读并加入。在「我的 → 书友与私信」可以给书友发私信、查看未读消息，也可以屏蔽不想互动的成员（屏蔽后互不可见共读与私信）。

微信读书密钥、阅读进度、本机读时、导入的微信读时、划线、想法和书签都会在云端账号下保存并在同步时双向合并：重新登录会先恢复云端密钥和记录，也会把本机尚未上传的数据补传回服务器。用户自定义的阅读排版与纸张设置会自动延续到每一本书，并同步到账号，重新登录或换机后自动恢复。

服务端使用 Node.js 24 和 SQLite。部署、更新、备份和迁移见[服务端说明](./server/README.md)。**服务器与 APK 分开升级**：只升级 APK 而不升级服务端时，幂等读时去重、重新登录恢复密钥等新服务端能力不会生效，请同步更新服务端（更新前运行 `./scripts/backup.sh` 备份整个数据目录，切勿丢失 `.app_secret_key`）。

## 构建与测试

Android 工程使用 Kotlin 2、Jetpack Compose、自研 Canvas 排版引擎、SQLite 和 DataStore。编译需要 JDK 21、Android SDK 36、Build Tools 35.0.0 和 Gradle 8.13（由 Wrapper 管理）。

在本机 Windows 环境中，工具链和缓存位于 `E:\AndroidDev`。从仓库根目录运行以下命令。

```powershell
.\android\run-android.ps1 -Task assemblePreview
.\android\run-android.ps1 -Task testDebugUnitTest
.\android\run-android.ps1 -Task assembleDebugAndroidTest
```

连接已开启 USB 调试并授权的手机，双击 [双击安装到手机.bat](./android/双击安装到手机.bat)。脚本会从 preview 和 debug 中选择最近构建的 APK。需要重新编译并安装时，使用 [双击编译并安装.bat](./android/双击编译并安装.bat)。

| 构建 | 包名 | 用途 |
| --- | --- | --- |
| 本机 preview | `com.readingtogether.reader` | 输出到 `android/app/build/outputs/apk/preview/app-preview.apk` |
| 独立预览 | `com.readingtogether.reader.preview` | 使用 `-IsolatedPreview`，与本机包并存 |
| 公开测试频道 | `com.readingtogether.reader.preview3` | 使用固定测试签名，可在「我的 → 设置 → 应用更新」检查更新 |

不同包名的书架与数据相互独立。覆盖安装需要相同包名和签名。公开测试频道沿用已有更新协议和发布文件名，详见[测试频道与发布流程](./docs/android-preview-updates.md)。

```powershell
# 已连接测试设备时运行 Android 交互测试
.\android\run-android.ps1 -Task connectedDebugAndroidTest
# 在本机启动临时服务并运行接口测试
npm --prefix server test
```

## 代码导航

| 位置 | 内容 |
| --- | --- |
| [reader](./android/app/src/main/java/com/readingtogether/reader/reader) | 电子书解析、分页、绘制与微信读书笔记定位 |
| [ui](./android/app/src/main/java/com/readingtogether/reader/ui) | Compose 页面、玻璃控件、开屏和主题 |
| [data](./android/app/src/main/java/com/readingtogether/reader/data) | 阅读状态、持久化、个人记录与云端接口 |
| [server](./server) | 账号、权限、书库、共读和阅读统计 |
| [设计与验收](./docs/android-design.md) | 页面交互、视觉规范和真机检查项 |
| [项目约定](./AGENT.md) | 协作边界与构建环境 |

`web/` 保留早期网站归档，不参与 Android 构建。
