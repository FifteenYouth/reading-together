"use client";
import { useEffect, useRef } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { VTLink } from "@/components/chrome/VTLink";
import { fmtDuration, fmtTime } from "@/components/lib/clientTime";
import type { ReaderView, RoundView } from "@/lib/views";

function ProgressRing({ p }: { p: number }) {
  const ringRef = useRef<HTMLDivElement>(null);
  const numRef = useRef<HTMLSpanElement>(null);

  useEffect(() => {
    const reduced = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
    if (reduced) {
      ringRef.current?.style.setProperty("--p", String(p));
      if (numRef.current) numRef.current.textContent = String(p);
      return;
    }
    const timer = setTimeout(() => {
      ringRef.current?.style.setProperty("--p", String(p));
      const t0 = performance.now(), D = 2200;
      let raf = 0;
      const step = (n: number) => {
        const k = Math.min(1, (n - t0) / D);
        const e = 1 - Math.pow(1 - k, 4);
        if (numRef.current) numRef.current.textContent = String(Math.round(p * e));
        if (k < 1) raf = requestAnimationFrame(step);
      };
      raf = requestAnimationFrame(step);
      return () => cancelAnimationFrame(raf);
    }, 200);
    return () => clearTimeout(timer);
  }, [p]);

  return (
    <div className="ring-wrap">
      <div className="ring" ref={ringRef} />
      <div className="v">
        <span className="num" ref={numRef}>0</span>
        <sup>%</sup>
      </div>
    </div>
  );
}

function PageRiver({ round }: { round: RoundView }) {
  const pathRef = useRef<SVGPathElement>(null);
  const faRef = useRef<SVGPathElement>(null);
  const fbRef = useRef<SVGPathElement>(null);
  const daRef = useRef<SVGGElement>(null);
  const dbRef = useRef<SVGGElement>(null);
  const a = round.readers.find((r) => r.key === "a");
  const b = round.readers.find((r) => r.key === "b");
  const pa = a?.progress ?? 0;
  const pb = b?.progress ?? 0;

  useEffect(() => {
    const p = pathRef.current;
    if (!p) return;
    const L = p.getTotalLength();
    const reduced = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
    const items: [SVGPathElement | null, SVGGElement | null, number, number][] = [
      [faRef.current, daRef.current, pa, 0],
      [fbRef.current, dbRef.current, pb, 6],
    ];
    let rafs: number[] = [];
    const timer = setTimeout(() => {
      items.forEach(([fl, dt, pc, oy]) => {
        if (!fl || !dt) return;
        fl.style.strokeDasharray = String(L);
        if (reduced) {
          fl.style.strokeDashoffset = String(L * (1 - pc / 100));
          const pt = p.getPointAtLength((L * pc) / 100);
          dt.setAttribute("transform", `translate(${pt.x},${pt.y + oy})`);
          return;
        }
        fl.style.strokeDashoffset = String(L);
        fl.getBoundingClientRect();
        fl.style.strokeDashoffset = String(L * (1 - pc / 100));
        const t0 = performance.now(), D = 2400;
        const step = (n: number) => {
          const k = Math.min(1, (n - t0) / D);
          const e = 1 - Math.pow(1 - k, 4);
          const pt = p.getPointAtLength((L * pc * e) / 100);
          dt.setAttribute("transform", `translate(${pt.x},${pt.y + oy})`);
          if (k < 1) rafs.push(requestAnimationFrame(step));
        };
        rafs.push(requestAnimationFrame(step));
      });
    }, 220);
    return () => {
      clearTimeout(timer);
      rafs.forEach(cancelAnimationFrame);
    };
  }, [pa, pb, round.seq]);

  const lead =
    pa === pb
      ? pa === 0 ? "两盏灯都还没启程，等第一页翻开" : "两盏灯并肩走到了同一页"
      : `${(pb > pa ? b?.name : a?.name) || "对方"} 先行 `;
  const diff = Math.abs(pb - pa);

  const dStr = "M10,90 C120,40 220,130 340,86 S560,40 660,88 S860,130 990,70";

  return (
    <div className="river reveal">
      <div className="river-top">
        <b>
          {lead}
          {pa !== pb && (
            <>
              <em>{diff}%</em>，在前面的城里等你
            </>
          )}
        </b>
        <span className="eyebrow">the river of pages</span>
      </div>
      <svg
        viewBox="0 0 1000 150"
        aria-label={`两人进度示意：${a?.name ?? "读者A"} ${pa}%，${b?.name ?? "读者B"} ${pb}%`}
      >
        <path ref={pathRef} className="base" d={dStr} />
        <path ref={faRef} className="flow" stroke="var(--maple)" d={dStr} />
        <path ref={fbRef} className="flow" stroke="var(--lamp)" transform="translate(0,6)" d={dStr} />
        <RiverTicks pathD={dStr} ticks={round.ticks} />
        <g ref={daRef}>
          <circle r="16" fill="var(--maple)" opacity=".18" className="glow" />
          <circle r="5" fill="var(--maple)" />
          <text className="nm" y="-22" textAnchor="middle" fill="var(--maple)">{a?.name ?? "A"}</text>
        </g>
        <g ref={dbRef}>
          <circle r="16" fill="var(--lamp)" opacity=".18" className="glow" />
          <circle r="5" fill="var(--lamp)" />
          <text className="nm" y="34" textAnchor="middle" fill="var(--lamp)">{b?.name ?? "B"}</text>
        </g>
      </svg>
    </div>
  );
}

