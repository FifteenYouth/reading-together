import type { IncomingMessage, ServerResponse } from "node:http";
import type { DatabaseSync } from "node:sqlite";
import fs from "node:fs";
import path from "node:path";
import type { ServerConfig } from "./config.ts";
import { sha256Hex } from "./crypto.ts";

export class HttpError extends Error {
  status: number;
  code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export interface UserRow {
  id: string;
  username: string;
  display_name: string;
  motto: string;
  avatar_filename: string | null;
  accent_lamp: string;
  theme_mode: string;
  default_coread_on: number;
  reader_prefs_json: string;
  password_hash: string;
  is_admin: number;
  weread_key_enc: string | null;
  weread_gateway_url: string;
  weread_user_name: string;
  created_at: number;
  updated_at: number;
}

export interface UserDto {
  id: string;
  username: string;
  displayName: string;
  initial: string;
  motto: string;
  avatarUrl: string | null;
  accentLamp: string;
  themeMode: string;
  defaultCoreadOn: boolean;
  readerPrefs: Record<string, unknown>;
  isAdmin: boolean;
  isSuperAdmin: boolean;
  wereadConnected: boolean;
  wereadGatewayUrl: string;
  wereadUserName: string;
  createdAt: number;
  updatedAt: number;
}

export interface AuthContext {
  user: UserRow;
  tokenHash: string;
}

export interface RouteContext {
  req: IncomingMessage;
  res: ServerResponse;
  url: URL;
  db: DatabaseSync;
  config: ServerConfig;
  auth: AuthContext | null;
  params: Record<string, string>;
}

export function serializeUser(row: UserRow): UserDto {
  let readerPrefs: Record<string, unknown> = {};
  try {
    const parsed = JSON.parse(row.reader_prefs_json || "{}");
    if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
      readerPrefs = parsed as Record<string, unknown>;
    }
  } catch {
    readerPrefs = {};
  }

  const label = (row.display_name || row.username || "灯").trim();
  return {
    id: row.id,
    username: row.username,
    displayName: row.display_name,
    initial: label.slice(0, 1).toUpperCase(),
    motto: row.motto,
    avatarUrl: row.avatar_filename ? `/api/avatars/${row.avatar_filename}` : null,
    accentLamp: row.accent_lamp,
    themeMode: row.theme_mode,
    defaultCoreadOn: row.default_coread_on !== 0,
    readerPrefs,
    isAdmin: row.is_admin !== 0,
    isSuperAdmin: row.is_admin === 2,
    wereadConnected: Boolean(row.weread_key_enc),
    wereadGatewayUrl: row.weread_gateway_url,
    wereadUserName: row.weread_user_name,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
  };
}

export function applyCorsHeaders(res: ServerResponse, config: ServerConfig): void {
  res.setHeader("Access-Control-Allow-Origin", config.corsOrigin);
  res.setHeader("Access-Control-Allow-Methods", "GET,POST,PUT,PATCH,DELETE,OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Authorization,Content-Type,If-None-Match");
  res.setHeader("Access-Control-Expose-Headers", "ETag,Content-Disposition");
}

export function sendJson(res: ServerResponse, status: number, payload: unknown, config: ServerConfig): void {
  applyCorsHeaders(res, config);
  const body = JSON.stringify(payload);
  res.statusCode = status;
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.setHeader("Content-Length", Buffer.byteLength(body, "utf8"));
  res.end(body);
}

export function sendEmpty(res: ServerResponse, status: number, config: ServerConfig): void {
  applyCorsHeaders(res, config);
  res.statusCode = status;
  res.end();
}

export function readRawBody(req: IncomingMessage, maxBytes: number): Promise<Buffer> {
  return new Promise((resolve, reject) => {
    const chunks: Buffer[] = [];
    let total = 0;
    let settled = false;

    const fail = (err: Error) => {
      if (settled) return;
      settled = true;
      reject(err);
    };

    req.on("data", (chunk: Buffer | string) => {
      if (settled) return;
      const buf = typeof chunk === "string" ? Buffer.from(chunk) : chunk;
      total += buf.length;
      if (total > maxBytes) {
        req.pause();
        fail(new HttpError(413, "payload_too_large", `上传内容超过上限（${Math.round(maxBytes / 1024 / 1024)} MB）`));
        return;
      }
      chunks.push(buf);
    });

    req.on("end", () => {
      if (settled) return;
      settled = true;
      resolve(Buffer.concat(chunks));
    });

    req.on("error", (err) => fail(err));
    req.on("aborted", () => fail(new HttpError(400, "aborted", "请求传输被中断")));
  });
}

export async function readJsonBody(req: IncomingMessage, maxBytes = 2 * 1024 * 1024): Promise<Record<string, unknown>> {
  const buf = await readRawBody(req, maxBytes);
  if (buf.length === 0) return {};
  try {
    const parsed = JSON.parse(buf.toString("utf8"));
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      throw new HttpError(400, "invalid_json", "请求体必须是 JSON 对象");
    }
    return parsed as Record<string, unknown>;
  } catch (err) {
    if (err instanceof HttpError) throw err;
    throw new HttpError(400, "invalid_json", "JSON 格式不正确");
  }
}

