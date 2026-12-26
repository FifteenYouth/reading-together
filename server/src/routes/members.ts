import {
  HttpError,
  getEffectiveInviteCode,
  readJsonBody,
  requireAdmin,
  safeUnlink,
  sendEmpty,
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

  const me = auth.user.id;
  const blocks = ctx.db.prepare("SELECT owner, peer FROM friend_blocks WHERE owner=? OR peer=?").all(me, me);
  const blocked = new Set(blocks.filter(b => b.owner === me).map(b => b.peer));
  const unavailable = new Set(blocks.map(b => b.owner));
  const unread = new Map(ctx.db.prepare(
    "SELECT sender, COUNT(*) AS n FROM direct_messages WHERE recipient=? AND seen=0 GROUP BY sender"
  ).all(me).map(r => [r.sender, r.n]));
  const members = rows.map((r) => ({
    id: r.id,
    username: r.username,
    displayName: r.display_name,
    initial: (r.display_name || r.username).trim().slice(0, 1).toUpperCase(),
    motto: r.motto,
    avatarUrl: r.avatar_filename ? `/api/avatars/${r.avatar_filename}` : null,
    accentLamp: r.accent_lamp,
    isAdmin: r.is_admin !== 0,
    isSuperAdmin: r.is_admin === 2,
    blocked: blocked.has(r.id),
    isFriend: r.id !== me && !blocked.has(r.id) && !unavailable.has(r.id),
    unread: blocked.has(r.id) || unavailable.has(r.id) ? 0 : unread.get(r.id) ?? 0,
    isMe: r.id === auth.user.id,
    createdAt: r.created_at,
  }));

  sendJson(ctx.res, 200, { members }, ctx.config);
}

function requireSuper(ctx: RouteContext) {
  const auth = requireAdmin(ctx);
  if (auth.user.is_admin !== 2) throw new HttpError(403, "forbidden", "仅超级管理员可操作");
  return auth.user.id;
}

function otherMember(ctx: RouteContext) {
  const me = requireSuper(ctx);
  const id = ctx.params.id ?? "";
  if (id === me) throw new HttpError(400, "self", "不能管理自己的账号");
  const member = ctx.db.prepare("SELECT id, avatar_filename FROM users WHERE id = ?").get(id) as
    Pick<MemberRow, "id" | "avatar_filename"> | undefined;
  if (!member) throw new HttpError(404, "not_found", "未找到该成员");
  return member;
}

export async function handleUpdateMemberRole(ctx: RouteContext) {
  requireSuper(ctx);
  const body = await readJsonBody(ctx.req);
  const { id } = otherMember(ctx);
  if (typeof body.isAdmin !== "boolean" ||
      (body.isSuperAdmin !== undefined && typeof body.isSuperAdmin !== "boolean") ||
      (body.isSuperAdmin === true && !body.isAdmin)) throw new HttpError(400, "invalid_role", "无效权限");
  const current = ctx.db.prepare("SELECT is_admin FROM users WHERE id=?").get(id) as { is_admin: number };
  const superAdmin = body.isSuperAdmin ?? current.is_admin === 2;
  const role = superAdmin ? 2 : body.isAdmin ? 1 : 0;
  ctx.db.prepare("UPDATE users SET is_admin = ?, updated_at = ? WHERE id = ?").run(role, Date.now(), id);
  sendJson(ctx.res, 200, { id, isAdmin: role > 0, isSuperAdmin: role === 2 }, ctx.config);
}

export function handleDeleteMember(ctx: RouteContext) {
  const member = otherMember(ctx);
  ctx.db.prepare("DELETE FROM users WHERE id = ?").run(member.id);
  safeUnlink(ctx.config.avatarsDir, member.avatar_filename);
  sendEmpty(ctx.res, 204, ctx.config);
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
