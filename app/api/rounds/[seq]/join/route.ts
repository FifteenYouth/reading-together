import { and, eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { roundParticipants } from "@/lib/db/schema";
import { ApiError, authed } from "@/lib/api";
import { getRoundBySeq } from "@/lib/db/queries/rounds";
import { syncParticipant } from "@/lib/sync/SyncService";

type P = { seq: string };

/** 点击「参与本轮」：加入 round_participants 并立即触发一次本人同步 */
export const POST = authed<P>(async ({ user, params }) => {
  const r = getRoundBySeq(Number(params.seq));
  if (!r) throw new ApiError(404, "not_found", "没有这一轮");
  if (r.status === "finished") throw new ApiError(400, "frozen", "这一轮已完结归档");

  const existing = db.select().from(roundParticipants)
    .where(and(eq(roundParticipants.roundId, r.id), eq(roundParticipants.userId, user.id)))
    .get();
  if (existing) return { joined: true, already: true };

  // 复用本轮发起人绑定的 bookId 与章节缓存
  const seed = db.select().from(roundParticipants)
    .where(eq(roundParticipants.roundId, r.id))
    .all()
    .find((p) => p.bookId);

  db.insert(roundParticipants).values({
    roundId: r.id,
    userId: user.id,
    bookId: seed?.bookId ?? null,
    readerLink: seed?.readerLink ?? null,
    chaptersJson: seed?.chaptersJson ?? null,
    chaptersSynckey: seed?.chaptersSynckey ?? null,
  }).run();

  if (r.status === "active" && seed?.bookId) {
    void syncParticipant(r, user.id, "manual").catch(() => {});
  }

  return { joined: true };
});
