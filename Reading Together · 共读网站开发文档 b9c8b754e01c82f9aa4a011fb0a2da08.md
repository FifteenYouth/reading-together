# Reading Together · 共读网站开发文档

<aside>
🏮

**一句话：**一个只属于两个人的私密网站。每一轮共读一本书，网站自动从微信读书同步双方的进度、时长、划线与想法，两人可以在每天的记录下留言、回复；读完的每一轮都归档到「旧书架」，随时可以抽出来重读当时的记录。

</aside>

---

## 0. 文档信息

| 项 | 内容 |
| --- | --- |
| 项目名 | Reading Together（中文名：共读） |
| 使用者 | Fifteen 与一位朋友，共 2 人（不对外开放） |
| 文档版本 | v1.0 · 2026年12月22日 |
| 视觉原型 | 见第 5 节内嵌的 HTML 原型（单文件，可直接打开） |
| 数据来源 | 微信读书官方 Skill（Tencent/WeChatReading，skill_version 1.0.7）所使用的 Agent API Gateway |
| 文档读者 | 参与开发的人类开发者与 AI；需要做决定的地方集中在第 16 节 |

---

## 1. 背景与目标

### 1.1 需求来源（原始设想整理）

- 活动名叫 **Reading Together**：两个人通过微信读书共同阅读同一本书。
- 需要一个网站，记录两人**每天读的进度**，以及**随时发表的感受和想法**。
- 数据获取：利用**微信读书官方 Skill** 导入两人的阅读记录；网站**每天轮询**抓取「本轮指定那本书」的记录，同步双方数据。
- 需要**每日的评论留言功能**，两个人可以各自写、互相回复。
- **一本书算一轮**；之前每一轮的记录都要完整保存下来。
- 界面：点开某一轮，显示这一轮读的是什么书、日期从哪天到哪天、每个人当前进度（由 Skill 抓取）、每个人关于这本书的留言与想法。
- 风格：非常漂亮、现代前端技术、现代动画与质感，偏文学气质，像一件艺术品。

### 1.2 目标

1. 两人打开网站就能看到：本轮书目、第几天、双方进度和差距、今天各自读了多少。
2. 每一天形成一页「边注」：双方当天的阅读量、在微信读书里的划线与想法、在网站上的留言和回复，按时间自然排列。
3. 同步几乎无需手动操作；同步失败时用普通人能理解的话提示，并能一键重试。
4. 历史轮次完整归档，可回看，且归档后数据不再变化。

### 1.3 非目标（这一版不做）

- 不做多人/公开社区，不对外提供服务（这也是微信读书 API 协议的要求，见第 7 节）。
- 不抓取、不存储书籍正文；不批量抓取他人热门划线。
- 不做原生 App；做移动端友好的网页（可加到手机主屏幕）。
- 不往微信读书写入任何数据（Skill 的导入文件功能与本项目无关）。

---

## 2. 名词表

| 名词 | 含义 |
| --- | --- |
| 轮（Round） | 一本书的一次共读。有序号（第 1 轮、第 2 轮…）、书目、计划起止日期、状态。 |
| 共读日（Day） | 一轮中的某个自然日，按 Asia/Shanghai 时区划分。「第 N 日」= 当天日期 − 开始日期 + 1。 |
| 参与者（Participant） | 某一轮中的一位读者。两人可以绑定**不同版本**（不同 bookId）的同一本书。 |
| 进度快照（Snapshot） | 某次同步时从微信读书读到的进度、所在章节、累计时长，原样保存，用于计算每日变化。 |
| 划线（Highlight） | 微信读书里的划线原文（`/book/bookmarklist`）。 |
| 想法（Thought） | 微信读书里的个人想法/点评（`/review/list/mine`），可能附带它针对的划线原文。 |
| 留言（Comment） | 在本网站上写的内容，可回复对方，与微信读书无关、不回写微信读书。 |
| 边注（Marginalia） | 一天之内所有划线、想法、留言的统称，是每日时间线的内容单位。 |
| 同步（Sync） | 网站后端调用微信读书 Gateway 拉取数据并入库的一次过程。 |

---

## 3. 功能需求

<aside>
🧭

优先级：**P0** = 第一版必须有；**P1** = 第一版最好有；**P2** = 之后再做。

</aside>

### F1 账号与登录（P0）

- 只有 2 个账号，由管理员（Fifteen）在部署时创建，或用一次性邀请链接让朋友自行设置密码。
- 登录方式：账号 + 密码，登录后保持 90 天（「记住我」默认开启）。
- 每个账号有：显示名、头像（可用微信读书昵称头像）、代表色（枫红 / 灯黄，对应原型中的两盏灯）。
- 未登录访问任何页面都跳转登录页；网站整体不被搜索引擎收录（`noindex` + robots）。

### F2 连接微信读书（P0）

- 每人在「设置」页**自己**粘贴自己的微信读书 API Key（格式 `wrk-xxxxxxxx`）。页面说明 Key 从哪里获取：微信读书 App「设置 → 微信读书Skill」，或网页版「头像 → 微信读书Skill」。
- 保存前先调用 `/user` 校验：成功则显示「已连接：<微信读书昵称>」，并保存昵称与头像。
- Key 加密保存，界面只显示末 4 位；支持「断开连接」（删除 Key）。
- 提示文案要写清：如果 Key 泄露，可在微信读书里「重置 Key」，旧 Key 立即失效。
- 任何人都看不到、也无法导出对方的 Key（包括管理员界面）。

### F3 轮次管理（P0）

- **开启新一轮：**
    1. 输入书名搜索（`/store/search`，scope=10），从结果里选书；或直接粘贴 bookId。
    2. 填写计划开始日期、计划结束日期（可不填结束日期）。
    3. 默认两人绑定同一个 bookId；可分别为某人改绑另一个版本（见 F3 说明）。
    4. 创建时拉取一次书籍信息（`/book/info`）和章节目录（`/book/chapterinfo`）并缓存。
- 同一时间只允许 1 个「进行中」的轮次（简化首页逻辑）；可以提前创建「待开始」的下一轮。
- **结束一轮：**手动点击「完结本轮」，或两人进度都到 100% 且有读完时间后提示「两盏灯都到了终点，要把这一轮放回书架吗？」。结束时执行一次最终同步，之后该轮**冻结**：停止同步，数据只读（留言仍可补写，可配置）。
- 可修改书目信息、日期；可删除「待开始」的轮次；已有数据的轮次不能删除，只能归档。
- 版本问题说明：两人可能读的是同一本书的不同出版版本，bookId 不同，章节结构也不同。因此进度用**百分比**比较，章节名按各自版本显示。

### F4 本轮总览页（P0）

