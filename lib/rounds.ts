import "server-only";
import { and, eq, max } from "drizzle-orm";
import { db } from "@/lib/db";
import { roundParticipants, rounds, users, wereadConnections } from "@/lib/db/schema";
import { decryptSecret } from "@/lib/crypto/keyVault";
import { WereadClient } from "@/lib/weread/client";
import { WereadError, friendlyMessage } from "@/lib/weread/errors";
import { ApiError } from "@/lib/api";
import { nowIso, today as localToday } from "@/lib/time";
import type { ChapterLite } from "@/lib/sync/types";
import { log } from "@/lib/logger";

/** 取当前用户的 Gateway 客户端（未连接则返回 null） */
export function clientFor(userId: number): WereadClient | null {
  const conn = db.select().from(wereadConnections).where(eq(wereadConnections.userId, userId)).get();
  if (!conn || conn.status !== "active" || !conn.keyCiphertext) return null;
  return new WereadClient(decryptSecret(conn.keyCiphertext, conn.keyIv!, conn.keyTag!));
}

export interface BookMeta {
  title: string; author: string | null; translator: string | null; intro: string | null; cover: string | null;
  readerLink: string | null; chapters: ChapterLite[] | null; synckey: number | null;
}

export async function fetchBookMeta(c: WereadClient, bookId: string): Promise<BookMeta> {
  const info = await c.bookInfo(bookId);
  let chapters: ChapterLite[] | null = null, synckey: number | null = null;
  try {
    const ci = await c.chapterInfo(bookId);
    chapters = ci.chapters.map((x) => ({ chapterUid: x.chapterUid, chapterIdx: x.chapterIdx ?? null, title: x.title ?? null, wordCount: x.wordCount ?? null, level: x.level ?? null }));
    synckey = ci.synckey ?? null;
  } catch (e) { log.warn("chapterinfo failed on create", { msg: String(e) }); }
  return {
    title: info.title || "未命名", author: info.author ?? null, translator: info.translator ?? null,
    intro: info.intro ?? null, cover: info.cover ?? null, readerLink: info.readerLink ?? info.deepLink ?? null, chapters, synckey,
  };
}

export function nextSeq(): number {
  const r = db.select({ m: max(rounds.seq) }).from(rounds).get();
  return (r?.m ?? 0) + 1;
}

export interface CreateRoundInput {
  bookIdA?: string | null; // 枫红读者的 bookId
  bookIdB?: string | null; // 灯黄读者的 bookId
  title?: string; author?: string | null; titleOriginal?: string | null; translator?: string | null; intro?: string | null;
  plannedStart: string; plannedEnd?: string | null; discussDay?: string | null; spineColor?: string | null; heroImage?: string | null;
}

export async function createRound(input: CreateRoundInput, creatorId: number) {
  const all = db.select().from(users).all();
  const maple = all.find((u) => u.color === "maple");
  const lamp = all.find((u) => u.color === "lamp");
  const bookA = input.bookIdA?.trim() || null;
  const bookB = input.bookIdB?.trim() || bookA;

  // 拉取书目信息与章节目录（用创建者自己的 Key）
  let metaA: BookMeta | null = null, metaB: BookMeta | null = null;
  const c = clientFor(creatorId);
  if (c && bookA) {
    try {
      metaA = await fetchBookMeta(c, bookA);
      if (bookB && bookB !== bookA) metaB = await fetchBookMeta(c, bookB);
    } catch (e) {
      if (!input.title) throw new ApiError(502, "weread", e instanceof WereadError ? friendlyMessage(e.kind) : "暂时无法获取书籍信息，请稍后再试");
    }
  }
  const title = input.title?.trim() || metaA?.title;
  if (!title) throw new ApiError(400, "invalid", "请先选一本书，或手动填写书名");

  const td = localToday();
  const active = db.select().from(rounds).where(eq(rounds.status, "active")).get();
  const seq = nextSeq();
  const created = db.transaction((tx) => {
    const r = tx.insert(rounds).values({
      seq, title, author: input.author ?? metaA?.author ?? null, translator: input.translator ?? metaA?.translator ?? null,
      titleOriginal: input.titleOriginal ?? null, intro: input.intro ?? metaA?.intro ?? null, coverUrl: metaA?.cover ?? null,
      spineColor: input.spineColor ?? null, heroImage: input.heroImage ?? null, plannedStart: input.plannedStart, plannedEnd: input.plannedEnd || null,
      discussDay: input.discussDay || null,
      // 同一时间只允许 1 个进行中；开始日不晚于今天且没有进行中的轮次 → 直接开始
      status: !active && input.plannedStart <= td ? "active" : "planned",
      startedAt: !active && input.plannedStart <= td ? nowIso() : null,
      createdBy: creatorId, createdAt: nowIso(),
    }).returning().get();
    for (const [u, book, meta] of [[maple, bookA, metaA], [lamp, bookB, metaB ?? metaA]] as const) {
      if (!u) continue;
      tx.insert(roundParticipants).values({
        roundId: r.id, userId: u.id, bookId: book, readerLink: meta?.readerLink ?? null,
        chaptersJson: meta?.chapters ? JSON.stringify(meta.chapters) : null, chaptersSynckey: meta?.synckey ?? null,
      }).run();
    }
    return r;
  });
  return created;
}

export function participant(roundId: number, userId: number) {
  return db.select().from(roundParticipants).where(and(eq(roundParticipants.roundId, roundId), eq(roundParticipants.userId, userId))).get();
}
