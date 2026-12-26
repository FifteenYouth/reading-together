import fs from "node:fs";
import path from "node:path";
import {
  HttpError,
  readFormData,
  readJsonBody,
  requireAuth,
  safeUnlink,
  sendFileWithEtag,
  sendJson,
  serializeUser,
  asTrimmedString,
} from "../http.ts";
import type { RouteContext, UserRow } from "../http.ts";
import {
  detectImageType,
  encryptSecret,
  decryptSecret,
  hashPassword,
  isSafeFilename,
  randomId,
  verifyPassword,
} from "../crypto.ts";

const VALID_LAMPS = new Set(["maple", "amber", "pine", "cyan", "dusk", "slate", "lamp", "rouge"]);
const VALID_THEMES = new Set(["light", "dark", "system"]);

export async function handleUpdateProfile(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const body = await readJsonBody(ctx.req);
  const current = auth.user;

  const displayName =
    body.displayName !== undefined ? asTrimmedString(body.displayName) || current.display_name : current.display_name;
  const motto = body.motto !== undefined ? asTrimmedString(body.motto) : current.motto;

  let accentLamp = current.accent_lamp;
  if (typeof body.accentLamp === "string" && VALID_LAMPS.has(body.accentLamp.trim().toLowerCase())) {
    accentLamp = body.accentLamp.trim().toLowerCase();
  }

  let themeMode = current.theme_mode;
  if (typeof body.themeMode === "string" && VALID_THEMES.has(body.themeMode.trim().toLowerCase())) {
    themeMode = body.themeMode.trim().toLowerCase();
  }

  const defaultCoreadOn =
    typeof body.defaultCoreadOn === "boolean"
      ? body.defaultCoreadOn
        ? 1
        : 0
      : current.default_coread_on;

  let readerPrefsJson = current.reader_prefs_json;
  if (body.readerPrefs && typeof body.readerPrefs === "object" && !Array.isArray(body.readerPrefs)) {
    readerPrefsJson = JSON.stringify(body.readerPrefs);
  }

  const now = Date.now();
  ctx.db
    .prepare(
      `UPDATE users
       SET display_name = ?, motto = ?, accent_lamp = ?, theme_mode = ?,
           default_coread_on = ?, reader_prefs_json = ?, updated_at = ?
       WHERE id = ?`
    )
    .run(displayName.slice(0, 32), motto.slice(0, 120), accentLamp, themeMode, defaultCoreadOn, readerPrefsJson, now, current.id);

  const updated = ctx.db.prepare("SELECT * FROM users WHERE id = ?").get(current.id) as UserRow;
  sendJson(ctx.res, 200, { user: serializeUser(updated) }, ctx.config);
}

export async function handleChangePassword(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const body = await readJsonBody(ctx.req);
  const currentPassword = typeof body.currentPassword === "string" ? body.currentPassword : "";
  const newPassword = typeof body.newPassword === "string" ? body.newPassword : "";

  if (!verifyPassword(auth.user.password_hash, currentPassword)) {
    throw new HttpError(401, "invalid_password", "当前密码不正确");
  }
  if (newPassword.length < 6 || newPassword.length > 128) {
    throw new HttpError(400, "invalid_new_password", "新密码长度需在 6–128 位之间");
  }

  const now = Date.now();
  ctx.db
    .prepare("UPDATE users SET password_hash = ?, updated_at = ? WHERE id = ?")
    .run(hashPassword(newPassword), now, auth.user.id);

  // 撤销其他设备会话，保留当前会话
  ctx.db
    .prepare("DELETE FROM sessions WHERE user_id = ? AND token_hash != ?")
    .run(auth.user.id, auth.tokenHash);

  sendJson(ctx.res, 200, { ok: true }, ctx.config);
}