function RiverTicks({ pathD, ticks }: { pathD: string; ticks: { label: string; pos: number }[] }) {
  const gRef = useRef<SVGGElement>(null);
  useEffect(() => {
    const g = gRef.current;
    if (!g) return;
    const svg = g.ownerSVGElement;
    if (!svg) return;
    const p = svg.querySelector("path.base") as SVGPathElement | null;
    if (!p) return;
    const L = p.getTotalLength();
    g.innerHTML =
      ticks
        .map((t) => {
          const pt = p.getPointAtLength(L * Math.max(0, Math.min(1, t.pos)));
          return `<line class="tick" x1="${pt.x}" y1="${pt.y - 8}" x2="${pt.x}" y2="${pt.y + 14}"/><text class="tlabel" x="${pt.x + 4}" y="${pt.y + 30}">${t.label}</text>`;
        })
        .join("") + `<text class="tlabel" x="985" y="56" text-anchor="end">fin.</text>`;
  }, [pathD, ticks]);
  return <g ref={gRef} />;
}

function LampCard({ r }: { r: ReaderView }) {
  const dim = r.connection === "none" && !r.hasSnapshot;
  return (
    <div className={`reader ${r.key}${dim ? " dim" : ""} reveal`}>
      <div className="who">
        <VTLink className="who-main" href={`/u/${r.username}`}>
          <span className="avatar">
            {r.avatarUrl ? <img src={r.avatarUrl} alt={r.name} /> : r.initial}
          </span>
          <div>
            <b>{r.name}</b>
            <small>{r.motto || (r.key === "a" ? "红枫那一盏" : "河对岸那一盏")}</small>
          </div>
        </VTLink>
        <VTLink className="who-link" href={`/u/${r.username}`}>主页 →</VTLink>
      </div>
      <div className="pct">
        <ProgressRing p={r.progress} />
        <div className="facts">
          <div>
            <span>阅读时长</span>
            <span>{fmtDuration(r.readSeconds)}</span>
          </div>
          <div>
            <span>划线 / 想法</span>
            <span className="num">{r.notesCount}</span>
          </div>
          <div>
            <span>最近一次翻页</span>
            <span>{fmtTime(r.lastRead)}</span>
          </div>
        </div>
      </div>
      <div className="chapter-now">
        此刻停在
        <b>
          {r.finished
            ? "全书读完"
            : r.chapterNow || (r.progress === 0 ? "还没翻开" : `已读 ${r.progress}%`)}
        </b>
      </div>
      {r.connection === "none" && (
        <div className="lamp-notice">
          <span>还没连接微信读书</span>
          {r.isMe ? (
            <Link className="btn btn-ghost btn-sm" href="/settings">去连接</Link>
          ) : (
            <span className="eyebrow">等 TA 点亮</span>
          )}
        </div>
      )}
      {r.connection === "invalid" && (
        <div className="lamp-notice">
          <span>微信读书连接已失效</span>
          {r.isMe && <Link className="btn btn-danger btn-sm" href="/settings">重新连接</Link>}
        </div>
      )}
    </div>
  );
}

export function TwoLamps({ round, onToast }: { round: RoundView; onToast: (m: string) => void }) {
  const router = useRouter();
  async function finishRound() {
    const res = await fetch(`/api/rounds/${round.seq}`, {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ action: "finish" }),
    });
    if (!res.ok) { onToast("操作没成功"); return; }
    onToast("这一轮已放回旧书架");
    router.refresh();
  }
  return (
    <section className="wrap" id="progress">
      <div className="sec-head reveal">
        <h3>
          <span className="eyebrow">I. Two lamps</span>
          两盏灯
        </h3>
        <p>进度、时长与划线由微信读书自动同步，每日 04:00、12:00、18:00 与 22:30 各抓取一次。</p>
      </div>
      <div className="lamps">
        {round.readers.map((r) => (
          <LampCard key={r.userId} r={r} />
        ))}
      </div>
      {round.suggestFinish && (
        <div className="finish-prompt reveal">
          <span>两盏灯都到了终点，要把这一轮放回书架吗？</span>
          <button type="button" className="btn btn-paper btn-sm" onClick={finishRound}>完结并归档</button>
        </div>
      )}
      <PageRiver round={round} />
    </section>
  );
}
