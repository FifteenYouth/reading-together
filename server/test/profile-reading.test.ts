import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import type { AddressInfo } from "node:net";
import { createApp } from "../src/app.ts";

test("Profile imported WeRead time follows actual shelf membership, never global daily history", async () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), "dengye-profile-stats-"));
  let app = createApp({ host: "127.0.0.1", port: 0, dataDir: root });
  let base = "";
  async function listen() {
    await new Promise<void>((resolve) => app.server.listen(0, "127.0.0.1", resolve));
    base = `http://127.0.0.1:${(app.server.address() as AddressInfo).port}`;
  }
  async function request(method: string, url: string, token?: string, body?: unknown) {
    const response = await fetch(`${base}${url}`, { method, headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(body === undefined ? {} : { "Content-Type": "application/json" }),
    }, body: body === undefined ? undefined : JSON.stringify(body) });
    const text = await response.text();
    return { status: response.status, data: text ? JSON.parse(text) : {} };
  }
  const day = "2026-12-24";
  try {
    await listen();
    const first = await request("POST", "/api/auth/register", undefined, { username: "profile_admin", password: "password123", displayName: "甲" });
    assert.equal(first.status, 201);
    const a = first.data.token; const aId = first.data.user.id;
    await request("PUT", "/api/admin/invite", a, { inviteCode: "PROFILE-TEST" });
    const member = await request("POST", "/api/auth/register", undefined, { username: "profile_member", password: "password123", displayName: "乙", inviteCode: "PROFILE-TEST" });
    assert.equal(member.status, 201); const b = member.data.token;
    const ids = [] as string[];
    for (const title of ["甲书", "乙书", "丙书"]) {
      const book = await request("POST", "/api/books", a, { title, author: "作者" });
      assert.equal(book.status, 201); ids.push(book.data.book.id);
    }
    const [one, two, three] = ids;
    async function mark(token: string, id: string, inShelf: boolean) {
      assert.equal((await request("PUT", `/api/books/${id}/shelf`, token, { inShelf })).status, 200);
    }
    async function report(token: string, id: string, readerDeltaSeconds: number, totalWeReadSeconds: number, historicalSeconds: number) {
      assert.equal((await request("POST", "/api/stats/reading", token, {
        bookId: id, readerDeltaSeconds, totalWeReadSeconds, dateKey: day, wereadDailyMap: { [day]: historicalSeconds },
      })).status, 200);
    }
    async function stats(token: string) { return (await request("GET", "/api/stats/profile", token)).data.stats; }
    await mark(a, three, false);
    await report(a, one, 45, 100, 400);
    await report(a, two, 15, 200, 700);
    await report(a, three, 30, 900, 1000);
    await report(a, one, 0, 100, 400); // identical cumulative import is idempotent
    await report(b, one, 13, 7000, 8000); // member has not added this book to their shelf yet
    assert.equal((await request("GET", "/api/stats/profile")).status, 401);
    let s = await stats(a);
    assert.equal(s.localSeconds, 90); assert.equal(s.wereadSeconds, 300); // NOT all-book or daily 2100
    assert.equal(s.heatmapHistory, "all-history");
    assert.deepEqual(Object.fromEntries(s.bookTimes.map((r: any) => [r.bookId, r.wereadSeconds])), { [one]: 100, [two]: 200, [three]: 900 });
    const before = await stats(b);
    assert.equal(before.localSeconds, 13); assert.equal(before.wereadSeconds, 0);
    assert.deepEqual(before.bookTimes, [{ bookId: one, readerSeconds: 13, wereadSeconds: 7000 }]);
    await mark(b, one, true); assert.equal((await stats(b)).wereadSeconds, 7000);
    await mark(a, one, false);
    s = await stats(a); assert.equal(s.wereadSeconds, 200); assert.equal(s.localSeconds, 90);
    assert.equal(s.bookTimes.find((r: any) => r.bookId === one).wereadSeconds, 100);
    await mark(a, one, true); assert.equal((await stats(a)).wereadSeconds, 300);
    await mark(a, three, true); assert.equal((await stats(a)).wereadSeconds, 1200);
    await mark(a, three, false); assert.equal((await stats(a)).wereadSeconds, 300);
    // Additive upgrade: old database has genuine source rows but none of the archive tables.
    app.db.exec("DROP TRIGGER preserve_book_reading_history; DROP TABLE archived_book_reading_stats; DROP TABLE archived_weread_book_daily");
    await app.close(); app = createApp({ host: "127.0.0.1", port: 0, dataDir: root }); await listen();
    assert.equal((await stats(a)).wereadSeconds, 300);
    assert.equal((await request("DELETE", `/api/books/${two}`, a)).status, 204);
    s = await stats(a);
    assert.equal(s.wereadSeconds, 100); assert.equal(s.localSeconds, 90);
    assert.equal(s.bookTimes.some((r: any) => r.bookId === two), false);
    const archived = app.db.prepare("SELECT reader_seconds, weread_seconds FROM archived_book_reading_stats WHERE user_id=? AND book_id=?").get(aId, two) as any;
    assert.equal(archived.reader_seconds, 15); assert.equal(archived.weread_seconds, 200);
    const archivedDaily = app.db.prepare("SELECT weread_seconds FROM archived_weread_book_daily WHERE user_id=? AND book_id=? AND date_key=?").get(aId, two, day) as any;
    assert.equal(archivedDaily.weread_seconds, 700);
    // Re-syncing another book on the same day must not erase historical deletion provenance.
    await report(a, one, 0, 100, 400);
    assert.equal((app.db.prepare("SELECT weread_seconds FROM daily_reading_stats WHERE user_id=? AND date_key=?").get(aId, day) as any).weread_seconds, 2100);
    assert.equal((await stats(a)).wereadSeconds, 100);
    assert.equal((await stats(b)).wereadSeconds, 7000);
    // Linked editions deliberately share a cumulative WeRead source; group only by exact ID.
    const linkedOne = (await request("POST", "/api/books", a, { title: "同一来源甲", wereadBookId: "we-source-id" })).data.book.id;
    const linkedTwo = (await request("POST", "/api/books", a, { title: "同一来源乙", wereadBookId: "we-source-id" })).data.book.id;
    await report(a, linkedOne, 0, 42, 0);
    await report(a, linkedTwo, 0, 75, 0);
    s = await stats(a); assert.equal(s.wereadSeconds, 175);
    assert.equal(s.bookTimes.find((r: any) => r.bookId === linkedOne).wereadSeconds, 42);
    assert.equal(s.bookTimes.find((r: any) => r.bookId === linkedTwo).wereadSeconds, 75);
    await mark(a, linkedTwo, false); assert.equal((await stats(a)).wereadSeconds, 142);
    await mark(a, linkedOne, false); assert.equal((await stats(a)).wereadSeconds, 100);
    const replace = { bookId: one, wereadBookId: "chosen-version", switchEdition: true,
      totalWeReadSeconds: 35, wereadDailyMap: { [day]: 20 } };
    for (let n = 0; n < 2; n++) {
      assert.equal((await request("POST", "/api/stats/reading", a, replace)).status, 200);
      assert.deepEqual((await request("GET", `/api/books/${one}/reading-stats`, a)).data,
        { readerSeconds: 45, wereadSeconds: 35, wereadBookId: "chosen-version" });
      assert.equal((await stats(a)).wereadSeconds, 35);
      const books = (await request("GET", "/api/books", a)).data.books;
      assert.equal(books.find((book: any) => book.id === one).wereadBookId, "chosen-version");
      assert.notEqual((await request("GET", `/api/books/${one}`, b)).data.book.wereadBookId, "chosen-version");
      assert.equal((await stats(b)).wereadSeconds, 7000);
    }
  } finally { await app.close(); fs.rmSync(root, { recursive: true, force: true }); }
});
