/** 顺序追加的 SQL 迁移。只追加，不修改已发布的条目。 */
export const MIGRATIONS: { id: number; sql: string }[] = [
  {
    id: 1,
    sql: `
CREATE TABLE users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  username TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  display_name TEXT NOT NULL,
  initial TEXT NOT NULL,
  color TEXT NOT NULL CHECK (color IN ('maple','lamp')),
  motto TEXT,
  avatar_url TEXT,
  failed_logins INTEGER NOT NULL DEFAULT 0,
  locked_until TEXT,
  created_at TEXT NOT NULL
);
CREATE TABLE sessions (
  id TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  expires_at TEXT NOT NULL,
  created_at TEXT NOT NULL,
  user_agent TEXT
);
CREATE TABLE weread_connections (
  user_id INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  mode TEXT NOT NULL DEFAULT 'server_key',
  key_ciphertext BLOB, key_iv BLOB, key_tag BLOB, key_last4 TEXT,
  push_token_hash TEXT,
  weread_vid TEXT, weread_name TEXT, weread_avatar TEXT,
  status TEXT NOT NULL DEFAULT 'active',
  last_ok_at TEXT, last_error_at TEXT, last_error TEXT,
  connected_at TEXT NOT NULL
);
CREATE TABLE rounds (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  seq INTEGER NOT NULL UNIQUE,
  title TEXT NOT NULL, author TEXT, translator TEXT, title_original TEXT, intro TEXT,
  cover_url TEXT, spine_color TEXT, hero_image TEXT,
  planned_start TEXT NOT NULL, planned_end TEXT,
  status TEXT NOT NULL DEFAULT 'planned',
  started_at TEXT, finished_at TEXT,
  created_by INTEGER REFERENCES users(id),
  created_at TEXT NOT NULL
);
CREATE TABLE round_participants (
  round_id INTEGER NOT NULL REFERENCES rounds(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  book_id TEXT, reader_link TEXT, chapters_json TEXT, chapters_synckey INTEGER,
  final_progress INTEGER, final_read_seconds INTEGER, finished_at TEXT,
  auto_import_thoughts INTEGER NOT NULL DEFAULT 1,
  PRIMARY KEY (round_id, user_id)
);
CREATE TABLE progress_snapshots (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  round_id INTEGER NOT NULL, user_id INTEGER NOT NULL, sync_run_id INTEGER,
  fetched_at TEXT NOT NULL,
  progress INTEGER NOT NULL DEFAULT 0,
  chapter_uid INTEGER, chapter_offset INTEGER, chapter_title TEXT,
  record_reading_time INTEGER NOT NULL DEFAULT 0,
  weread_update_time INTEGER, finish_time INTEGER,
  is_start_reading INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX snap_round_user ON progress_snapshots(round_id, user_id, fetched_at);
CREATE TABLE daily_stats (
  round_id INTEGER NOT NULL, user_id INTEGER NOT NULL, day TEXT NOT NULL,
  read_seconds INTEGER NOT NULL DEFAULT 0,
  read_seconds_source TEXT NOT NULL DEFAULT 'derived',
  progress_end INTEGER NOT NULL DEFAULT 0,
  progress_delta INTEGER NOT NULL DEFAULT 0,
  chapter_end_title TEXT,
  updated_at TEXT NOT NULL,
  PRIMARY KEY (round_id, user_id, day)
);
CREATE TABLE weread_highlights (
  bookmark_id TEXT PRIMARY KEY,
  round_id INTEGER NOT NULL, user_id INTEGER NOT NULL, book_id TEXT,
  chapter_uid INTEGER, chapter_title TEXT,
  mark_text TEXT NOT NULL, range TEXT,
  created_at_wr INTEGER NOT NULL, day TEXT NOT NULL,
  hidden INTEGER NOT NULL DEFAULT 0, removed_at TEXT
);
CREATE INDEX hl_round_day ON weread_highlights(round_id, day);
CREATE TABLE weread_thoughts (
  review_id TEXT PRIMARY KEY,
  round_id INTEGER NOT NULL, user_id INTEGER NOT NULL, book_id TEXT,
  content TEXT NOT NULL, abstract TEXT, range TEXT,
  chapter_uid INTEGER, chapter_name TEXT, star INTEGER,
  created_at_wr INTEGER NOT NULL, day TEXT NOT NULL,
  hidden INTEGER NOT NULL DEFAULT 0, removed_at TEXT
);
CREATE INDEX th_round_day ON weread_thoughts(round_id, day);
CREATE TABLE comments (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  round_id INTEGER NOT NULL, user_id INTEGER NOT NULL, day TEXT NOT NULL,
  tag TEXT NOT NULL DEFAULT 'thought',
  body TEXT NOT NULL,
  quote_type TEXT, quote_id TEXT,
  parent_type TEXT, parent_id TEXT,
  spoiler_progress INTEGER,
  created_at TEXT NOT NULL, edited_at TEXT, deleted_at TEXT
);
CREATE INDEX cm_round_day ON comments(round_id, day);
CREATE TABLE sync_runs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  trigger TEXT NOT NULL, round_id INTEGER, user_id INTEGER,
  started_at TEXT NOT NULL, finished_at TEXT,
  status TEXT NOT NULL DEFAULT 'running',
  request_count INTEGER NOT NULL DEFAULT 0,
  error_code TEXT, error_message TEXT
);
`,
  },
  {
    id: 2,
    sql: `ALTER TABLE rounds ADD COLUMN discuss_day TEXT;`,
  },
  {
    id: 3,
    sql: `ALTER TABLE users ADD COLUMN accent_color TEXT;`,
  },
  {
    id: 4,
    sql: `ALTER TABLE rounds ADD COLUMN word_count INTEGER; ALTER TABLE rounds ADD COLUMN publisher TEXT; ALTER TABLE rounds ADD COLUMN rating INTEGER;`,
  },
];
