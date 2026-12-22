"use client";
import { useEffect, useRef } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { VTLink } from "@/components/chrome/VTLink";
import { fmtDuration, fmtTime } from "@/components/lib/clientTime";
import { resolveColorHex } from "@/lib/colors";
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
  const flowRefs = useRef<(SVGPathElement | null)[]>([]);
  const dotRefs = useRef<(SVGGElement | null)[]>([]);
  const readers = round.readers;

  useEffect(() => {
    const p = pathRef.current;
    if (!p || !readers.length) return;
    const L = p.getTotalLength();
    const reduced = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
    const rafs: number[] = [];
    const timer = setTimeout(() => {
      readers.forEach((rd, idx) => {
        const fl = flowRefs.current[idx];
        const dt = dotRefs.current[idx];
        const pc = rd.progress;
        const oy = (idx - (readers.length - 1) / 2) * 6;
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
  }, [readers, round.seq]);

  const sorted = [...readers].sort((x, y) => y.progress - x.progress);
  const top = sorted[0];
  const second = sorted[1];
  const allSame = readers.length > 1 && readers.every((r) => r.progress === top.progress);
  const lead =
    readers.length === 0 ? "等待第一位读者启程"
    : readers.length === 1 ? `${top.name} 已走到 `
    : allSame ? (top.progress === 0 ? "大家都还没启程，等第一页翻开" : "大家并肩走到了同一页")
    : `${top.name} 先行 `;
  const diff = second ? top.progress - second.progress : top?.progress ?? 0;

  const dStr = "M10,90 C120,40 220,130 340,86 S560,40 660,88 S860,130 990,70";

  return (
    <div className="river reveal">
      <div className="river-top">
        <b>
          {lead}
          {readers.length === 1 && <em>{diff}%</em>}
          {readers.length > 1 && !allSame && (
            <>
              <em>{diff}%</em>，在前面的章节里等你
            </>
          )}
        </b>
        <span className="eyebrow">the river of pages</span>
      </div>
      <svg
        viewBox="0 0 1000 150"
        aria-label={`进度示意：${readers.map((r) => `${r.name} ${r.progress}%`).join("，")}`}
      >
        <path ref={pathRef} className="base" d={dStr} />
        {readers.map((rd, idx) => {
          const stroke = resolveColorHex(rd.color, rd.accentColor);
          const oy = (idx - (readers.length - 1) / 2) * 6;
          return (
            <path
              key={`flow-${rd.userId}`}
              ref={(el) => { flowRefs.current[idx] = el; }}
              className="flow"
              stroke={stroke}
              transform={`translate(0,${oy})`}
              d={dStr}
            />
          );
        })}
        <RiverTicks pathD={dStr} ticks={round.ticks} />
        {readers.map((rd, idx) => {
          const color = resolveColorHex(rd.color, rd.accentColor);
          const labelY = idx % 2 === 0 ? -22 : 34;
          return (
            <g key={`dot-${rd.userId}`} ref={(el) => { dotRefs.current[idx] = el; }}>
              <circle r="16" fill={color} opacity=".18" className="glow" />
              <circle r="5" fill={color} />
              <text className="nm" y={labelY} textAnchor="middle" fill={color}>{rd.name}</text>
            </g>
          );
        })}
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
  const cHex = resolveColorHex(r.color, r.accentColor);
  return (
    <div className={`reader ${r.key}${dim ? " dim" : ""} reveal`} style={dim ? undefined : ({ "--c": cHex } as React.CSSProperties)}>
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
          <span className="eyebrow">I. Reading lamps</span>
          {round.readers.length === 2 ? "两盏灯" : "共读灯火"}
        </h3>
        <p>进度、时长与划线由微信读书自动同步，每日 04:00、12:00、18:00 与 22:30 各抓取一次。</p>
      </div>
      <div className={`lamps${round.readers.length === 1 ? " single" : ""}`}>
        {round.readers.map((r) => (
          <LampCard key={r.userId} r={r} />
        ))}
      </div>
      {round.suggestFinish && (
        <div className="finish-prompt reveal">
          <span>大家都到了终点，要把这一轮放回书架吗？</span>
          <button type="button" className="btn btn-paper btn-sm" onClick={finishRound}>完结并归档</button>
        </div>
      )}
      <PageRiver round={round} />
    </section>
  );
}
