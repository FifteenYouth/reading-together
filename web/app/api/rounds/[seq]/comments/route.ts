import { z } from "zod";
import { and, desc, eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { comments, progressSnapshots, wereadHighlights, wereadThoughts } from "@/lib/db/schema";
import { ApiError, authed, parseBody } from "@/lib/api";
import { allowArchiveComments, getRoundBySeq, roundEnd } from "@/lib/db/queries/rounds";
import { isValidDay, nowIso, today } from "@/lib/time";

const Body = z.object({
  day: z.string().refine(isValidDay).optional(),
  tag: z.string().regex(/^(thought|highlight|chapter:\d{1,3})$/).default("thought"),
  body: z.string().trim().min(1, "写点什么再落笔").max(2000, "最长 2000 字"),
  quote: z.object({ type: z.enum(["highlight", "thought", "comment"]), id: z.string().max(80) }).optional().nullable(),
  parent: z.object({ type: z.enum(["comment", "highlight", "thought"]), id: z.string().max(80) }).optional().nullable(),
});

export const POST = authed<{ seq: string }>(async ({ req, user, params }) => {
  const r = getRoundBySeq(Number(params.seq));
  if (!r) throw new ApiError(404, "not_found", "没有这一轮");
  if (r.status === "planned") throw new ApiError(400, "invalid", "这一轮还没开始");
  if (r.status === "finished" && !allowArchiveComments()) throw new ApiError(403, "frozen", "这一轮已归档");
  const b = await parseBody(req, Body);

  let day = b.day ?? (r.status === "finished" ? roundEnd(r) : today());
  // 回复：挂在被回复内容所在的那一天，只做一层
  if (b.parent) {
    let parentDay: string | undefined;
    if (b.parent.type === "comment") {
      const p = db.select().from(comments).where(and(eq(comments.id, Number(b.parent.id)), eq(comments.roundId, r.id))).get();
      if (!p || p.deletedAt) throw new ApiError(404, "not_found", "这条边注已经不在了");
      if (p.parentId) { b.parent = { type: p.parentType!, id: p.parentId }; } // 楼中楼不再嵌套
      parentDay = p.day;
    } else if (b.parent.type === "highlight") {
      parentDay = db.select().from(wereadHighlights).where(eq(wereadHighlights.bookmarkId, b.parent.id)).get()?.day;
    } else {
      parentDay = db.select().from(wereadThoughts).where(eq(wereadThoughts.reviewId, b.parent.id)).get()?.day;
    }
    if (!parentDay) throw new ApiError(404, "not_found", "这条边注已经不在了");
    day = parentDay;
  }
  if (day < r.plannedStart || day > roundEnd(r)) throw new ApiError(400, "invalid", "这一天不在本轮的日子里");

  const snap = db.select().from(progressSnapshots)
    .where(and(eq(progressSnapshots.roundId, r.id), eq(progressSnapshots.userId, user.id)))
    .orderBy(desc(progressSnapshots.fetchedAt)).limit(1).get();
  const c = db.insert(comments).values({
    roundId: r.id, userId: user.id, day, tag: b.parent ? "thought" : b.tag, body: b.body,
    quoteType: b.quote?.type ?? null, quoteId: b.quote?.id ?? null,
    parentType: b.parent?.type ?? null, parentId: b.parent?.id ?? null,
    spoilerProgress: snap?.progress ?? 0, createdAt: nowIso(),
  }).returning().get();
  return { comment: { id: c.id, day: c.day } };
});
