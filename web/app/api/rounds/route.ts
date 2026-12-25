import { z } from "zod";
import { authed, parseBody } from "@/lib/api";
import { listShelf } from "@/lib/db/queries/rounds";
import { createRound } from "@/lib/rounds";
import { isValidDay } from "@/lib/time";

export const GET = authed(async () => ({ rounds: listShelf() }));

const Body = z.object({
  bookIdA: z.string().trim().max(64).optional().nullable(),
  bookIdB: z.string().trim().max(64).optional().nullable(),
  title: z.string().trim().max(120).optional(),
  author: z.string().trim().max(120).optional().nullable(),
  titleOriginal: z.string().trim().max(160).optional().nullable(),
  translator: z.string().trim().max(120).optional().nullable(),
  intro: z.string().trim().max(2000).optional().nullable(),
  plannedStart: z.string().refine(isValidDay, "请填写开始日期"),
  plannedEnd: z.string().refine(isValidDay, "结束日期格式不对").optional().nullable().or(z.literal("")),
  discussDay: z.string().refine(isValidDay, "讨论日格式不对").optional().nullable().or(z.literal("")),
  spineColor: z.string().regex(/^#[0-9a-fA-F]{6}$/).optional().nullable().or(z.literal("")),
  heroImage: z.string().max(200).optional().nullable().or(z.literal("")),
}).refine((b) => !b.plannedEnd || b.plannedEnd >= b.plannedStart, "结束日期不能早于开始日期");

export const POST = authed(async ({ req, user }) => {
  const b = await parseBody(req, Body);
  const r = await createRound({ ...b, plannedEnd: b.plannedEnd || null, discussDay: b.discussDay || null, spineColor: b.spineColor || null }, user.id);
  return { round: { seq: r.seq, status: r.status } };
});
