import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import type { AddressInfo } from "node:net";
import { createApp } from "../src/app.ts";

test("Book reviews are durable, book-scoped, authenticated, author-owned and separate from reading stats", async () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), "dengye-reviews-test-"));
  let app = createApp({ host: "127.0.0.1", port: 0, dataDir: root });
  let base = "";
  async function listen() {
    await new Promise<void>((resolve) => app.server.listen(0, "127.0.0.1", resolve));
    base = `http://127.0.0.1:${(app.server.address() as AddressInfo).port}`;
  }
  async function request(method: string, route: string, token?: string, body?: unknown) {
    const response = await fetch(`${base}${route}`, {
      method,
      headers: {
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(body === undefined ? {} : { "Content-Type": "application/json" }),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    const text = await response.text();
    return { status: response.status, data: text ? JSON.parse(text) : {} };
  }
  try {
    await listen();
    const admin = await request("POST", "/api/auth/register", undefined, { username: "review_admin", password: "password123", displayName: "书友甲" });
    assert.equal(admin.status, 201);
    const a = admin.data.token as string;
    const aId = admin.data.user.id;
    app.db.prepare("UPDATE users SET is_admin=2 WHERE id=?").run(aId);
    const invite = await request("PUT", "/api/admin/invite", a, { inviteCode: "BOOK-REVIEWS-TEST" });
    assert.equal(invite.status, 200);
    const member = await request("POST", "/api/auth/register", undefined,
      { username: "review_member", password: "password123", displayName: "书友乙", inviteCode: "BOOK-REVIEWS-TEST" });
    assert.equal(member.status, 201);
    const m = member.data.token as string;
    const mId = member.data.user.id;
    const first = await request("POST", "/api/books", a, { title: "第一本书", author: "某作者" });
    const second = await request("POST", "/api/books", a, { title: "另一本书", author: "另作者" });
    assert.equal(first.status, 201); assert.equal(second.status, 201);
    const bookId = first.data.book.id;
    const otherId = second.data.book.id;
    const scope = `/api/books/${bookId}/reviews`;
    const otherScope = `/api/books/${otherId}/reviews`;
    const time = `/api/books/${bookId}/reading-stats`;
    const otherTime = `/api/books/${otherId}/reading-stats`;

    // Simulate upgrading an existing database without the new review table. Existing authentic
    // sessions, book metadata and reading state survive the additive migration.
    await request("PUT", `/api/books/${bookId}/progress`, m, { progress: 27, currentChapter: 2 });
    app.db.exec("DROP TABLE book_reviews");
    await app.close();
    app = createApp({ host: "127.0.0.1", port: 0, dataDir: root });
    await listen();
    const oldBook = await request("GET", `/api/books/${bookId}`, m);
    assert.equal(oldBook.status, 200); assert.equal(oldBook.data.book.progress, 27);
    assert.deepEqual((await request("GET", scope, a)).data, { reviews: [], shortCount: 0, longCount: 0, nextOffset: null });

    for (const [method, route, body] of [
      ["GET", scope, undefined], ["POST", scope, { kind: "short", content: "匿名点评" }],
      ["PUT", `${scope}/missing`, {}], ["DELETE", `${scope}/missing`, undefined], ["GET", time, undefined],
    ] as const) assert.equal((await request(method, route, undefined, body)).status, 401);
    assert.equal((await request("GET", "/api/books/missing/reviews", a)).status, 404);
    assert.equal((await request("GET", "/api/books/missing/reading-stats", a)).status, 404);
    for (const query of ["kind=other", "kind=short%27%20OR%201%3D1", "offset=-1", "limit=0", "limit=101", "offset=NaN"]) {
      assert.equal((await request("GET", `${scope}?${query}`, m)).status, 400);
    }
    for (const draft of [
      { kind: "other", content: "正文" }, { kind: "short", content: "  \n  " }, { kind: "short", content: 42 },
      { kind: "short", title: "不应有标题", content: "正文" }, { kind: "short", content: "字".repeat(501) },
      { kind: "short", content: "含\u0000零字符" }, { kind: "long", content: "缺标题" },
      { kind: "long", title: "标题\n另行", content: "正文" }, { kind: "long", title: "题".repeat(121), content: "正文" },
      { kind: "long", title: "标题", content: "字".repeat(12001) },
    ]) assert.equal((await request("POST", scope, a, draft)).status, 400);

    const short = await request("POST", scope, a, {
      kind: "short", content: "📖".repeat(500), authorId: mId, authorName: "伪造姓名", isMine: false, createdAt: 0, id: "forged",
    });
    assert.equal(short.status, 201);
    const shortReview = short.data.review;
    assert.equal(shortReview.authorId, aId); assert.equal(shortReview.authorName, "书友甲");
    assert.notEqual(shortReview.id, "forged"); assert.equal(shortReview.isMine, true);
    assert.equal(Array.from(shortReview.content).length, 500); assert.equal(shortReview.title, "");
    assert.equal((await request("POST", scope, a, { kind: "short", content: "📖".repeat(501) })).status, 400);
    const long = await request("POST", scope, m, { kind: "long", title: "题".repeat(120), content: "字".repeat(12000) });
    assert.equal(long.status, 201); assert.equal(long.data.review.authorId, mId);
    const longId = long.data.review.id;
    const longCreated = long.data.review.createdAt;
    const secondShort = await request("POST", scope, m, { kind: "short", content: "一段带有引号 ' 与换行\n的短评。" });
    assert.equal(secondShort.status, 201);
    const other = await request("POST", otherScope, a, { kind: "short", content: "另一册独立短评" });
    assert.equal(other.status, 201);
    const all = await request("GET", scope, m);
    assert.equal(all.status, 200); assert.equal(all.data.shortCount, 2); assert.equal(all.data.longCount, 1);
    assert.equal(all.data.reviews.length, 3);
    assert.equal(all.data.reviews.find((r: any) => r.id === shortReview.id).isMine, false);
    assert.equal(all.data.reviews.find((r: any) => r.id === longId).isMine, true);
    assert.ok(all.data.reviews.every((r: any) => r.bookId === bookId));
    const page1 = await request("GET", `${scope}?kind=short&limit=1`, m);
    assert.equal(page1.data.reviews.length, 1); assert.equal(page1.data.nextOffset, 1);
    assert.equal(page1.data.shortCount, 2); assert.equal(page1.data.longCount, 1);
    const page2 = await request("GET", `${scope}?kind=short&limit=1&offset=1`, m);
    assert.equal(page2.data.nextOffset, null); assert.notEqual(page2.data.reviews[0].id, page1.data.reviews[0].id);
    const longPage = await request("GET", `${scope}?kind=long`, a);
    assert.deepEqual(longPage.data.reviews.map((r: any) => r.id), [longId]);

    const update = { kind: "long", title: "读后笔记", content: "第一段。\n\n第二段。", authorId: aId, authorName: "冒名" };
    // Even admins may not rewrite another member's review.
    assert.equal((await request("PUT", `${scope}/${longId}`, a, update)).status, 403);
    assert.equal((await request("DELETE", `${scope}/${longId}`, a)).status, 403);
    assert.equal((await request("PATCH", `${scope}/${shortReview.id}`, m, { kind: "short", content: "冒写" })).status, 403);
    assert.equal((await request("DELETE", `${scope}/${shortReview.id}`, m)).status, 403);
    assert.equal((await request("PUT", `${otherScope}/${longId}`, m, update)).status, 404);
    assert.equal((await request("DELETE", `${otherScope}/${longId}`, m)).status, 404);
    assert.equal((await request("PUT", `${scope}/${longId}`, m, { kind: "long", title: "", content: "无效" })).status, 400);
    const updated = await request("PUT", `${scope}/${longId}`, m, update);
    assert.equal(updated.status, 200); assert.equal(updated.data.review.authorId, mId);
    assert.equal(updated.data.review.createdAt, longCreated);
    assert.ok(updated.data.review.updatedAt >= longCreated);
    assert.equal(updated.data.review.content, update.content);
    const patch = await request("PATCH", `${scope}/${longId}`, m, { kind: "long", title: "继续修订", content: update.content });
    assert.equal(patch.status, 200);
    // Chapter annotations and shared co-reading are independent of book reviews.
    const annotations = await request("GET", `/api/books/${bookId}/annotations`, m);
    assert.equal(annotations.status, 200); assert.deepEqual(annotations.data.annotations, []);
    const round = await request("GET", `/api/books/${bookId}/coread`, m);
    assert.equal(round.status, 200);
    assert.equal(JSON.stringify(round.data).includes(longId), false);

    assert.deepEqual((await request("GET", time, a)).data, { readerSeconds: 0, wereadSeconds: 0 });
    for (const [token, id, readerDeltaSeconds, totalWeReadSeconds] of [
      [a, bookId, 130, 340], [a, bookId, 7, 100], [m, bookId, 12, 8], [a, otherId, 900, 1500],
    ] as const) {
      assert.equal((await request("POST", "/api/stats/reading", token, { bookId: id, readerDeltaSeconds, totalWeReadSeconds })).status, 200);
    }
    assert.deepEqual((await request("GET", time, a)).data, { readerSeconds: 137, wereadSeconds: 340 });
    assert.deepEqual((await request("GET", time, m)).data, { readerSeconds: 12, wereadSeconds: 8 });
    assert.deepEqual((await request("GET", otherTime, m)).data, { readerSeconds: 0, wereadSeconds: 0 });
    assert.deepEqual((await request("GET", otherTime, a)).data, { readerSeconds: 900, wereadSeconds: 1500 });

    await app.close();
    app = createApp({ host: "127.0.0.1", port: 0, dataDir: root });
    await listen();
    const reopened = await request("GET", `${scope}?kind=long`, m);
    assert.equal(reopened.data.reviews[0].title, "继续修订");
    assert.equal(reopened.data.reviews[0].content, update.content);
    assert.equal(reopened.data.reviews[0].authorId, mId);
    assert.deepEqual((await request("GET", time, a)).data, { readerSeconds: 137, wereadSeconds: 340 });
    assert.equal((await request("DELETE", `${scope}/${longId}`, m)).status, 204);
    assert.equal((await request("DELETE", `${scope}/${longId}`, m)).status, 404);
    assert.equal((await request("GET", scope, a)).data.longCount, 0);
    assert.equal((await request("GET", scope, a)).data.shortCount, 2);
    assert.equal((await request("DELETE", `/api/books/${bookId}`, a)).status, 204);
    assert.equal((await request("GET", scope, a)).status, 404);
    assert.equal((app.db.prepare("SELECT COUNT(*) AS n FROM book_reviews WHERE book_id = ?").get(bookId) as {n:number}).n, 0);
    assert.equal((await request("GET", otherScope, a)).data.reviews.length, 1);
  } finally {
    await app.close();
    fs.rmSync(root, { recursive: true, force: true });
  }
});
