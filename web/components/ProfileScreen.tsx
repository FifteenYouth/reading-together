"use client";
import { useRef, useState } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { TopBar, type TopBarUser } from "@/components/chrome/TopBar";
import { Toast, useToast } from "@/components/chrome/Toast";
import { VTLink } from "@/components/chrome/VTLink";
import { fmtDuration, fmtTime } from "@/components/lib/clientTime";
import { resolveColorHex } from "@/lib/colors";
import type { ProfileView } from "@/lib/db/queries/profile";

function buildHeatCells(heatStart: string, heat: { day: string; sec: number }[]) {
  const map = new Map(heat.map((x) => [x.day, x.sec]));
  const [y, m, d] = heatStart.split("-").map(Number);
  const startDt = new Date(Date.UTC(y, m - 1, d));
  const cells: { day: string; sec: number; level: number }[] = [];
  for (let i = 0; i < 26 * 7; i++) {
    const dt = new Date(startDt.getTime() + i * 86400e3);
    const day = dt.toISOString().slice(0, 10);
    const sec = map.get(day) ?? 0;
    const min = sec / 60;
    const level = min <= 0 ? 0 : min < 15 ? 1 : min < 40 ? 2 : min < 75 ? 3 : 4;
    cells.push({ day, sec, level });
  }
  return cells;
}

