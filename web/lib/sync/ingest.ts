import "server-only";
import { and, desc, eq, isNull, lt } from "drizzle-orm";
import { db } from "@/lib/db";
import {
  dailyStats, progressSnapshots, roundParticipants, rounds, wereadHighlights, wereadThoughts,
  type Participant, type Round,
} from "@/lib/db/schema";
import { nowIso, today, toDay } from "@/lib/time";
import { computeDaily, readinfoToMap } from "./daily";
import type { ChapterLite, SyncPayload } from "./types";

export function parseChapters(json: string | null | undefined): ChapterLite[] {
  if (!json) return [];
  try { return JSON.parse(json) as ChapterLite[]; } catch { return []; }
}

export function chapterTitle(chapters: ChapterLite[], uid: number | null | undefined): string | null {
  if (uid == null) return null;
  return chapters.find((c) => c.chapterUid === uid)?.title ?? null;
}

/** 某轮应计算到哪一天 */
export function roundEndDay(r: Round): string {
  const t = today();
  if (r.status === "finished" && r.finishedAt) return toDay(r.finishedAt) < t ? toDay(r.finishedAt) : t;
  return t;
}

export function roundStartDay(r: Round): string {
  return r.plannedStart;
}

/**
 * 同一套入库逻辑（方案 A 服务器拉取与方案 B 推送共用）。在一个事务内完成：
 * 写快照（相同则只更新 fetched_at）→ upsert 划线/想法 → 标记已删除 → 重算每日统计。
 */
export function ingestPayload(round: Round, part: Participant, payload: SyncPayload, syncRunId: number | null) {
  const now = nowIso();
  const userId = part.userId;
  let chapters = parseChapters(part.chaptersJson);

  db.transaction((tx) => {
    if (payload.chapters && payload.chapters.length) {
      chapters = payload.chapters;
      tx.update(roundParticipants)
        .set({ chaptersJson: JSON.stringify(chapters), chaptersSynckey: payload.chaptersSynckey ?? null })
        .where(and(eq(roundParticipants.roundId, round.id), eq(roundParticipants.userId, userId)))
        .run();
    }
    if (payload.readerLink) {
      tx.update(roundParticipants).set({ readerLink: payload.readerLink })
        .where(and(eq(roundParticipants.roundId, round.id), eq(roundParticipants.userId, userId))).run();
    }

    // a. 进度快照
    if (payload.progress) {
      const p = payload.progress;
      const title = chapterTitle(chapters, p.chapterUid) ?? p.chapterTitle ?? null;
      const last = tx.select().from(progressSnapshots)
        .where(and(eq(progressSnapshots.roundId, round.id), eq(progressSnapshots.userId, userId)))
        .orderBy(desc(progressSnapshots.fetchedAt)).limit(1).get();
      const same = last && last.progress === p.progress && last.chapterUid === (p.chapterUid ?? null)
        && last.chapterOffset === (p.chapterOffset ?? null) && last.recordReadingTime === p.recordReadingTime
        && toDay(last.fetchedAt) === toDay(now);
      if (same) {
        tx.update(progressSnapshots).set({ fetchedAt: payload.fetchedAt ?? now, finishTime: p.finishTime ?? null })
          .where(eq(progressSnapshots.id, last!.id)).run();
      } else {
        tx.insert(progressSnapshots).values({
          roundId: round.id, userId, syncRunId, fetchedAt: payload.fetchedAt ?? now,
          progress: p.progress, chapterUid: p.chapterUid ?? null, chapterOffset: p.chapterOffset ?? null,
          chapterTitle: title, recordReadingTime: p.recordReadingTime, wereadUpdateTime: p.updateTime ?? null,
          finishTime: p.finishTime ?? null, isStartReading: p.isStartReading ? 1 : 0,
        }).run();
      }
      if (p.progress === 100 && p.finishTime) {
        tx.update(roundParticipants).set({ finishedAt: new Date(p.finishTime * 1000).toISOString() })
          .where(and(eq(roundParticipants.roundId, round.id), eq(roundParticipants.userId, userId))).run();
      }
    }

    // b/c. 划线
    if (payload.highlights) {
      const seen = new Set<string>();
      for (const h of payload.highlights) {
        if (!h.markText) continue;
        seen.add(h.bookmarkId);
        const vals = {
          roundId: round.id, userId, bookId: part.bookId, chapterUid: h.chapterUid ?? null,
          chapterTitle: h.chapterTitle ?? chapterTitle(chapters, h.chapterUid), markText: h.markText,
          range: h.range ?? null, createdAtWr: h.createTime, day: toDay(h.createTime), removedAt: null,
        };
        tx.insert(wereadHighlights).values({ bookmarkId: h.bookmarkId, ...vals })
          .onConflictDoUpdate({ target: wereadHighlights.bookmarkId, set: vals }).run();
      }
      const existing = tx.select({ id: wereadHighlights.bookmarkId }).from(wereadHighlights)
        .where(and(eq(wereadHighlights.roundId, round.id), eq(wereadHighlights.userId, userId), isNull(wereadHighlights.removedAt))).all();
      for (const e of existing) if (!seen.has(e.id)) {
        tx.update(wereadHighlights).set({ removedAt: now }).where(eq(wereadHighlights.bookmarkId, e.id)).run();
      }
    }

    // b/c. 想法
    if (payload.thoughts) {
      const seen = new Set<string>();
      for (const t of payload.thoughts) {
        if (!t.content) continue;
        seen.add(t.reviewId);
        const vals = {
          roundId: round.id, userId, bookId: part.bookId, content: t.content, abstract: t.abstract || null,
          range: t.range ?? null, chapterUid: t.chapterUid ?? null,
          chapterName: t.chapterName || chapterTitle(chapters, t.chapterUid), star: t.star ?? null,
          createdAtWr: t.createTime, day: toDay(t.createTime), removedAt: null,
        };
        tx.insert(wereadThoughts).values({ reviewId: t.reviewId, hidden: part.autoImportThoughts ? 0 : 1, ...vals })
          .onConflictDoUpdate({ target: wereadThoughts.reviewId, set: vals }).run();
      }
      const existing = tx.select({ id: wereadThoughts.reviewId }).from(wereadThoughts)
        .where(and(eq(wereadThoughts.roundId, round.id), eq(wereadThoughts.userId, userId), isNull(wereadThoughts.removedAt))).all();
      for (const e of existing) if (!seen.has(e.id)) {
        tx.update(wereadThoughts).set({ removedAt: now }).where(eq(wereadThoughts.reviewId, e.id)).run();
      }
    }
  });

  // d. 重算每日统计
  recomputeDaily(round, userId, payload.readDetail === undefined ? null : readinfoToMap(payload.readDetail));
}

