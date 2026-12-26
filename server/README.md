# 灯页 · Dengye 云端后端服务（`server/`）

**零第三方依赖、零 `npm install` 卡顿、单目录数据卷 5 分钟一键迁移** 的纯原生 Node.js 24 LTS TypeScript 后端。

- **运行时**：Node.js 24（内置 `node:sqlite` + 原生 TypeScript + `node:crypto` + 原生 `FormData` 文件上传）
- **数据落盘**：所有可变数据集中存放在唯一目录（默认 `/opt/dengye-data/`）：
  - `db/dengye.db`（WAL 模式 SQLite）
  - `books/`（管理员上传的 EPUB / TXT）
  - `covers/`（书目封面）
  - `avatars/`（用户裁剪后的头像）
  - `.app_secret_key`（微信读书 Key 的 AES-256-GCM 加密主密钥）

---

## 一、首次部署到国内服务器（约 2 分钟）

1. 将整个 `server/` 目录上传到你的服务器（例如 `/opt/dengye-server`）。
2. 初始化配置：
   ```bash
   cd /opt/dengye-server
   cp .env.example .env
   # 可按需编辑 INVITE_CODE（小圈子邀请码）或 BIND_PORT
   nano .env
   ```
3. 一键启动（无域名、直接用 `IP:8787`）：
   ```bash
   docker compose up -d --build
   ```
4. 检查服务健康状态：
   ```bash
   curl http://127.0.0.1:8787/api/health
   ```
5. 记得在云服务器安全组 / 防火墙放行 `8787/tcp`。  
   **第一位注册的用户将自动成为管理员**，后续可在 App「我的 → 成员与权限」中动态授予/收回管理员或修改邀请码。

> 如已绑定域名（需大陆 ICP 备案或使用香港/新加坡节点），编辑 `Caddyfile` 填入你的域名后执行：
> `docker compose --profile https up -d` 即可自动签发并续签 HTTPS 证书。

---

## 二、服务器过期换机（5 分钟无损迁移）

1. **在旧服务器一键热备份**（无需停机）：
   ```bash
   cd /opt/dengye-server
   chmod +x scripts/*.sh
   ./scripts/backup.sh
   # 生成 dengye-backup-YYYYMMDD-HHMMSS.tar.gz
   ```
2. **传到新服务器**（`scp` 或下载再上传），并复制 `server/` 与 `.env`。
3. **在新服务器一键恢复启动**：
   ```bash
   cd /opt/dengye-server
   ./scripts/restore.sh /path/to/dengye-backup-xxxx.tar.gz
   ```
4. 切换域名 DNS（或让书友在 App 登录页/设置页更新服务器地址）即可无缝继续阅读，账号、电子书、划线、共读回复、双源读时 100% 保留。

---

## 三、本地开发与自动化测试

```bash
cd server
node src/index.ts            # 本地启动（数据存于 ./data）
node --test test/api.test.ts # 运行端到端自动化集成测试
```

---

## 四、核心 API 概览

- **健康检查**：`GET /api/health`
- **账号认证**：`POST /api/auth/register`、`POST /api/auth/login`、`POST /api/auth/logout`、`GET /api/auth/me`
- **资料、头像与设置**：`PATCH /api/me/profile`、`PUT /api/me/password`、`POST /api/me/avatar`、`DELETE /api/me/avatar`、`GET /api/avatars/:filename`、`PUT/DELETE /api/me/weread`
- **成员与邀请码**：`GET /api/members`、`PATCH /api/members/:id/role`（管理员）、`GET/PUT /api/admin/invite`（管理员）
- **公共书库**：`GET /api/books`、`POST /api/books`（管理员 multipart 上传 EPUB/TXT + 封面）、`GET /api/books/:id`、`PATCH /api/books/:id`、`DELETE /api/books/:id`、`GET /api/books/:id/file`（支持 `ETag` 304）、`GET /api/books/:id/cover`
- **书架 / 进度 / 划线 / 书签 / 双源读时**：`PUT /api/books/:id/shelf`、`PUT /api/books/:id/progress`、`GET/PUT/DELETE /api/books/:id/annotations`、`GET/POST/DELETE /api/books/:id/bookmarks`、`POST /api/stats/reading`、`GET /api/stats/profile`
- **书籍短评与长评**：`GET /api/books/:id/reviews?kind=short|long&offset=0&limit=30`（`kind` 可省略，返回两类计数及下一页偏移），`POST /api/books/:id/reviews`，`PUT /api/books/:id/reviews/:reviewId`（也支持 `PATCH` 整条更新），`DELETE /api/books/:id/reviews/:reviewId`。所有操作均需要登录；只有作者可以修改/删除点评，管理员也不能代改。短评正文最多 500 字、无需标题；长评标题 1–120 字、正文最多 12,000 字。书评与批注及共读独立，删除公共书籍时由数据库外键清理。旧数据库启动时自动添加书评表，不删除原数据。本机私藏点评不会调用这些接口。
- **单书读时**：`GET /api/books/:id/reading-stats`，仅返回当前登录用户在该书中的 `readerSeconds`（本机阅读上报）和 `wereadSeconds`（微信读书同步）两类累计秒数，未记录为 0。
- **个人统计**：`GET /api/stats/profile` 保留账号累计 Dengye 读时与历史热力图，`wereadSeconds` 只统计当前账号 `user_books.in_shelf` 的各书已导入总秒数（明确绑定同一微信读书书目 ID 的不同版本只取最大值，不按书名猜测）；返回 `bookTimes`（当前账号各书的精确读时，包括移出书架的记录，供客户端恢复）。历史每日统计独立，不用于补算书架微信读时。可选 `endDate=YYYY-MM-DD` 按客户端本地日期返回最近七个自然日；新增 `dailyTotals`（每日合计与未能细分到书目的真实历史剩余）和 `dailyBookTimes`（有来源的每日单书秒数、已知书名作者，含归档书目）。旧版历史仅有合计时不推算单书分配。同步过的云端 Dengye 心跳不可重复加到客户端本机累计中。删除公共书籍时，读时来源记录归档保留；移出/恢复书架不删除记录。旧客户端可继续读取原响应字段，客户端遇到旧服务器无 `bookTimes` 时可使用已验证本机记录或单书接口。
- **多人共读与回复**：`GET/POST/DELETE /api/books/:id/coread`、`POST /api/coread/:crId/replies`、`DELETE /api/coread/replies/:replyId`
