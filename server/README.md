# Verso 云端后端服务（`server/`）

**零第三方依赖、零 `npm install` 卡顿、单目录数据卷 5 分钟一键迁移** 的纯原生 Node.js 24 LTS TypeScript 后端。

- **运行时**：Node.js 24（内置 `node:sqlite` + 原生 TypeScript + `node:crypto` + 原生 `FormData` 文件上传）
- **数据落盘**：所有可变数据集中存放在唯一目录（默认 `/opt/dengye-data/`）：
  - `db/dengye.db`（WAL 模式 SQLite）
  - `books/`（管理员上传的 EPUB、TXT、MD、HTML、DOCX、FB2、RTF、MOBI、AZW3、PDF 和 CBZ，默认每本上限 250 MiB，可通过 `MAX_BOOK_MB` 调整）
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
   **第一位注册的用户将自动成为超级管理员**（`is_admin = 2`），后续可在 App「我的 → 成员与权限」中管理成员。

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

## 三、权限体系（成员 / 普通管理员 / 超级管理员）

| 能力 | 普通成员 `is_admin=0` | 普通管理员 `is_admin=1` | 超级管理员 `is_admin=2` |
| --- | --- | --- | --- |
| 浏览书库、加入书架、上传微信读时/笔记/书签 | ✓ | ✓ | ✓ |
| 上传公共书库电子书 | × | ✓ | ✓ |
| 编辑公共书目和封面 | 仅自己上传的书 | 仅自己上传的书 | 全部书籍 |
| 删除公共书籍、修改共读精选或微信读书关联 | × | 仅自己上传的书 | 全部书籍 |
| 查看/修改注册邀请码 | × | ✓ | ✓ |
| 修改用户角色（普通成员/管理员/超管） | × | × | ✓（不能在此接口改自己） |
| 删除用户账号 | × | × | ✓（不能删除自己） |

- 把现有部署中的某个账号设为超级管理员（Docker 部署推荐在容器内执行；非 Docker 部署在 `server/` 目录执行 `node src/grant-super.ts <登录账号>`）：
  ```bash
  cd /opt/dengye-server
  docker compose exec dengye-api node src/grant-super.ts <登录账号>
  ```
  脚本读取 `DATA_DIR`（容器内已默认为 `/data`，非容器未设置时为 `./data`）。修改后重新登录 App 生效。
- 超级管理员在「我的 → 成员与权限」可将其他成员设为「普通成员 / 管理员 / 超级管理员」，并在二次确认后删除测试账号。普通成员和普通管理员看不到这些修改控件（设置页保留只读入口供管理员查看成员）。

## 四、用户数据持久化与同步约定

- **微信读书密钥**：`PUT /api/me/weread` 用 AES-256-GCM 加密存入 `users.weread_key_enc`；`GET /api/me/weread`（需登录）仅向密钥所有者返回解密后的 `apiKey`、`gatewayUrl`、`userName`。`wereadConnected` 只表示已保存，不泄露明文。
- **主密钥不可丢失**：解密依赖环境变量 `APP_ENCRYPTION_KEY` 或数据目录中的 `<DATA_DIR>/.app_secret_key`（Docker 默认映射为宿主机 `/opt/dengye-data/.app_secret_key`）。**换机、备份、重建容器时务必保留整个数据目录或 `APP_ENCRYPTION_KEY`**，否则已保存的微信读书 Key 无法解密。
- **退出登录不清空云端数据**：`POST /api/auth/logout` 只注销当前会话令牌，绝不删除用户、读时、划线、想法、书签或微信读书 Key。App 端退出登录也不再清除本机已验证的微信读书配置。
- **阅读时长幂等**：`POST /api/stats/reading` 支持可选 `operationId`（≤100 字符）。客户端本地心跳先写入本机待上传队列，再携带同一个 `operationId` 重传；服务端在 `reading_receipts(user_id, book_id, operation)` 中去重，重试不会重复累加。旧表对 `books(id)` 的外键会在启动时自动迁移移除，因此书目删改也不会卡死读时重试。
- **进度时间戳合并**：`PUT /api/books/:id/progress` 接受可选 `updatedAt`（毫秒），只有当 `updatedAt >= 服务端已有 updated_at` 时才覆盖进度；书目接口额外返回 `progressUpdatedAt` 与 `uploadedBy`。`PUT /api/books/:id/shelf` 只改 `in_shelf`，不再改动进度 `updated_at`。
- **划线与想法**：`PUT /api/books/:id/annotations` 按 `client_annotation_id`（请求里的 `id`）在 `(user_id, book_id)` 范围内幂等更新，保存并比较 `updatedAt`（仅当新 `updatedAt >= 已存 updated_at` 才更新），不同账号的同名微信笔记不会互相覆盖。客户端同步采用「双向合并 + 删除墓碑」，不会用空响应清空本地笔记。

## 五、书友、共读与私信

