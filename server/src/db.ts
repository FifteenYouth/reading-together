import { DatabaseSync } from "node:sqlite";
import fs from "node:fs";
import path from "node:path";

export function openDatabase(dbPath: string): DatabaseSync {
  fs.mkdirSync(path.dirname(dbPath), { recursive: true });
  const db = new DatabaseSync(dbPath);
  db.exec("PRAGMA journal_mode = WAL;");
  db.exec("PRAGMA foreign_keys = ON;");
  db.exec("PRAGMA busy_timeout = 5000;");
  migrateSchema(db);
  return db;
}

function migrateSchema(db: DatabaseSync): void {
  db.exec(`
    CREATE TABLE IF NOT EXISTS app_settings (
      key TEXT PRIMARY KEY,
      value TEXT NOT NULL,
      updated_at INTEGER NOT NULL
    );

    CREATE TABLE IF NOT EXISTS users (
      id TEXT PRIMARY KEY,
      username TEXT NOT NULL UNIQUE COLLATE NOCASE,
      display_name TEXT NOT NULL,
      motto TEXT NOT NULL DEFAULT '在慢下来的黄昏里，与旧书重逢。',
      avatar_filename TEXT,
      accent_lamp TEXT NOT NULL DEFAULT 'maple',
      theme_mode TEXT NOT NULL DEFAULT 'light',
      default_coread_on INTEGER NOT NULL DEFAULT 1,
      reader_prefs_json TEXT NOT NULL DEFAULT '{}',
      password_hash TEXT NOT NULL,
      is_admin INTEGER NOT NULL DEFAULT 0,
      weread_key_enc TEXT,
      weread_gateway_url TEXT NOT NULL DEFAULT 'https://i.weread.qq.com/api/agent/gateway',
      weread_user_name TEXT NOT NULL DEFAULT '',
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL
    );

    CREATE TABLE IF NOT EXISTS sessions (
      token_hash TEXT PRIMARY KEY,
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      device_name TEXT NOT NULL DEFAULT '',
      created_at INTEGER NOT NULL,
      expires_at INTEGER NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_sessions_user ON sessions(user_id);

    CREATE TABLE IF NOT EXISTS books (
      id TEXT PRIMARY KEY,
      title TEXT NOT NULL,
      author TEXT NOT NULL,
      translator TEXT NOT NULL DEFAULT '',
      publisher TEXT NOT NULL DEFAULT '馆藏上传',
      words TEXT NOT NULL DEFAULT '—',
      category TEXT NOT NULL DEFAULT '文学',
      kicker TEXT NOT NULL DEFAULT 'LIBRARY EDITION',
      intro TEXT NOT NULL DEFAULT '',
      format TEXT NOT NULL DEFAULT 'EPUB',
      chapter_count INTEGER NOT NULL DEFAULT 1,
      coread_featured INTEGER NOT NULL DEFAULT 0,
      weread_book_id TEXT,
      file_name TEXT,
      file_size INTEGER NOT NULL DEFAULT 0,
      file_sha256 TEXT NOT NULL DEFAULT '',
      cover_filename TEXT,
      uploaded_by TEXT REFERENCES users(id) ON DELETE SET NULL,
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_books_category ON books(category);

    -- Shared book reviews are separate from chapter annotations and co-reading discussions.
    -- Additive migration for existing deployments; existing books/users and reading state remain intact.
    CREATE TABLE IF NOT EXISTS book_reviews (
      id TEXT PRIMARY KEY,
      book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      kind TEXT NOT NULL CHECK (kind IN ('short', 'long')),
      title TEXT NOT NULL DEFAULT '',
      content TEXT NOT NULL,
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_book_reviews_book_order ON book_reviews(book_id, updated_at DESC, created_at DESC, id DESC);
    CREATE INDEX IF NOT EXISTS idx_book_reviews_book_kind ON book_reviews(book_id, kind, updated_at DESC, created_at DESC, id DESC);

    CREATE TABLE IF NOT EXISTS user_books (
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
      in_shelf INTEGER NOT NULL DEFAULT 1,
      current_chapter INTEGER NOT NULL DEFAULT 0,
      current_char_offset INTEGER NOT NULL DEFAULT 0,
      progress REAL NOT NULL DEFAULT 0,
      weread_progress REAL NOT NULL DEFAULT 0,
      weread_chapter_title TEXT,
      weread_sync_at TEXT,
      last_read_at INTEGER NOT NULL DEFAULT 0,
      updated_at INTEGER NOT NULL,
      PRIMARY KEY (user_id, book_id)
    );

    CREATE TABLE IF NOT EXISTS annotations (
      id TEXT PRIMARY KEY,
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
      chapter_index INTEGER NOT NULL,
      chapter_title TEXT NOT NULL,
      start_offset INTEGER NOT NULL,
      end_offset INTEGER NOT NULL,
      quote_text TEXT NOT NULL,
      note_text TEXT NOT NULL DEFAULT '',
      style_key TEXT NOT NULL DEFAULT 'wave',
      color_key TEXT NOT NULL DEFAULT 'lamp',
      source TEXT NOT NULL DEFAULT 'LOCAL',
      created_at INTEGER NOT NULL,
      updated_at INTEGER NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_annotations_user_book ON annotations(user_id, book_id, chapter_index);

    CREATE TABLE IF NOT EXISTS bookmarks (
      id TEXT PRIMARY KEY,
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
      chapter_index INTEGER NOT NULL,
      chapter_title TEXT NOT NULL,
      char_offset INTEGER NOT NULL,
      excerpt TEXT NOT NULL,
      created_at INTEGER NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_bookmarks_user_book ON bookmarks(user_id, book_id);

    CREATE TABLE IF NOT EXISTS daily_reading_stats (
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      date_key TEXT NOT NULL,
      reader_seconds INTEGER NOT NULL DEFAULT 0,
      weread_seconds INTEGER NOT NULL DEFAULT 0,
      updated_at INTEGER NOT NULL,
      PRIMARY KEY (user_id, date_key)
    );

    CREATE TABLE IF NOT EXISTS book_reading_stats (
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
      reader_seconds INTEGER NOT NULL DEFAULT 0,
      weread_seconds INTEGER NOT NULL DEFAULT 0,
      updated_at INTEGER NOT NULL,
      PRIMARY KEY (user_id, book_id)
    );

    CREATE TABLE IF NOT EXISTS weread_book_daily (
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
      date_key TEXT NOT NULL,
      weread_seconds INTEGER NOT NULL DEFAULT 0,
      updated_at INTEGER NOT NULL,
      PRIMARY KEY (user_id, book_id, date_key)
    );

    -- New true per-day device reports. No book FK: a catalogue deletion must
    -- not erase the authenticated reader's dated historical record.
    CREATE TABLE IF NOT EXISTS reader_book_daily (
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      book_id TEXT NOT NULL, date_key TEXT NOT NULL,
      reader_seconds INTEGER NOT NULL DEFAULT 0, updated_at INTEGER NOT NULL,
      PRIMARY KEY (user_id, book_id, date_key)
    );
    CREATE INDEX IF NOT EXISTS idx_reader_book_day ON reader_book_daily(user_id,date_key);
    CREATE TABLE IF NOT EXISTS reading_history_book_metadata (
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      book_id TEXT NOT NULL, title TEXT, author TEXT, weread_book_id TEXT,
      PRIMARY KEY(user_id,book_id)
    );
    CREATE INDEX IF NOT EXISTS idx_weread_book_day ON weread_book_daily(user_id,date_key);

    -- Preserve reading provenance if an administrator truly removes a catalogue book.
    -- These archived rows are deliberately independent of the catalogue FK and never
    -- participate in the current-shelf total or public book lookup.
    CREATE TABLE IF NOT EXISTS archived_book_reading_stats (
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      book_id TEXT NOT NULL,
      reader_seconds INTEGER NOT NULL DEFAULT 0,
      weread_seconds INTEGER NOT NULL DEFAULT 0,
      updated_at INTEGER NOT NULL,
      PRIMARY KEY (user_id, book_id)
    );
    CREATE TABLE IF NOT EXISTS archived_weread_book_daily (
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      book_id TEXT NOT NULL,
      date_key TEXT NOT NULL,
      weread_seconds INTEGER NOT NULL DEFAULT 0,
      updated_at INTEGER NOT NULL,
      PRIMARY KEY (user_id, book_id, date_key)
    );
    CREATE TRIGGER IF NOT EXISTS preserve_book_reading_history BEFORE DELETE ON books
    BEGIN
      INSERT INTO archived_book_reading_stats(user_id, book_id, reader_seconds, weread_seconds, updated_at)
        SELECT user_id, book_id, reader_seconds, weread_seconds, updated_at FROM book_reading_stats WHERE book_id = OLD.id
        ON CONFLICT(user_id, book_id) DO UPDATE SET
          reader_seconds = MAX(reader_seconds, excluded.reader_seconds),
          weread_seconds = MAX(weread_seconds, excluded.weread_seconds), updated_at = MAX(updated_at, excluded.updated_at);
      INSERT INTO archived_weread_book_daily(user_id, book_id, date_key, weread_seconds, updated_at)
        SELECT user_id, book_id, date_key, weread_seconds, updated_at FROM weread_book_daily WHERE book_id = OLD.id
        ON CONFLICT(user_id, book_id, date_key) DO UPDATE SET
          weread_seconds = MAX(weread_seconds, excluded.weread_seconds), updated_at = MAX(updated_at, excluded.updated_at);
    END;

    CREATE TRIGGER IF NOT EXISTS preserve_reading_history_metadata BEFORE DELETE ON books
    BEGIN
      INSERT INTO reading_history_book_metadata(user_id,book_id,title,author,weread_book_id)
        SELECT user_id,OLD.id,OLD.title,OLD.author,OLD.weread_book_id FROM (
          SELECT user_id FROM book_reading_stats WHERE book_id=OLD.id
          UNION SELECT user_id FROM reader_book_daily WHERE book_id=OLD.id
          UNION SELECT user_id FROM weread_book_daily WHERE book_id=OLD.id
        )
        WHERE 1 ON CONFLICT(user_id,book_id) DO UPDATE SET
          title=excluded.title,author=excluded.author,
          weread_book_id=COALESCE(reading_history_book_metadata.weread_book_id,excluded.weread_book_id);
    END;

    CREATE TABLE IF NOT EXISTS coread_annotations (
      id TEXT PRIMARY KEY,
      book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      chapter_index INTEGER NOT NULL,
      chapter_title TEXT NOT NULL,
      start_offset INTEGER NOT NULL,
      end_offset INTEGER NOT NULL,
      quote_text TEXT NOT NULL,
      thought_text TEXT NOT NULL,
      is_spoiler INTEGER NOT NULL DEFAULT 0,
      created_at INTEGER NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_coread_book_ch ON coread_annotations(book_id, chapter_index);

    CREATE TABLE IF NOT EXISTS coread_replies (
      id TEXT PRIMARY KEY,
      annotation_id TEXT NOT NULL REFERENCES coread_annotations(id) ON DELETE CASCADE,
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      content TEXT NOT NULL,
      created_at INTEGER NOT NULL
    );

    CREATE INDEX IF NOT EXISTS idx_coread_reply_ann ON coread_replies(annotation_id);

    CREATE TABLE IF NOT EXISTS coread_rounds (
      id TEXT PRIMARY KEY,
      book_id TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
      round_number INTEGER NOT NULL,
      title TEXT NOT NULL,
      initiator_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      status TEXT NOT NULL DEFAULT 'ACTIVE',
      started_at INTEGER NOT NULL,
      finished_at INTEGER
    );

    CREATE TABLE IF NOT EXISTS friend_blocks (owner TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, peer TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, PRIMARY KEY(owner,peer), CHECK(owner<>peer));
    CREATE TABLE IF NOT EXISTS direct_messages (id INTEGER PRIMARY KEY AUTOINCREMENT, sender TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, recipient TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, content TEXT NOT NULL, created_at INTEGER NOT NULL, seen INTEGER NOT NULL DEFAULT 0, CHECK(sender<>recipient));
    CREATE INDEX IF NOT EXISTS idx_conversation ON direct_messages(sender,recipient,id);
    CREATE TABLE IF NOT EXISTS reading_receipts (user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE, book_id TEXT NOT NULL, operation TEXT NOT NULL, PRIMARY KEY(user_id,book_id,operation));
    CREATE INDEX IF NOT EXISTS idx_direct_messages_recipient ON direct_messages(recipient, seen, sender);
    CREATE INDEX IF NOT EXISTS idx_coread_rounds_book ON coread_rounds(book_id);

    CREATE TABLE IF NOT EXISTS coread_round_participants (
      round_id TEXT NOT NULL REFERENCES coread_rounds(id) ON DELETE CASCADE,
      user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      joined_at INTEGER NOT NULL,
      PRIMARY KEY (round_id, user_id)
    );
  `);
  db.exec("CREATE INDEX IF NOT EXISTS idx_coread_round_participants_user ON coread_round_participants(user_id, round_id)");
  // Legacy annotation IDs were globally unique. WeRead's deterministic ID is
  // often identical for two accounts reading the same edition; the old upsert
  // silently lost the second account's note. Keep physical keys and backfill
  // an independent, exact owner/book-scoped client identifier.
  withTransaction(db, () => {
    const columns = db.prepare("PRAGMA table_info(annotations)").all() as unknown as { name: string }[];
    if (!columns.some(column => column.name === "client_annotation_id"))
      db.exec("ALTER TABLE annotations ADD COLUMN client_annotation_id TEXT");
    db.exec("UPDATE annotations SET client_annotation_id=id WHERE client_annotation_id IS NULL");
    db.exec("CREATE UNIQUE INDEX IF NOT EXISTS idx_annotation_client_identity ON annotations(user_id,book_id,client_annotation_id)");
  });
  // v1 receipts referenced books(id) and blocked valid reading-time retries when
  // a catalogue book was removed. SQLite cannot drop an FK in place cheaply.
  const receiptFks = db.prepare("PRAGMA foreign_key_list(reading_receipts)").all() as unknown as { table: string }[];
  if (receiptFks.some(fk => fk.table === "books")) {
    withTransaction(db, () => {
      db.exec("ALTER TABLE reading_receipts RENAME TO reading_receipts_with_fk");
      db.exec(`CREATE TABLE reading_receipts (
        user_id TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
        book_id TEXT NOT NULL,
        operation TEXT NOT NULL,
        PRIMARY KEY(user_id,book_id,operation)
      )`);
      db.exec("INSERT OR IGNORE INTO reading_receipts SELECT user_id, book_id, operation FROM reading_receipts_with_fk");
      db.exec("DROP TABLE reading_receipts_with_fk");
    });
  }
}

export function withTransaction<T>(db: DatabaseSync, fn: () => T): T {
  db.exec("BEGIN IMMEDIATE;");
  try {
    const out = fn();
    db.exec("COMMIT;");
    return out;
  } catch (err) {
    try {
      db.exec("ROLLBACK;");
    } catch {
      // ignore rollback failure if connection closed
    }
    throw err;
  }
}

export function hotBackupSqlite(db: DatabaseSync, destPath: string): void {
  const resolved = path.resolve(destPath);
  fs.mkdirSync(path.dirname(resolved), { recursive: true });
  if (fs.existsSync(resolved)) fs.unlinkSync(resolved);
  const escaped = resolved.replace(/'/g, "''");
  db.exec(`VACUUM INTO '${escaped}';`);
}
