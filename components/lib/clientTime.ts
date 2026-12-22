"use client";

export function fmtTime(iso: string | null | undefined): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "—";
  const sec = (Date.now() - d.getTime()) / 1000;
  if (sec >= 0 && sec < 90) return "刚刚";
  if (sec >= 0 && sec < 3600) return `${Math.floor(sec / 60)} 分钟前`;
  const parts = new Intl.DateTimeFormat("zh-CN", {
    timeZone: "Asia/Shanghai", month: "numeric", day: "numeric", hour: "2-digit", minute: "2-digit", hour12: false,
  }).formatToParts(d);
  const p = Object.fromEntries(parts.map((x) => [x.type, x.value]));
  const today = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Shanghai" }).format(new Date());
  const yest = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Shanghai" }).format(new Date(Date.now() - 86400e3));
  const day = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Shanghai" }).format(d);
  const hh = Number(p.hour);
  const clock = `${p.hour}:${p.minute}`;
  if (day === today) return `${hh < 11 ? "今晨" : hh < 13 ? "中午" : hh < 18 ? "下午" : "今夜"} ${clock}`;
  if (day === yest) return `${hh >= 18 || hh < 5 ? "昨夜" : "昨天"} ${clock}`;
  return `${p.month}月${p.day}日 ${clock}`;
}

export function fmtClock(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return "";
  return new Intl.DateTimeFormat("zh-CN", {
    timeZone: "Asia/Shanghai", hour: "2-digit", minute: "2-digit", hour12: false,
  }).format(d);
}

export function fmtDuration(sec: number | null | undefined): string {
  const s = Math.max(0, Math.round(sec || 0));
  const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60);
  if (h === 0) return `${m} 分钟`;
  return `${h} 小时 ${String(m).padStart(2, "0")} 分`;
}
