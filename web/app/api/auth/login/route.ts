import { NextResponse, type NextRequest } from "next/server";
import { z } from "zod";
import { sql, eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { users } from "@/lib/db/schema";
import { verifyPassword } from "@/lib/auth/password";
import { createSession } from "@/lib/auth/session";
import { jsonError } from "@/lib/api";

const Body = z.object({ username: z.string().trim().min(1).max(64), password: z.string().min(1).max(200), remember: z.boolean().optional().default(true) });
const MAX_FAILS = 5;
const LOCK_MIN = 15;

export async function POST(req: NextRequest) {
  let body: z.infer<typeof Body>;
  try { body = Body.parse(await req.json()); } catch { return jsonError(400, "invalid", "请填写账号和密码"); }
  const u = db.select().from(users).where(sql`lower(${users.username}) = ${body.username.toLowerCase()}`).get();
  if (!u) {
    await new Promise((r) => setTimeout(r, 400));
    return jsonError(401, "bad_credentials", "账号或密码不对");
  }
  if (u.lockedUntil && new Date(u.lockedUntil) > new Date()) {
    const min = Math.ceil((new Date(u.lockedUntil).getTime() - Date.now()) / 60000);
    return jsonError(429, "locked", `试错太多次了，${min} 分钟后再来`);
  }
  const ok = await verifyPassword(u.passwordHash, body.password);
  if (!ok) {
    const fails = u.failedLogins + 1;
    db.update(users).set(fails >= MAX_FAILS
      ? { failedLogins: 0, lockedUntil: new Date(Date.now() + LOCK_MIN * 60e3).toISOString() }
      : { failedLogins: fails }).where(eq(users.id, u.id)).run();
    return jsonError(401, "bad_credentials", fails >= MAX_FAILS ? `试错太多次了，${LOCK_MIN} 分钟后再来` : "账号或密码不对");
  }
  db.update(users).set({ failedLogins: 0, lockedUntil: null }).where(eq(users.id, u.id)).run();
  await createSession(u.id, body.remember);
  return NextResponse.json({ ok: true });
}
