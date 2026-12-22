import Link from "next/link";
import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { wereadConnections } from "@/lib/db/schema";
import { requireUser } from "@/lib/auth/session";
import { listShelf } from "@/lib/db/queries/rounds";
import { TopBar } from "@/components/chrome/TopBar";
import { Shelf } from "@/components/shelf/Shelf";
import { VTLink } from "@/components/chrome/VTLink";

export const dynamic = "force-dynamic";

export default async function HomePage() {
  const user = await requireUser();
  const shelf = listShelf(user.id);
  const conn = db.select().from(wereadConnections).where(eq(wereadConnections.userId, user.id)).get();
  const connected = conn?.status === "active";

  if (shelf.length === 0) {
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
                : "挑一本想一起读的书，点亮第一盏灯。"}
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

  return (
    <>
      <TopBar user={user} showSync={false} />
      <main>
        <section className="wrap home-shelf-head">
          <div>
            <span className="eyebrow">Reading Together · Bookshelf</span>
            <h1>共读书架</h1>
            <p>点开书架上的任意一本，进入那一轮共读。想记录自己的进度与笔记，记得在轮次页点击「参与本轮」。</p>
          </div>
          <Link className="btn btn-paper" href="/rounds/new">开启新一轮</Link>
        </section>

        <Shelf books={shelf} />

        <section className="wrap" style={{ paddingTop: 48 }}>
          <div className="profile-rounds">
            {[...shelf].reverse().map((b) => {
              const words = b.wordCount && b.wordCount > 0
                ? (b.wordCount >= 10000 ? `${(b.wordCount / 10000).toFixed(1)} 万字` : `${b.wordCount} 字`)
                : null;
              const rating = b.rating && b.rating > 0 ? (b.rating / 10).toFixed(1) : null;
              return (
                <VTLink key={b.seq} href={`/rounds/${b.seq}`} className="p-round home-book-card">
                  {b.coverUrl ? (
                    <div className="book-cover-thumb">
                      <img src={b.coverUrl} alt={b.title} />
                    </div>
                  ) : (
                    <div className="p-round-spine" style={{ background: b.bg }} />
                  )}
                  <div className="p-round-body">
                    <div className="top">
                      <h4>{b.title}</h4>
                      <span className="eyebrow">{b.roman}</span>
                    </div>
                    <div className="au">
                      {[b.author, b.publisher].filter(Boolean).join(" · ") || "—"}
                    </div>
                    {(words || rating) && (
                      <div className="book-facts">
                        {words && <span>{words}</span>}
                        {rating && <span style={{ color: "var(--lamp)" }}>★ {rating}</span>}
                      </div>
                    )}
                    <div className="home-round-meta">
                      <span>{b.plannedStart}{b.plannedEnd ? ` — ${b.plannedEnd}` : ""}</span>
                      {b.discussDay && <span style={{ color: "var(--lamp)" }}>Discuss · {b.discussDay}</span>}
                    </div>
                    <div className="foot" style={{ marginTop: 10 }}>
                      <span>
                        {b.status === "active" ? "● 进行中" : b.status === "planned" ? "待开始" : "已完结"}
                        {` · ${b.participantCount ?? 0} 人参与`}
                      </span>
                      <span style={{ color: b.joined ? "var(--lamp)" : "var(--paper-3)" }}>
                        {b.joined ? "已参与" : "未参与"}
                      </span>
                    </div>
                  </div>
                </VTLink>
              );
            })}
          </div>
        </section>

        <footer className="wrap">
          <p>同一页纸，两处灯火。</p>
          <small>READING TOGETHER · SINCE 2026</small>
        </footer>
      </main>
    </>
  );
}
