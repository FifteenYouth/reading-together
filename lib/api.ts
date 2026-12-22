import "server-only";
import { NextResponse, type NextRequest } from "next/server";
import type { ZodType } from "zod";
import { getCurrentUser, type SessionUser } from "@/lib/auth/session";

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string) { super(message); }
}

export function jsonError(status: number, code: string, message: string) {
  return NextResponse.json({ error: { code, message } }, { status });
}

/** 写操作校验 Origin（CSRF） */
function checkOrigin(req: NextRequest) {
  if (req.method === "GET" || req.method === "HEAD") return;
  const origin = req.headers.get("origin");
  if (!origin) return; // 同源 fetch 在部分浏览器下可能不带；SameSite=Lax Cookie 兜底
  const host = req.headers.get("x-forwarded-host") ?? req.headers.get("host");
  try {
    if (new URL(origin).host !== host) throw new ApiError(403, "bad_origin", "请求来源不对");
  } catch (e) {
    if (e instanceof ApiError) throw e;
    throw new ApiError(403, "bad_origin", "请求来源不对");
  }
}

type Handler<C> = (ctx: { req: NextRequest; user: SessionUser; params: C }) => Promise<Response | unknown>;

export function authed<C = Record<string, string>>(fn: Handler<C>) {
  return async (req: NextRequest, ctx: { params: Promise<C> }) => {
    try {
      checkOrigin(req);
      const user = await getCurrentUser();
      if (!user) return jsonError(401, "unauthorized", "请先登录");
      const params = (await ctx?.params) ?? ({} as C);
      const out = await fn({ req, user, params });
      if (out instanceof Response) return out;
      return NextResponse.json(out ?? { ok: true });
    } catch (e) {
      if (e instanceof ApiError) return jsonError(e.status, e.code, e.message);
      console.error("[api]", e instanceof Error ? e.message : e);
      return jsonError(500, "internal", "出了点问题，请稍后再试");
    }
  };
}

export async function parseBody<T>(req: NextRequest, schema: ZodType<T>): Promise<T> {
  let raw: unknown;
  try { raw = await req.json(); } catch { throw new ApiError(400, "bad_json", "内容格式不对"); }
  const r = schema.safeParse(raw);
  if (!r.success) throw new ApiError(400, "invalid", r.error.issues[0]?.message || "填写的内容不完整");
  return r.data;
}
