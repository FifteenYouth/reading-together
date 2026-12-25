"use client";
import { useState } from "react";
import { useRouter } from "next/navigation";
import { fmtClock, fmtDuration } from "@/components/lib/clientTime";
import { resolveColorHex } from "@/lib/colors";
import type { DayView, DaysPage, GapView, ItemView, ReaderKey, RoundView } from "@/lib/views";

interface ComposerTarget {
  mode: "new" | "reply";
  day?: string;
  parent?: { type: "comment" | "highlight" | "thought"; id: string; label: string };
  quote?: { type: "highlight" | "thought" | "comment"; id: string; text: string };
}

function NoteCard({
  item,
  onReply,
  onQuote,
  onRefresh,
  onToast,
}: {
  item: ItemView;
  onReply: (it: ItemView) => void;
  onQuote: (it: ItemView) => void;
  onRefresh: () => void;
  onToast: (m: string) => void;
}) {
  const [reveal, setReveal] = useState(false);
  const [editing, setEditing] = useState(false);
  const [expanded, setExpanded] = useState(false);
  const [draft, setDraft] = useState(item.text);

  const isWeRead = item.kind === "highlight" || item.kind === "thought";
  const isLong = item.text.length > 120;
  const shownText = isLong && !expanded ? item.text.slice(0, 120) + "…" : item.text;

  async function toggleHide() {
    const res = await fetch(`/api/marginalia/${item.kind}/${encodeURIComponent(item.id)}`, {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ hidden: !item.hidden }),
    });
    if (!res.ok) { onToast("操作没成功"); return; }
    onToast(item.hidden ? "已重新在共读页显示" : "已不在共读页显示");
    onRefresh();
  }

  async function saveEdit() {
    if (!draft.trim()) return;
    const res = await fetch(`/api/comments/${item.id}`, {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ body: draft.trim() }),
    });
    if (!res.ok) { onToast("修改没成功"); return; }
    setEditing(false);
    onRefresh();
  }

  async function del() {
    if (!window.confirm("收回这条边注吗？")) return;
    const res = await fetch(`/api/comments/${item.id}`, { method: "DELETE" });
    if (!res.ok) { onToast("没法收回"); return; }
    onRefresh();
  }

  const isHl = item.kind === "highlight";
  const cls = `note${isHl ? " hl" : ""}${isWeRead ? " from-weread" : ""}${item.hidden ? " is-hidden" : ""}${item.deleted ? " is-deleted" : ""}`;

  return (
    <article className={cls}>
      {isWeRead && !item.deleted && (
        <div className="weread-badge" aria-label="来源：微信读书">
          <span>{item.kind === "highlight" ? "微信读书 · 划线" : "微信读书 · 想法"}</span>
        </div>
      )}
      {item.deleted ? (
        <p>这条边注被收回了</p>
      ) : item.spoiler && !reveal ? (
        <button type="button" className="spoiler-mask" onClick={() => setReveal(true)} style={{ width: "100%", textAlign: "left" }}>
          <div className="blur-txt">{item.text.slice(0, 48)}</div>
          <span>这一段在你前面的章节，读到再看 · 点按显示</span>
        </button>
      ) : (
        <>
          {item.quote && (
            <div className="quote">
              {item.quote.by ? `${item.quote.by}：` : ""}“{item.quote.text}”
            </div>
          )}
          {editing ? (
            <div style={{ display: "grid", gap: 8 }}>
              <textarea
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
                rows={3}
                style={{ background: "rgba(14,15,18,.65)", border: "1px solid var(--line-2)", borderRadius: 8, padding: "8px 10px", minWidth: 220 }}
              />
              <div style={{ display: "flex", gap: 8 }}>
                <button type="button" className="btn btn-paper btn-sm" onClick={saveEdit}>保存</button>
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => setEditing(false)}>取消</button>
              </div>
            </div>
          ) : (
            <>
              <p>{shownText}</p>
              {isLong && (
                <button
                  type="button"
                  className="expand-btn"
                  onClick={() => setExpanded((v) => !v)}
                >
                  {expanded ? "收起" : "展开全文"}
                </button>
              )}
            </>
          )}
        </>
      )}

      <div className="meta">
        <span className="tag">{item.tagLabel}</span>
        <span>{fmtClock(item.at)}</span>
        {item.edited && !item.deleted && <span>已修改</span>}
        {item.hidden && <span>仅自己可见</span>}
        {item.overlap && <span className="overlap">你们都划了这一句</span>}
        {!item.deleted && (
          <span className="acts">
            <button type="button" onClick={() => onReply(item)}>回复</button>
            <button type="button" onClick={() => onQuote(item)}>引用</button>
            {(item.kind === "highlight" || item.kind === "thought") && item.mine && (
              <button type="button" onClick={toggleHide}>{item.hidden ? "显示" : "隐藏"}</button>
            )}
            {item.kind === "comment" && item.mine && !editing && (
              <>
                <button type="button" onClick={() => { setDraft(item.text); setEditing(true); }}>编辑</button>
                <button type="button" onClick={del}>收回</button>
              </>
            )}
          </span>
        )}
      </div>

      {item.replies.map((rp) => (
        <div className="reply" key={rp.id}>
          <i className={rp.side} style={{ background: resolveColorHex(rp.side === "b" ? "lamp" : "maple", rp.accentColor), overflow: "hidden" }}>
            {rp.avatarUrl ? <img src={rp.avatarUrl} alt="" style={{ width: "100%", height: "100%", objectFit: "cover", borderRadius: "50%" }} /> : rp.initial}
          </i>
          <span className="reply-body">{rp.deleted ? <em style={{ color: "var(--paper-3)" }}>这条回复被收回了</em> : rp.text}</span>
        </div>
      ))}
    </article>
  );
}

