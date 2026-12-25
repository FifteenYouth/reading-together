import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";

export interface ServerConfig {
  port: number;
  host: string;
  dataDir: string;
  dbPath: string;
  booksDir: string;
  coversDir: string;
  avatarsDir: string;
  inviteCode: string;
  encryptionKey: Buffer;
  maxBookBytes: number;
  maxAvatarBytes: number;
  corsOrigin: string;
  sessionTtlMs: number;
}

export interface ConfigOverrides {
  port?: number;
  host?: string;
  dataDir?: string;
  inviteCode?: string;
  encryptionKey?: Buffer;
  maxBookBytes?: number;
  maxAvatarBytes?: number;
  corsOrigin?: string;
  sessionTtlDays?: number;
}

function loadOrCreateMasterKey(dataDir: string): Buffer {
  const envRaw = process.env.APP_ENCRYPTION_KEY?.trim();
  if (envRaw) {
    const key = Buffer.from(envRaw, "base64");
    if (key.length !== 32) {
      throw new Error("APP_ENCRYPTION_KEY must be a 32-byte base64 string");
    }
    return key;
  }

  const keyFile = path.join(dataDir, ".app_secret_key");
  if (fs.existsSync(keyFile)) {
    const existing = Buffer.from(fs.readFileSync(keyFile, "utf8").trim(), "base64");
    if (existing.length === 32) return existing;
  }

  const generated = crypto.randomBytes(32);
  fs.writeFileSync(keyFile, generated.toString("base64"), { mode: 0o600 });
  return generated;
}

function parsePositiveNumber(raw: string | undefined, fallback: number): number {
  const n = Number(raw);
  return Number.isFinite(n) && n > 0 ? n : fallback;
}

export function loadConfig(overrides: ConfigOverrides = {}): ServerConfig {
  const dataDir = path.resolve(overrides.dataDir ?? process.env.DATA_DIR ?? "./data");
  const dbDir = path.join(dataDir, "db");
  const booksDir = path.join(dataDir, "books");
  const coversDir = path.join(dataDir, "covers");
  const avatarsDir = path.join(dataDir, "avatars");

  for (const dir of [dataDir, dbDir, booksDir, coversDir, avatarsDir]) {
    fs.mkdirSync(dir, { recursive: true });
  }

  const port = overrides.port ?? (process.env.PORT !== undefined ? Number(process.env.PORT) : 8787);
  const maxBookMb = parsePositiveNumber(process.env.MAX_BOOK_MB, 100);
  const maxAvatarMb = parsePositiveNumber(process.env.MAX_AVATAR_MB, 5);
  const sessionTtlDays = overrides.sessionTtlDays ?? parsePositiveNumber(process.env.SESSION_TTL_DAYS, 30);

  return {
    port: Number.isFinite(port) && port >= 0 ? port : 8787,
    host: overrides.host ?? process.env.HOST ?? "0.0.0.0",
    dataDir,
    dbPath: path.join(dbDir, "dengye.db"),
    booksDir,
    coversDir,
    avatarsDir,
    inviteCode: (overrides.inviteCode ?? process.env.INVITE_CODE ?? "").trim(),
    encryptionKey: overrides.encryptionKey ?? loadOrCreateMasterKey(dataDir),
    maxBookBytes: overrides.maxBookBytes ?? Math.floor(maxBookMb * 1024 * 1024),
    maxAvatarBytes: overrides.maxAvatarBytes ?? Math.floor(maxAvatarMb * 1024 * 1024),
    corsOrigin: overrides.corsOrigin ?? process.env.CORS_ORIGIN ?? "*",
    sessionTtlMs: Math.floor(sessionTtlDays * 86_400_000),
  };
}
