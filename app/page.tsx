import { redirect } from "next/navigation";
import Link from "next/link";
import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { wereadConnections } from "@/lib/db/schema";
import { requireUser } from "@/lib/auth/session";
import { activeRound } from "@/lib/sync/SyncService";
import { listShelf } from "@/lib/db/queries/rounds";
import { TopBar } from "@/components/chrome/TopBar";
import { Shelf } from "@/components/shelf/Shelf";

export const dynamic = "force-dynamic";

export default async function HomePage() {
  const user = await requireUser();
  const active = activeRound();
  if (active) redirect(`/rounds/${active.seq}`);
  const shelf = listShelf();
  if (shelf.length > 0) redirect(`/rounds/${shelf[shelf.length - 1].seq}`);

  const conn = db.select().from(wereadConnections).where(eq(wereadConnections.userId, user.id)).get();
  const connected = conn?.status === "active";

  // 首次使用、没有任何轮次：空书架 + 一盏灯 + 「开启第一轮」
  return (
    <>
      <TopBar user={user} showSync={false} />
      <main>
        <section className="empty-stage">
          <div className="empty-lamp" aria-hidden="true" />
          <h1 style={{ fontSize: 36, fontWeight: 600, letterSpacing: ".16em" }}>书架还是空的</h1>
          <p style={{ color: "var(--paper-2)", maxWidth: 420 }}>
            {connected
              ? `微信读书已连接${conn?.wereadName ? `（${conn.wereadName}）` : ""}，从你的书架挑一本开始第一轮吧。`
              : "挑一本你们想一起读的书，点亮两岸的第一盏灯。"}
          </p>
          <div style={{ display: "flex", gap: 12, marginTop: 8 }}>
            <Link className="btn btn-paper" href="/rounds/new">开启第一轮</Link>
            {connected ? (
              <Link className="btn btn-ghost" href={`/u/${user.username}`}>我的主页</Link>
            ) : (
              <Link className="btn btn-ghost" href="/settings">先连接微信读书</Link>
            )}
          </div>
        </section>
        <Shelf books={[]} />
        <footer className="wrap">
          <p>同一页纸，两处灯火。</p>
          <small>READING TOGETHER · SINCE 2026</small>
        </footer>
      </main>
    </>
  );
}
