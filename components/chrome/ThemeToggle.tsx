"use client";
import { useEffect, useRef, useState } from "react";

export type ThemeMode = "system" | "light" | "dark";
export type ResolvedTheme = "light" | "dark";

export function resolveTheme(mode: ThemeMode): ResolvedTheme {
  if (mode === "light" || mode === "dark") return mode;
  if (typeof window !== "undefined" && window.matchMedia?.("(prefers-color-scheme: light)").matches) {
    return "light";
  }
  return "dark";
}

export function applyThemeMode(mode: ThemeMode): ResolvedTheme {
  const resolved = resolveTheme(mode);
  if (typeof document !== "undefined") {
    document.documentElement.dataset.theme = resolved;
    document.documentElement.dataset.themeMode = mode;
    document.documentElement.style.colorScheme = resolved;
  }
  return resolved;
}

export function readStoredThemeMode(): ThemeMode {
  try {
    const raw = localStorage.getItem("rt_theme");
    if (raw === "light" || raw === "dark" || raw === "system") return raw;
  } catch {}
  return "system";
}

export function saveThemeMode(mode: ThemeMode): ResolvedTheme {
  try { localStorage.setItem("rt_theme", mode); } catch {}
  const resolved = applyThemeMode(mode);
  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent("rt-theme-change", { detail: mode }));
  }
  return resolved;
}

export function useThemeMode() {
  const [mode, setMode] = useState<ThemeMode>("system");
  const [resolved, setResolved] = useState<ResolvedTheme>("dark");
  const [mounted, setMounted] = useState(false);

  useEffect(() => {
    setMounted(true);
    const initial = readStoredThemeMode();
    setMode(initial);
    setResolved(applyThemeMode(initial));

    const mq = window.matchMedia?.("(prefers-color-scheme: light)");
    const onSystemChange = () => {
      const cur = readStoredThemeMode();
      if (cur === "system") setResolved(applyThemeMode("system"));
    };
    const onCustom = (e: Event) => {
      const next = (e as CustomEvent<ThemeMode>).detail;
      if (next === "system" || next === "light" || next === "dark") {
        setMode(next);
        setResolved(resolveTheme(next));
      }
    };
    mq?.addEventListener?.("change", onSystemChange);
    window.addEventListener("rt-theme-change", onCustom);
    return () => {
      mq?.removeEventListener?.("change", onSystemChange);
      window.removeEventListener("rt-theme-change", onCustom);
    };
  }, []);

  const setThemeMode = (next: ThemeMode) => {
    setMode(next);
    setResolved(saveThemeMode(next));
  };

  return { mode, resolved, mounted, setThemeMode };
}

export const THEME_OPTIONS: { id: ThemeMode; label: string }[] = [
  { id: "system", label: "跟随设备" },
  { id: "light", label: "浅色宣纸" },
  { id: "dark", label: "深色墨夜" },
];

function ThemeIcon({ mode }: { mode: ThemeMode }) {
  if (mode === "system") {
    return (
      <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <rect x="2" y="3" width="20" height="14" rx="2" />
        <path d="M8 21h8M12 17v4" />
      </svg>
    );
  }
  if (mode === "light") {
    return (
      <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <circle cx="12" cy="12" r="4" />
        <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41" />
      </svg>
    );
  }
  return (
    <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z" />
    </svg>
  );
}

export function ThemeToggle({ className = "" }: { className?: string }) {
  const { mode, mounted, setThemeMode } = useThemeMode();
  const [open, setOpen] = useState(false);
  const wrapRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const onDown = (e: MouseEvent) => {
      if (wrapRef.current && !wrapRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setOpen(false);
    };
    document.addEventListener("mousedown", onDown);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDown);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  const curLabel = THEME_OPTIONS.find((o) => o.id === mode)?.label ?? "跟随设备";

  return (
    <div className={`theme-picker ${className}`} ref={wrapRef}>
      <button
        type="button"
        className="theme-toggle"
        onClick={() => setOpen((v) => !v)}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={`外观模式：${curLabel}`}
        title={`外观：${curLabel}`}
      >
        <ThemeIcon mode={mounted ? mode : "system"} />
      </button>
      {open && (
        <div className="theme-menu" role="menu" aria-label="选择外观模式">
          {THEME_OPTIONS.map((opt) => (
            <button
              key={opt.id}
              type="button"
              role="menuitemradio"
              aria-checked={mode === opt.id}
              className={mode === opt.id ? "active" : ""}
              onClick={() => {
                setThemeMode(opt.id);
                setOpen(false);
              }}
            >
              <span className="tm-left">
                <ThemeIcon mode={opt.id} />
                <span>{opt.label}</span>
              </span>
              {mode === opt.id && <span className="tm-check" aria-hidden="true">✓</span>}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

export function ThemeOptionGroup() {
  const { mode, resolved, setThemeMode } = useThemeMode();
  return (
    <div>
      <div className="theme-opt-group" role="group" aria-label="外观模式">
        {THEME_OPTIONS.map((opt) => (
          <button
            key={opt.id}
            type="button"
            aria-pressed={mode === opt.id}
            onClick={() => setThemeMode(opt.id)}
          >
            <ThemeIcon mode={opt.id} />
            <span>{opt.label}</span>
          </button>
        ))}
      </div>
      <p className="hint" style={{ marginTop: 8 }}>
        {mode === "system"
          ? `当前随设备显示为${resolved === "light" ? "浅色宣纸" : "深色墨夜"}模式。`
          : `已固定为${mode === "light" ? "浅色宣纸" : "深色墨夜"}模式。`}
      </p>
    </div>
  );
}