对应原型的首屏和「两盏灯」部分：

- 书名（竖排）、作者、外文名、轮次序号（罗马数字 + 中文）、计划起止日期、当前是第几日 / 共几日。
- 每人一张卡片：进度环（百分比）、累计阅读时长、本书划线/想法数、最近一次阅读时间、当前所在章节。
- 「书页之河」：一条曲线代表全书，标出章节刻度，两人的光点停在各自进度处；文字说明谁领先多少（如「阿遥 先行 6%，在前面的城里等你」）；两人进度相同时显示「两盏灯并肩走到了同一页」。
- 同步状态徽章：最近一次同步时间；正在同步时有动画；失败时显示可理解的原因与「重试」。

### F5 每日边注时间线（P0）

- 按日期倒序，一天一行；桌面端中线分隔，左边是一个人、右边是另一个人；手机端单列，用颜色条 + 名字区分。
- 每一天、每个人显示：
    - 当天阅读量：进度增加了多少（+x%）、读了多少分钟；当天没读显示「今日未读」。
    - 当天在微信读书里的**划线**（引文样式）和**想法**（如果想法对应某段划线，原文和想法放在一起显示）。
    - 当天在网站上的**留言**与回复。
- 长期没内容的日子折叠为「这几天两盏灯都没亮」一行，点开可看。
- 默认加载最近 14 天，向下滚动分页加载更早的日子。
- 每条导入的划线/想法，本人可以点「不在共读页显示」（只隐藏，不删除，不影响微信读书）。

### F6 留言与回复（P0）

- 底部常驻输入框（原型中的「落笔」）：默认挂在「今天」；也可以从某一天的「＋ 补一句」给过去的某天留言。
- 可选标签：想法 / 第 N 章 / 划线（标签只是分类，不要求真的对应微信读书划线）。
- 可以「引用」某条划线或想法后再留言（留言卡片上方显示被引用的原文）。
- 可回复对方的留言、划线或想法；回复只做一层（楼中楼不再嵌套）。
- 可编辑、删除自己的留言（删除后显示「这条边注被收回了」）。
- 防剧透（P1）：如果留言的章节标签超过对方当前进度，对方看到的是模糊遮罩 + 「这一段在你前面的章节，读到再看」，点按可强制显示。
- 表情回应（P2）：给一条边注点一个小印章，例如「同感」「划过」「笑了」。

### F7 旧书架 / 历史轮次（P0）

- 书架用书脊展示所有轮次，最新的在右边；进行中的一本有「进行中」标记，略微抽出。
- 书脊颜色从封面提取主色（P1），否则从预设色板中按序号取。
- 点击书脊切换到那一轮：整页用 View Transition 平滑过渡；URL 变为 `/rounds/7`，可以直接分享给对方或收藏。
- 归档轮次的总览显示最终结果：两人最终进度、各自读完的日期、总时长、总划线/想法/留言数、共读天数。

### F8 同步（P0，详见第 10 节）

- 自动：每天固定时间运行若干次（建议 04:00、12:00、18:00、22:30，Asia/Shanghai）。
- 手动：任一人点「同步」，同步**两个人**的数据；冷却时间 5 分钟。
- 打开网站时如果距上次同步超过 2 小时，后台静默触发一次（页面先显示已有数据，同步完再无缝更新）。
- 只同步「进行中」轮次对应的书；不扫描整个书架。

### F9 统计与小细节（P1）

- 本轮统计条：共读天数、两人合计时长、划线总数、边注总数。
- 「划线重合」：两人在同一章节且原文位置范围有重叠的划线，标注「你们都划了这一句」。
- 连续共读天数（两人当天都读了 ≥1 分钟的连续天数）。
- 每轮结束生成一张「轮次卡片」：书名、起止日期、两人时长、一条两人都划过的句子（如有），可下载为图片（P2）。

### F10 提醒（P2）

- 对方留言或回复你时，通过邮件或第三方推送（如 Server酱、Bark）通知；默认关闭。
- 每晚 21:00 如果你今天还没读，可选提醒「今天的灯还没亮」。

---

## 4. 信息架构与页面

### 4.1 路由

| 路由 | 页面 | 说明 |
| --- | --- | --- |
| `/login` | 登录 | 账号密码；「记住我」默认勾选 |
| `/` | 当前轮 | 重定向到进行中的轮次；没有进行中轮次则显示书架 + 「开启新一轮」 |
| `/rounds/[seq]` | 某一轮 | 首屏 + 两盏灯 + 书页之河 + 每日边注 + 书架 |
| `/rounds/[seq]/days/[date]` | 某一天（P1） | 单日放大视图，适合分享某一天 |
| `/rounds/new` | 开启新一轮 | 搜书、选版本、填日期 |
| `/settings` | 设置 | 个人资料、代表色、连接微信读书、同步记录、提醒开关 |

### 4.2 一轮页面的区块顺序（与原型一致）

1. 顶栏：印章 Logo「共读」+ Reading Together；右侧同步状态徽章与同步按钮。
2. 首屏 Hero：全幅插画（河两岸两盏灯），竖排书名逐字浮现；轮次、简介一句、起止日期（中间的点表示今天在整轮中的位置）；右侧大号「第 N 日 / 共 M 日」。
3. I. 两盏灯：两张读者卡片 + 书页之河。
4. II. 日日边注：统计条、图例、按日时间线、底部输入框。
5. III. 旧书架：书脊、开启新一轮、「to be continued」。
6. 页脚：「同一页纸，两处灯火。」

### 4.3 必须设计的状态

| 状态 | 表现 |
| --- | --- |
| 首次使用、没有任何轮次 | 空书架 + 一盏灯的插画 + 「开启第一轮」 |
| 某人还没连接微信读书 | 他的卡片显示灰色灯 + 「还没连接微信读书」，本人看到「去连接」按钮，对方看到「等 TA 点亮」 |
| 本轮书某人还没开始读 | 进度 0%，卡片显示「还没翻开」 |
| 正在同步 | 徽章圆点变为灯黄色快速闪烁，文案「正在从微信读书取回进度…」 |
| 同步失败：Key 失效 | 「微信读书连接已失效，请重新连接」+ 本人的「重新连接」按钮 |
| 同步失败：网络/服务繁忙 | 「微信读书暂时没有回应，稍后会自动再试」+「重试」 |
| 进度到 100% 但没有读完时间 | 显示 100%，但不判定为读完（按官方口径） |
| 归档轮次 | 首屏书名旁显示红色「已完结」印章；输入框隐藏或改为「补一句」 |
| 加载中 | 骨架屏用纸色细线条和淡入，不用转圈 |

---

## 5. 视觉与动效规范

### 5.1 原型

