import { authed } from "@/lib/api";
import { getRoundBySeq } from "@/lib/db/queries/rounds";
import { activeRound, syncStatus } from "@/lib/sync/SyncService";

export const GET = authed(async ({ req, user }) => {
  const seq = req.nextUrl.searchParams.get("seq");
  const r = seq ? getRoundBySeq(Number(seq)) : activeRound();
  return syncStatus(r && r.status === "active" ? r.id : activeRound()?.id ?? null, user.id);
});