export function ProfileScreen({
  viewer,
  profile,
}: {
  viewer: TopBarUser;
  profile: ProfileView;
}) {
  const router = useRouter();
  const { msg, show } = useToast();
  const { user, totals, rounds, heat, heatStart, notes, friends, connection, isMe } = profile;
  const [avatarUrl, setAvatarUrl] = useState<string | null>(user.avatarUrl);
  const [uploading, setUploading] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);
  const cells = buildHeatCells(heatStart, heat);
  const colorVar = resolveColorHex(user.color, user.accentColor);

  async function onPickAvatar(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > 4 * 1024 * 1024) { show("图片大小不能超过 4 MB"); return; }
    setUploading(true);
    try {
      const fd = new FormData();
      fd.append("file", file);
      const res = await fetch("/api/me/avatar", { method: "POST", body: fd });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) { show(data?.error?.message || "上传没成功"); return; }
      setAvatarUrl(data.avatarUrl);
      show("头像已更新");
      router.refresh();
    } finally {
      setUploading(false);
      if (fileRef.current) fileRef.current.value = "";
    }
  }

  async function logout() {
    await fetch("/api/auth/logout", { method: "POST" });
    router.push("/login");
    router.refresh();
  }

  return (
    <>
      <TopBar user={viewer} showSync={false} onToast={show} />
      <Toast msg={msg} />
      <main style={{ "--c": colorVar } as React.CSSProperties}>
        <section className="profile-hero">
          <div className="wrap profile-head">
            <div className="profile-avatar">
              {avatarUrl ? <img src={avatarUrl} alt={user.name} /> : user.initial}
              {isMe && (
                <>
                  <input
                    ref={fileRef}
                    type="file"
                    accept="image/jpeg,image/png,image/webp,image/gif"
                    onChange={onPickAvatar}
                    hidden
                    id="avatar-upload-input"
                  />
                  <label htmlFor="avatar-upload-input" className="avatar-upload-btn">
                    {uploading ? "上传中…" : "换头像"}
                  </label>
                </>
              )}
            </div>
            <div className="profile-id">
              <h1>
                <span>{user.name}</span>
                <span className="eyebrow">@{user.username}</span>
              </h1>
              <p className="profile-motto">
                {user.motto || (user.color === "maple" ? "红枫那一盏" : "河对岸那一盏")}
              </p>
              <div className="profile-meta">
                <span className={`conn-pill${connection.status === "active" ? " ok" : connection.status === "invalid" ? " err" : ""}`}>
                  <i />
                  {connection.status === "active"
                    ? `微信读书已连接${connection.wereadName ? ` · ${connection.wereadName}` : ""}`
                    : connection.status === "invalid"
                      ? "微信读书连接已失效"
                      : "尚未连接微信读书"}
                </span>
                <span>累计点亮 {totals.readDays} 天</span>
                <span>最长连续 {totals.longestStreak} 天</span>
              </div>
            </div>
            <div className="profile-actions">
              {isMe && (
                <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
                  <button type="button" className="btn btn-ghost btn-sm" onClick={() => fileRef.current?.click()} disabled={uploading}>
                    {uploading ? "上传中…" : "上传头像"}
                  </button>
                  <Link className="btn btn-paper btn-sm" href="/settings">编辑与设置</Link>
                  <button type="button" className="btn btn-ghost btn-sm" onClick={logout}>退出</button>
                </div>
              )}
            </div>
          </div>
        </section>

        <section className="wrap" style={{ paddingTop: 48 }}>
          <div className="stats reveal">
            <div><span className="num">{totals.rounds}</span><small>共读轮次</small></div>
            <div><span className="num">{totals.finished}</span><small>完整读完</small></div>
            <div><span className="num">{totals.hours}</span><small>合计小时</small></div>
            <div><span className="num">{totals.highlights + totals.thoughts + totals.comments}</span><small>划线与边注</small></div>
          </div>
        </section>

        <section className="wrap">
          <div className="sec-head" style={{ paddingTop: 28, marginBottom: 20 }}>
            <h3>
              <span className="eyebrow">I. Reading friends</span>
              书友
            </h3>
            <p>所有成员默认互为书友，点开任意一位查看 TA 的灯火与笔记。</p>
          </div>
          {friends.length === 0 ? (
            <p className="quiet" style={{ padding: "8px 0 12px" }}>— 还没有其他书友加入 —</p>
          ) : (
            <div className="friends-grid">
              {friends.map((f) => {
                const fc = resolveColorHex(f.color, f.accentColor);
                return (
                  <VTLink
                    key={f.username}
                    href={`/u/${f.username}`}
                    className="friend-card"
                    style={{ "--c": fc } as React.CSSProperties}
                  >
                    <span className="avatar">
                      {f.avatarUrl ? <img src={f.avatarUrl} alt={f.name} /> : f.initial}
                    </span>
                    <div className="fc-info">
                      <b>{f.name}</b>
                      <small>{f.motto || `@${f.username}`}</small>
                    </div>
                  </VTLink>
                );
              })}
            </div>
          )}
        </section>

        <section className="wrap">
          <div className="sec-head" style={{ paddingTop: 28, marginBottom: 24 }}>
            <h3>
              <span className="eyebrow">I. Lamp calendar</span>
              灯火日历
            </h3>
            <p>最近半年的阅读灯火。颜色越亮，那天读得越久。</p>
          </div>
          <div className="heat-wrap">
            <div className="heat-grid" role="img" aria-label={`最近 26 周阅读日历，共 ${totals.readDays} 天有阅读记录`}>
              {cells.map((c) => (
                <div
                  key={c.day}
                  className={`heat-cell${c.level > 0 ? ` l${c.level}` : ""}`}
                  title={`${c.day} · ${c.sec > 0 ? fmtDuration(c.sec) : "未读"}`}
                />
              ))}
            </div>
            <div className="heat-legend">
              <span>{heatStart} 起 · 共 {totals.readDays} 个有灯火的夜晚</span>
              <div className="heat-scale">
                <span>少</span>
                <div className="heat-cell" />
                <div className="heat-cell l1" />
                <div className="heat-cell l2" />
                <div className="heat-cell l3" />
                <div className="heat-cell l4" />
                <span>多</span>
              </div>
            </div>
          </div>
        </section>

        <section className="wrap">
          <div className="sec-head" style={{ paddingTop: 84, marginBottom: 28 }}>
            <h3>
              <span className="eyebrow">II. Books read</span>
              共读足迹
            </h3>
            <p>每一轮走过的河，都留在这里。点任意一本回到那页。</p>
          </div>
          {rounds.length === 0 ? (
            <div className="panel" style={{ textAlign: "center", color: "var(--paper-3)" }}>
              还没有参与过任何一轮共读。<VTLink href="/rounds/new" style={{ color: "var(--lamp)", marginLeft: 8 }}>开启新一轮 →</VTLink>
            </div>
          ) : (
            <div className="profile-rounds">
              {rounds.map((r) => (
                <VTLink key={r.book.seq} href={`/rounds/${r.book.seq}`} className="p-round">
                  <div className="p-round-spine" style={{ background: r.book.bg }} />
                  <div className="p-round-body">
                    <div className="top">
                      <h4>{r.book.title}</h4>
                      <span className="eyebrow">{r.book.roman}</span>
                    </div>
                    <div className="au">{r.author || "—"}</div>
                    <div className="p-bar"><i style={{ width: `${r.progress}%` }} /></div>
                    <div className="foot">
                      <span>{r.progress}% · {fmtDuration(r.readSeconds)}</span>
                      <span>{r.status === "active" ? "进行中" : r.status === "planned" ? "待开始" : `${r.notes} 条笔记`}</span>
                    </div>
                  </div>
                </VTLink>
              ))}
            </div>
          )}
        </section>

        <section className="wrap">
          <div className="sec-head" style={{ paddingTop: 84, marginBottom: 28 }}>
            <h3>
              <span className="eyebrow">III. Recent marginalia</span>
              近来的边注
            </h3>
            <p>最近落下的划线、想法与留言。</p>
          </div>
          {notes.length === 0 ? (
            <p className="quiet" style={{ padding: "24px 0" }}>— 还没有留下边注 —</p>
          ) : (
            <div className="p-notes">
              {notes.map((n, i) => (
                <VTLink
                  key={`${n.kind}-${n.at}-${i}`}
                  href={`/rounds/${n.roundSeq}`}
                  className={`note${n.kind === "highlight" ? " hl" : ""}`}
                  style={{ textDecoration: "none" }}
                >
                  {n.quote && <div className="quote">“{n.quote}”</div>}
                  <p>{n.text}</p>
                  <div className="meta">
                    <span className="tag">《{n.roundTitle}》</span>
                    <span>{n.tag}</span>
                    <span>{fmtTime(n.at)}</span>
                  </div>
                </VTLink>
              ))}
            </div>
          )}
        </section>

        <footer className="wrap">
          <p>同一页纸，两处灯火。</p>
          <small>READING TOGETHER · {user.name} · PROFILE</small>
        </footer>
      </main>
    </>
  );
}
