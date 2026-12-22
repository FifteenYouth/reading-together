import { z } from "zod";
import { eq, sql } from "drizzle-orm";
import { db } from "@/lib/db";
import { comments, progressSnapshots, rounds, wereadHighlights, wereadThoughts } from "@/lib/db/schema";
import { ApiError, authed, parseBody } from "@/lib/api";
import { buildRoundView, getRoundBySeq } from "@/lib/db/queries/rounds";
import { syncRound, syncStatus } from "@/lib/sync/SyncService";
import { freezeRound } from "@/lib/sync/ingest";
import { isValidDay, nowIso } from "@/lib/time";

type P = { seq: string };

function load(seq: string) {
  const r = getRoundBySeq(Number(seq));
  if (!r) throw new ApiError(404, "not_found", "没有这一轮");
  return r;
}

export const GET = authed<P>(async ({ user, params }) => {
  const r = load(params.seq);
  return { round: buildRoundView(r, user.id), sync: syncStatus(r.id, user.id) };
});

const Patch = z.object({
  action: z.enum(["start", "finish", "reopen"]).optional(),
  title: z.string().trim().min(1).max(120).optional(),
  author: z.string().trim().max(120).optional().nullable(),
  titleOriginal: z.string().trim().max(160).optional().nullable(),
  translator: z.string().trim().max(120).optional().nullable(),
  intro: z.string().trim().max(2000).optional().nullable(),
  plannedStart: z.string().refine(isValidDay).optional(),
  plannedEnd: z.string().refine(isValidDay).optional().nullable().or(z.literal("")),
  discussDay: z.string().refine(isValidDay).optional().nullable().or(z.literal("")),
  spineColor: z.string().regex(/^#[0-9a-fA-F]{6}$/).optional().nullable().or(z.literal("")),
  heroImage: z.string().max(200).optional().nullable().or(z.literal("")),
});

export const PATCH = authed<P>(async ({ req, params }) => {
  const r = load(params.seq);
  const b = await parseBody(req, Patch);
  const { action, ...fields } = b;
  const patch: Partial<typeof rounds.$inferInsert> = {};
  for (const [k, v] of Object.entries(fields)) if (v !== undefined) (patch as Record<string, unknown>)[k] = v === "" ? null : v;
  if (patch.plannedEnd && (patch.plannedStart ?? r.plannedStart) > patch.plannedEnd) throw new ApiError(400, "invalid", "结束日期不能早于开始日期");
  if (Object.keys(patch).length) db.update(rounds).set(patch).where(eq(rounds.id, r.id)).run();

  if (action === "start") {
    if (r.status !== "planned") throw new ApiError(400, "invalid", "这一轮已经开始过了");
    const active = db.select().from(rounds).where(eq(rounds.status, "active")).get();
    if (active) throw new ApiError(409, "busy", `第 ${active.seq} 轮还没完结，同一时间只能读一本`);
    db.update(rounds).set({ status: "active", startedAt: nowIso() }).where(eq(rounds.id, r.id)).run();
    void syncRound(r.id, "manual").catch(() => {});
  }
  if (action === "finish") {
    if (r.status !== "active") throw new ApiError(400, "invalid", "只有进行中的轮次可以完结");
    await syncRound(r.id, "finish"); // 结束时执行一次最终同步
    db.update(rounds).set({ status: "finished", finishedAt: nowIso(), plannedEnd: r.plannedEnd }).where(eq(rounds.id, r.id)).run();
    freezeRound(r.id);
  }
  if (action === "reopen") {
    if (r.status !== "finished") throw new ApiError(400, "invalid", "这一轮还没完结");
    const active = db.select().from(rounds).where(eq(rounds.status, "active")).get();
    if (active) throw new ApiError(409, "busy", `第 ${active.seq} 轮正在进行中`);
    db.update(rounds).set({ status: "active", finishedAt: null }).where(eq(rounds.id, r.id)).run();
  }
  return { ok: true };
});

/** 只能删除「待开始」且没有数据的轮次 */
export const DELETE = authed<P>(async ({ params }) => {
  const r = load(params.seq);
  if (r.status !== "planned") throw new ApiError(400, "invalid", "已有数据的轮次不能删除，只能归档");
  const has = [progressSnapshots, wereadHighlights, wereadThoughts, comments].some((t) =>
    (db.select({ n: sql<number>`count(*)` }).from(t).where(eq(t.roundId, r.id)).get()?.n ?? 0) > 0);
  if (has) throw new ApiError(400, "invalid", "这一轮已经有记录了，不能删除");
  db.delete(rounds).where(eq(rounds.id, r.id)).run();
  return { ok: true };
});
