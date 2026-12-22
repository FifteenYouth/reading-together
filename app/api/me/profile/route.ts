import { z } from "zod";
import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { users, roundParticipants } from "@/lib/db/schema";
import { ApiError, authed, parseBody } from "@/lib/api";
import { LAMP_COLORS } from "@/lib/colors";

const Body = z.object({
  displayName: z.string().trim().min(1, "名字不能为空").max(20, "名字太长了").optional(),
  initial: z.string().trim().min(1, "头像字不能为空").max(2, "最多 2 个字").optional(),
  motto: z.string().trim().max(60, "签名最长 60 字").optional().nullable(),
  color: z.string().optional(),
  accentColor: z.string().regex(/^#[0-9a-fA-F]{6}$/).optional().nullable(),
  autoImportThoughts: z.boolean().optional(),
});

export const PATCH = authed(async ({ req, user }) => {
  const b = await parseBody(req, Body);
  const patch: Partial<typeof users.$inferInsert> = {};
  if (b.displayName !== undefined) patch.displayName = b.displayName;
  if (b.initial !== undefined) patch.initial = b.initial;
  if (b.motto !== undefined) patch.motto = b.motto || null;
  if (b.accentColor !== undefined) {
    patch.accentColor = b.accentColor || null;
  }
  if (b.color !== undefined) {
    const preset = LAMP_COLORS.find((c) => c.id === b.color);
    if (preset) patch.accentColor = preset.hex;
    if (b.color === "maple" || b.color === "lamp") {
      patch.color = b.color;
    }
  }
  if (Object.keys(patch).length) {
    db.update(users).set(patch).where(eq(users.id, user.id)).run();
  }
  if (b.autoImportThoughts !== undefined) {
    db.update(roundParticipants)
      .set({ autoImportThoughts: b.autoImportThoughts ? 1 : 0 })
      .where(eq(roundParticipants.userId, user.id))
      .run();
  }
  const updated = db.select({
    id: users.id,
    username: users.username,
    displayName: users.displayName,
    initial: users.initial,
    color: users.color,
    accentColor: users.accentColor,
    motto: users.motto,
  }).from(users).where(eq(users.id, user.id)).get();
  if (!updated) throw new ApiError(404, "not_found", "用户不存在");
  return { user: updated };
});
