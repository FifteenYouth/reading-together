import {
  HttpError,
  getEffectiveInviteCode,
  readJsonBody,
  requireAuth,
  sendEmpty,
  sendJson,
  serializeUser,
  asTrimmedString,
} from "../http.ts";
import type { RouteContext, UserRow } from "../http.ts";
import { hashPassword, randomId, randomToken, sha256Hex, verifyPassword } from "../crypto.ts";

export async function handleRegister(ctx: RouteContext): Promise<void> {
  const body = await readJsonBody(ctx.req);
  const username = asTrimmedString(body.username);
  const password = typeof body.password === "string" ? body.password : "";
  const displayName = asTrimmedString(body.displayName) || username;
  const inviteCode = asTrimmedString(body.inviteCode);
  const deviceName = asTrimmedString(body.deviceName);

  if (!/^[A-Za-z0-9_.-]{3,32}$/.test(username)) {
    throw new HttpError(400, "invalid_username", "账号需为 3–32 位字母、数字、下划线或点");
  }
  if (password.length < 6 || password.length > 128) {
    throw new HttpError(400, "invalid_password", "密码长度需在 6–128 位之间");
  }

  const userCountRow = ctx.db.prepare("SELECT COUNT(*) AS cnt FROM users").get() as { cnt: number };
  const isFirstUser = userCountRow.cnt === 0;

  if (!isFirstUser) {
    const requiredInvite = getEffectiveInviteCode(ctx.db, ctx.config);
    if (requiredInvite && inviteCode !== requiredInvite) {
      throw new HttpError(403, "invalid_invite_code", "邀请码不正确，请向管理员获取");
    }
  }

  const existing = ctx.db.prepare("SELECT id FROM users WHERE username = ?").get(username) as
    | { id: string }
    | undefined;
  if (existing) {
    throw new HttpError(409, "username_taken", "该账号已被注册");
  }

  const now = Date.now();
  const userId = randomId("u");
  const pwHash = hashPassword(password);
  const isAdmin = isFirstUser ? 1 : 0;

  ctx.db
    .prepare(
      `INSERT INTO users (id, username, display_name, password_hash, is_admin, created_at, updated_at)
       VALUES (?, ?, ?, ?, ?, ?, ?)`
    )
    .run(userId, username, displayName.slice(0, 32), pwHash, isAdmin, now, now);

  const token = randomToken(32);
  ctx.db
    .prepare(
      `INSERT INTO sessions (token_hash, user_id, device_name, created_at, expires_at)
       VALUES (?, ?, ?, ?, ?)`
    )
    .run(sha256Hex(token), userId, deviceName.slice(0, 64), now, now + ctx.config.sessionTtlMs);

  const created = ctx.db.prepare("SELECT * FROM users WHERE id = ?").get(userId) as UserRow;
  sendJson(ctx.res, 201, { token, user: serializeUser(created) }, ctx.config);
}

export async function handleLogin(ctx: RouteContext): Promise<void> {
  const body = await readJsonBody(ctx.req);
  const username = asTrimmedString(body.username);
  const password = typeof body.password === "string" ? body.password : "";
  const deviceName = asTrimmedString(body.deviceName);

  if (!username || !password) {
    throw new HttpError(400, "missing_credentials", "请输入账号与密码");
  }

  const user = ctx.db.prepare("SELECT * FROM users WHERE username = ?").get(username) as
    | UserRow
    | undefined;
  if (!user || !verifyPassword(user.password_hash, password)) {
    throw new HttpError(401, "invalid_credentials", "账号或密码不正确");
  }

  const now = Date.now();
  ctx.db.prepare("DELETE FROM sessions WHERE expires_at <= ?").run(now);

  const token = randomToken(32);
  ctx.db
    .prepare(
      `INSERT INTO sessions (token_hash, user_id, device_name, created_at, expires_at)
       VALUES (?, ?, ?, ?, ?)`
    )
    .run(sha256Hex(token), user.id, deviceName.slice(0, 64), now, now + ctx.config.sessionTtlMs);

  sendJson(ctx.res, 200, { token, user: serializeUser(user) }, ctx.config);
}

export async function handleLogout(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  ctx.db.prepare("DELETE FROM sessions WHERE token_hash = ?").run(auth.tokenHash);
  sendEmpty(ctx.res, 204, ctx.config);
}

export async function handleGetMe(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  sendJson(ctx.res, 200, { user: serializeUser(auth.user) }, ctx.config);
}
