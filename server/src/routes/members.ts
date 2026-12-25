import {
  HttpError,
  getEffectiveInviteCode,
  readJsonBody,
  requireAdmin,
  requireAuth,
  sendJson,
  asTrimmedString,
} from "../http.ts";
import type { RouteContext } from "../http.ts";

interface MemberRow {
  id: string;
  username: string;
  display_name: string;
  motto: string;
  avatar_filename: string | null;
  accent_lamp: string;
  is_admin: number;
  created_at: number;
}

export async function handleListMembers(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const rows = ctx.db
    .prepare(
      `SELECT id, username, display_name, motto, avatar_filename, accent_lamp, is_admin, created_at
       FROM users
       ORDER BY is_admin DESC, created_at ASC`
    )
    .all() as unknown as MemberRow[];

  const members = rows.map((r) => ({
    id: r.id,
    username: r.username,
    displayName: r.display_name,
    initial: (r.display_name || r.username).trim().slice(0, 1).toUpperCase(),
    motto: r.motto,
    avatarUrl: r.avatar_filename ? `/api/avatars/${r.avatar_filename}` : null,
    accentLamp: r.accent_lamp,
    isAdmin: r.is_admin !== 0,
    isMe: r.id === auth.user.id,
    createdAt: r.created_at,
  }));

  sendJson(ctx.res, 200, { members }, ctx.config);
}

export async function handleUpdateMemberRole(ctx: RouteContext): Promise<void> {
  requireAdmin(ctx);
  const targetId = ctx.params.id ?? "";
  const body = await readJsonBody(ctx.req);
  if (typeof body.isAdmin !== "boolean") {
    throw new HttpError(400, "invalid_role", "请提供布尔类型的 isAdmin 字段");
  }

  const target = ctx.db.prepare("SELECT id, is_admin FROM users WHERE id = ?").get(targetId) as
    | { id: string; is_admin: number }
    | undefined;
  if (!target) {
    throw new HttpError(404, "not_found", "未找到该成员");
  }

  if (!body.isAdmin && target.is_admin !== 0) {
    const adminCount = ctx.db
      .prepare("SELECT COUNT(*) AS cnt FROM users WHERE is_admin != 0")
      .get() as { cnt: number };
    if (adminCount.cnt <= 1) {
      throw new HttpError(400, "last_admin", "至少需要保留一位管理员");
    }
  }

  const now = Date.now();
  ctx.db
    .prepare("UPDATE users SET is_admin = ?, updated_at = ? WHERE id = ?")
    .run(body.isAdmin ? 1 : 0, now, targetId);

  sendJson(ctx.res, 200, { id: targetId, isAdmin: body.isAdmin }, ctx.config);
}

export async function handleGetInviteCode(ctx: RouteContext): Promise<void> {
  requireAdmin(ctx);
  const inviteCode = getEffectiveInviteCode(ctx.db, ctx.config);
  sendJson(ctx.res, 200, { inviteCode }, ctx.config);
}

export async function handleUpdateInviteCode(ctx: RouteContext): Promise<void> {
  requireAdmin(ctx);
  const body = await readJsonBody(ctx.req);
  const nextCode = asTrimmedString(body.inviteCode).slice(0, 64);
  const now = Date.now();
  ctx.db
    .prepare(
      `INSERT INTO app_settings (key, value, updated_at) VALUES ('invite_code', ?, ?)
       ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at`
    )
    .run(nextCode, now);
  sendJson(ctx.res, 200, { inviteCode: nextCode }, ctx.config);
}