- 同一云端书房（同一服务端实例）的成员默认互为书友；任何一方调用 `PUT /api/friends/:id/block`（body `{"blocked": true}`）屏蔽后，双向解除书友可见性：互相看不到对方的共读想法、回复、共读轮次、在读信息，不能加入对方发起的共读轮次，也不能互发私信；解除屏蔽后恢复。
- 私信接口：`GET /api/friends/:id/messages`（返回最近 50 条并把对方发来的消息标记已读，响应头 `Cache-Control: private, no-store`）、`POST /api/friends/:id/messages`（body `{"content": "..."}`，1–2000 字）。`GET /api/members` 返回 `isSuperAdmin`、`isFriend`、`blocked`、`unread`。
- 共读接口（`GET /api/coread/rounds` 等）已按书友可见性过滤；加入共读 `POST /api/rounds/:roundId/join` 会校验发起人与加入者是否仍为书友。结营与删除共读想法/回复仅发起人或超级管理员可操作（普通管理员不再能越权删除他人共读内容）。

## 六、服务端更新与回滚

更新服务端代码不会重置数据。标准更新流程：

```bash
cd /opt/dengye-server
# 1. 先热备份（备份会包含数据库、书籍、封面、头像以及 .app_secret_key）
./scripts/backup.sh
# 2. 替换 server/ 代码后重建并重启容器（数据卷 /opt/dengye-data 保持不变）
docker compose up -d --build
# 3. 验证
curl http://127.0.0.1:8787/api/health
```

注意：**仅升级手机 APK 而不升级服务端时，客户端的新同步字段（如 `operationId` 去重、`GET /api/me/weread` 恢复密钥）在旧服务端上不生效**。要让「重新登录不丢数据、退出后还能恢复密钥」完整生效，请同步部署本目录对应版本的服务端。

## 七、本地开发与自动化测试
```bash
cd server
node src/index.ts            # 本地启动（数据存于 ./data）
npm test                     # 运行全部端到端测试（权限、共读、同步、读时、书评）
```

---

## 八、核心 API 概览

- **健康检查**：`GET /api/health`
- **账号认证**：`POST /api/auth/register`、`POST /api/auth/login`、`POST /api/auth/logout`、`GET /api/auth/me`
- **资料、头像与设置**：`PATCH /api/me/profile`（含 `readerPrefs` 云端排版备份）、`PUT /api/me/password`、`POST /api/me/avatar`、`DELETE /api/me/avatar`、`GET /api/avatars/:filename`、`GET/PUT/DELETE /api/me/weread`
- **成员与邀请码**：`GET /api/members`、`PATCH /api/members/:id/role`（仅超管，body `isAdmin` + 可选 `isSuperAdmin`）、`DELETE /api/members/:id`（仅超管，不可删自己）、`GET/PUT /api/admin/invite`（管理员及以上）
- **公共书库**：`GET /api/books`、`POST /api/books`（管理员 multipart 上传书籍及封面）、`GET /api/books/:id`、`PATCH /api/books/:id`（超管或上传者本人）、`DELETE /api/books/:id`（超管或仍有管理员权限的上传者）、`GET /api/books/:id/file`（支持 `ETag` 304）、`GET /api/books/:id/cover`
- **书架 / 进度 / 划线 / 书签 / 双源读时**：`PUT /api/books/:id/shelf`、`PUT /api/books/:id/progress`、`GET/PUT/DELETE /api/books/:id/annotations`、`GET/POST/DELETE /api/books/:id/bookmarks`、`POST /api/stats/reading`、`GET /api/stats/profile`
- **书籍短评与长评**：`GET /api/books/:id/reviews?kind=short|long&offset=0&limit=30`（`kind` 可省略，返回两类计数及下一页偏移），`POST /api/books/:id/reviews`，`PUT /api/books/:id/reviews/:reviewId`（也支持 `PATCH` 整条更新），`DELETE /api/books/:id/reviews/:reviewId`。所有操作均需要登录；只有作者可以修改/删除点评，管理员也不能代改。短评正文最多 500 字、无需标题；长评标题 1–120 字、正文最多 12,000 字。书评与批注及共读独立，删除公共书籍时由数据库外键清理。旧数据库启动时自动添加书评表，不删除原数据。本机私藏点评不会调用这些接口。
- **单书读时**：`GET /api/books/:id/reading-stats`，仅返回当前登录用户在该书中的 `readerSeconds`（本机阅读上报）和 `wereadSeconds`（微信读书同步）两类累计秒数，未记录为 0。
- **个人统计**：`GET /api/stats/profile` 保留账号累计 Dengye 读时与历史热力图，`wereadSeconds` 只统计当前账号 `user_books.in_shelf` 的各书已导入总秒数（明确绑定同一微信读书书目 ID 的不同版本只取最大值，不按书名猜测）；返回 `bookTimes`（当前账号各书的精确读时，包括移出书架的记录，供客户端恢复）。历史每日统计独立，不用于补算书架微信读时。可选 `endDate=YYYY-MM-DD` 按客户端本地日期返回最近七个自然日；新增 `dailyTotals`（每日合计与未能细分到书目的真实历史剩余）和 `dailyBookTimes`（有来源的每日单书秒数、已知书名作者，含归档书目）。旧版历史仅有合计时不推算单书分配。同步过的云端 Dengye 心跳不可重复加到客户端本机累计中。删除公共书籍时，读时来源记录归档保留；移出/恢复书架不删除记录。旧客户端可继续读取原响应字段，客户端遇到旧服务器无 `bookTimes` 时可使用已验证本机记录或单书接口。
- **多人共读与回复**：`GET/POST/DELETE /api/books/:id/coread`、`POST /api/coread/:crId/replies`、`DELETE /api/coread/replies/:replyId`
