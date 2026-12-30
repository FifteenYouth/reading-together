import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import type { AddressInfo } from "node:net";
import { createApp } from "../src/app.ts";
import { hotBackupSqlite } from "../src/db.ts";

// 合法 1×1 PNG 魔数测试图
const SAMPLE_PNG = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
  "base64"
);

// 合法最小 JPEG 魔数头
const SAMPLE_JPEG = Buffer.from([
  0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01, 0xff, 0xd9,
]);

test("Dengye server full end-to-end API workflow", async () => {
  const tempRoot = fs.mkdtempSync(path.join(os.tmpdir(), "dengye-srv-test-"));
  const app = createApp({ port: 0, host: "127.0.0.1", dataDir: tempRoot });

  await new Promise<void>((resolve) => app.server.listen(0, "127.0.0.1", resolve));
  const addr = app.server.address() as AddressInfo;
  const baseUrl = `http://127.0.0.1:${addr.port}`;

  const reqJson = async (
    method: string,
    route: string,
    body?: unknown,
    token?: string
  ): Promise<{ status: number; data: Record<string, any> }> => {
    const headers: Record<string, string> = {};
    if (body !== undefined) headers["Content-Type"] = "application/json";
    if (token) headers.Authorization = `Bearer ${token}`;
    const res = await fetch(`${baseUrl}${route}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
    const text = await res.text();
    const data = text ? JSON.parse(text) : {};
    return { status: res.status, data };
  };

  try {
    // 1. Health
    const health = await reqJson("GET", "/api/health");
    assert.equal(health.status, 200);
    assert.equal(health.data.ok, true);
    assert.equal(health.data.usersCount, 0);

    // 2. First user registers & becomes admin automatically
    const reg1 = await reqJson("POST", "/api/auth/register", {
      username: "zhouyuan",
      password: "password123",
      displayName: "周远",
    });
    assert.equal(reg1.status, 201);
    assert.equal(reg1.data.user.isAdmin, true);
    assert.equal(reg1.data.user.isSuperAdmin, true);
    const adminToken: string = reg1.data.token;
    const adminId: string = reg1.data.user.id;

    // 3. Admin sets invite code; 2nd user rejected without valid code, succeeds with code
    const setInv = await reqJson("PUT", "/api/admin/invite", { inviteCode: "DENGYE-2026" }, adminToken);
    assert.equal(setInv.status, 200);

    const badReg2 = await reqJson("POST", "/api/auth/register", {
      username: "linyu",
      password: "password123",
      displayName: "林屿",
      inviteCode: "WRONG",
    });
    assert.equal(badReg2.status, 403);

    const reg2 = await reqJson("POST", "/api/auth/register", {
      username: "linyu",
      password: "password123",
      displayName: "林屿",
      inviteCode: "DENGYE-2026",
    });
    assert.equal(reg2.status, 201);
    assert.equal(reg2.data.user.isAdmin, false);
    const memberToken: string = reg2.data.token;
    const memberId: string = reg2.data.user.id;

    // Same-room members are friends by default, with direct messages available.
    const memberList = await reqJson("GET", "/api/members", undefined, memberToken);
    assert.equal(memberList.status, 200);
    assert.equal(memberList.data.members.find((m: any) => m.id === adminId)?.isFriend, true);
    const sent = await reqJson("POST", `/api/friends/${adminId}/messages`, { content: "你好，书友" }, memberToken);
    assert.equal(sent.status, 201);
    const inbox = await reqJson("GET", `/api/friends/${memberId}/messages`, undefined, adminToken);
    assert.equal(inbox.data.messages.some((m: any) => m.content === "你好，书友"), true);
    const regularRoleChange = await reqJson("PATCH", `/api/members/${adminId}/role`, { isAdmin: false }, memberToken);
    assert.equal(regularRoleChange.status, 403);
    await reqJson("PUT", `/api/friends/${adminId}/block`, { blocked: true }, memberToken);
    const blockedMessage = await reqJson("POST", `/api/friends/${adminId}/messages`, { content: "should fail" }, memberToken);
    assert.equal(blockedMessage.status, 403);
    await reqJson("PUT", `/api/friends/${adminId}/block`, { blocked: false }, memberToken);

    // 4. Profile & settings update
    const updProf = await reqJson(
      "PATCH",
      "/api/me/profile",
      {
        displayName: "周远·灯下",
        motto: "慢一点读完每本好书",
        accentLamp: "pine",
        themeMode: "dark",
        defaultCoreadOn: false,
      },
      adminToken
    );
    assert.equal(updProf.status, 200);
    assert.equal(updProf.data.user.displayName, "周远·灯下");
    assert.equal(updProf.data.user.accentLamp, "pine");
    assert.equal(updProf.data.user.themeMode, "dark");
    assert.equal(updProf.data.user.defaultCoreadOn, false);

    // 5. Avatar upload (magic-byte check + cleanup old file + delete)
    const badAvForm = new FormData();
    badAvForm.append("avatar", new File([Buffer.from("not an image")], "fake.png", { type: "image/png" }));
    const badAvRes = await fetch(`${baseUrl}/api/me/avatar`, {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: badAvForm,
    });
    assert.equal(badAvRes.status, 400);

    const avForm1 = new FormData();
    avForm1.append("avatar", new File([SAMPLE_PNG], "avatar.png", { type: "image/png" }));
    const avRes1 = await fetch(`${baseUrl}/api/me/avatar`, {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: avForm1,
    });
    assert.equal(avRes1.status, 200);
    const avData1 = (await avRes1.json()) as { user: { avatarUrl: string } };
    assert.ok(avData1.user.avatarUrl.startsWith("/api/avatars/"));
    const avFile1Name = path.basename(avData1.user.avatarUrl);
    assert.equal(fs.existsSync(path.join(tempRoot, "avatars", avFile1Name)), true);

    const avFetch = await fetch(`${baseUrl}${avData1.user.avatarUrl}`);
    assert.equal(avFetch.status, 200);
    assert.equal(avFetch.headers.get("content-type"), "image/png");

    // Re-upload cleans previous avatar file
    const avForm2 = new FormData();
    avForm2.append("avatar", new File([SAMPLE_JPEG], "avatar2.jpg", { type: "image/jpeg" }));
    const avRes2 = await fetch(`${baseUrl}/api/me/avatar`, {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: avForm2,
    });
    assert.equal(avRes2.status, 200);
    assert.equal(fs.existsSync(path.join(tempRoot, "avatars", avFile1Name)), false);

    // 6. WeRead key encrypted storage (never exposes plaintext)
    const wrSave = await reqJson(
      "PUT",
      "/api/me/weread",
      { apiKey: "wrk-super-secret-1234", wereadUserName: "周远" },
      adminToken
    );
    assert.equal(wrSave.status, 200);
    assert.equal(wrSave.data.user.wereadConnected, true);
    assert.equal("weread_key_enc" in wrSave.data.user, false);
    assert.equal(JSON.stringify(wrSave.data).includes("wrk-super-secret-1234"), false);

    const login = await reqJson("POST", "/api/auth/login", {username:"zhouyuan", password:"password123"});
    const restored = await reqJson("GET", "/api/me/weread", undefined, login.data.token);
    assert.equal(restored.status, 200);
    assert.ok(restored.data.apiKey === "wrk-super-secret-1234");
    assert.ok(!(await reqJson("GET", "/api/me/weread", undefined, memberToken)).data.apiKey);
    const rawRow = app.db.prepare("SELECT weread_key_enc FROM users WHERE id = ?").get(adminId) as {
      weread_key_enc: string;
    };
    assert.ok(rawRow.weread_key_enc.startsWith("v1:"));
    assert.equal(rawRow.weread_key_enc.includes("wrk-super-secret-1234"), false);

    // 7. Password change invalidates old secondary session
    const secondLogin = await reqJson("POST", "/api/auth/login", {
      username: "zhouyuan",
      password: "password123",
      deviceName: "OldDevice",
    });
    assert.equal(secondLogin.status, 200);
    const oldToken: string = secondLogin.data.token;

    const pwChange = await reqJson(
      "PUT",
      "/api/me/password",
      { currentPassword: "password123", newPassword: "newpassword456" },
      adminToken
    );
    assert.equal(pwChange.status, 200);

    const oldMe = await reqJson("GET", "/api/auth/me", undefined, oldToken);
    assert.equal(oldMe.status, 401);
    const activeMe = await reqJson("GET", "/api/auth/me", undefined, adminToken);
    assert.equal(activeMe.status, 200);

    // 8. Role guards: non-admin rejected, cannot demote last admin
    const badRole = await reqJson("PATCH", `/api/members/${memberId}/role`, { isAdmin: true }, memberToken);
    assert.equal(badRole.status, 403);
    const demoteLast = await reqJson("PATCH", `/api/members/${adminId}/role`, { isAdmin: false, isSuperAdmin: false }, adminToken);
    assert.equal(demoteLast.status, 400);

    // 9. Shared library upload: non-admin rejected, admin uploads EPUB + cover
    const badBookForm = new FormData();
    badBookForm.append("title", "Forbidden Book");
    const badBookRes = await fetch(`${baseUrl}/api/books`, {
      method: "POST",
      headers: { Authorization: `Bearer ${memberToken}` },
      body: badBookForm,
    });
    assert.equal(badBookRes.status, 403);

    const fakeEpubBytes = Buffer.from("PK\x03\x04dengye-epub-content");
    const bookForm = new FormData();
    bookForm.append("title", "悉达多");
    bookForm.append("author", "赫尔曼·黑塞");
    bookForm.append("translator", "姜乙");
    bookForm.append("category", "哲学");
    bookForm.append("coreadFeatured", "true");
    bookForm.append("file", new File([fakeEpubBytes], "siddhartha.epub", { type: "application/epub+zip" }));
    bookForm.append("cover", new File([SAMPLE_PNG], "cover.png", { type: "image/png" }));

    const uploadRes = await fetch(`${baseUrl}/api/books`, {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}` },
      body: bookForm,
    });
    assert.equal(uploadRes.status, 201);
    const uploadData = (await uploadRes.json()) as { book: Record<string, any> };
    const bookId: string = uploadData.book.id;
    assert.equal(uploadData.book.title, "悉达多");
    assert.equal(uploadData.book.hasFile, true);
    assert.ok(uploadData.book.coverUrl);

    // Member lists library & downloads EPUB with ETag -> 304 cache hit
    const listRes = await reqJson("GET", "/api/books?q=黑塞", undefined, memberToken);
    assert.equal(listRes.status, 200);
    assert.equal(listRes.data.books.length, 1);

    const dl1 = await fetch(`${baseUrl}/api/books/${bookId}/file`, {
      headers: { Authorization: `Bearer ${memberToken}` },
    });
    assert.equal(dl1.status, 200);
    const etag = dl1.headers.get("etag") ?? "";
    assert.ok(etag.length > 0);
    const dlBuf = Buffer.from(await dl1.arrayBuffer());
    assert.deepEqual(dlBuf, fakeEpubBytes);

    const dl2 = await fetch(`${baseUrl}/api/books/${bookId}/file`, {
      headers: { Authorization: `Bearer ${memberToken}`, "If-None-Match": etag },
    });
    assert.equal(dl2.status, 304);

    // 10. Shelf, progress & annotations (replaceWeRead preserves LOCAL)
    const shelfPut = await reqJson("PUT", `/api/books/${bookId}/shelf`, { inShelf: true }, memberToken);
    assert.equal(shelfPut.status, 200);
    assert.equal(shelfPut.data.inShelf, true);

    const progPut = await reqJson(
      "PUT",
      `/api/books/${bookId}/progress`,
      { currentChapter: 1, currentCharOffset: 420, progress: 35.5, wereadProgress: 60.0 },
      memberToken
    );
    assert.equal(progPut.status, 200);
    assert.equal(progPut.data.progress, 35.5);

    await reqJson(
      "PUT",
      `/api/books/${bookId}/annotations`,
      {
        annotations: [
          {
            id: "ann_local_1",
            chapterIndex: 0,
            chapterTitle: "第一卷",
            startOffset: 10,
            endOffset: 28,
            quoteText: "知识可以传授，智慧却不能",
            noteText: "本地笔记",
            style: "wave",
            color: "lamp",
            source: "LOCAL",
          },
          {
            id: "ann_wr_old",
            chapterIndex: 0,
            chapterTitle: "第一卷",
            startOffset: 40,
            endOffset: 60,
            quoteText: "旧的微信读书划线",
            source: "WEREAD",
          },
        ],
      },
      memberToken
    );

    const replaced = await reqJson(
      "PUT",
      `/api/books/${bookId}/annotations`,
      {
        replaceWeRead: true,
        annotations: [
          {
            id: "ann_wr_new",
            chapterIndex: 0,
            chapterTitle: "第一卷",
            startOffset: 45,
            endOffset: 70,
            quoteText: "新的微信读书划线",
            source: "WEREAD",
          },
        ],
      },
      memberToken
    );
    assert.equal(replaced.status, 200);
    const annIds = replaced.data.annotations.map((a: { id: string }) => a.id).sort();
    assert.deepEqual(annIds, ["ann_local_1", "ann_wr_new"]);

    // 11. Dual-source reading stats isolation (WeRead sync never overwrites local seconds)
    const today = new Intl.DateTimeFormat("en-CA", {
      timeZone: "Asia/Shanghai",
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
    }).format(new Date());

    await reqJson(
      "POST",
      "/api/stats/reading",
      { bookId, readerDeltaSeconds: 300, dateKey: today },
      memberToken
    );
    await reqJson(
      "POST",
      "/api/stats/reading",
      { bookId, totalWeReadSeconds: 1800, wereadDailyMap: { [today]: 1200 } },
      memberToken
    );
    const statsRes = await reqJson("GET", "/api/stats/profile", undefined, memberToken);
    assert.equal(statsRes.status, 200);
    assert.equal(statsRes.data.stats.localSeconds, 300);
    assert.equal(statsRes.data.stats.wereadSeconds, 1800);
    assert.equal(statsRes.data.stats.streakDays, 1);
    assert.equal(statsRes.data.stats.heatmapLevels.length, 84);
    assert.ok(statsRes.data.stats.heatmapLevels[83] >= 2);

    // 12. Multi-user Co-Reading & Spoiler & Reply thread
    const crCreate = await reqJson(
      "POST",
      `/api/books/${bookId}/coread`,
      {
        chapterIndex: 0,
        chapterTitle: "第一卷",
        startOffset: 10,
        endOffset: 28,
        quoteText: "知识可以传授，智慧却不能",
        thoughtText: "这段是后文伏笔，注意剧透。",
        isSpoiler: true,
      },
      adminToken
    );
    assert.equal(crCreate.status, 201);
    const crId: string = crCreate.data.item.id;
    const peerNotes = await reqJson("GET", `/api/books/${bookId}/coread`, undefined, memberToken);
    assert.equal(peerNotes.status, 200);
    assert.equal(peerNotes.data.items[0].id, crId);
    assert.equal(peerNotes.data.items[0].isMine, false);
    assert.equal(peerNotes.data.items[0].thoughtText, "这段是后文伏笔，注意剧透。");

    const replyCreate = await reqJson(
      "POST",
      `/api/coread/${crId}/replies`,
      { content: "刚读到这里，共鸣很深！" },
      memberToken
    );
    assert.equal(replyCreate.status, 201);
    const replyId: string = replyCreate.data.reply.id;

    const crList = await reqJson("GET", `/api/books/${bookId}/coread`, undefined, adminToken);
    assert.equal(crList.status, 200);
    assert.equal(crList.data.items.length, 1);
    assert.equal(crList.data.items[0].isSpoiler, true);
    assert.equal(crList.data.items[0].replies.length, 1);
    assert.equal(crList.data.items[0].replies[0].authorName, "林屿");

    const delReply = await reqJson("DELETE", `/api/coread/replies/${replyId}`, undefined, memberToken);
    assert.equal(delReply.status, 204);

    // 13. Multi-round co-reading: create -> list -> join -> leave -> finish
    const roundCreate = await reqJson(
      "POST",
      `/api/books/${bookId}/rounds`,
      { title: "第一轮共读 · 现代主义切片" },
      memberToken
    );
    assert.equal(roundCreate.status, 201);
    const roundId: string = roundCreate.data.round.id;
    assert.equal(roundCreate.data.round.roundNumber, 1);
    assert.equal(roundCreate.data.round.participants.length, 1);

    const roundJoin = await reqJson("POST", `/api/rounds/${roundId}/join`, {}, adminToken);
    assert.equal(roundJoin.status, 200);

    const roundsList = await reqJson("GET", "/api/coread/rounds", undefined, adminToken);
    assert.equal(roundsList.status, 200);
    assert.equal(roundsList.data.rounds.length, 1);
    assert.equal(roundsList.data.rounds[0].participants.length, 2);

    const roundLeave = await reqJson("POST", `/api/rounds/${roundId}/leave`, {}, adminToken);
    assert.equal(roundLeave.status, 200);

    const roundFinish = await reqJson("POST", `/api/rounds/${roundId}/finish`, {}, memberToken);
    assert.equal(roundFinish.status, 200);

    const joinFinished = await reqJson("POST", `/api/rounds/${roundId}/join`, {}, adminToken);
    assert.equal(joinFinished.status, 400);

    // 14. Hot SQLite backup snapshot
    const backupFile = path.join(tempRoot, "backup-test.db");
    hotBackupSqlite(app.db, backupFile);
    assert.equal(fs.existsSync(backupFile), true);
    assert.ok(fs.statSync(backupFile).size > 0);

    // 15. A format field must not turn an unsupported extension into an EPUB.
    for (const fileName of ["unknown.bin", "unknown.constructor", "unknown.zip"]) {
      const invalid = new FormData();
      invalid.append("title", "Unknown");
      invalid.append("format", "EPUB");
      invalid.append("file", new Blob(["unsupported"]), fileName);
      const response = await fetch(`${baseUrl}/api/books`, {
        method: "POST", headers: { Authorization: `Bearer ${adminToken}` }, body: invalid,
      });
      assert.equal(response.status, 400);
      assert.equal((await response.json() as { error: string }).error, "unsupported_format");
    }
    // Exercise the transport independently of Android's document validation.
    for (const sample of [
      { fileName: "notes.mdown", format: "MD", mime: "text/plain", expectedMime: "text/markdown", bytes: Buffer.from("## Notes") },
      { fileName: "book.txt", format: "TXT", mime: "text/plain", expectedMime: "text/plain", bytes: Buffer.from("text") },
      { fileName: "book.prc", format: "MOBI", mime: "application/octet-stream", expectedMime: "application/x-mobipocket-ebook", bytes: Buffer.from("BOOKMOBI") },
      { fileName: "book.kf8", format: "AZW3", mime: "application/octet-stream", expectedMime: "application/vnd.amazon.ebook", bytes: Buffer.from("BOOKMOBI") },
      { fileName: "book.docx", format: "DOCX", mime: "application/zip", expectedMime: "application/vnd.openxmlformats-officedocument.wordprocessingml.document", bytes: Buffer.from("PK") },
      { fileName: "book.fb2.zip", format: "FB2", mime: "application/zip", expectedMime: "application/x-fictionbook+xml", bytes: Buffer.from("PK") },
      { fileName: "book.xhtml", format: "HTML", mime: "text/html", expectedMime: "application/octet-stream", bytes: Buffer.from("<p>html</p>") },
      { fileName: "book.RTF", format: "RTF", mime: "text/rtf", expectedMime: "application/rtf", bytes: Buffer.from("rtf") },
      { fileName: "notes.md", format: "MD", mime: "text/markdown", expectedMime: "text/markdown", bytes: Buffer.from("# Title\nBody", "utf8") },
      { fileName: "paper.pdf", format: "PDF", mime: "application/pdf", expectedMime: "application/pdf", bytes: Buffer.from("%PDF-1.4\n%%EOF", "latin1") },
      { fileName: "vol1.cbz", format: "CBZ", mime: "application/vnd.comicbook+zip", expectedMime: "application/vnd.comicbook+zip", bytes: Buffer.from("PK\x03\x04cbz-sample", "latin1") },
    ]) {
      const mf = new FormData();
      mf.append("title", `Multi ${sample.format}`);
      mf.append("author", "测试作者");
      mf.append("format", sample.format);
      mf.append("file", new Blob([sample.bytes], { type: sample.mime }), sample.fileName);
      const up = await fetch(`${baseUrl}/api/books`, {
        method: "POST",
        headers: { Authorization: `Bearer ${adminToken}` },
        body: mf,
      });
      assert.equal(up.status, 201);
      const upJson = (await up.json()) as { book: { id: string; format: string } };
      assert.equal(upJson.book.format, sample.format);

      const dl = await fetch(`${baseUrl}/api/books/${upJson.book.id}/file`, {
        headers: { Authorization: `Bearer ${memberToken}` },
      });
      assert.equal(dl.status, 200);
      assert.ok((dl.headers.get("content-type") ?? "").includes(sample.expectedMime));
      assert.deepEqual(Buffer.from(await dl.arrayBuffer()), sample.bytes);
    }
  } finally {
    await app.close();
    fs.rmSync(tempRoot, { recursive: true, force: true });
  }
});
