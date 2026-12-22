"use client";
import { useEffect, useState } from "react";
import { usePathname, useRouter } from "next/navigation";
import Link from "next/link";
import { VTLink } from "./VTLink";
import { LogoMark } from "./Logo";
import { ThemeToggle } from "./ThemeToggle";
import { fmtTime } from "@/components/lib/clientTime";
import { resolveColorHex } from "@/lib/colors";
import type { SyncStatus } from "@/lib/sync/SyncService";

export interface TopBarUser {
  username: string;
  displayName: string;
  initial: string;
  color: "maple" | "lamp";
  accentColor?: string | null;
  avatarUrl?: string | null;
}

export function TopBar({
  user,
  initialSync,
  roundSeq,
  showSync = true,
  onToast,
}: {
  user: TopBarUser;
  initialSync?: SyncStatus | null;
  roundSeq?: number | null;
  showSync?: boolean;
  onToast?: (m: string) => void;
}) {
  const pathname = usePathname();
  const router = useRouter();
  const [solid, setSolid] = useState(false);
  const [sync, setSync] = useState<SyncStatus | null>(initialSync ?? null);

  useEffect(() => {
    const onScroll = () => setSolid(window.scrollY > 40);
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  // 同步中每 2 秒轮询一次
  useEffect(() => {
    if (!showSync || sync?.state !== "running") return;
    const id = setInterval(async () => {
      try {
        const res = await fetch(`/api/sync/status${roundSeq ? `?seq=${roundSeq}` : ""}`, { cache: "no-store" });
        if (!res.ok) return;
        const data: SyncStatus = await res.json();
        setSync(data);
        if (data.state !== "running") router.refresh();
      } catch {}
    }, 2000);
    return () => clearInterval(id);
  }, [showSync, sync?.state, roundSeq, router]);

  async function triggerSync() {
    if (sync?.state === "running") return;
    setSync((s) => ({
      state: "running",
      lastOkAt: s?.lastOkAt ?? null,
      message: "正在从微信读书取回进度…",
      errorKind: null,
      selfInvalid: s?.selfInvalid ?? false,
      cooldownLeft: s?.cooldownLeft ?? 0,
    }));
    try {
      const res = await fetch("/api/sync", { method: "POST" });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        onToast?.(data?.error?.message || "暂时没法同步");
        const st = await fetch(`/api/sync/status${roundSeq ? `?seq=${roundSeq}` : ""}`).then((r) => r.json()).catch(() => null);
        if (st) setSync(st);
      }
    } catch {
      onToast?.("网络不太顺畅，稍后再试");
    }
  }

  const syncClass = sync?.state === "running" ? "sync spin" : sync?.state === "error" ? "sync err" : sync?.state === "never" ? "sync never" : "sync";
  const syncText =
    sync?.state === "running" ? "正在从微信读书取回进度…"
    : sync?.state === "error" ? (sync.message || "微信读书暂时没有回应")
    : sync?.lastOkAt ? `微信读书 · ${fmtTime(sync.lastOkAt)} 已同步`
    : "尚未同步";

  const onProfile = pathname.startsWith(`/u/${user.username}`);
  const onSettings = pathname.startsWith("/settings");

  return (
    <header className={`bar${solid ? " solid" : ""}`}>
      <VTLink className="brand" href="/" aria-label="共读首页">
        <LogoMark size={34} />
        <b>Reading Together</b>
      </VTLink>
      <div className="bar-r">
        {showSync && sync && (
          <div className={syncClass} role="status" aria-live="polite">
            <i />
            <span className="lbl">{syncText}</span>
            {sync.selfInvalid ? (
              <Link className="act" href="/settings">重新连接</Link>
            ) : (
              <button type="button" onClick={triggerSync} disabled={sync.state === "running"}>
                {sync.state === "error" ? "重试" : sync.state === "running" ? "同步中" : "同步"}
              </button>
            )}
          </div>
        )}
        <nav className="bar-nav" aria-label="导航">
          <VTLink className={`bar-link${onProfile ? " active" : ""}`} href={`/u/${user.username}`} aria-label="我的主页">
            <span
              className={`bar-avatar${user.color === "lamp" ? " lamp" : ""}`}
              style={{ background: resolveColorHex(user.color, user.accentColor), boxShadow: `0 0 0 2px color-mix(in srgb, ${resolveColorHex(user.color, user.accentColor)} 28%, transparent)` }}
            >
              {user.avatarUrl ? <img src={user.avatarUrl} alt={user.displayName} /> : user.initial}
            </span>
            <span className="txt">{user.displayName}</span>
          </VTLink>
          <VTLink className={`bar-link${onSettings ? " active" : ""}`} href="/settings" aria-label="设置">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <circle cx="12" cy="12" r="3" />
              <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.85 1 1.51 1H21a2 2 0 1 1 0 4h-.09c-.66 0-1.25.4-1.51 1z" />
            </svg>
            <span className="txt">设置</span>
          </VTLink>
          <ThemeToggle />
        </nav>
      </div>
    </header>
  );
}
