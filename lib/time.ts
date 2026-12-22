/**
 * 所有时区换算集中在这里。
 * - 「某一天」统一使用 APP_TIMEZONE（默认 Asia/Shanghai）的 YYYY-MM-DD 字符串。
 * - 时间点统一使用 UTC ISO 字符串或 Unix 秒。
 */
export const TZ = process.env.APP_TIMEZONE || "Asia/Shanghai";

const dayFmt = new Intl.DateTimeFormat("en-CA", { timeZone: TZ, year: "numeric", month: "2-digit", day: "2-digit" });
const partsFmt = new Intl.DateTimeFormat("en-US", {
  timeZone: TZ, year: "numeric", month: "2-digit", day: "2-digit", hour: "2-digit", minute: "2-digit", hourCycle: "h23", weekday: "short",
});

/** Date | ISO | unix 秒 → 本地日 YYYY-MM-DD */
export function toDay(t: Date | string | number): string {
  return dayFmt.format(toDate(t));
}

export function toDate(t: Date | string | number): Date {
  if (t instanceof Date) return t;
  if (typeof t === "number") return new Date(t < 1e12 ? t * 1000 : t);
  return new Date(t);
}

export function today(): string {
  return toDay(new Date());
}

export function nowIso(): string {
  return new Date().toISOString();
}

export function localParts(t: Date | string | number) {
  const p = Object.fromEntries(partsFmt.formatToParts(toDate(t)).map((x) => [x.type, x.value]));
  return { y: +p.year, m: +p.month, d: +p.day, hh: p.hour, mm: p.minute, weekday: p.weekday as string };
}

/** YYYY-MM-DD 加减天数（纯日历运算，与时区无关） */
export function addDays(day: string, n: number): string {
  const [y, m, d] = day.split("-").map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d + n));
  return dt.toISOString().slice(0, 10);
}

/** b - a 的天数 */
export function diffDays(a: string, b: string): number {
  const [y1, m1, d1] = a.split("-").map(Number);
  const [y2, m2, d2] = b.split("-").map(Number);
  return Math.round((Date.UTC(y2, m2 - 1, d2) - Date.UTC(y1, m1 - 1, d1)) / 86400000);
}

export function isValidDay(s: unknown): s is string {
  return typeof s === "string" && /^\d{4}-\d{2}-\d{2}$/.test(s) && !Number.isNaN(Date.parse(s + "T00:00:00Z"));
}

/** 2026-12-01 → 2026.12.01 */
export function dotted(day: string): string {
  return day.replaceAll("-", ".");
}

const WEEK = "日一二三四五六";
export function stampOf(day: string) {
  const [y, m, d] = day.split("-").map(Number);
  const wd = new Date(Date.UTC(y, m - 1, d)).getUTCDay();
  return { d: String(d).padStart(2, "0"), m: `${m}月 · 周${WEEK[wd]}` };
}

export function hhmm(t: Date | string | number): string {
  const p = localParts(t);
  return `${p.hh}:${p.mm}`;
}

/** 面向人的时间：「刚刚」「今晨 08:00」「昨夜 23:41」「12月20日 16:48」 */
export function humanTime(t: Date | string | number | null | undefined, now: Date = new Date()): string {
  if (t == null || t === "") return "—";
  const dt = toDate(t);
  const sec = (now.getTime() - dt.getTime()) / 1000;
  if (sec >= 0 && sec < 90) return "刚刚";
  if (sec >= 0 && sec < 3600) return `${Math.floor(sec / 60)} 分钟前`;
  const day = toDay(dt), td = toDay(now);
  const p = localParts(dt);
  const h = +p.hh;
  const clock = `${p.hh}:${p.mm}`;
  const period = h < 5 ? "凌晨" : h < 11 ? "今晨" : h < 13 ? "中午" : h < 18 ? "下午" : "今夜";
  if (day === td) return `${period === "今晨" ? "今晨" : "今天" + (period === "今夜" ? "晚上" : period)} ${clock}`;
  if (day === addDays(td, -1)) return `${h >= 18 || h < 5 ? "昨夜" : "昨天"} ${clock}`;
  if (p.y === localParts(now).y) return `${p.m}月${p.d}日 ${clock}`;
  return `${p.y}.${String(p.m).padStart(2, "0")}.${String(p.d).padStart(2, "0")}`;
}

export function fmtDuration(sec: number | null | undefined): string {
  const s = Math.max(0, Math.round(sec || 0));
  const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60);
  if (h === 0) return `${m} 分钟`;
  return `${h} 小时 ${String(m).padStart(2, "0")} 分`;
}

const ROMAN: [number, string][] = [[1000, "M"], [900, "CM"], [500, "D"], [400, "CD"], [100, "C"], [90, "XC"], [50, "L"], [40, "XL"], [10, "X"], [9, "IX"], [5, "V"], [4, "IV"], [1, "I"]];
export function roman(n: number): string {
  let out = "";
  for (const [v, s] of ROMAN) while (n >= v) { out += s; n -= v; }
  return out;
}

const CN = "零一二三四五六七八九";
export function cnNum(n: number): string {
  if (n < 10) return CN[n];
  if (n < 20) return "十" + (n % 10 ? CN[n % 10] : "");
  if (n < 100) return CN[Math.floor(n / 10)] + "十" + (n % 10 ? CN[n % 10] : "");
  return String(n);
}
