import { z } from "zod";
import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { wereadHighlights, wereadThoughts } from "@/lib/db/schema";
import { ApiError, authed, parseBody } from "@/lib/api";

const Body = z.object({ hidden: z.boolean() });

/** 隐藏/显示自己导入的划线或想法（只隐藏，不删除，不影响微信读书） */
export const PATCH = authed<{ type: string; id: string }>(async ({ req, user, params }) => {
  const b = await parseBody(req, Body);
  const id = decodeURIComponent(params.id);
  if (params.type === "highlight") {
    const h = db.select().from(wereadHighlights).where(eq(wereadHighlights.bookmarkId, id)).get();
    if (!h) throw new ApiError(404, "not_found", "没有找到这条划线");
    if (h.userId !== user.id) throw new ApiError(403, "forbidden", "只能隐藏自己的划线");
    db.update(wereadHighlights).set({ hidden: b.hidden ? 1 : 0 }).where(eq(wereadHighlights.bookmarkId, id)).run();
  } else if (params.type === "thought") {
    const t = db.select().from(wereadThoughts).where(eq(wereadThoughts.reviewId, id)).get();
    if (!t) throw new ApiError(404, "not_found", "没有找到这条想法");
    if (t.userId !== user.id) throw new ApiError(403, "forbidden", "只能隐藏自己的想法");
    db.update(wereadThoughts).set({ hidden: b.hidden ? 1 : 0 }).where(eq(wereadThoughts.reviewId, id)).run();
  } else {
    throw new ApiError(400, "invalid", "类型不对");
  }
  return { ok: true };
});
