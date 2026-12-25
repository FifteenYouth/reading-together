import { desc, eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { roundParticipants, syncRuns, users, wereadConnections } from "@/lib/db/schema";
import { requireUser } from "@/lib/auth/session";
import { SettingsScreen, type SettingsInitial } from "@/components/SettingsScreen";

export const dynamic = "force-dynamic";

export default async function SettingsPage() {
  const user = await requireUser();
  const conn = db.select().from(wereadConnections).where(eq(wereadConnections.userId, user.id)).get();
  const part = db.select().from(roundParticipants).where(eq(roundParticipants.userId, user.id)).all();
  const autoImportThoughts = part.length ? part[part.length - 1].autoImportThoughts === 1 : true;
  const allU = new Map(db.select().from(users).all().map((u) => [u.id, u.displayName]));
  const runs = db.select().from(syncRuns).orderBy(desc(syncRuns.startedAt)).limit(20).all().map((r) => ({
    id: r.id,
    trigger: r.trigger,
    status: r.status,
    startedAt: r.startedAt,
    requestCount: r.requestCount,
    errorMessage: r.errorMessage,
    userName: r.userId ? allU.get(r.userId) ?? "?" : "全站",
  }));

  const initial: SettingsInitial = {
    user: {
      username: user.username,
      displayName: user.displayName,
      initial: user.initial,
      color: user.color,
      accentColor: user.accentColor,
      motto: user.motto,
      avatarUrl: user.avatarUrl,
    },
    connection: {
      status: !conn ? "none" : conn.status,
      wereadName: conn?.wereadName ?? null,
      keyLast4: conn?.keyLast4 ?? null,
      lastOkAt: conn?.lastOkAt ?? null,
      lastError: conn?.lastError ?? null,
    },
    autoImportThoughts,
    runs,
  };
  return <SettingsScreen initial={initial} />;
}
