"use client";
import { useEffect, useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { TopBar, type TopBarUser } from "@/components/chrome/TopBar";
import { Toast, useToast } from "@/components/chrome/Toast";
import { HERO_SCENES } from "@/lib/heroScenes";

const SWATCHES = ["#1F3247", "#4A3A2C", "#2F4A47", "#6B2F25", "#2A2E3B", "#7A6A45", "#3B2B3F", "#4B2E2A", "#33402F"];

interface ShelfBookItem {
  bookId: string;
  title: string;
  author: string | null;
  cover: string | null;
  category: string | null;
  finished?: boolean;
  isTop?: boolean;
}

export function NewRoundScreen({
  user,
  connected,
  todayStr,
}: {
  user: TopBarUser;
  connected: boolean;
  todayStr: string;
}) {
  const router = useRouter();
  const { msg, show } = useToast();

  // 从当前登录用户自己的微信读书书架加载
  const [shelfBooks, setShelfBooks] = useState<ShelfBookItem[]>([]);
  const [loadingShelf, setLoadingShelf] = useState(connected);
  const [shelfErr, setShelfErr] = useState<string | null>(null);
  const [filter, setFilter] = useState("");

  // 选中的书
  const [picked, setPicked] = useState<ShelfBookItem | null>(null);

  // 时间与 Discuss Day
  const [plannedStart, setPlannedStart] = useState(todayStr);
  const [plannedEnd, setPlannedEnd] = useState("");
  const [discussDay, setDiscussDay] = useState("");
  const [spineColor, setSpineColor] = useState(SWATCHES[0]);
  const [heroImage, setHeroImage] = useState(HERO_SCENES[0].url);

  // 备用手动输入
  const [manualTitle, setManualTitle] = useState("");
  const [manualAuthor, setManualAuthor] = useState("");
  const [manualBookId, setManualBookId] = useState("");

  const [submitting, setSubmitting] = useState(false);
  const [err, setErr] = useState<string | null>(null);

  useEffect(() => {
    if (!connected) return;
    let alive = true;
    setLoadingShelf(true);
    fetch("/api/books/shelf", { cache: "no-store" })
      .then(async (res) => {
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data?.error?.message || "书架信息暂时没拉到");
        if (alive) setShelfBooks(data.books || []);
      })
      .catch((e) => {
        if (alive) setShelfErr(e instanceof Error ? e.message : "书架信息暂时没拉到");
      })
      .finally(() => {
        if (alive) setLoadingShelf(false);
      });
    return () => { alive = false; };
  }, [connected]);

  const filteredBooks = useMemo(() => {
    const q = filter.trim().toLowerCase();
    if (!q) return shelfBooks;
    return shelfBooks.filter((b) =>
      b.title.toLowerCase().includes(q) || (b.author || "").toLowerCase().includes(q),
    );
  }, [shelfBooks, filter]);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    const bookId = picked?.bookId || manualBookId.trim() || null;
    const title = picked?.title || manualTitle.trim() || undefined;
    const author = picked?.author || manualAuthor.trim() || null;

    if (!bookId && !title) {
      setErr("先从你的书架里挑一本书吧");
      return;
    }
    if (plannedEnd && plannedEnd < plannedStart) {
      setErr("结束日期不能早于开始日期");
      return;
    }
    setErr(null);
    setSubmitting(true);
    try {
      const res = await fetch("/api/rounds", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          bookIdA: bookId,
          bookIdB: bookId,
          title,
          author,
          plannedStart,
          plannedEnd: plannedEnd || null,
          discussDay: discussDay || null,
          spineColor,
          heroImage,
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setErr(data?.error?.message || "创建失败");
        return;
      }
      router.push(`/rounds/${data.round.seq}`);
      router.refresh();
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <>
      <TopBar user={user} showSync={false} onToast={show} />
      <Toast msg={msg} />
      <main className="wrap page-shell">
        <div className="page-head">
          <h1>
            <span className="eyebrow">New round</span>
            开启新一轮
          </h1>
          <p>直接从你自己的微信读书书架挑一本书，定好起止日期和 Discuss Day。书名、作者、封面与章节会自动从微信读书导出。</p>
        </div>

        <form className="stack" onSubmit={submit}>
          <section className="panel">
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "baseline", gap: 12, flexWrap: "wrap" }}>
              <h2>从我的微信读书书架选择</h2>
              {connected && !loadingShelf && (
                <span className="eyebrow">{shelfBooks.length} books</span>
              )}
            </div>
            <p className="desc">
              {connected
                ? "仅读取你自己账号的书架，不会访问其他人的数据。"
                : "你还没连接微信读书，先去设置里连接后再从书架选书。"}
            </p>

            {!connected ? (
              <Link className="btn btn-paper" href="/settings">去连接微信读书</Link>
            ) : loadingShelf ? (
              <div style={{ display: "grid", gap: 10 }}>
                <div className="skel" style={{ height: 64 }} />
                <div className="skel" style={{ height: 64 }} />
                <div className="skel" style={{ height: 64 }} />
              </div>
            ) : shelfErr ? (
              <p className="form-err">{shelfErr}</p>
            ) : (
              <>
                <div className="field" style={{ marginBottom: 14 }}>
                  <input
                    value={filter}
                    onChange={(e) => setFilter(e.target.value)}
                    placeholder="按书名或作者筛选…"
                    aria-label="筛选书架书籍"
                  />
                </div>
                {filteredBooks.length === 0 ? (
                  <p className="quiet">书架里没有匹配的书</p>
                ) : (
                  <div className="search-results" style={{ maxHeight: 380, overflowY: "auto", paddingRight: 4 }}>
                    {filteredBooks.map((b) => {
                      const active = picked?.bookId === b.bookId;
                      return (
                        <button
                          type="button"
                          key={b.bookId}
                          className={`book-hit${active ? " picked" : ""}`}
                          onClick={() => {
                            setPicked(b);
                            setErr(null);
                          }}
                        >
                          {b.cover ? (
                            <img src={b.cover} alt="" />
                          ) : (
                            <div style={{ width: 42, height: 58, background: "var(--ink-3)", borderRadius: 3, flex: "none" }} />
                          )}
                          <div className="bi">
                            <b>
                              {b.title}
                              {b.isTop && <span style={{ marginLeft: 8, fontSize: 11, color: "var(--lamp)" }}>置顶</span>}
                              {b.finished && <span style={{ marginLeft: 8, fontSize: 11, color: "var(--paper-3)" }}>已读完</span>}
                            </b>
                            <small>{[b.author, b.category].filter(Boolean).join(" · ") || "电子书"}</small>
                          </div>
                          {active && <span style={{ color: "var(--lamp)", fontSize: 13, flex: "none" }}>已选</span>}
                        </button>
                      );
                    })}
                  </div>
                )}
              </>
            )}

            <details style={{ marginTop: 18 }}>
              <summary style={{ cursor: "pointer", fontSize: 13, color: "var(--paper-3)" }}>
                没在书架里？手动填写书名或 bookId
              </summary>
              <div className="grid-2" style={{ marginTop: 14 }}>
                <div className="field" style={{ marginBottom: 0 }}>
                  <label htmlFor="nr-mtitle">书名</label>
                  <input id="nr-mtitle" value={manualTitle} onChange={(e) => { setManualTitle(e.target.value); setPicked(null); }} placeholder="书名" />
                </div>
                <div className="field" style={{ marginBottom: 0 }}>
                  <label htmlFor="nr-mauthor">作者</label>
                  <input id="nr-mauthor" value={manualAuthor} onChange={(e) => setManualAuthor(e.target.value)} placeholder="作者（可选）" />
                </div>
              </div>
              <div className="field" style={{ marginTop: 12, marginBottom: 0 }}>
                <label htmlFor="nr-mbid">微信读书 bookId（可选）</label>
                <input id="nr-mbid" value={manualBookId} onChange={(e) => { setManualBookId(e.target.value); setPicked(null); }} placeholder="粘贴 bookId" />
              </div>
            </details>
          </section>

          <section className="panel">
            <h2>日程与讨论日</h2>
            <p className="desc">
              {picked ? (
                <>已选：<strong style={{ color: "var(--paper)" }}>《{picked.title}》</strong>{picked.author ? ` · ${picked.author}` : ""}</>
              ) : (
                "设定这一轮的开始时间、结束时间和 Discuss Day（讨论日）。"
              )}
            </p>

            <div className="grid-2">
              <div className="field">
                <label htmlFor="nr-start">开始日期 *</label>
                <input id="nr-start" type="date" value={plannedStart} onChange={(e) => setPlannedStart(e.target.value)} required />
              </div>
              <div className="field">
                <label htmlFor="nr-end">结束日期（可选）</label>
                <input id="nr-end" type="date" value={plannedEnd} onChange={(e) => setPlannedEnd(e.target.value)} />
              </div>
            </div>

            <div className="field">
              <label htmlFor="nr-discuss">Discuss Day · 讨论日（可选）</label>
              <input id="nr-discuss" type="date" value={discussDay} onChange={(e) => setDiscussDay(e.target.value)} />
              <span className="hint">约定一起聊这本书的日子，会标在轮次页首屏。</span>
            </div>

            <div className="field">
              <label>首屏背景风格</label>
              <div className="scene-grid">
                {HERO_SCENES.map((s) => (
                  <button
                    type="button"
                    key={s.url}
                    className={`scene-card${heroImage === s.url ? " picked" : ""}`}
                    aria-pressed={heroImage === s.url}
                    onClick={() => setHeroImage(s.url)}
                  >
                    <img src={s.url} alt={s.label} />
                    <span>{s.label}</span>
                  </button>
                ))}
              </div>
            </div>

            <div className="field">
              <label>书脊颜色</label>
              <div className="swatches">
                {SWATCHES.map((hex) => (
                  <button
                    type="button"
                    key={hex}
                    className="swatch"
                    style={{ background: hex }}
                    aria-label={hex}
                    aria-pressed={spineColor === hex}
                    onClick={() => setSpineColor(hex)}
                  />
                ))}
              </div>
            </div>

            {err && <p className="form-err" role="alert">{err}</p>}
            <button type="submit" className="btn btn-paper" disabled={submitting}>
              {submitting ? "正在导出书目并创建…" : "开启这一轮"}
            </button>
          </section>
        </form>
      </main>
    </>
  );
}