[reading-together.html](reading-together.html)

原型为单文件 HTML，所有数据为示例数据。正式开发时视觉以原型为基准，组件化重写。

### 5.2 设计意象

- 核心意象：**河两岸的两盏灯**。左岸红枫旁的灯代表一人（枫红），右岸的灯代表另一人（灯黄）；河流就是书页。
- 整体是夜色水墨 + 纸张颗粒质感，文字像印在纸上；强调留白、竖排、印章、引文斜体等书籍排版元素。

### 5.3 色彩

| Token | 值 | 用途 |
| --- | --- | --- |
| `--ink` | #0E0F12 | 页面底色（墨夜） |
| `--ink-2` / `--ink-3` | #15171B / #1D2026 | 卡片与浮层 |
| `--paper` | #ECE2CE | 主文字（纸色） |
| `--paper-2` / `--paper-3` | 纸色 72% / 50% 透明度 | 次要文字 / 说明文字 |
| `--line` / `--line-2` | 纸色 12% / 22% 透明度 | 分隔线、边框 |
| `--maple` | #E0745A | 读者 A（枫红） |
| `--lamp` | #EBBE74 | 读者 B（灯黄） |
| `--seal` | #B8442E | 印章、「第 N 日」、「已完结」 |

两人的区分不能只靠颜色：始终同时出现名字或头像字。

### 5.4 字体

- 中文：Noto Serif SC（思源宋体），字重 300 / 400 / 600 / 900。书名用 900，竖排（`writing-mode: vertical-rl`）。
- 西文与数字：Cormorant Garamond（含斜体），用于数字、罗马数字、英文小标题。
- 中文字体体积大，需按页面实际用字做子集化（构建时用 `subset-font` 或 Google Fonts 的 `text=` 参数），或自托管 woff2 分片；国内访问不要依赖 Google Fonts CDN。
- 正文 15.5–16px，行高 1.75–1.85；说明文字不小于 13px。

### 5.5 动效清单

| 位置 | 动效 | 实现 |
| --- | --- | --- |
| 首屏插画 | 28 秒缓慢推拉漂移 | CSS `@keyframes` transform |
| 首屏光晕 | 跟随指针的淡淡灯光 | pointermove 写入 CSS 变量 + radial-gradient |
| 竖排书名 | 逐字由模糊到清晰「洇开」 | 每字 `animation-delay` 递增，blur + translate |
| 进度环 | 从 0 填充到当前百分比 | `@property --p` 注册数值变量 + conic-gradient 过渡 |
| 百分比数字 | 数字滚动计数 | requestAnimationFrame + easeOutQuart |
| 书页之河 | 彩色线条沿河流延伸，光点同步移动 | SVG `stroke-dashoffset` 与 `getPointAtLength` |
| 灯光卡片 | 卡片角落的光晕轻微闪烁 | opacity 关键帧 |
| 区块进入 | 滚动到时上浮淡入 | CSS 滚动驱动动画 `animation-timeline: view()`，不支持时降级为直接显示 |
| 新留言 | 从模糊中落下 | 0.9s 关键帧 |
| 切换轮次 | 整页模糊交叉过渡 | View Transitions API（Next.js 中用 `startViewTransition` 包裹路由切换） |
| 书脊 | 悬停抽出并轻微倾斜 | transform + transition |
| 同步中 | 状态圆点脉冲 | box-shadow 关键帧 |
- 系统开启「减少动态效果」时关闭所有动画，内容直接显示。
- 动画只用 transform / opacity / filter，避免引起重排。

### 5.6 响应式

- 断点 860px：以下改为单列；时间线日期章移到左侧窄列；输入框换行（文本框占满一行）。
- 手机首屏插画调整取景到左岸（`background-position: 16% 40%`），保证能看到灯。
- 所有可点按目标 ≥ 44×44px；焦点状态可见（灯黄色描边）。

### 5.7 每轮插画（P1）

- 默认所有轮次共用「两盏灯」主插画。
- 可选：开启新一轮时为这本书生成或上传一张专属插画（同样的水墨夜色风格），存为该轮的 `hero_image`。不要使用书籍封面或书中插图作为大图，避免版权问题。

---

## 6. 微信读书 Skill 接入

### 6.1 Skill 是什么

- 微信读书官方在 GitHub 开源了 Agent Skill（仓库 `Tencent/WeChatReading`，当前 `skill_version` 为 **1.0.7**）。它本质是一份给 AI 读的接口说明，底层是一个统一的 HTTP 网关。
- 本项目**不需要**安装 Skill 或接入任何 AI：网站后端按 Skill 文档的规范直接调用同一个网关即可。Skill 的各个 `.md` 文件就是接口文档，开发前必须逐个阅读（见第 17 节链接）。

### 6.2 调用规范（必须遵守）

| 规则 | 说明 |
| --- | --- |
| 统一入口 | `POST https://i.weread.qq.com/api/agent/gateway` |
| 鉴权 | Header `Authorization: Bearer <API Key>`；Key 格式 `wrk-xxxxxxxx`，绑定用户身份（vid），接口会自动注入用户身份，**不需要也不能**传 vid 查别人 |
| 请求体 | JSON；`api_name` 指定接口；业务参数与 `api_name`、`skill_version` **平铺在同一层**，不能包在 `params` 里（包了会被忽略，表现为分页失效） |
| 版本上报 | 每次请求必须带 `"skill_version": "1.0.7"`。回包出现 `upgrade_info` 时，正常使用本次数据，同时记日志提醒开发者升级 |
| 错误 | 回包 `errcode` 非 0 表示错误，附中文提示 |
| 接口清单 | 发送 `{"api_name": "/_list"}` 可获取所有接口及参数定义，可用于启动时自检 |
| 时间 | 所有时间字段是 Unix 秒；时长字段单位是**秒** |
| 链接 | 用回包里的 `readerLink`（打开阅读）或 `deepLink`（查看详情），不要自己拼接微信读书链接 |

请求示例：

```bash
curl -X POST "https://i.weread.qq.com/api/agent/gateway" \
  -H "Authorization: Bearer $WEREAD_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"api_name":"/book/getprogress","bookId":"695233","skill_version":"1.0.7"}'
```

### 6.3 本项目用到的接口

