import { eq } from "drizzle-orm";
import { db } from "../lib/db";
import {
  comments, dailyStats, progressSnapshots, roundParticipants, rounds, syncRuns, users, wereadHighlights, wereadThoughts,
} from "../lib/db/schema";
import { hashPassword } from "../lib/auth/password";
import { addDays, nowIso, today } from "../lib/time";

const demo = process.argv.includes("--demo");

async function ensureUser(
  username: string,
  password: string,
  displayName: string,
  initial: string,
  color: "maple" | "lamp",
  motto: string,
) {
  const existing = db.select().from(users).where(eq(users.username, username)).get();
  if (existing) return existing;
  const passwordHash = await hashPassword(password);
  return db
    .insert(users)
    .values({ username, passwordHash, displayName, initial, color, motto, createdAt: nowIso() })
    .returning()
    .get();
}

async function main() {
  const aPw = process.env.SEED_A_PASSWORD || "change-me";
  const bPw = process.env.SEED_B_PASSWORD || "change-me";
  const uA = await ensureUser(
    process.env.SEED_A_USERNAME || "reader-a",
    aPw,
    process.env.SEED_A_NAME || "读者甲",
    process.env.SEED_A_INITIAL || "甲",
    "maple",
    "红枫那一盏",
  );
  const uB = await ensureUser(
    process.env.SEED_B_USERNAME || "reader-b",
    bPw,
    process.env.SEED_B_NAME || "读者乙",
    process.env.SEED_B_INITIAL || "乙",
    "lamp",
    "河对岸那一盏",
  );
  console.log(`Accounts ready: ${uA.username} (${uA.displayName}), ${uB.username} (${uB.displayName})`);
  if (!demo) return;

  const existingRounds = db.select().from(rounds).all();
  if (existingRounds.length > 0) {
    console.log("Rounds already exist, skipping demo seed.");
    return;
  }

  const demoBooks = [
    { seq: 1, title: "斯通纳", author: "约翰·威廉斯", en: "Stoner", from: "2026-03-02", to: "2026-04-08", bg: "#4A3A2C", pa: 100, pb: 100, sa: 36720, sb: 43200 },
    { seq: 2, title: "长日将尽", author: "石黑一雄", en: "The Remains of the Day", from: "2026-04-15", to: "2026-05-20", bg: "#2F4A47", pa: 100, pb: 100, sa: 41040, sb: 45000 },
    { seq: 3, title: "佩德罗·巴拉莫", author: "胡安·鲁尔福", en: "Pedro Páramo", from: "2026-06-01", to: "2026-06-24", bg: "#6B2F25", pa: 100, pb: 100, sa: 22400, sb: 26100 },
    { seq: 4, title: "维特根斯坦的侄子", author: "托马斯·伯恩哈德", en: "Wittgensteins Neffe", from: "2026-07-06", to: "2026-08-02", bg: "#2A2E3B", pa: 100, pb: 92, sa: 28800, sb: 25200 },
    { seq: 5, title: "献给阿尔吉侬的花束", author: "丹尼尔·凯斯", en: "Flowers for Algernon", from: "2026-08-20", to: "2026-10-03", bg: "#7A6A45", pa: 100, pb: 100, sa: 46800, sb: 50400 },
    { seq: 6, title: "夜晚的潜水艇", author: "陈春成", en: "Submarine at Night", from: "2026-10-12", to: "2026-11-22", bg: "#3B2B3F", pa: 100, pb: 100, sa: 34200, sb: 37800 },
  ];

  const now = nowIso();
  for (const b of demoBooks) {
    const r = db.insert(rounds).values({
      seq: b.seq, title: b.title, author: b.author, titleOriginal: b.en,
      intro: "两个人，一本书，隔着一条河读同一页",
      spineColor: b.bg, plannedStart: b.from, plannedEnd: b.to,
      status: "finished", startedAt: b.from + "T01:00:00.000Z", finishedAt: b.to + "T14:00:00.000Z",
      createdBy: uA.id, createdAt: b.from + "T01:00:00.000Z",
    }).returning().get();

    for (const [u, p, sec] of [[uA, b.pa, b.sa], [uB, b.pb, b.sb]] as const) {
      db.insert(roundParticipants).values({
        roundId: r.id, userId: u.id, finalProgress: p, finalReadSeconds: sec,
        finishedAt: p === 100 ? b.to + "T14:00:00.000Z" : null,
      }).run();
      db.insert(progressSnapshots).values({
        roundId: r.id, userId: u.id, fetchedAt: b.to + "T14:00:00.000Z",
        progress: p, chapterTitle: p < 100 ? "倒数第二章" : "全书读完",
        recordReadingTime: sec, finishTime: p === 100 ? Math.floor(new Date(b.to + "T14:00:00.000Z").getTime() / 1000) : null,
        isStartReading: 1,
      }).run();
      db.insert(dailyStats).values({
        roundId: r.id, userId: u.id, day: b.to, readSeconds: 3600, readSecondsSource: "readinfo",
        progressEnd: p, progressDelta: p < 100 ? 0 : 4, updatedAt: now,
      }).run();
    }

    db.insert(comments).values([
      { roundId: r.id, userId: uA.id, day: b.to, tag: "thought", body: "合上书的那一刻，窗外刚好天亮。这一轮读完了。", spoilerProgress: 100, createdAt: b.to + "T05:42:00.000Z" },
      { roundId: r.id, userId: uB.id, day: b.to, tag: "thought", body: b.pb < 100 ? "最后几十页还没读完，先存在这里，某天一定补上。" : "读完了。想和你约一个时间，当面聊一次这本书。", spoilerProgress: b.pb, createdAt: b.to + "T14:18:00.000Z" },
      { roundId: r.id, userId: uA.id, day: b.from, tag: "chapter:1", body: "新的一轮。第一页读了好几遍才进去。", spoilerProgress: 5, createdAt: b.from + "T14:00:00.000Z" },
      { roundId: r.id, userId: uB.id, day: b.from, tag: "chapter:1", body: "开篇很安静，我喜欢。", spoilerProgress: 8, createdAt: b.from + "T15:10:00.000Z" },
    ]).run();
  }

  // 第 7 轮：进行中《看不见的城市》
  const td = today();
  const r7Start = addDays(td, -21);
  const r7End = addDays(td, 14);
  const r7 = db.insert(rounds).values({
    seq: 7, title: "看不见的城市", author: "伊塔洛·卡尔维诺", titleOriginal: "Le città invisibili",
    intro: "两个人，一本书，隔着一条河读同一页",
    spineColor: "#1F3247", plannedStart: r7Start, plannedEnd: r7End,
    status: "active", startedAt: r7Start + "T01:00:00.000Z",
    createdBy: uA.id, createdAt: r7Start + "T01:00:00.000Z",
  }).returning().get();

  const chs = ["第一章", "第二章", "第三章", "第四章", "第五章", "第六章", "第七章", "第八章", "第九章"].map((title, i) => ({
    chapterUid: i + 1, chapterIdx: i + 1, title, wordCount: 10000, level: 1,
  }));
  db.insert(roundParticipants).values([
    { roundId: r7.id, userId: uA.id, bookId: "demo-a", chaptersJson: JSON.stringify(chs) },
    { roundId: r7.id, userId: uB.id, bookId: "demo-b", chaptersJson: JSON.stringify(chs) },
  ]).run();

  db.insert(progressSnapshots).values([
    { roundId: r7.id, userId: uA.id, fetchedAt: addDays(td, -1) + "T15:41:00.000Z", progress: 58, chapterUid: 5, chapterTitle: "第五章 · 城市与天空 3", recordReadingTime: 51960, wereadUpdateTime: Math.floor(new Date(addDays(td, -1) + "T15:41:00.000Z").getTime() / 1000), isStartReading: 1 },
    { roundId: r7.id, userId: uB.id, fetchedAt: td + "T00:12:00.000Z", progress: 64, chapterUid: 6, chapterTitle: "第六章 · 城市与死者 2", recordReadingTime: 58080, wereadUpdateTime: Math.floor(new Date(td + "T00:12:00.000Z").getTime() / 1000), isStartReading: 1 },
  ]).run();

  // 近 14 天热力图 + 每日统计
  const dayData = [
    { off: 0, ad: 0, am: 0, bd: 3, bm: 42 },
    { off: -1, ad: 5, am: 68, bd: 4, bm: 51 },
    { off: -2, ad: 2, am: 25, bd: 6, bm: 80 },
    { off: -3, ad: 4, am: 47, bd: 3, bm: 36 },
    { off: -4, ad: 3, am: 32, bd: 2, bm: 24 },
    { off: -5, ad: 4, am: 55, bd: 5, bm: 62 },
    { off: -6, ad: 0, am: 0, bd: 0, bm: 0 },
    { off: -7, ad: 0, am: 0, bd: 0, bm: 0 },
    { off: -8, ad: 3, am: 38, bd: 4, bm: 46 },
    { off: -9, ad: 5, am: 60, bd: 3, bm: 35 },
    { off: -10, ad: 2, am: 28, bd: 4, bm: 50 },
    { off: -11, ad: 6, am: 72, bd: 5, bm: 64 },
  ];
  for (const x of dayData) {
    const d = addDays(td, x.off);
    db.insert(dailyStats).values([
      { roundId: r7.id, userId: uA.id, day: d, readSeconds: x.am * 60, readSecondsSource: "readinfo", progressEnd: 58, progressDelta: x.ad, updatedAt: now },
      { roundId: r7.id, userId: uB.id, day: d, readSeconds: x.bm * 60, readSecondsSource: "readinfo", progressEnd: 64, progressDelta: x.bd, updatedAt: now },
    ]).run();
  }

  // 划线（重合测试）
  const d1 = addDays(td, -1);
  const t1 = Math.floor(new Date(d1 + "T15:36:00.000Z").getTime() / 1000);
  db.insert(wereadHighlights).values([
    { bookmarkId: "demo-hl-a1", roundId: r7.id, userId: uA.id, bookId: "demo-shared", chapterUid: 5, chapterTitle: "第五章", markText: "记忆中的形象一旦被词语固定住，就被抹掉了。", range: "393-412", createdAtWr: t1, day: d1 },
    { bookmarkId: "demo-hl-b1", roundId: r7.id, userId: uB.id, bookId: "demo-shared", chapterUid: 5, chapterTitle: "第五章", markText: "记忆中的形象一旦被词语固定住，就被抹掉了。", range: "393-412", createdAtWr: t1 - 600, day: d1 },
  ]).run();

  db.insert(wereadThoughts).values([
    { reviewId: "demo-th-a1", roundId: r7.id, userId: uA.id, bookId: "demo-shared", content: "所以马可·波罗每次讲别的城市，其实都在讲威尼斯。突然明白他为什么不敢直接讲。", chapterUid: 5, chapterName: "第五章", createdAtWr: t1 + 240, day: d1 },
  ]).run();

  const cTodayA = db.insert(comments).values({ roundId: r7.id, userId: uA.id, day: td, tag: "thought", body: "今天还没翻开。等晚上下班，把昨天那段重读一遍再往下走。", spoilerProgress: 58, createdAt: td + "T04:10:00.000Z" }).returning().get();
  const cTodayB = db.insert(comments).values({ roundId: r7.id, userId: uB.id, day: td, tag: "chapter:6", body: "死者之城那一节，城市在地下再造了一个自己。读完在地铁上发了很久的呆。", spoilerProgress: 64, createdAt: td + "T00:15:00.000Z" }).returning().get();
  db.insert(comments).values({
    roundId: r7.id, userId: uA.id, day: td, tag: "thought", body: "别剧透！我晚上就追上来。",
    parentType: "comment", parentId: String(cTodayB.id), spoilerProgress: 58, createdAt: td + "T01:20:00.000Z",
  }).run();
  db.insert(comments).values([
    { roundId: r7.id, userId: uB.id, day: d1, tag: "thought", body: "今天读得很慢，每座城都像一首短诗，读一座要停一会儿。", spoilerProgress: 60, createdAt: d1 + "T14:02:00.000Z" },
    { roundId: r7.id, userId: uB.id, day: addDays(td, -2), tag: "chapter:5", body: "周末一口气读了三十页。建议你也找个下雨天读这一章。", spoilerProgress: 56, createdAt: addDays(td, -2) + "T08:48:00.000Z" },
    { roundId: r7.id, userId: uA.id, day: addDays(td, -3), tag: "thought", body: "开始给每座城画一个小图标，画到第十几座的时候发现它们其实长得都很像。", spoilerProgress: 49, createdAt: addDays(td, -3) + "T13:20:00.000Z" },
    { roundId: r7.id, userId: uB.id, day: addDays(td, -3), tag: "thought", body: "今晚只读了两座城，但读了三遍。", spoilerProgress: 50, createdAt: addDays(td, -3) + "T15:58:00.000Z" },
  ]).run();
  void cTodayA;

  db.insert(syncRuns).values({
    trigger: "cron", roundId: r7.id, userId: uA.id,
    startedAt: td + "T00:00:00.000Z", finishedAt: td + "T00:00:12.000Z", status: "ok", requestCount: 4,
  }).run();

  console.log("Demo seed complete: 7 rounds created.");
}

main().catch((e) => { console.error(e); process.exit(1); });
