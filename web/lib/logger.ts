/** 统一 logger：过滤 Authorization 与 wrk- 开头的 Key */
const KEY_RE = /wrk-[A-Za-z0-9_\-]+/g;

function scrub(v: unknown): unknown {
  if (typeof v === "string") return v.replace(KEY_RE, "wrk-****");
  if (Array.isArray(v)) return v.map(scrub);
  if (v && typeof v === "object") {
    const out: Record<string, unknown> = {};
    for (const [k, val] of Object.entries(v)) {
      out[k] = /^authorization$/i.test(k) || /api_?key/i.test(k) ? "[redacted]" : scrub(val);
    }
    return out;
  }
  return v;
}

function emit(level: "info" | "warn" | "error", msg: string, meta?: unknown) {
  const line = `[${new Date().toISOString()}] ${level.toUpperCase()} ${scrub(msg)}`;
  const m = meta === undefined ? "" : " " + JSON.stringify(scrub(meta));
  (level === "error" ? console.error : level === "warn" ? console.warn : console.log)(line + m);
}

export const log = {
  info: (msg: string, meta?: unknown) => emit("info", msg, meta),
  warn: (msg: string, meta?: unknown) => emit("warn", msg, meta),
  error: (msg: string, meta?: unknown) => emit("error", msg, meta),
  scrub,
};