| 接口 | 用途 | 调用时机 | 关键参数 |
| --- | --- | --- | --- |
| `/user` | 校验 Key，取昵称、头像 | 连接微信读书时；之后每周一次 | 无 |
| `/store/search` | 开启新一轮时搜书拿 bookId | 用户搜索时 | `keyword`，`scope=10`（电子书），`context`（必须传用户原始搜索词） |
| `/book/info` | 书名、作者、译者、封面、简介、字数、readerLink | 创建轮次时，之后每周一次 | `bookId` |
| `/book/chapterinfo` | 章节目录（chapterUid → 标题、序号、层级、字数） | 创建轮次时；`synckey` 变化时刷新 | `bookId` |
| `/book/getprogress` | 当前进度、章节、累计时长、最后阅读时间、读完时间 | 每次同步 | `bookId` |
| `/book/readinfo` | 该书逐日阅读时长、开始/读完日期、阅读天数、笔记计数 | 每次同步 | `bookId`（注意大小写） |
| `/book/bookmarklist` | 该书全部划线原文（已过滤书签） | 每次同步 | `bookId` |
| `/review/list/mine` | 该书全部个人想法/点评（含对应划线原文） | 每次同步，按 `synckey` 翻页至 `hasMore=0` | `bookid`（**小写**）、`synckey`、`count` |

不使用：书架全量同步、阅读统计总览、热门划线、公开书评、推荐、朋友在读、导入文件。需要时再加，且遵守「最小必要」原则（第 7 节）。

### 6.4 关键字段与口径（容易出错的地方）

**`/book/getprogress`**

- `book.progress`：0–100 的整数，**1 表示 1%**。0 = 未读，100 = 已读完。
- 判断「读完」必须同时满足 `progress = 100` 且存在 `book.finishTime`。
- `book.chapterUid` + `book.chapterOffset`：当前位置；用缓存的章节目录把 chapterUid 换成章节标题。
- `book.recordReadingTime`：该书累计阅读时长（秒）。
- `book.updateTime`：最后阅读时间；`book.isStartReading`：是否已开始。

**`/book/readinfo`**

- `readDetail.data[]`：逐日记录，每项 `readDate`（Unix 秒，当天）+ `readTime`（当天秒数）。**这是每日阅读时长的首选来源。**
- 只有 `showDetail = 1` 且返回了 `readDetail.data` 时才能用；缺失时**不能当成 0**，要降级为用快照差值估算（第 10.4 节）。
- `readingBookDate` 开始阅读时间、`finishedDate` 读完时间（缺失不代表没读完）、`readDetail.totalReadDay` 阅读天数。
- `reviewCount` / `underlineCount` / `markCount`：想法数 / 划线数 / 书签数。

**`/book/bookmarklist`**

- `updated[]`：每条划线有 `bookmarkId`（唯一）、`chapterUid`、`markText`（原文）、`range`（位置，如 `"393-401"`）、`createTime`、`colorStyle`。
- `chapters[]`：用于把划线归到章节。书签内容拿不到，只有数量。

**`/review/list/mine`**

- `reviews[].review`：`reviewId`、`content`（想法正文）、`abstract`（对应的划线原文，可能为空）、`range`、`chapterUid`、`chapterName`、`createTime`、`star`（-1 = 无评分）。
- 有 `abstract` 时显示为「原文 + 想法」；同一 `range` 的划线就不要再单独显示一遍（去重规则见 10.5）。
- 分页：首次 `synckey=0`，`hasMore=1` 时用回包的 `synckey` 继续请求。

### 6.5 Gateway 客户端封装（伪代码）

```tsx
// lib/weread/client.ts
const GATEWAY = process.env.WEREAD_GATEWAY_URL!;      // https://i.weread.qq.com/api/agent/gateway
const SKILL_VERSION = process.env.WEREAD_SKILL_VERSION!; // "1.0.7"

export async function callWeread<T>(apiKey: string, apiName: string, params: Record<string, unknown> = {}): Promise<T> {
  const body = { api_name: apiName, ...params, skill_version: SKILL_VERSION }; // 参数平铺
  const res = await fetchWithRetry(GATEWAY, {
    method: "POST",
    headers: { Authorization: `Bearer ${apiKey}`, "Content-Type": "application/json" },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(10_000),
  }, { retries: 2, backoffMs: [1000, 4000], retryOn: [429, 500, 502, 503, 504] });

  if (res.status === 401 || res.status === 403) throw new WereadAuthError();
  const json = await res.json();
  if (json.upgrade_info) logger.warn("weread skill upgrade available", json.upgrade_info);
  if (json.errcode && json.errcode !== 0) throw mapWereadError(json.errcode, json.errmsg);
  return json as T;
}
```

- 所有回包都用 zod 做**宽松**校验：只校验用到的字段，其余字段允许缺失或多出；官方说明回包会裁剪字段且可能更新。
- 鉴权类错误（Key 失效/被重置）转换为 `WereadAuthError`，标记该用户连接失效，不再重试。
- 日志里**不得**出现 API Key（请求头整体脱敏）。

---

## 7. 协议与合规约束

<aside>
⚖️

使用 Skill 即视为同意《微信读书API使用许可及服务协议》（2026年12月3日 更新）。下面是与本项目直接相关的条款整理，原文见第 17 节。开发与使用中必须遵守。

</aside>

| 协议要求 | 对本项目的约束 |
| --- | --- |
| 仅限个人用途、非商业化、不对外提供服务 | 网站只给两个人用；必须登录；禁止搜索引擎收录；不收费、不推广；不宣传「接入微信读书」 |
| API Key 不得转让、出借、**与他人共享**，不得写入公开代码、明文配置、非必要日志 | 每人只录入**自己的** Key；加密存储；日志脱敏；仓库设为私有，`.env` 不入库（风险见 7.1） |
| 不得批量获取书籍内容、笔记等版权敏感内容；不得永久存储书籍正文 | 只取本轮书、本人的划线与想法；不取正文；不批量取热门划线 |
| 不得超出平台设置的频率和配额；平台可随时限速 | 低频同步（每人每次约 5 次请求，每天约 5 次），请求串行、间隔 ≥1 秒，失败退避 |
| 不得因「将来可能用到」而预先获取、存储数据 | 不同步整个书架、不同步全量阅读统计；只拉当前轮次需要的接口 |
| 不得将数据用于训练 | 不把导入数据交给任何模型训练；如果以后加 AI 功能，只做即时调用 |
| 不得开发「笔记同步到第三方」类中转服务 | 本站只在两人之间私下展示，不提供导出到其他平台的功能 |
| 第三方个人信息需获得授权 | 朋友的数据由朋友本人连接、本人同意显示；朋友可随时断开连接并要求删除其数据 |
| 许可终止后应删除全部用户数据、凭证、缓存与衍生数据 | 设置页提供「删除我的全部微信读书数据」；运维文档写明终止时的清理步骤 |
| 接口可能不经通知更新，旧版本可能不可用 | `skill_version` 做成配置；监控 `upgrade_info` 与接口报错 |

### 7.1 需要正视的风险：Key 托管

