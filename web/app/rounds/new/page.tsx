import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { wereadConnections } from "@/lib/db/schema";
import { requireUser } from "@/lib/auth/session";
import { today } from "@/lib/time";
import { NewRoundScreen } from "@/components/NewRoundScreen";

export const dynamic = "force-dynamic";

export default async function NewRoundPage() {
  const user = await requireUser();
  const conn = db.select().from(wereadConnections).where(eq(wereadConnections.userId, user.id)).get();
  return <NewRoundScreen user={user} connected={conn?.status === "active"} todayStr={today()} />;
}
