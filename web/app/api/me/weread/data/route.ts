import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { dailyStats, progressSnapshots, wereadHighlights, wereadThoughts } from "@/lib/db/schema";
import { authed } from "@/lib/api";

/** 删除当前用户的全部微信读书导入数据（不影响网站留言） */
export const DELETE = authed(async ({ user }) => {
  db.transaction((tx) => {
    tx.delete(wereadHighlights).where(eq(wereadHighlights.userId, user.id)).run();
    tx.delete(wereadThoughts).where(eq(wereadThoughts.userId, user.id)).run();
    tx.delete(progressSnapshots).where(eq(progressSnapshots.userId, user.id)).run();
    tx.delete(dailyStats).where(eq(dailyStats.userId, user.id)).run();
  });
  return { ok: true };
});