- 网站后端由 Fifteen 部署。朋友把自己的 Key 存到这台服务器上，从协议字面看，有被理解为「向他人共享 Key」的可能。协议里没有专门针对「两位好友互相分享自己阅读数据」的条款。
- 本文档给出两种方案，在第 16 节决策：
    - **方案 A（推荐先做）：服务器托管加密 Key。**每人只在自己的账号里录入自己的 Key；AES-256-GCM 加密，主密钥只存在服务器环境变量；任何界面都无法查看明文；本人随时可断开，或在微信读书里重置 Key 让其立即失效。体验最好、开发量最小。
    - **方案 B（最严格）：各自本地同步。**Key 永远不离开本人的设备。每人在自己电脑上运行一个小同步程序（或在自己的 GitHub 私有仓库里用 Actions + 自己的 Secret 定时运行），把**已整理好的少量字段**（进度、时长、划线、想法）推送到网站的上传接口。网站不持有任何 Key。代价是朋友需要做一次技术配置，电脑关机时不会同步。
- 代码里把「数据来源」抽象成一层接口（`SyncSource`），方案 A 和 B 只是两种实现，可以随时切换或并存。

---

## 8. 技术架构

### 8.1 技术选型

| 层 | 选择 | 理由 |
| --- | --- | --- |
| 框架 | Next.js 15（App Router）+ React 19 + TypeScript | 页面与接口同一个项目；服务端组件直接读数据库，首屏快 |
| 样式 | 原生 CSS（CSS Modules + 全局 Design Tokens） | 原型大量使用 `@property`、滚动驱动动画、容器查询、`color-mix()`，原生 CSS 最直接；不引入 Tailwind 以免和这些写法互相干扰 |
| 动画 | 优先原生 CSS + Web Animations API；复杂编排用 Motion（`motion/react`） | 现代、性能好；减少依赖 |
| 页面切换 | View Transitions API | 切换轮次时整页过渡，浏览器不支持时自动降级 |
| 数据库 | SQLite（better-sqlite3）+ Drizzle ORM | 两个用户的数据量极小；单文件易备份；Drizzle 类型安全、迁移清晰 |
| 校验 | zod | 校验微信读书回包与表单输入 |
| 登录 | 自建：Argon2 密码哈希 + 数据库会话 + HttpOnly Cookie | 只有两个账号，无需第三方登录服务 |
| 定时任务 | 同进程 node-cron（或容器内 cron 调用内部接口） | 部署在常驻服务器上，最简单 |
| 测试 | Vitest（单元）+ Playwright（端到端，含视觉截图） | 覆盖同步计算与关键页面 |
| 部署 | Docker Compose 部署到一台常驻服务器（见第 13 节） | 两人都在国内，需要国内能稳定访问 |

### 8.2 架构图

```mermaid
flowchart LR
  subgraph Browser[两人的浏览器]
    UI[Next.js 页面<br/>Hero · 两盏灯 · 边注 · 书架]
  end
  subgraph Server[服务器 Docker]
    APP[Next.js 服务<br/>页面 + Route Handlers]
    CRON[定时同步任务]
    SYNC[同步服务 SyncService]
    DB[(SQLite)]
  end
  WR[微信读书 Agent Gateway<br/>i.weread.qq.com]
  UI -- HTTPS --> APP
  APP --> DB
  APP -- 手动同步 --> SYNC
  CRON --> SYNC
  SYNC -- 每人自己的 Key --> WR
  SYNC --> DB
```

### 8.3 目录结构

```
reading-together/
├─ app/
│  ├─ (auth)/login/page.tsx
│  ├─ rounds/[seq]/page.tsx          # 一轮页面（服务端组件取数）
│  ├─ rounds/[seq]/days/[date]/page.tsx
│  ├─ rounds/new/page.tsx
│  ├─ settings/page.tsx
│  └─ api/                            # Route Handlers（第 11 节）
├─ components/
│  ├─ hero/ (Hero, VerticalTitle, DateRail, DayCount)
│  ├─ lamps/ (ReaderCard, ProgressRing, PageRiver)
│  ├─ marginalia/ (DayRow, Delta, HighlightCard, ThoughtCard, CommentCard, ReplyThread, Composer)
│  ├─ shelf/ (Shelf, Spine, NewRoundSlot)
│  └─ chrome/ (TopBar, SyncPill, Toast)
├─ lib/
│  ├─ weread/ (client.ts, schemas.ts, errors.ts)
│  ├─ sync/ (SyncService.ts, sources/serverKey.ts, sources/pushUpload.ts, daily.ts, dedupe.ts)
│  ├─ db/ (schema.ts, migrations/, queries/)
│  ├─ auth/ (session.ts, password.ts)
│  ├─ crypto/ (keyVault.ts)
│  └─ time.ts                        # 全部时区换算集中在这里
├─ styles/ (tokens.css, global.css)
├─ public/ (hero/, fonts/)
├─ tests/ (unit/, e2e/, fixtures/weread/)
└─ docker-compose.yml
```

---

## 9. 数据模型

<aside>
🗂️

时间统一存 UTC ISO 字符串或 Unix 秒；「某一天」统一存 Asia/Shanghai 的 `YYYY-MM-DD` 字符串。所有时区换算只在 `lib/time.ts` 中进行。

</aside>

### 9.1 表结构

**users** 用户

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | integer PK |  |
| username | text unique | 登录名 |
| password_hash | text | Argon2id |
| display_name | text | 网站显示名，如「十五」 |
| initial | text | 头像字，如「十」 |
| color | text | `maple` / `lamp` |
| avatar_url | text null | 可用微信读书头像 |
| created_at | text |  |

**sessions** 会话：`id`（随机 32 字节）、`user_id`、`expires_at`、`created_at`、`user_agent`。

**weread_connections** 微信读书连接（每人一条）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| user_id | integer PK FK |  |
| mode | text | `server_key`（方案 A）/ `push`（方案 B） |
| key_ciphertext / key_iv / key_tag | blob | AES-256-GCM 密文（仅方案 A） |
| key_last4 | text | 界面显示用 |
| push_token_hash | text null | 方案 B 上传令牌的哈希 |
| weread_vid / weread_name / weread_avatar | text | 来自 `/user` |
| status | text | `active` / `invalid` / `disconnected` |
| last_ok_at / last_error_at / last_error | text | 最近一次成功/失败 |
| connected_at | text |  |

**rounds** 轮次

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | integer PK |  |
| seq | integer unique | 第几轮，用于 URL 与罗马数字 |
| title / author / translator / title_original | text | 书目信息（来自 `/book/info`，可手改） |
| intro | text | 简介 |
| cover_url | text | 封面（只用于小图与提取书脊颜色） |
| spine_color | text | 书脊颜色 |
| hero_image | text null | 专属插画（P1） |
| planned_start / planned_end | text | `YYYY-MM-DD` |
| status | text | `planned` / `active` / `finished` |
| started_at / finished_at | text | 实际开始/结束 |
| created_by | integer FK |  |

