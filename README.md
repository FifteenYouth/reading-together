# Reading Together · 共读

一个只属于两个人的私密共读网站。每轮共读一本书，自动从微信读书 Agent API Gateway 同步双方的进度、时长、划线与想法，支持每日边注留言、回复、引用与历史轮次归档。

## 页面

- `/login` — 登录页（与原型同款水墨夜色两盏灯风格，记住我 90 天）
- `/rounds/[seq]` — 轮次页（竖排书名 Hero、两盏灯进度环、书页之河 SVG、日日边注时间线、底部落笔框、旧书架）
- `/u/[username]` — 用户主页（灯火头像 Hero、统计条、26 周灯火日历、共读足迹、近来的边注、切换另一位读者）
- `/rounds/new` — 开启新一轮（支持微信读书搜书与手动填写，支持不同版本 bookId）
- `/settings` — 设置（个人资料、代表色互换、微信读书 API Key 加密连接/断开、一键删除导入数据、最近 20 次同步记录）

## 本地运行

```bash
cp .env.example .env
# 生成 32 字节 base64 填入 APP_ENCRYPTION_KEY：
# node -e "console.log(require('crypto').randomBytes(32).toString('base64'))"

npm install
npm run seed:demo   # 创建两个账号并写入 7 轮演示数据（npm run seed 仅创建账号）
npm run dev
```

默认演示账号（可通过 `.env` 修改）：

- `reader-a` / `change-me`（读者甲 · 枫红）
- `reader-b` / `change-me`（读者乙 · 灯黄）

## 常用命令

- `npm run typecheck` — TypeScript 类型检查
- `npm test` — 运行 Vitest 单元测试
- `npm run build` — Next.js 生产构建（`output: "standalone"`）
- `npm run user:create -- <username> <password> [displayName] [initial] [maple|lamp]` — 创建或重置账号密码

## 同步与安全

- 定时同步默认每天 `04:00`、`12:00`、`18:00`、`22:30`（`Asia/Shanghai`），可通过 `SYNC_CRON` 调整。
- 微信读书 API Key 使用 AES-256-GCM 加密存储，界面仅显示末 4 位，日志自动脱敏。
- 全站设置 `noindex, nofollow, noarchive` 与 `robots.txt` 禁止搜索引擎收录。
- 写操作校验 `Origin`，登录失败 5 次锁定 15 分钟，会话 Cookie 为 `HttpOnly` + `SameSite=Lax`。