export async function handleUploadAvatar(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const form = await readFormData(ctx.req, ctx.config.maxAvatarBytes + 256 * 1024);
  const entry = form.get("avatar") ?? form.get("file");
  if (!(entry instanceof File)) {
    throw new HttpError(400, "missing_avatar", "请选择需要上传的头像图片");
  }
  if (entry.size === 0 || entry.size > ctx.config.maxAvatarBytes) {
    throw new HttpError(400, "invalid_avatar_size", `头像大小需在 1B–${Math.round(ctx.config.maxAvatarBytes / 1024 / 1024)}MB 之间`);
  }

  const buf = Buffer.from(await entry.arrayBuffer());
  const detected = detectImageType(buf);
  if (!detected) {
    throw new HttpError(400, "invalid_image", "仅支持 JPEG、PNG 或 WebP 格式的真实图片");
  }

  const filename = `${randomId("av")}.${detected.ext}`;
  const dest = path.join(ctx.config.avatarsDir, filename);
  fs.writeFileSync(dest, buf);

  const oldFilename = auth.user.avatar_filename;
  const now = Date.now();
  ctx.db
    .prepare("UPDATE users SET avatar_filename = ?, updated_at = ? WHERE id = ?")
    .run(filename, now, auth.user.id);

  if (oldFilename && oldFilename !== filename) {
    safeUnlink(ctx.config.avatarsDir, oldFilename);
  }

  const updated = ctx.db.prepare("SELECT * FROM users WHERE id = ?").get(auth.user.id) as UserRow;
  sendJson(ctx.res, 200, { user: serializeUser(updated) }, ctx.config);
}

export async function handleDeleteAvatar(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const oldFilename = auth.user.avatar_filename;
  const now = Date.now();
  ctx.db
    .prepare("UPDATE users SET avatar_filename = NULL, updated_at = ? WHERE id = ?")
    .run(now, auth.user.id);
  safeUnlink(ctx.config.avatarsDir, oldFilename);

  const updated = ctx.db.prepare("SELECT * FROM users WHERE id = ?").get(auth.user.id) as UserRow;
  sendJson(ctx.res, 200, { user: serializeUser(updated) }, ctx.config);
}

export async function handleGetAvatar(ctx: RouteContext): Promise<void> {
  const filename = ctx.params.filename ?? "";
  if (!isSafeFilename(filename)) {
    throw new HttpError(400, "invalid_filename", "非法的头像文件名");
  }
  const filePath = path.join(ctx.config.avatarsDir, filename);
  const lower = filename.toLowerCase();
  const mime = lower.endsWith(".png")
    ? "image/png"
    : lower.endsWith(".webp")
      ? "image/webp"
      : "image/jpeg";
  sendFileWithEtag(ctx, filePath, mime, {
    cacheControl: "public, max-age=31536000, immutable",
  });
}

export function handleGetWeReadConfig(ctx: RouteContext): void {
 const {user}=requireAuth(ctx); ctx.res.setHeader("Cache-Control","private, no-store");
 const apiKey=user.weread_key_enc ? decryptSecret(user.weread_key_enc,ctx.config.encryptionKey):null;
 if(user.weread_key_enc && !apiKey) throw new HttpError(503,"key_unavailable","暂时无法恢复微信读书配置");
 sendJson(ctx.res,200,{apiKey,gatewayUrl:user.weread_gateway_url,userName:user.weread_user_name},ctx.config);
}
export async function handleSaveWeReadConfig(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const body = await readJsonBody(ctx.req);
  const apiKey = asTrimmedString(body.apiKey);
  const gatewayUrl =
    asTrimmedString(body.gatewayUrl) || "https://i.weread.qq.com/api/agent/gateway";
  const wereadUserName = asTrimmedString(body.wereadUserName);

  if (!apiKey) {
    throw new HttpError(400, "missing_api_key", "请输入微信读书 API Key");
  }
  const encrypted = encryptSecret(apiKey, ctx.config.encryptionKey);
  const now = Date.now();
  ctx.db
    .prepare(
      `UPDATE users
       SET weread_key_enc = ?, weread_gateway_url = ?, weread_user_name = ?, updated_at = ?
       WHERE id = ?`
    )
    .run(encrypted, gatewayUrl.slice(0, 256), wereadUserName.slice(0, 64), now, auth.user.id);

  const updated = ctx.db.prepare("SELECT * FROM users WHERE id = ?").get(auth.user.id) as UserRow;
  sendJson(ctx.res, 200, { user: serializeUser(updated) }, ctx.config);
}

export async function handleDeleteWeReadConfig(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const now = Date.now();
  ctx.db
    .prepare(
      `UPDATE users
       SET weread_key_enc = NULL, weread_user_name = '', updated_at = ?
       WHERE id = ?`
    )
    .run(now, auth.user.id);

  const updated = ctx.db.prepare("SELECT * FROM users WHERE id = ?").get(auth.user.id) as UserRow;
  sendJson(ctx.res, 200, { user: serializeUser(updated) }, ctx.config);
}