**round_participants** 参与者（每轮两条）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| round_id + user_id | PK |  |
| book_id | text | 此人绑定的 bookId（支持不同版本） |
| reader_link | text | 来自 `/book/info` |
| chapters_json | text | 章节目录缓存 |
| chapters_synckey | integer | 目录版本，变化时刷新 |
| final_progress / final_read_seconds | integer | 归档时写入 |
| finished_at | text null | 来自 `finishTime` |
| auto_import_thoughts | integer | 是否自动显示微信读书想法，默认 1 |

**progress_snapshots** 进度快照（只追加，不修改）

| 字段 | 说明 |
| --- | --- |
| id, round_id, user_id, sync_run_id |  |
| fetched_at | 本次抓取时间 |
| progress | 0–100 |
| chapter_uid / chapter_offset / chapter_title | 当前位置 |
| record_reading_time | 累计秒数 |
| weread_update_time | 微信读书的最后阅读时间 |
| finish_time | 读完时间，可空 |
| is_start_reading | 0/1 |

去重：如果与上一条快照的 progress、chapter_uid、chapter_offset、record_reading_time 全部相同，只更新上一条的 `fetched_at`，不新增行。

**daily_stats** 每人每日统计（可重算）

| 字段 | 说明 |
| --- | --- |
| round_id + user_id + day | PK |
| read_seconds | 当天阅读秒数 |
| read_seconds_source | `readinfo`（官方逐日明细）/ `derived`（快照差值） |
| progress_end | 当天结束时的进度 |
| progress_delta | 当天进度增量 |
| chapter_end_title | 当天结束时所在章节 |
| updated_at |  |

**weread_highlights** 划线

| 字段 | 说明 |
| --- | --- |
| bookmark_id | PK（微信读书的 bookmarkId） |
| round_id, user_id, book_id |  |
| chapter_uid, chapter_title |  |
| mark_text | 划线原文 |
| range | 位置范围 |
| created_at_wr | 微信读书创建时间（Unix 秒） |
| day | 归属的共读日 |
| hidden | 本人选择「不在共读页显示」 |
| removed_at | 微信读书中已删除时标记 |

**weread_thoughts** 想法：`review_id` PK，`round_id`、`user_id`、`book_id`、`content`、`abstract`、`range`、`chapter_uid`、`chapter_name`、`star`、`created_at_wr`、`day`、`hidden`、`removed_at`。

**comments** 网站留言

| 字段 | 说明 |
| --- | --- |
| id | PK |
| round_id, user_id |  |
| day | 挂在哪一天 |
| tag | `thought` / `chapter:N` / `highlight` |
| body | 正文（纯文本，最长 2000 字） |
| quote_type / quote_id | 引用的划线/想法/留言（可空） |
| parent_id | 回复对象（只一层） |
| spoiler_progress | 写下时作者的进度，用于防剧透判断 |
| created_at / edited_at / deleted_at |  |

**sync_runs** 同步记录：`id`、`trigger`（`cron` / `manual` / `stale` / `push`）、`round_id`、`user_id`、`started_at`、`finished_at`、`status`（`ok` / `partial` / `failed`）、`request_count`、`error_code`、`error_message`。

### 9.2 归档规则

- 轮次变为 `finished` 时：执行最终同步 → 写入 `final_*` 字段 → 之后同步任务跳过该轮。
- 快照、划线、想法、留言全部保留，不压缩、不删除。

---

## 10. 同步设计

### 10.1 触发

| 触发方式 | 时间 | 范围 |
| --- | --- | --- |
| 定时 | 每天 04:00 / 12:00 / 18:00 / 22:30（Asia/Shanghai） | 进行中轮次 × 两人 |
| 手动 | 点击「同步」；全站冷却 5 分钟 | 进行中轮次 × 两人 |
| 打开页面时 | 距上次成功同步 > 2 小时，后台静默触发 | 同上 |
| 结束轮次 | 点击「完结本轮」 | 该轮 × 两人，最终一次 |

04:00 那次用于「结算昨天」：保证深夜读书的数据进入正确的日期。

### 10.2 单人单轮同步流程

```
syncParticipant(round, user):
  1. 加锁（同一 round+user 同时只能有一个同步在跑；数据库锁表或内存互斥）
  2. 取 Key（方案 A 解密；方案 B 跳过，等待推送）
  3. GET progress   = /book/getprogress {bookId}
  4. GET readinfo   = /book/readinfo {bookId}
  5. GET highlights = /book/bookmarklist {bookId}
  6. GET thoughts   = /review/list/mine {bookid, synckey, count:50} 循环到 hasMore=0
  7. 若章节目录缺失或 chapterUid 查不到 -> /book/chapterinfo 刷新缓存
  8. 事务内写库：
     a. 写进度快照（相同则只更新 fetched_at）
     b. upsert 划线 / 想法（按 bookmarkId / reviewId）
     c. 本次未出现但库里存在的划线/想法 -> 标记 removed_at
     d. 重算受影响日期的 daily_stats
  9. 记录 sync_run，释放锁
```

- 两人的同步串行执行，每个请求之间间隔 ≥ 1 秒。
- 第 3 步失败则本人本次同步失败；第 4–6 步某一步失败，已成功的部分照常写入，状态记为 `partial`。

### 10.3 每日阅读时长

1. **首选**：`/book/readinfo` 的 `readDetail.data[]`。把每项 `readDate` 转为 Asia/Shanghai 日期，直接写入 `read_seconds`，来源记 `readinfo`。
2. **降级**：`showDetail ≠ 1` 或无 `data` 时，用快照估算：某天的时长 = 当天最后一条快照的 `record_reading_time` − 前一天最后一条快照的值；来源记 `derived`，界面上显示「约 x 分钟」。
3. 两种来源冲突时，以 `readinfo` 为准，并覆盖之前的 `derived` 值。

### 10.4 每日进度增量

- `progress_end(day)` = 当天最后一条快照的 progress；当天没有快照则沿用前一天。
- `progress_delta(day)` = `progress_end(day)` − `progress_end(day − 1)`；第一天减去本轮开始前最后一条快照（没有则为 0）。
- 局限：进度只能在「同步发生时」被观察到。如果某天读了但那天没有任何同步（例如服务器宕机），这部分增量会算到下一次同步的那天。04:00 的结算同步能覆盖绝大多数情况。
- 进度可能倒退（用户往回翻）：增量为负时显示为「回读」，不显示负数。