function DayBlock({
  d,
  round,
  onReply,
  onQuote,
  onAddDay,
  onRefresh,
  onToast,
}: {
  d: DayView;
  round: RoundView;
  onReply: (it: ItemView) => void;
  onQuote: (it: ItemView) => void;
  onAddDay: (day: string) => void;
  onRefresh: () => void;
  onToast: (m: string) => void;
}) {
  const maxD = 8;
  const activeSides = (["a", "b"] as ReaderKey[]).filter((k) =>
    round.readers.some((r) => r.key === k) || d.sides[k].items.length > 0,
  );
  const single = activeSides.length <= 1;
  return (
    <div className={`day reveal${single ? " single" : ""}`} data-date={d.day}>
      <div className="stamp">
        <div className="d num">{d.stamp.d}</div>
        <div className="m">{d.stamp.m}</div>
        <span className="n">{d.label}</span>
        {round.canComment && (
          <button type="button" className="add-day" onClick={() => onAddDay(d.day)}>＋ 补一句</button>
        )}
      </div>
      {activeSides.map((k) => {
        const s = d.sides[k];
        const reader = round.readers.find((r) => r.key === k);
        const w = s.progressDelta > 0 ? Math.min(100, (s.progressDelta / maxD) * 100) : s.readSeconds > 0 ? 18 : 0;
        const deltaText =
          s.progressDelta < 0
            ? `回读 · ${s.source === "derived" ? "约 " : ""}${fmtDuration(s.readSeconds)}`
            : s.progressDelta > 0 || s.readSeconds >= 60
              ? (
                <>
                  {s.progressDelta > 0 && <><b>+{s.progressDelta}%</b> · </>}
                  {s.source === "derived" ? "约 " : ""}
                  {Math.max(1, Math.round(s.readSeconds / 60))} 分钟
                </>
              )
              : "今日未读";
        return (
          <div className={`side ${k}`} key={k} style={reader ? ({ "--c": resolveColorHex(reader.color, reader.accentColor) } as React.CSSProperties) : undefined}>
            <div className="delta">
              <span>{reader?.name ?? ""}</span>
              <div className="barx"><i style={{ "--w": `${w}%` } as React.CSSProperties} /></div>
              <span>{deltaText}</span>
            </div>
            {s.items.length > 0 ? (
              s.items.map((it) => (
                <NoteCard
                  key={`${it.kind}-${it.id}`}
                  item={it}
                  onReply={onReply}
                  onQuote={onQuote}
                  onRefresh={onRefresh}
                  onToast={onToast}
                />
              ))
            ) : (
              <span className="quiet">— no words today —</span>
            )}
          </div>
        );
      })}
    </div>
  );
}

