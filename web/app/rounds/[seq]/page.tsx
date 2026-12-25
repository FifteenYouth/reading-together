import { notFound } from "next/navigation";
import { requireUser } from "@/lib/auth/session";
import { allUsers, buildRoundView, getRoundBySeq, listShelf, loadDays } from "@/lib/db/queries/rounds";
import { maybeStaleSync, syncStatus } from "@/lib/sync/SyncService";
import { RoundScreen } from "@/components/RoundScreen";

export const dynamic = "force-dynamic";

export default async function RoundPage({ params }: { params: Promise<{ seq: string }> }) {
  const user = await requireUser();
  const { seq } = await params;
  const r = getRoundBySeq(Number(seq));
  if (!r) notFound();

  maybeStaleSync(r);
  const round = buildRoundView(r, user.id);
  const days = loadDays(r, user.id, { limit: 14 });
  const shelf = listShelf(user.id);
  const sync = syncStatus(r.status === "active" ? r.id : null, user.id);
  const names = allUsers().map((u) => u.displayName).join(" & ") || user.displayName;

  return <RoundScreen user={user} round={round} days={days} shelf={shelf} sync={sync} names={names} />;
}