### 10.5 划线与想法的归日与去重

- 归日：按 `createTime` 转为 Asia/Shanghai 日期。早于本轮开始日期的（以前读过这本书留下的）默认不显示，归入「此前的旧划线」折叠区。
- 去重：若某条想法有 `abstract` 和 `range`，且同一用户存在 `chapterUid` 相同、`range` 相同的划线，则时间线上只显示「原文 + 想法」这一张卡片。
- 划线重合（P1）：两人同一章节、`range` 有重叠（不同版本 bookId 时用 `markText` 文本相似度判断）则标记为「你们都划了这一句」。

### 10.6 错误处理与提示文案

| 情况 | 处理 | 给用户看的话 |
| --- | --- | --- |
| Key 无效 / 被重置 | 连接置为 `invalid`，停止该用户的自动同步 | 「微信读书连接已失效，请重新连接」 |
| 网络超时、5xx | 重试 2 次（1s、4s 后），仍失败记 `failed` | 「微信读书暂时没有回应，稍后会自动再试」 |
| 被限流 | 本轮次的自动同步推迟到下一个时间点 | 「同步太频繁了，过一会儿再试」 |
| `errcode` 其他 | 原样记录到 sync_run，不重试 | 「这次没取到数据，已记下原因」 |
| 回包结构变化（zod 校验失败） | 记录原始回包摘要（不含 Key），告警给开发者 | 「同步遇到了新情况，已通知维护者」 |
| 出现 `upgrade_info` | 正常使用数据，在管理日志里提醒升级 | 不提示用户 |

**界面上不出现** errcode、HTTP 状态码、接口名等技术术语。

### 10.7 方案 B：推送上传接口（如采用）

- `POST /api/ingest`，Header `Authorization: Bearer <个人上传令牌>`（在设置页生成，只显示一次，库里只存哈希）。
- Body 为本地同步程序整理好的 JSON：`{ roundSeq, bookId, progress{...}, readDetail[...], highlights[...], thoughts[...] }`。服务端用同一套 zod 结构校验、同一套入库逻辑处理。
- 本地同步程序是一个 Node 脚本：读取本机环境变量中的 Key → 调同样的 4 个接口 → 只挑出上述字段 → 上传。附带 macOS launchd / Windows 任务计划程序的定时配置说明。

---

## 11. 内部接口（Route Handlers）