export function DailyMarginalia({
  round,
  initialPage,
  me,
  onToast,
}: {
  round: RoundView;
  initialPage: DaysPage;
  me: { initial: string; color: "maple" | "lamp"; accentColor?: string | null; avatarUrl?: string | null };
  onToast: (m: string) => void;
}) {
  const router = useRouter();
  const [entries, setEntries] = useState<(DayView | GapView)[]>(initialPage.days);
  const [nextBefore, setNextBefore] = useState<string | null>(initialPage.nextBefore);
  const [openGaps, setOpenGaps] = useState<Set<string>>(new Set());
  const [loadingMore, setLoadingMore] = useState(false);

  const [text, setText] = useState("");
  const [tag, setTag] = useState("thought");
  const [target, setTarget] = useState<ComposerTarget>({ mode: "new" });
  const [sending, setSending] = useState(false);

  const activeKeys = (["a", "b"] as ReaderKey[]).filter((k) => round.readers.some((r) => r.key === k));
  const singleMode = activeKeys.length <= 1;

  async function reloadTop() {
    const res = await fetch(`/api/rounds/${round.seq}/days?limit=14`, { cache: "no-store" });
    if (res.ok) {
      const page: DaysPage = await res.json();
      setEntries(page.days);
      setNextBefore(page.nextBefore);
    }
    router.refresh();
  }

  async function loadMore() {
    if (!nextBefore || loadingMore) return;
    setLoadingMore(true);
    try {
      const res = await fetch(`/api/rounds/${round.seq}/days?before=${nextBefore}&limit=14`, { cache: "no-store" });
      if (res.ok) {
        const page: DaysPage = await res.json();
        setEntries((prev) => [...prev, ...page.days]);
        setNextBefore(page.nextBefore);
      }
    } finally {
      setLoadingMore(false);
    }
  }

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (!text.trim() || sending) return;
    setSending(true);
    try {
      const res = await fetch(`/api/rounds/${round.seq}/comments`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          day: target.day,
          tag,
          body: text.trim(),
          parent: target.parent ? { type: target.parent.type, id: target.parent.id } : undefined,
          quote: target.quote ? { type: target.quote.type, id: target.quote.id } : undefined,
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) { onToast(data?.error?.message || "落笔没成功"); return; }
      setText("");
      setTarget({ mode: "new" });
      await reloadTop();
      onToast("已落笔");
    } finally {
      setSending(false);
    }
  }

  const focusComposer = () => document.getElementById("composer-txt")?.focus();

  return (
    <section className="wrap" id="daily">
      <div className="sec-head reveal">
        <h3>
          <span className="eyebrow">II. Daily marginalia</span>
          日日边注
        </h3>
        <p>每天各自读了多少、划了什么、想到什么。留言可以随时写，也可以互相回复。</p>
      </div>

      <div className="stats reveal">
        <div><span className="num">{round.stats.days}</span><small>共读天数</small></div>
        <div><span className="num">{round.stats.hours}</span><small>合计小时</small></div>
        <div><span className="num">{round.stats.highlights}</span><small>划线</small></div>
        <div><span className="num">{round.stats.marginalia}</span><small>边注</small></div>
      </div>

      <div className="legend">
        {round.readers.map((r) => (
          <span key={r.userId} style={{ "--dot-c": resolveColorHex(r.color, r.accentColor) } as React.CSSProperties}>{r.name}</span>
        ))}
      </div>

      <div className={`days${singleMode ? " single" : ""}`} id="days">
        {entries.length === 0 && (
          <p className="quiet" style={{ textAlign: "center", padding: "48px 0" }}>
            — 这一轮还没翻开第一页 —
          </p>
        )}
        {entries.map((entry) => {
          if (entry.kind === "gap") {
            const open = openGaps.has(entry.from);
            if (!open) {
              return (
                <button
                  type="button"
                  key={`gap-${entry.from}`}
                  className="gap-row"
                  onClick={() => setOpenGaps((s) => new Set(s).add(entry.from))}
                >
                  {entry.from.slice(5)} — {entry.to.slice(5)} · 这 {entry.days.length} 天两盏灯都没亮 · 点开
                </button>
              );
            }
            return entry.days.map((d) => (
              <DayBlock
                key={d.day}
                d={d}
                round={round}
                onReply={(it) => { setTarget({ mode: "reply", parent: { type: it.kind, id: it.id, label: it.text.slice(0, 26) } }); focusComposer(); }}
                onQuote={(it) => { setTarget({ mode: "new", quote: { type: it.kind, id: it.id, text: it.text.slice(0, 60) } }); focusComposer(); }}
                onAddDay={(day) => { setTarget({ mode: "new", day }); focusComposer(); }}
                onRefresh={reloadTop}
                onToast={onToast}
              />
            ));
          }
          return (
            <DayBlock
              key={entry.day}
              d={entry}
              round={round}
              onReply={(it) => { setTarget({ mode: "reply", parent: { type: it.kind, id: it.id, label: it.text.slice(0, 26) } }); focusComposer(); }}
              onQuote={(it) => { setTarget({ mode: "new", quote: { type: it.kind, id: it.id, text: it.text.slice(0, 60) } }); focusComposer(); }}
              onAddDay={(day) => { setTarget({ mode: "new", day }); focusComposer(); }}
              onRefresh={reloadTop}
              onToast={onToast}
            />
          );
        })}
      </div>

      {nextBefore && (
        <button type="button" className="btn btn-ghost load-more" onClick={loadMore} disabled={loadingMore}>
          {loadingMore ? "翻阅中…" : "看更早的日子"}
        </button>
      )}

      {initialPage.earlier && initialPage.earlier.length > 0 && (
        <details className="earlier-wrap">
          <summary>此前的旧划线与想法（{initialPage.earlier.length} 条 · 本轮开始前留下）</summary>
          <div className="earlier-list">
            {initialPage.earlier.map((it) => (
              <NoteCard
                key={`old-${it.kind}-${it.id}`}
                item={it}
                onReply={() => {}}
                onQuote={() => {}}
                onRefresh={reloadTop}
                onToast={onToast}
              />
            ))}
          </div>
        </details>
      )}

      {round.canComment && (
        <div className="composer-wrap">
          {(target.parent || target.quote || target.day) && (
            <div className="composer-ctx">
              <span>
                {target.parent ? `回复：「${target.parent.label}${target.parent.label.length >= 26 ? "…" : ""}」`
                  : target.quote ? `引用：「${target.quote.text}${target.quote.text.length >= 60 ? "…" : ""}」`
                  : `补写在 ${target.day}`}
              </span>
              <button type="button" onClick={() => setTarget({ mode: "new" })}>取消</button>
            </div>
          )}
          <form className="composer" onSubmit={submit}>
            <div className="me" aria-hidden="true">
              <span
                className={me.color === "lamp" ? "lamp" : ""}
                style={{ background: resolveColorHex(me.color, me.accentColor), overflow: "hidden" }}
              >
                {me.avatarUrl ? <img src={me.avatarUrl} alt="" style={{ width: "100%", height: "100%", objectFit: "cover", borderRadius: "50%", display: "block" }} /> : me.initial}
              </span>
            </div>
            <textarea
              id="composer-txt"
              rows={1}
              value={text}
              onChange={(e) => setText(e.target.value)}
              placeholder={round.status === "finished" ? "给这一轮补一句后记……" : "写下此刻的念头，像在书页边上落一笔……"}
              aria-label="留言"
              onKeyDown={(e) => {
                if ((e.metaKey || e.ctrlKey) && e.key === "Enter") void submit(e);
              }}
            />
            {!target.parent && (
              <select value={tag} onChange={(e) => setTag(e.target.value)} aria-label="标签">
                <option value="thought">想法</option>
                {round.chapterOptions.map((c, i) => (
                  <option key={c} value={`chapter:${i + 1}`}>{c}</option>
                ))}
                <option value="highlight">划线</option>
              </select>
            )}
            <button className="send" type="submit" disabled={sending || !text.trim()}>
              {sending ? "…" : "落笔"}
            </button>
          </form>
        </div>
      )}
    </section>
  );
}