export async function readFormData(req: IncomingMessage, maxBytes: number): Promise<FormData> {
  const contentType = req.headers["content-type"] ?? "";
  if (!contentType.toLowerCase().includes("multipart/form-data")) {
    throw new HttpError(400, "invalid_content_type", "请使用 multipart/form-data 上传文件");
  }
  const buf = await readRawBody(req, maxBytes);
  const request = new Request("http://localhost/upload", {
    method: req.method ?? "POST",
    headers: { "content-type": contentType },
    body: new Uint8Array(buf),
  });
  try {
    return await request.formData();
  } catch {
    throw new HttpError(400, "invalid_multipart", "文件表单解析失败");
  }
}

export function authenticateRequest(req: IncomingMessage, db: DatabaseSync): AuthContext | null {
  const header = req.headers.authorization;
  if (!header || !header.startsWith("Bearer ")) return null;
  const token = header.slice(7).trim();
  if (!token) return null;

  const tokenHash = sha256Hex(token);
  const now = Date.now();
  const row = db
    .prepare(
      `SELECT u.* FROM sessions s
       JOIN users u ON u.id = s.user_id
       WHERE s.token_hash = ? AND s.expires_at > ?`
    )
    .get(tokenHash, now) as UserRow | undefined;

  if (!row) return null;
  return { user: row, tokenHash };
}

export function requireAuth(ctx: RouteContext): AuthContext {
  if (!ctx.auth) {
    throw new HttpError(401, "unauthorized", "请先登录后再操作");
  }
  return ctx.auth;
}

export function requireAdmin(ctx: RouteContext): AuthContext {
  const auth = requireAuth(ctx);
  if (auth.user.is_admin === 0) {
    throw new HttpError(403, "forbidden", "该操作仅限管理员执行");
  }
  return auth;
}

export function getEffectiveInviteCode(db: DatabaseSync, config: ServerConfig): string {
  const row = db.prepare("SELECT value FROM app_settings WHERE key = 'invite_code'").get() as
    | { value: string }
    | undefined;
  if (row) return row.value.trim();
  return config.inviteCode;
}

export function safeUnlink(dir: string, filename: string | null | undefined): void {
  if (!filename) return;
  const full = path.join(dir, path.basename(filename));
  try {
    if (fs.existsSync(full)) fs.unlinkSync(full);
  } catch {
    // ignore unlink failure
  }
}

export function sendFileWithEtag(
  ctx: RouteContext,
  filePath: string,
  mimeType: string,
  options: { etag?: string; cacheControl?: string; downloadName?: string } = {}
): void {
  const { req, res, config } = ctx;
  if (!fs.existsSync(filePath)) {
    throw new HttpError(404, "not_found", "文件不存在");
  }
  const stat = fs.statSync(filePath);
  const etag = options.etag ?? `"${stat.size.toString(16)}-${Math.floor(stat.mtimeMs).toString(16)}"`;

  applyCorsHeaders(res, config);
  res.setHeader("ETag", etag);
  res.setHeader("Cache-Control", options.cacheControl ?? "private, max-age=3600");
  if (options.downloadName) {
    const encoded = encodeURIComponent(options.downloadName);
    res.setHeader("Content-Disposition", `attachment; filename*=UTF-8''${encoded}`);
  }

  const ifNoneMatch = req.headers["if-none-match"];
  if (ifNoneMatch && ifNoneMatch.replace(/^W\//, "") === etag) {
    res.statusCode = 304;
    res.end();
    return;
  }

  res.statusCode = 200;
  res.setHeader("Content-Type", mimeType);
  res.setHeader("Content-Length", stat.size);
  fs.createReadStream(filePath).pipe(res);
}

export function dateKeyShanghai(ms: number): string {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Shanghai",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date(ms));
  const y = parts.find((p) => p.type === "year")?.value ?? "1970";
  const m = parts.find((p) => p.type === "month")?.value ?? "01";
  const d = parts.find((p) => p.type === "day")?.value ?? "01";
  return `${y}-${m}-${d}`;
}

export function shiftDateKey(dateKey: string, deltaDays: number): string {
  const [y, m, d] = dateKey.split("-").map(Number);
  const utc = Date.UTC(y, (m || 1) - 1, (d || 1) + deltaDays);
  const dt = new Date(utc);
  const yy = dt.getUTCFullYear();
  const mm = String(dt.getUTCMonth() + 1).padStart(2, "0");
  const dd = String(dt.getUTCDate()).padStart(2, "0");
  return `${yy}-${mm}-${dd}`;
}

export function asTrimmedString(value: unknown, fallback = ""): string {
  return typeof value === "string" ? value.trim() : fallback;
}

export function asOptionalString(value: unknown): string | null {
  if (typeof value !== "string") return null;
  return value.trim();
}
