"use client";
import { useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { HERO_SCENES } from "@/lib/heroScenes";
import type { RoundView } from "@/lib/views";

export function Hero({ round, onToast }: { round: RoundView; onToast: (m: string) => void }) {
  const ref = useRef<HTMLElement>(null);
  const router = useRouter();
  const [introOpen, setIntroOpen] = useState(false);
  const live = round.status === "active";
  const planned = round.status === "planned";
  const introText = round.intro || "两个人，一本书，隔着一条河读同一页";
  const hasLongIntro = introText.length > 72;
  const heroUrl = round.heroImage || HERO_SCENES[0].url;
  const heroLabel = HERO_SCENES.find((s) => s.url === heroUrl)?.label || "首屏背景";

  useEffect(() => {
    const onMove = (e: PointerEvent) => {
      if (!ref.current) return;
      ref.current.style.setProperty("--mx", e.clientX + "px");
      ref.current.style.setProperty("--my", e.clientY + "px");
    };
    window.addEventListener("pointermove", onMove, { passive: true });
    return () => window.removeEventListener("pointermove", onMove);
  }, []);

  const [joining, setJoining] = useState(false);

  async function joinRound() {
    setJoining(true);
    try {
      const res = await fetch(`/api/rounds/${round.seq}/join`, { method: "POST" });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) { onToast(data?.error?.message || "加入失败"); return; }
      onToast("已加入本轮共读，正在同步你的记录");
      router.refresh();
    } finally {
      setJoining(false);
    }
  }

  async function doAction(action: "start" | "finish") {
    const label = action === "finish" ? "完结这一轮并放回书架吗？之后会执行一次最终同步并冻结数据。" : "现在开始这一轮共读吗？";
    if (!window.confirm(label)) return;
    const res = await fetch(`/api/rounds/${round.seq}`, {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ action }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) { onToast(data?.error?.message || "操作没成功"); return; }
    onToast(action === "finish" ? "这一轮已放回旧书架" : "新的一轮开始了");
    router.refresh();
  }

  return (
    <section className="hero" id="top" ref={ref}>
      <div
        className="hero-img"
        style={{ backgroundImage: `url("${heroUrl}")` }}
        role="img"
        aria-label={`首屏背景：${heroLabel}`}
      />
      <div className="wrap hero-inner">
        <h1 className="vtitle" aria-label={round.title}>
          {[...round.title].map((c, i) => (
            <span key={`${round.seq}-${i}`} style={{ animationDelay: `${0.15 + i * 0.12}s` }}>{c}</span>
          ))}
          {round.author && <small>{round.author}</small>}
        </h1>

        <div className="hero-meta">
          <div className="round-tag">
            <span className="roman">{round.roman}</span>
            <span className="eyebrow">
              Round {round.seq}
              <i>第{round.cnSeq}轮共读</i>
              {round.status === "finished" && <span className="badge-done">已完结</span>}
              {planned && <span className="badge-planned">待开始</span>}
            </span>
          </div>
          <div className={`hero-intro${introOpen ? " expanded" : ""}`}>
            <h2>
              <span className="hero-intro-clip">{introText}</span>
              {round.titleOriginal && <em>{round.titleOriginal}</em>}
            </h2>
            {hasLongIntro && (
              <button
                type="button"
                className="intro-toggle"
                aria-expanded={introOpen}
                onClick={() => setIntroOpen((v) => !v)}
              >
                {introOpen ? "收起简介" : "展开简介"}
              </button>
            )}
          </div>
          <div className="dates">
            <span className="num">{round.plannedStart}</span>
            <span className="dash" style={{ "--t": `calc(${round.ratio}% - 4px)` } as React.CSSProperties} />
            <span className="num">{round.endLabel}</span>
          </div>
          {round.discussDay && (
            <p style={{ marginTop: 12, fontSize: 13.5, color: "var(--lamp)", letterSpacing: ".12em" }}>
              Discuss Day · <span className="num" style={{ fontSize: 16 }}>{round.discussDay}</span>
            </p>
          )}
          {(live || planned) && (
            <div className="hero-actions">
              {!round.viewerJoined && (
                <button type="button" className="btn btn-paper btn-sm" onClick={joinRound} disabled={joining}>
                  {joining ? "加入中…" : "参与本轮"}
                </button>
              )}
              {planned && round.viewerJoined && (
                <button type="button" className="btn btn-paper btn-sm" onClick={() => doAction("start")}>开始本轮</button>
              )}
              {live && round.viewerJoined && (
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => doAction("finish")}>完结本轮</button>
              )}
            </div>
          )}
        </div>

        <div className="daycount">
          <div className="big num">
            {planned ? "待" : round.status === "finished" ? "终" : round.dayN}
            {live && round.totalDays ? <sup>/{round.totalDays}</sup> : null}
          </div>
          <p>
            {planned ? "尚未翻开" : round.status === "finished" ? "此轮已归档" : `共读第 ${round.dayN} 日`}
          </p>
        </div>
      </div>
      <div className="scrollcue">scroll</div>
    </section>
  );
}
