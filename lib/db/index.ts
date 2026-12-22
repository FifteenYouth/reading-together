import Database from "better-sqlite3";
import { drizzle, type BetterSQLite3Database } from "drizzle-orm/better-sqlite3";
import fs from "node:fs";
import path from "node:path";
import * as schema from "./schema";
import { MIGRATIONS } from "./migrations";

type DB = BetterSQLite3Database<typeof schema> & { $client: Database.Database };

function resolveFile(): string {
  const url = process.env.DATABASE_URL || "file:./data/reading-together.db";
  const p = url.replace(/^file:/, "");
  return path.isAbsolute(p) ? p : path.join(process.cwd(), p);
}

function open(): DB {
  const file = resolveFile();
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const sqlite = new Database(file);
  sqlite.pragma("journal_mode = WAL");
  sqlite.pragma("foreign_keys = ON");
  sqlite.pragma("busy_timeout = 5000");
  migrate(sqlite);
  return drizzle(sqlite, { schema }) as DB;
}

function migrate(sqlite: Database.Database) {
  sqlite.exec("CREATE TABLE IF NOT EXISTS _migrations (id INTEGER PRIMARY KEY, applied_at TEXT NOT NULL)");
  const done = new Set((sqlite.prepare("SELECT id FROM _migrations").all() as { id: number }[]).map((r) => r.id));
  for (const m of MIGRATIONS) {
    if (done.has(m.id)) continue;
    sqlite.transaction(() => {
      sqlite.exec(m.sql);
      sqlite.prepare("INSERT INTO _migrations (id, applied_at) VALUES (?, ?)").run(m.id, new Date().toISOString());
    })();
  }
}

const g = globalThis as unknown as { __rtdb?: DB };
export const db: DB = g.__rtdb ?? (g.__rtdb = open());
export { schema };
