import "server-only";
import { cookies, headers } from "next/headers";
import { redirect } from "next/navigation";
import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { sessions, users, type User } from "@/lib/db/schema";
import { randomToken, sha256 } from "@/lib/crypto/keyVault";

export const SESSION_COOKIE = "rt_session";
// Chromium 浏览器单次 Cookie 上限约 400 天；服务端会话设为 10 年（永久有效）
const PERMANENT_DB_DAYS = 3650;
const COOKIE_MAX_DAYS = 400;
const SHORT_HOURS = 12;

export type SessionUser = Pick<User, "id" | "username" | "displayName" | "initial" | "color" | "accentColor" | "motto" | "avatarUrl">;

export async function createSession(userId: number, remember: boolean) {
  const token = randomToken(32);
  const now = new Date();
  const dbExpires = new Date(now.getTime() + (remember ? PERMANENT_DB_DAYS * 86400e3 : SHORT_HOURS * 3600e3));
  const cookieExpires = new Date(now.getTime() + (remember ? COOKIE_MAX_DAYS * 86400e3 : SHORT_HOURS * 3600e3));
  const h = await headers();
  db.insert(sessions).values({
    id: sha256(token), // 库里只存哈希，Cookie 里是原值
    userId,
    expiresAt: dbExpires.toISOString(),
    createdAt: now.toISOString(),
    userAgent: h.get("user-agent")?.slice(0, 200) ?? null,
  }).run();
  const jar = await cookies();
  jar.set(SESSION_COOKIE, token, {
    httpOnly: true,
    sameSite: "lax",
    secure: process.env.COOKIE_SECURE === "true",
    path: "/",
    ...(remember ? { expires: cookieExpires, maxAge: COOKIE_MAX_DAYS * 86400 } : {}),
  });
}

export async function destroySession() {
  const jar = await cookies();
  const token = jar.get(SESSION_COOKIE)?.value;
  if (token) db.delete(sessions).where(eq(sessions.id, sha256(token))).run();
  jar.delete(SESSION_COOKIE);
}

export async function getCurrentUser(): Promise<SessionUser | null> {
  const jar = await cookies();
  const token = jar.get(SESSION_COOKIE)?.value;
  if (!token) return null;
  const row = db
    .select({ s: sessions, u: users })
    .from(sessions)
    .innerJoin(users, eq(users.id, sessions.userId))
    .where(eq(sessions.id, sha256(token)))
    .get();
  if (!row) return null;
  if (new Date(row.s.expiresAt) < new Date()) {
    db.delete(sessions).where(eq(sessions.id, row.s.id)).run();
    return null;
  }
  const { id, username, displayName, initial, color, accentColor, motto, avatarUrl } = row.u;
  return { id, username, displayName, initial, color, accentColor, motto, avatarUrl };
}

/** 页面用：未登录跳转登录页 */
export async function requireUser(): Promise<SessionUser> {
  const u = await getCurrentUser();
  if (!u) redirect("/login");
  return u;
}
