import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import type { AddressInfo } from "node:net";
import { createApp } from "../src/app.ts";
import { hotBackupSqlite } from "../src/db.ts";

test("Super admin, regular admin ownership, friends privacy and durable sync", async () => {
  const tempRoot = fs.mkdtempSync(path.join(os.tmpdir(), "dengye-roles-sync-"));
  const app = createApp({ port: 0, host: "127.0.0.1", dataDir: tempRoot });
  await new Promise<void>((resolve) => app.server.listen(0, "127.0.0.1", resolve));
  const base = `http://127.0.0.1:${(app.server.address() as AddressInfo).port}`;

  const call = async (method: string, route: string, body?: unknown, token?: string) => {
    const headers: Record<string, string> = {};
    if (body !== undefined) headers["Content-Type"] = "application/json";
    if (token) headers.Authorization = `Bearer ${token}`;
    const res = await fetch(base + route, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
    const text = await res.text();
    return { status: res.status, data: text ? JSON.parse(text) : {}, headers: res.headers };
  };

  const upload = async (title: string, token: string) => {
    const form = new FormData();
    form.append("title", title);
    form.append("author", "Test Author");
    form.append("file", new File([Buffer.from("PK\x03\x04" + title)], `${title}.epub`));
    const res = await fetch(`${base}/api/books`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}` },
      body: form,
    });
    return { status: res.status, data: await res.json() };
  };

  try {
    const reg = async (name: string) => {
      const r = await call("POST", "/api/auth/register", {
        username: name,
        password: "password123",
        displayName: name,
      });
      assert.equal(r.status, 201);
      return r.data;
    };
    const u1 = await reg("owner");
    const u2 = await reg("friend");
    const u3 = await reg("third");
    assert.equal(u1.user.isSuperAdmin, true);
    assert.equal(u2.user.isSuperAdmin, false);

    await call("PUT", "/api/me/weread", { apiKey: "wrk-persistent-key-999", wereadUserName: "Owner" }, u1.token);
    await call("POST", "/api/auth/logout", undefined, u1.token);
    const relogin = await call("POST", "/api/auth/login", { username: "owner", password: "password123" });
    const t1 = relogin.data.token as string;
    const gotKey = await call("GET", "/api/me/weread", undefined, t1);
    assert.equal(gotKey.data.apiKey, "wrk-persistent-key-999");

    const promote = await call("PATCH", `/api/members/${u2.user.id}/role`, { isAdmin: true }, t1);
    assert.equal(promote.status, 200);
    assert.equal(promote.data.isAdmin, true);
    assert.equal(promote.data.isSuperAdmin, false);
    const loginU2 = await call("POST", "/api/auth/login", { username: "friend", password: "password123" });
    const t2 = loginU2.data.token as string;
    const t3 = u3.token as string;

    assert.equal((await call("PATCH", `/api/members/${u3.user.id}/role`, { isAdmin: true }, t2)).status, 403);
    assert.equal((await call("DELETE", `/api/members/${u3.user.id}`, undefined, t2)).status, 403);
    assert.equal((await call("PATCH", `/api/members/${u2.user.id}/role`, { isAdmin: true, isSuperAdmin: true }, t2)).status, 403);
    assert.equal((await call("GET", "/api/admin/invite", undefined, t2)).status, 200);
    assert.equal((await call("PUT", "/api/admin/invite", { inviteCode: "ROOM" }, t2)).status, 200);
    assert.equal((await call("PUT", "/api/admin/invite", { inviteCode: "BAD" }, t3)).status, 403);

    const book1 = await upload("OwnedByAdmin", t2);
    const book2 = await upload("OwnedBySuper", t1);
    assert.equal(book1.status, 201);
    assert.equal(book2.status, 201);
    const b1Id = book1.data.book.id as string;
    const b2Id = book2.data.book.id as string;
    assert.equal((await call("PATCH", `/api/books/${b1Id}`, { intro: "mine" }, t2)).status, 200);
    assert.equal((await call("PATCH", `/api/books/${b2Id}`, { intro: "nope" }, t2)).status, 403);
    assert.equal((await call("DELETE", `/api/books/${b2Id}`, undefined, t2)).status, 403);
    assert.equal((await call("PATCH", `/api/books/${b1Id}`, { intro: "super can edit" }, t1)).status, 200);

    assert.equal((await call("PATCH", `/api/members/${u2.user.id}/role`, { isAdmin: false, isSuperAdmin: true }, t1)).status, 400);
    assert.equal((await call("PATCH", `/api/members/${u2.user.id}/role`, { isSuperAdmin: true, isAdmin: true }, t1)).status, 200);
    const partial = await call("PATCH", `/api/members/${u2.user.id}/role`, { isAdmin: true }, t1);
    assert.equal(partial.data.isSuperAdmin, true);

    // An uploader retains metadata editing rights after losing the administrator role.
    assert.equal((await call("PATCH", `/api/members/${u2.user.id}/role`, { isAdmin: false, isSuperAdmin: false }, t1)).status, 200);
    const ownPath = `/api/books/${b1Id}`;
    assert.equal((await call("PATCH", ownPath, { title: "Owner edition", intro: "My intro" }, t2)).status, 200);
    const form = new FormData();
    form.set("intro", "Updated by uploader");
    form.set("publisher", "");
    const patch = await fetch(`${base}${ownPath}`, {
      method: "PATCH", headers: { Authorization: `Bearer ${t2}` }, body: form,
    });
    assert.equal(patch.status, 200);
    const edited = (await call("GET", ownPath, undefined, t2)).data.book;
    assert.equal(edited.title, "Owner edition");
    assert.equal(edited.intro, "Updated by uploader");
    assert.equal(edited.uploadedBy, u2.user.id);
    assert.equal((await call("PATCH", ownPath, { coreadFeatured: true }, t2)).status, 403);
    assert.equal((await call("PATCH", ownPath, { intro: "someone else" }, t3)).status, 403);
    assert.equal((await call("DELETE", ownPath, undefined, t2)).status, 403);
    assert.equal((await call("PATCH", `/api/members/${u2.user.id}/role`, { isSuperAdmin: true, isAdmin: true }, t1)).status, 200);

    const co1 = await call("POST", `/api/books/${b1Id}/coread`, {
      quoteText: "quote",
      thoughtText: "note",
      chapterIndex: 0,
      startOffset: 0,
      endOffset: 5,
    }, t2);
    assert.equal(co1.status, 201);
    const round1 = await call("POST", `/api/books/${b1Id}/rounds`, { title: "共读一" }, t2);
    assert.equal(round1.status, 201);
    const roundId = round1.data.round.id as string;
    assert.equal((await call("POST", `/api/rounds/${roundId}/join`, {}, t3)).status, 200);

    assert.equal((await call("PUT", `/api/friends/${u2.user.id}/block`, { blocked: true }, t3)).status, 204);
    const listedU3 = await call("GET", "/api/coread/rounds", undefined, t3);
    assert.equal((listedU3.data.rounds as any[]).some(r => r.id === roundId), false);
    const round2 = await call("POST", `/api/books/${b1Id}/rounds`, { title: "共读二" }, t2);
    assert.equal((await call("POST", `/api/rounds/${round2.data.round.id}/join`, {}, t3)).status, 403);
    const crListU3 = await call("GET", `/api/books/${b1Id}/coread`, undefined, t3);
    assert.equal((crListU3.data.items as any[]).some(i => i.authorId === u2.user.id), false);
    assert.equal((await call("POST", `/api/friends/${u2.user.id}/messages`, { content: "x" }, t3)).status, 403);
    await call("PUT", `/api/friends/${u2.user.id}/block`, { blocked: false }, t3);

    const statsBody = { bookId: b2Id, readerDeltaSeconds: 120, dateKey: "2026-12-26", operationId: "op-once-1" };
    assert.equal((await call("POST", "/api/stats/reading", statsBody, t3)).status, 200);
    assert.equal((await call("POST", "/api/stats/reading", statsBody, t3)).status, 200);
    const rs = await call("GET", `/api/books/${b2Id}/reading-stats`, undefined, t3);
    assert.equal(rs.data.readerSeconds, 120);
    assert.equal((await call("DELETE", `/api/books/${b2Id}`, undefined, t1)).status, 204);

    const tsOld = Date.now() + 60_000;
    const tsNew = tsOld + 10_000;
    await call("PUT", `/api/books/${b1Id}/progress`, { currentChapter: 5, progress: 50, updatedAt: tsNew }, t2);
    await call("PUT", `/api/books/${b1Id}/progress`, { currentChapter: 1, progress: 10, updatedAt: tsOld }, t2);
    const bDetail = await call("GET", `/api/books/${b1Id}`, undefined, t2);
    assert.equal(bDetail.data.book.currentChapter, 5);

    assert.equal((await call("DELETE", `/api/members/${u3.user.id}`, undefined, t1)).status, 204);
    assert.equal((await call("GET", "/api/auth/me", undefined, t3)).status, 401);

    const backupPath = path.join(tempRoot, "reopen-check.db");
    hotBackupSqlite(app.db, backupPath);
    assert.ok(fs.existsSync(backupPath));
  } finally {
    await new Promise<void>((resolve) => app.server.close(() => resolve()));
    app.db.close();
    fs.rmSync(tempRoot, { recursive: true, force: true });
  }
});
