import "server-only";
import { and, desc, eq, gte, inArray } from "drizzle-orm";
import { db } from "@/lib/db";
import { roundParticipants, rounds, syncRuns, wereadConnections, type Round, type SyncRun } from "@/lib/db/schema";
import { decryptSecret } from "@/lib/crypto/keyVault";
import { WereadClient } from "@/lib/weread/client";
import { WereadError, friendlyMessage } from "@/lib/weread/errors";
import { log } from "@/lib/logger";
import { nowIso } from "@/lib/time";
import { ingestPayload, parseChapters } from "./ingest";
import { ServerKeySource } from "./sources/serverKey";

type Trigger = SyncRun["trigger"];

const g = globalThis as unknown as { __rtLocks?: Set<string>; __rtRoundRunning?: Set<number> };
const locks = (g.__rtLocks ??= new Set());
const roundRunning = (g.__rtRoundRunning ??= new Set());

export const COOLDOWN_SEC = () => Number(process.env.MANUAL_SYNC_COOLDOWN_SEC || 300);
const STALE_MS = 2 * 3600e3;

export function activeRound(): Round | undefined {
  return db.select().from(rounds).where(eq(rounds.status, "active")).get();
}

export function isRoundSyncing(roundId: number) {
  return roundRunning.has(roundId);
}

/** 单人单轮同步（第 10.2 节） */
export async function syncParticipant(round: Round, userId: number, trigger: Trigger) {
  const key = `${round.id}:${userId}`;
  if (locks.has(key)) return { status: "skipped" as const };
  locks.add(key);
  const part = db.select().from(roundParticipants)
    .where(and(eq(roundParticipants.roundId, round.id), eq(roundParticipants.userId, userId))).get();
  const conn = db.select().from(wereadConnections).where(eq(wereadConnections.userId, userId)).get();
  try {
    if (!part?.bookId || !conn || conn.status !== "active" || conn.mode !== "server_key" || !conn.keyCiphertext) {
      return { status: "skipped" as const };
    }
    const run = db.insert(syncRuns).values({ trigger, roundId: round.id, userId, startedAt: nowIso(), status: "running" }).returning().get();
    let requestCount = 0;
    try {
      const apiKey = decryptSecret(conn.keyCiphertext, conn.keyIv!, conn.keyTag!);
      const chapters = parseChapters(part.chaptersJson);
      const src = new ServerKeySource(apiKey);
      const { payload, requestCount: rc, partialErrors } = await src.fetch(part.bookId, {
        needChapters: chapters.length === 0,
        knownChapterUids: new Set(chapters.map((c) => c.chapterUid)),
      });
      requestCount = rc;
      ingestPayload(round, part, payload, run.id);
      // 若旧轮次缺少封面 / 字数 / 出版社 / 评分，同步时顺便从 /book/info 补全一次
      if (!round.coverUrl || !round.wordCount || !round.publisher || !round.rating) {
        try {
          const info = await new WereadClient(apiKey).bookInfo(part.bookId);
          db.update(rounds).set({
            coverUrl: round.coverUrl || info.cover || null,
            wordCount: round.wordCount ?? (info.wordCount != null ? Math.round(info.wordCount) : null),
            publisher: round.publisher || info.publisher || null,
            rating: round.rating ?? (info.newRating != null ? Math.round(info.newRating) : null),
          }).where(eq(rounds.id, round.id)).run();
        } catch (e) {
          log.warn("backfill bookInfo skipped", { roundId: round.id, msg: String(e) });
        }
      }
      const status = partialErrors.length ? "partial" : "ok";
      db.update(syncRuns).set({
        status, finishedAt: nowIso(), requestCount,
        errorCode: partialErrors.length ? "partial" : null,
        errorMessage: partialErrors.length ? partialErrors.join(", ") : null,
      }).where(eq(syncRuns.id, run.id)).run();
      db.update(wereadConnections).set({ lastOkAt: nowIso() }).where(eq(wereadConnections.userId, userId)).run();
      return { status };
    } catch (e) {
      const kind = e instanceof WereadError ? e.kind : "api";
      log.error("sync failed", { roundId: round.id, userId, kind, msg: e instanceof Error ? e.message : String(e) });
      db.update(syncRuns).set({
        status: "failed", finishedAt: nowIso(), requestCount, errorCode: kind,
        errorMessage: (e instanceof Error ? e.message : String(e)).slice(0, 300),
      }).where(eq(syncRuns.id, run.id)).run();
      const patch: Partial<typeof wereadConnections.$inferInsert> = { lastErrorAt: nowIso(), lastError: friendlyMessage(kind) };
      if (kind === "auth") patch.status = "invalid"; // 停止该用户的自动同步
      db.update(wereadConnections).set(patch).where(eq(wereadConnections.userId, userId)).run();
      return { status: "failed" as const, kind };
    }
  } finally {
    locks.delete(key);
  }
}

