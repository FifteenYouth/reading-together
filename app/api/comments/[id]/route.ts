import { z } from "zod";
import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { comments } from "@/lib/db/schema";
import { ApiError, authed, parseBody } from "@/lib/api";
import { nowIso } from "@/lib/time";

type P = { id: string };

function own(id: string, userId: number) {
  const c = db.select().from(comments).where(eq(comments.id, Number(id))).get();
  if (!c || c.deletedAt) throw new ApiError(404, "not_found", "这条边注已经不在了");
  if (c.userId !== userId) throw new ApiError(403, "forbidden", "只能修改自己的边注");
  return c;
}

const Body = z.object({ body: z.string().trim().min(1).max(2000) });

export const PATCH = authed<P>(async ({ req, user, params }) => {
  const c = own(params.id, user.id);
  const b = await parseBody(req, Body);
  db.update(comments).set({ body: b.body, editedAt: nowIso() }).where(eq(comments.id, c.id)).run();
  return { ok: true };
});

/** 软删除：显示「这条边注被收回了」 */
export const DELETE = authed<P>(async ({ user, params }) => {
  const c = own(params.id, user.id);
  db.update(comments).set({ deletedAt: nowIso() }).where(eq(comments.id, c.id)).run();
  return { ok: true };
});