export function recomputeDaily(round: Round, userId: number, readinfo: Map<string, number> | null) {
  const start = roundStartDay(round);
  const end = roundEndDay(round);
  const snaps = db.select().from(progressSnapshots)
    .where(and(eq(progressSnapshots.roundId, round.id), eq(progressSnapshots.userId, userId))).all();
  const existingRows = db.select().from(dailyStats)
    .where(and(eq(dailyStats.roundId, round.id), eq(dailyStats.userId, userId))).all();
  const existing = new Map(existingRows.map((r) => [r.day, r]));
  const rows = computeDaily({ start, end, snapshots: snaps, readinfo, existing });
  const now = nowIso();
  db.transaction((tx) => {
    for (const r of rows) {
      const vals = { ...r, updatedAt: now };
      tx.insert(dailyStats).values({ roundId: round.id, userId, ...vals })
        .onConflictDoUpdate({ target: [dailyStats.roundId, dailyStats.userId, dailyStats.day], set: vals }).run();
    }
  });
}

/** 归档时写入 final_* 字段 */
export function freezeRound(roundId: number) {
  const r = db.select().from(rounds).where(eq(rounds.id, roundId)).get();
  if (!r) return;
  const parts = db.select().from(roundParticipants).where(eq(roundParticipants.roundId, roundId)).all();
  for (const p of parts) {
    const last = db.select().from(progressSnapshots)
      .where(and(eq(progressSnapshots.roundId, roundId), eq(progressSnapshots.userId, p.userId)))
      .orderBy(desc(progressSnapshots.fetchedAt)).limit(1).get();
    db.update(roundParticipants).set({
      finalProgress: last?.progress ?? 0,
      finalReadSeconds: last?.recordReadingTime ?? 0,
    }).where(and(eq(roundParticipants.roundId, roundId), eq(roundParticipants.userId, p.userId))).run();
  }
}

export { lt };