/** 同步某轮的两个人：串行执行 */
export async function syncRound(roundId: number, trigger: Trigger) {
  if (roundRunning.has(roundId)) return { started: false, reason: "running" as const };
  const round = db.select().from(rounds).where(eq(rounds.id, roundId)).get();
  if (!round) return { started: false, reason: "missing" as const };
  if (round.status === "finished" && trigger !== "finish") return { started: false, reason: "frozen" as const };
  roundRunning.add(roundId);
  try {
    const parts = db.select().from(roundParticipants).where(eq(roundParticipants.roundId, roundId)).all();
    const results = [];
    for (const p of parts) results.push({ userId: p.userId, ...(await syncParticipant(round, p.userId, trigger)) });
    return { started: true, results };
  } finally {
    roundRunning.delete(roundId);
  }
}

export function lastManualRun(): SyncRun | undefined {
  return db.select().from(syncRuns).where(eq(syncRuns.trigger, "manual")).orderBy(desc(syncRuns.startedAt)).limit(1).get();
}

export function cooldownLeft(): number {
  const last = lastManualRun();
  if (!last) return 0;
  const left = COOLDOWN_SEC() - (Date.now() - new Date(last.startedAt).getTime()) / 1000;
  return Math.max(0, Math.ceil(left));
}

/** 打开页面时：距上次成功同步 > 2 小时，后台静默触发 */
export function maybeStaleSync(round: Round) {
  if (round.status !== "active" || roundRunning.has(round.id)) return false;
  const anyConnected = db.select({ id: wereadConnections.userId }).from(wereadConnections)
    .innerJoin(roundParticipants, and(eq(roundParticipants.userId, wereadConnections.userId), eq(roundParticipants.roundId, round.id)))
    .where(and(eq(wereadConnections.status, "active"), eq(wereadConnections.mode, "server_key"))).all();
  if (!anyConnected.length) return false;
  const lastOk = db.select().from(syncRuns)
    .where(and(eq(syncRuns.roundId, round.id), inArray(syncRuns.status, ["ok", "partial"])))
    .orderBy(desc(syncRuns.startedAt)).limit(1).get();
  const recent = db.select().from(syncRuns)
    .where(and(eq(syncRuns.roundId, round.id), gte(syncRuns.startedAt, new Date(Date.now() - 15 * 60e3).toISOString()))).get();
  if (recent) return false; // 最近刚试过（无论成败），避免反复打扰
  if (lastOk && Date.now() - new Date(lastOk.startedAt).getTime() < STALE_MS) return false;
  void syncRound(round.id, "stale").catch((e) => log.error("stale sync crashed", { msg: String(e) }));
  return true;
}

export interface SyncStatus {
  state: "idle" | "running" | "error" | "never";
  lastOkAt: string | null;
  message: string | null;
  errorKind: string | null;
  /** 当前用户自己的连接失效 */
  selfInvalid: boolean;
  cooldownLeft: number;
}

export function syncStatus(roundId: number | null, viewerId: number): SyncStatus {
  const selfConn = db.select().from(wereadConnections).where(eq(wereadConnections.userId, viewerId)).get();
  const base = { selfInvalid: selfConn?.status === "invalid", cooldownLeft: cooldownLeft() };
  if (roundId == null) return { state: "never", lastOkAt: null, message: null, errorKind: null, ...base };
  if (roundRunning.has(roundId)) return { state: "running", lastOkAt: null, message: "正在从微信读书取回进度…", errorKind: null, ...base };
  const lastOk = db.select().from(syncRuns)
    .where(and(eq(syncRuns.roundId, roundId), inArray(syncRuns.status, ["ok", "partial"])))
    .orderBy(desc(syncRuns.startedAt)).limit(1).get();
  const last = db.select().from(syncRuns).where(eq(syncRuns.roundId, roundId)).orderBy(desc(syncRuns.startedAt)).limit(1).get();
  const lastOkAt = lastOk?.finishedAt ?? lastOk?.startedAt ?? null;
  if (base.selfInvalid) return { state: "error", lastOkAt, message: friendlyMessage("auth"), errorKind: "auth", ...base };
  if (last && last.status === "failed" && (!lastOk || last.startedAt > lastOk.startedAt)) {
    return { state: "error", lastOkAt, message: friendlyMessage(last.errorCode), errorKind: last.errorCode, ...base };
  }
  if (!lastOk) return { state: "never", lastOkAt: null, message: null, errorKind: null, ...base };
  return { state: "idle", lastOkAt, message: null, errorKind: null, ...base };
}
