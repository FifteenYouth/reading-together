"use client";
import { useState } from "react";
import { useRouter } from "next/navigation";
import { TopBar, type TopBarUser } from "@/components/chrome/TopBar";
import { Toast, useToast } from "@/components/chrome/Toast";
import { ThemeOptionGroup } from "@/components/chrome/ThemeToggle";
import { fmtTime } from "@/components/lib/clientTime";
import { LAMP_COLORS, resolveColorHex, resolveColorId } from "@/lib/colors";

export interface SettingsInitial {
  user: TopBarUser & { motto: string | null };
  connection: {
    status: "active" | "invalid" | "disconnected" | "none";
    wereadName: string | null;
    keyLast4: string | null;
    lastOkAt: string | null;
    lastError: string | null;
  };
  autoImportThoughts: boolean;
  runs: {
    id: number;
    trigger: string;
    status: string;
    startedAt: string;
    requestCount: number;
    errorMessage: string | null;
    userName: string;
  }[];
}

export function SettingsScreen({ initial }: { initial: SettingsInitial }) {
  const router = useRouter();
  const { msg, show } = useToast();

  const [displayName, setDisplayName] = useState(initial.user.displayName);
  const [initialChar, setInitialChar] = useState(initial.user.initial);
  const [motto, setMotto] = useState(initial.user.motto || "");
  const [color, setColor] = useState<string>(resolveColorId(initial.user.accentColor, initial.user.color));
  const [autoThoughts, setAutoThoughts] = useState(initial.autoImportThoughts);
  const [savingProfile, setSavingProfile] = useState(false);

  const [conn, setConn] = useState(initial.connection);
  const [apiKey, setApiKey] = useState("");
  const [connecting, setConnecting] = useState(false);
  const [keyErr, setKeyErr] = useState<string | null>(null);

  async function saveProfile(e: React.FormEvent) {
    e.preventDefault();
    setSavingProfile(true);
    try {
      const res = await fetch("/api/me/profile", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          displayName: displayName.trim(),
          initial: initialChar.trim(),
          motto: motto.trim() || null,
          color,
          autoImportThoughts: autoThoughts,
        }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) { show(data?.error?.message || "保存没成功"); return; }
      show("资料已保存");
      router.refresh();
    } finally {
      setSavingProfile(false);
    }
  }

  async function connectWeread(e: React.FormEvent) {
    e.preventDefault();
    setKeyErr(null);
    if (!apiKey.trim()) { setKeyErr("请粘贴你的 API Key"); return; }
    setConnecting(true);
    try {
      const res = await fetch("/api/me/weread", {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ apiKey: apiKey.trim() }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) { setKeyErr(data?.error?.message || "连接失败"); return; }
      setApiKey("");
      setConn({
        status: "active",
        wereadName: data.wereadName,
        keyLast4: data.keyLast4,
        lastOkAt: new Date().toISOString(),
        lastError: null,
      });
      show(`已连接：${data.wereadName}`);
      router.refresh();
    } finally {
      setConnecting(false);
    }
  }

  async function disconnect() {
    const deleteData = window.confirm("要同时删除已导入的划线和想法吗？\n点「确定」会一并删除，点「取消」只断开连接。");
    const res = await fetch(`/api/me/weread${deleteData ? "?deleteData=1" : ""}`, { method: "DELETE" });
    if (!res.ok) { show("断开没成功"); return; }
    setConn({ status: "disconnected", wereadName: null, keyLast4: null, lastOkAt: null, lastError: null });
    show(deleteData ? "已断开并删除导入数据" : "已断开连接");
    router.refresh();
  }

  async function wipeData() {
    if (!window.confirm("确定删除你的全部微信读书导入数据（进度、划线、想法）吗？网站留言会保留。")) return;
    const res = await fetch("/api/me/weread/data", { method: "DELETE" });
    if (!res.ok) { show("删除没成功"); return; }
    show("已删除你的全部微信读书导入数据");
    router.refresh();
  }

  async function logout() {
    await fetch("/api/auth/logout", { method: "POST" });
    router.push("/login");
    router.refresh();
  }

  return (
    <>
      <TopBar
        user={{
          username: initial.user.username,
          displayName,
          initial: initialChar,
          color: color === "lamp" ? "lamp" : "maple",
          accentColor: resolveColorHex(color),
          avatarUrl: initial.user.avatarUrl,
        }}
        showSync={false}
        onToast={show}
      />
      <Toast msg={msg} />
      <main className="wrap page-shell">
        <div className="page-head">
          <h1>
            <span className="eyebrow">Settings</span>
            设置
          </h1>
          <p>打理你的资料、灯火颜色，以及微信读书的数据连接。</p>
        </div>

        <div className="stack">
          <section className="panel">
            <h2>外观模式</h2>
            <p className="desc">默认跟随设备系统的深浅色设置，也可以手动固定为宣纸浅色或墨夜深色。</p>
            <ThemeOptionGroup />
          </section>

          <section className="panel">
            <h2>个人资料</h2>
            <p className="desc">显示在共读页的两盏灯与时间线上。切换代表色会与对方自动互换，保持两岸分明。</p>
            <form onSubmit={saveProfile}>
              <div className="grid-2">
                <div className="field">
                  <label htmlFor="st-name">显示名</label>
                  <input id="st-name" value={displayName} onChange={(e) => setDisplayName(e.target.value)} maxLength={20} />
                </div>
                <div className="field">
                  <label htmlFor="st-init">头像字</label>
                  <input id="st-init" value={initialChar} onChange={(e) => setInitialChar(e.target.value)} maxLength={2} />
                </div>
              </div>
              <div className="field">
                <label htmlFor="st-motto">一句小注</label>
                <input id="st-motto" value={motto} onChange={(e) => setMotto(e.target.value)} placeholder="比如：红枫那一盏" maxLength={60} />
              </div>
              <div className="field">
                <label>代表色</label>
                <div className="color-pick-grid">
                  {LAMP_COLORS.map((c) => (
                    <button
                      type="button"
                      key={c.id}
                      className="color-opt"
                      aria-pressed={color === c.id}
                      onClick={() => setColor(c.id)}
                    >
                      <i style={{ background: c.hex }} />
                      <span>{c.label}</span>
                    </button>
                  ))}
                </div>
              </div>
              <div className="check-row" style={{ marginBottom: 20 }}>
                <label>
                  <input type="checkbox" checked={autoThoughts} onChange={(e) => setAutoThoughts(e.target.checked)} />
                  <span>默认在共读页展示我在微信读书里的想法（也可单条隐藏）</span>
                </label>
              </div>
              <button type="submit" className="btn btn-paper" disabled={savingProfile}>
                {savingProfile ? "保存中…" : "保存资料"}
              </button>
            </form>
          </section>

          <section className="panel">
            <h2>连接微信读书</h2>
            <p className="desc">
              数据来自你的微信读书账号。在微信读书 App「设置 → 微信读书Skill」或网页版「头像 → 微信读书Skill」获取 API Key（格式 <code>wrk-xxxxxxxx</code>）。
              Key 加密保存，任何人都看不到明文，包括管理员；如果怀疑泄露，在微信读书里「重置 Key」即可立即失效。
            </p>

            {conn.status === "active" && (
              <div className="lamp-notice" style={{ marginTop: 0, marginBottom: 18 }}>
                <span>
                  已连接：<strong style={{ color: "var(--paper)" }}>{conn.wereadName}</strong>
                  {conn.keyLast4 ? ` · 末四位 ${conn.keyLast4}` : ""}
                </span>
                <button type="button" className="btn btn-danger btn-sm" onClick={disconnect}>断开连接</button>
              </div>
            )}
            {conn.status === "invalid" && (
              <p className="form-err">微信读书连接已失效，请重新粘贴新的 API Key。</p>
            )}

            <form onSubmit={connectWeread}>
              <div className="field">
                <label htmlFor="st-key">{conn.status === "active" ? "更换 API Key" : "粘贴 API Key"}</label>
                <input
                  id="st-key"
                  type="password"
                  value={apiKey}
                  onChange={(e) => setApiKey(e.target.value)}
                  placeholder="wrk-..."
                  autoComplete="off"
                />
              </div>
              {keyErr && <p className="form-err">{keyErr}</p>}
              <div style={{ display: "flex", gap: 10, flexWrap: "wrap" }}>
                <button type="submit" className="btn btn-paper" disabled={connecting}>
                  {connecting ? "校验中…" : conn.status === "active" ? "更新连接" : "校验并连接"}
                </button>
                <button type="button" className="btn btn-danger" onClick={wipeData}>
                  删除我的全部微信读书数据
                </button>
              </div>
            </form>
          </section>

          <section className="panel">
            <h2>同步记录</h2>
            <p className="desc">最近 20 次同步结果，方便排查问题。</p>
            {initial.runs.length === 0 ? (
              <p className="quiet">还没有同步记录</p>
            ) : (
              <div className="run-list">
                {initial.runs.map((r) => (
                  <div className="run-row" key={r.id}>
                    <span>{fmtTime(r.startedAt)}</span>
                    <span>{r.userName}</span>
                    <span className={`run-status ${r.status}`}>
                      {r.status === "ok" ? "成功" : r.status === "partial" ? "部分" : r.status === "running" ? "进行中" : "失败"}
                    </span>
                    <span style={{ color: "var(--paper-3)" }}>
                      {r.trigger} · {r.requestCount} 次请求{r.errorMessage ? ` · ${r.errorMessage}` : ""}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </section>

          <section className="panel" style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 12 }}>
            <div>
              <h2 style={{ marginBottom: 2 }}>退出登录</h2>
              <p className="desc" style={{ marginBottom: 0 }}>退出当前浏览器里的登录状态。</p>
            </div>
            <button type="button" className="btn btn-ghost" onClick={logout}>退出登录</button>
          </section>
        </div>
      </main>
    </>
  );
}