全部需要登录（`/api/ingest` 除外，它用上传令牌）。返回 JSON；错误统一为 `{ error: { code, message } }`，`message` 用普通话。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/auth/login` | 登录 |
| POST | `/api/auth/logout` | 登出 |
| GET | `/api/rounds` | 所有轮次（书架用） |
| POST | `/api/rounds` | 创建轮次：`{ bookIdA, bookIdB?, plannedStart, plannedEnd? }` |
| GET | `/api/rounds/:seq` | 轮次总览：书目、两人当前状态、统计、同步状态 |
| PATCH | `/api/rounds/:seq` | 修改书目/日期/状态（开始、完结） |
| GET | `/api/rounds/:seq/days?before=YYYY-MM-DD&limit=14` | 每日边注分页 |
| GET | `/api/books/search?q=` | 代理 `/store/search`（用当前用户的 Key，`context` 传搜索词） |
| POST | `/api/rounds/:seq/comments` | 新留言 `{ day, tag, body, quote?, parentId? }` |
| PATCH / DELETE | `/api/comments/:id` | 编辑 / 删除自己的留言 |
| PATCH | `/api/marginalia/:type/:id` | 隐藏/显示自己的划线或想法 |
| POST | `/api/sync` | 手动同步（冷却 5 分钟；返回 sync_run id） |
| GET | `/api/sync/status` | 最近一次同步状态（顶栏轮询，同步中每 2 秒一次） |
| PUT / DELETE | `/api/me/weread` | 连接 / 断开微信读书（PUT 先调 `/user` 校验） |
| DELETE | `/api/me/weread/data` | 删除我的全部微信读书导入数据 |
| POST | `/api/ingest` | 方案 B 推送入口 |

**GET /api/rounds/:seq/days 返回结构示例**

```json
{
  "days": [
    {
      "day": "2026-12-21",
      "n": 21,
      "readers": {
        "a": {
          "progressDelta": 5, "readSeconds": 4080, "readSecondsSource": "readinfo",
          "items": [
            { "kind": "highlight", "id": "bm_123", "text": "…", "chapter": "第五章", "at": "2026-12-21T15:36:00Z" },
            { "kind": "thought", "id": "rv_456", "quote": "…", "text": "…", "at": "…" },
            { "kind": "comment", "id": 88, "tag": "thought", "text": "…", "at": "…",
              "replies": [{ "id": 89, "by": "b", "text": "…", "at": "…" }] }
          ]
        },
        "b": { "progressDelta": 4, "readSeconds": 3060, "items": [] }
      }
    }
  ],
  "nextBefore": "2026-12-07"
}
```

---

## 12. 安全与隐私

- **Key 加密：**AES-256-GCM，每条随机 12 字节 IV；主密钥 `APP_ENCRYPTION_KEY`（32 字节）只放在服务器环境变量，不入库、不入仓库。解密只在同步服务内存中进行。
- **日志脱敏：**统一的 logger 过滤 `Authorization`、`wrk-` 开头的字符串。
- **会话：**HttpOnly、Secure、SameSite=Lax Cookie；登录失败 5 次后锁定 15 分钟。
- **CSRF：**写操作校验 Origin；表单用 Server Actions 自带的防护。
- **XSS：**留言与导入内容一律按纯文本渲染，不支持 HTML。
- **权限：**只能编辑/删除/隐藏自己的内容；两人都能看到对方的全部可见内容。
- **数据删除：**断开微信读书时询问「是否同时删除已导入的划线和想法」；提供一键删除。
- **仓库：**私有；`.env*` 列入 `.gitignore`；提交前用 gitleaks 扫描。
- **对外标识：**页面不使用微信读书 Logo 与品牌字样作为装饰，只在设置页说明「数据来自你的微信读书账号」。

---

## 13. 部署与运维

### 13.1 托管

- 两人都在国内访问，海外托管（如 Vercel）在国内经常访问不稳定，不推荐。
- **推荐：**腾讯云轻量应用服务器（1 核 2G 足够）+ Docker Compose，内含 Next.js 服务和 Caddy（自动 HTTPS）。
    - 选**中国香港**地域：不需要 ICP 备案，国内访问速度通常可以接受。
    - 选**中国大陆**地域：速度最好，但绑定域名对外访问需要完成 ICP 备案。
- 服务器时区设为 Asia/Shanghai，同时代码中显式使用时区，不依赖系统时区。

### 13.2 环境变量

```bash
DATABASE_URL=file:/data/reading-together.db
APP_ENCRYPTION_KEY=<32字节base64>
SESSION_SECRET=<随机串>
WEREAD_GATEWAY_URL=https://i.weread.qq.com/api/agent/gateway
WEREAD_SKILL_VERSION=1.0.7
APP_TIMEZONE=Asia/Shanghai
SYNC_CRON="0 4,12,18 * * *;30 22 * * *"
MANUAL_SYNC_COOLDOWN_SEC=300
```

### 13.3 备份与监控

- 每天 05:00 用 SQLite `.backup` 命令导出数据库，上传到腾讯云 COS（保留 30 天）；每月手动恢复演练一次。
- 同步连续失败 3 次时，给 Fifteen 发一封邮件或推送。
- 设置页「同步记录」显示最近 20 次同步结果，方便排查。

### 13.4 许可终止时的清理

若微信读书撤销许可或停止服务：停止所有同步 → 删除 `weread_connections` 中的密钥 → 按协议要求删除导入的数据与衍生数据（网站留言属于两人自己写的内容，可保留）。

---

## 14. 开发计划与里程碑

<aside>
🛤️

顺序按真实开发推进：先让页面「长出来」，再接入真实数据，最后打磨。每个阶段结束时都应该能打开网站看到可用的东西。

</aside>

### M0 项目骨架与设计系统（约 2 天）

- 初始化 Next.js + TypeScript + Drizzle + Vitest + Playwright；配置 ESLint/Prettier。
- 把原型的颜色、字体、间距整理为 `styles/tokens.css`；字体子集化并自托管。
- 拆出静态组件：TopBar、Hero、ReaderCard、ProgressRing、PageRiver、DayRow、NoteCards、Composer、Shelf、Spine，用假数据渲染出与原型一致的页面。
- **验收：**桌面 1440px 与手机 390px 截图与原型一致；减少动态效果模式下内容完整可见。

### M1 账号、轮次与留言（约 3 天）

- 数据库表与迁移；种子脚本创建两个账号。
- 登录/登出/会话；未登录跳转。
- 轮次创建（此阶段可手填书目）、开始、完结；书架读取真实轮次；切换轮次的页面过渡。
- 留言：新增、回复、编辑、删除、引用；时间线按日分组。
- **验收：**两个账号在不同浏览器登录，互相留言回复，刷新后数据还在；完结一轮后它出现在书架上且可回看。

### M2 微信读书连接与同步（约 4 天）

- Gateway 客户端、zod 回包结构、错误映射；用真实 Key 录制回包作为测试样本（脱敏后存入 `tests/fixtures`）。
- 设置页连接/断开（Key 加密存储，`/user` 校验）。
- 开启新一轮时的搜书（`/store/search`）与书目信息、章节目录缓存。
- SyncService：进度快照、划线、想法入库；每日统计计算；定时与手动同步；同步锁；状态徽章。
- **验收：**两人各自在微信读书里读几页、划一句线、写一条想法，点「同步」后 1 分钟内在网站正确的日期下看到；第二天 04:00 后昨天的时长与进度增量正确。

### M3 时间线完善与归档（约 3 天）

- 想法与划线去重、旧划线折叠、隐藏单条、空白日期折叠、分页加载。
- 两人不同版本 bookId 的支持。
- 完结一轮：最终同步、冻结、归档总览数据。
- 所有空状态、错误状态与提示文案。
- **验收：**第 4.3 节状态表中每一项都能被构造并显示正确。

### M4 打磨与上线（约 3 天）

- 动效细节、滚动驱动动画降级、View Transitions 降级。
- 性能：首屏图片 AVIF/WebP 多尺寸；字体预加载；LCP < 2.5s（国内 4G）。
- 无障碍：对比度、焦点、键盘操作、屏幕阅读器标签。
- Docker 部署、HTTPS、备份、告警。
- 两人试用一周，修复真实使用中遇到的问题。

### M5 之后（P1 / P2）

防剧透、划线重合、每轮专属插画、书脊取色、单日页面、轮次卡片导出、表情印章、提醒推送、方案 B 本地同步程序。

---

## 15. 测试计划

| 类型 | 内容 |
| --- | --- |
| 单元 | 时区归日（23:59 / 00:01 / 04:00 边界）；进度增量（含回读、跳天、首日）；时长两种来源与覆盖规则；想法/划线去重；删除标记；Key 加解密；日志脱敏 |
| 接口 | 用 fixtures 模拟 Gateway：成功、errcode 错误、Key 失效、超时、分页 `hasMore`、`upgrade_info`、字段缺失 |
| 端到端 | 登录 → 开启一轮 → 同步（mock）→ 留言回复 → 完结 → 书架回看；两个账号权限隔离 |
| 视觉 | Playwright 在 1440 / 390 宽度截图各区块，与基准图对比 |
| 真实环境 | 用两人真实 Key 跑一次完整同步，核对与微信读书 App 中显示一致 |

---

## 16. 待确认事项

1. **Key 托管方案**：先用方案 A（服务器加密托管），还是直接做方案 B（各自本地同步）？需要朋友知情并同意。
2. **朋友的称呼与代表色**：网站上显示的名字、头像字；谁是枫红、谁是灯黄。
3. **服务器地域**：中国香港（免备案）还是大陆（需备案）；是否已有域名。
4. **「一天」的分界**：按自然日 0 点（与微信读书逐日数据一致，推荐），还是凌晨 4 点（更符合熬夜读书的直觉，但会与微信读书的日数据错位）。
5. **微信读书想法是否默认公开给对方**：默认自动显示（推荐，可单条隐藏），还是默认不显示、手动挑选？
6. **归档后是否允许补写留言**。
7. 是否需要 P2 的提醒功能，用什么渠道。

---

## 17. 参考资料

- [微信读书 Skill 官方介绍页](https://weread.qq.com/r/weread-skills)
- [Tencent/WeChatReading 仓库](https://github.com/Tencent/WeChatReading)
- [SKILL.md：调用规范与通用规则](https://github.com/Tencent/WeChatReading/blob/main/skills/SKILL.md)
- [book.md：书籍信息、章节、进度、单书阅读明细](https://github.com/Tencent/WeChatReading/blob/main/skills/book.md)
- [notes.md：划线与想法](https://github.com/Tencent/WeChatReading/blob/main/skills/notes.md)
- [search.md：搜索](https://github.com/Tencent/WeChatReading/blob/main/skills/search.md)
- [profile.md：用户信息](https://github.com/Tencent/WeChatReading/blob/main/skills/profile.md)
- [微信读书API使用许可及服务协议](https://weread.qq.com/policy?type=api_agreement)