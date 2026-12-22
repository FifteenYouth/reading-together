import { Suspense } from "react";
import { redirect } from "next/navigation";
import { getCurrentUser } from "@/lib/auth/session";
import { activeRound } from "@/lib/sync/SyncService";
import { listShelf } from "@/lib/db/queries/rounds";
import { LoginScreen } from "@/components/LoginScreen";

export default async function RegisterPage() {
  const user = await getCurrentUser();
  if (user) {
    const r = activeRound() ?? null;
    if (r) redirect(`/rounds/${r.seq}`);
    const shelf = listShelf();
    if (shelf.length) redirect(`/rounds/${shelf[shelf.length - 1].seq}`);
    redirect("/");
  }
  return (
    <Suspense fallback={null}>
      <LoginScreen initialMode="register" />
    </Suspense>
  );
}
