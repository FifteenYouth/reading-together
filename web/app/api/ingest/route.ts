import { NextResponse, type NextRequest } from "next/server";
import { z } from "zod";
import { and, eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { roundParticipants, syncRuns, wereadConnections } from "@/lib/db/schema";
import { sha256 } from "@/lib/crypto/keyVault";
import { jsonError } from "@/lib/api";
import { getRoundBySeq } from "@/lib/db/queries/rounds";
import { ingestPayload } from "@/lib/sync/ingest";
import { nowIso } from "@/lib/time";

const PayloadSchema = z.object({
  roundSeq: z.number().int().positive(),
  bookId: z.string().trim().optional(),
  progress: z.object({
    progress: z.number().min(0).max(100),
    chapterUid: z.number().int().optional().nullable(),
    chapterOffset: z.number().int().optional().nullable(),
    chapterTitle: z.string().optional().nullable(),
    recordReadingTime: z.number().min(0),
    updateTime: z.number().optional().nullable(),
    finishTime: z.number().optional().nullable(),
    isStartReading: z.boolean().optional(),
  }).nullable(),
  readDetail: z.array(z.object({ readDate: z.number(), readTime: z.number() })).optional().nullable(),
  highlights: z.array(z.object({
    bookmarkId: z.string(),
    chapterUid: z.number().int().optional().nullable(),
    chapterTitle: z.string().optional().nullable(),
    markText: z.string(),
    range: z.string().optional().nullable(),
    createTime: z.number(),
  })).nullable().default(null),
  thoughts: z.array(z.object({
    reviewId: z.string(),
    content: z.string(),
    abstract: z.string().optional().nullable(),
    range: z.string().optional().nullable(),
    chapterUid: z.number().int().optional().nullable(),
    chapterName: z.string().optional().nullable(),
    star: z.number().optional().nullable(),
    createTime: z.number(),
  })).nullable().default(null),
});

/** 方案 B：本地同步程序推送入口（Bearer 上传令牌） */
export async function POST(req: NextRequest) {
  const auth = req.headers.get("authorization") || "";
  const m = /^Bearer\s+(.+)$/i.exec(auth);
  if (!m) return jsonError(401, "unauthorized", "缺少上传令牌");
  const tokenHash = sha256(m[1].trim());
  const conn = db.select().from(wereadConnections).where(eq(wereadConnections.pushTokenHash, tokenHash)).get();
  if (!conn) return jsonError(401, "unauthorized", "上传令牌无效");

  let parsed: z.infer<typeof PayloadSchema>;
  try { parsed = PayloadSchema.parse(await req.json()); } catch { return jsonError(400, "invalid", "上传的数据格式不对"); }

  const round = getRoundBySeq(parsed.roundSeq);
  if (!round) return jsonError(404, "not_found", "没有这一轮");
  if (round.status === "finished") return jsonError(409, "frozen", "这一轮已归档，不再接收新数据");

  const part = db.select().from(roundParticipants)
    .where(and(eq(roundParticipants.roundId, round.id), eq(roundParticipants.userId, conn.userId))).get();
  if (!part) return jsonError(404, "not_found", "你不在这一轮中");

  const run = db.insert(syncRuns).values({
    trigger: "push", roundId: round.id, userId: conn.userId, startedAt: nowIso(), status: "running",
  }).returning().get();

  try {
    ingestPayload(round, part, {
      progress: parsed.progress,
      readDetail: parsed.readDetail,
      highlights: parsed.highlights,
      thoughts: parsed.thoughts,
    }, run.id);
    const now = nowIso();
    db.update(syncRuns).set({ status: "ok", finishedAt: now }).where(eq(syncRuns.id, run.id)).run();
    db.update(wereadConnections).set({ lastOkAt: now, status: "active" }).where(eq(wereadConnections.userId, conn.userId)).run();
    return NextResponse.json({ ok: true, runId: run.id });
  } catch (e) {
    db.update(syncRuns).set({
      status: "failed", finishedAt: nowIso(), errorCode: "ingest",
      errorMessage: (e instanceof Error ? e.message : String(e)).slice(0, 300),
    }).where(eq(syncRuns.id, run.id)).run();
    return jsonError(500, "ingest_failed", "数据入库失败");
  }
}
