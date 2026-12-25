import { sqliteTable, text, integer, blob, primaryKey, index } from "drizzle-orm/sqlite-core";

export const users = sqliteTable("users", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  username: text("username").notNull().unique(),
  passwordHash: text("password_hash").notNull(),
  displayName: text("display_name").notNull(),
  initial: text("initial").notNull(),
  color: text("color", { enum: ["maple", "lamp"] }).notNull(),
  accentColor: text("accent_color"),
  motto: text("motto"),
  avatarUrl: text("avatar_url"),
  failedLogins: integer("failed_logins").notNull().default(0),
  lockedUntil: text("locked_until"),
  createdAt: text("created_at").notNull(),
});

export const sessions = sqliteTable("sessions", {
  id: text("id").primaryKey(),
  userId: integer("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  expiresAt: text("expires_at").notNull(),
  createdAt: text("created_at").notNull(),
  userAgent: text("user_agent"),
});

export const wereadConnections = sqliteTable("weread_connections", {
  userId: integer("user_id").primaryKey().references(() => users.id, { onDelete: "cascade" }),
  mode: text("mode", { enum: ["server_key", "push"] }).notNull().default("server_key"),
  keyCiphertext: blob("key_ciphertext", { mode: "buffer" }),
  keyIv: blob("key_iv", { mode: "buffer" }),
  keyTag: blob("key_tag", { mode: "buffer" }),
  keyLast4: text("key_last4"),
  pushTokenHash: text("push_token_hash"),
  wereadVid: text("weread_vid"),
  wereadName: text("weread_name"),
  wereadAvatar: text("weread_avatar"),
  status: text("status", { enum: ["active", "invalid", "disconnected"] }).notNull().default("active"),
  lastOkAt: text("last_ok_at"),
  lastErrorAt: text("last_error_at"),
  lastError: text("last_error"),
  connectedAt: text("connected_at").notNull(),
});

export const rounds = sqliteTable("rounds", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  seq: integer("seq").notNull().unique(),
  title: text("title").notNull(),
  author: text("author"),
  translator: text("translator"),
  titleOriginal: text("title_original"),
  intro: text("intro"),
  coverUrl: text("cover_url"),
  wordCount: integer("word_count"),
  publisher: text("publisher"),
  rating: integer("rating"),
  spineColor: text("spine_color"),
  heroImage: text("hero_image"),
  plannedStart: text("planned_start").notNull(),
  plannedEnd: text("planned_end"),
  discussDay: text("discuss_day"),
  status: text("status", { enum: ["planned", "active", "finished"] }).notNull().default("planned"),
  startedAt: text("started_at"),
  finishedAt: text("finished_at"),
  createdBy: integer("created_by").references(() => users.id),
  createdAt: text("created_at").notNull(),
});

export const roundParticipants = sqliteTable(
  "round_participants",
  {
    roundId: integer("round_id").notNull().references(() => rounds.id, { onDelete: "cascade" }),
    userId: integer("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
    bookId: text("book_id"),
    readerLink: text("reader_link"),
    chaptersJson: text("chapters_json"),
    chaptersSynckey: integer("chapters_synckey"),
    finalProgress: integer("final_progress"),
    finalReadSeconds: integer("final_read_seconds"),
    finishedAt: text("finished_at"),
    autoImportThoughts: integer("auto_import_thoughts").notNull().default(1),
  },
  (t) => [primaryKey({ columns: [t.roundId, t.userId] })],
);

export const progressSnapshots = sqliteTable(
  "progress_snapshots",
  {
    id: integer("id").primaryKey({ autoIncrement: true }),
    roundId: integer("round_id").notNull(),
    userId: integer("user_id").notNull(),
    syncRunId: integer("sync_run_id"),
    fetchedAt: text("fetched_at").notNull(),
    progress: integer("progress").notNull().default(0),
    chapterUid: integer("chapter_uid"),
    chapterOffset: integer("chapter_offset"),
    chapterTitle: text("chapter_title"),
    recordReadingTime: integer("record_reading_time").notNull().default(0),
    wereadUpdateTime: integer("weread_update_time"),
    finishTime: integer("finish_time"),
    isStartReading: integer("is_start_reading").notNull().default(0),
  },
  (t) => [index("snap_round_user").on(t.roundId, t.userId, t.fetchedAt)],
);

export const dailyStats = sqliteTable(
  "daily_stats",
  {
    roundId: integer("round_id").notNull(),
    userId: integer("user_id").notNull(),
    day: text("day").notNull(),
    readSeconds: integer("read_seconds").notNull().default(0),
    readSecondsSource: text("read_seconds_source", { enum: ["readinfo", "derived"] }).notNull().default("derived"),
    progressEnd: integer("progress_end").notNull().default(0),
    progressDelta: integer("progress_delta").notNull().default(0),
    chapterEndTitle: text("chapter_end_title"),
    updatedAt: text("updated_at").notNull(),
  },
  (t) => [primaryKey({ columns: [t.roundId, t.userId, t.day] })],
);

export const wereadHighlights = sqliteTable(
  "weread_highlights",
  {
    bookmarkId: text("bookmark_id").primaryKey(),
    roundId: integer("round_id").notNull(),
    userId: integer("user_id").notNull(),
    bookId: text("book_id"),
    chapterUid: integer("chapter_uid"),
    chapterTitle: text("chapter_title"),
    markText: text("mark_text").notNull(),
    range: text("range"),
    createdAtWr: integer("created_at_wr").notNull(),
    day: text("day").notNull(),
    hidden: integer("hidden").notNull().default(0),
    removedAt: text("removed_at"),
  },
  (t) => [index("hl_round_day").on(t.roundId, t.day)],
);

export const wereadThoughts = sqliteTable(
  "weread_thoughts",
  {
    reviewId: text("review_id").primaryKey(),
    roundId: integer("round_id").notNull(),
    userId: integer("user_id").notNull(),
    bookId: text("book_id"),
    content: text("content").notNull(),
    abstract: text("abstract"),
    range: text("range"),
    chapterUid: integer("chapter_uid"),
    chapterName: text("chapter_name"),
    star: integer("star"),
    createdAtWr: integer("created_at_wr").notNull(),
    day: text("day").notNull(),
    hidden: integer("hidden").notNull().default(0),
    removedAt: text("removed_at"),
  },
  (t) => [index("th_round_day").on(t.roundId, t.day)],
);

export const comments = sqliteTable(
  "comments",
  {
    id: integer("id").primaryKey({ autoIncrement: true }),
    roundId: integer("round_id").notNull(),
    userId: integer("user_id").notNull(),
    day: text("day").notNull(),
    tag: text("tag").notNull().default("thought"),
    body: text("body").notNull(),
    quoteType: text("quote_type", { enum: ["highlight", "thought", "comment"] }),
    quoteId: text("quote_id"),
    parentType: text("parent_type", { enum: ["comment", "highlight", "thought"] }),
    parentId: text("parent_id"),
    spoilerProgress: integer("spoiler_progress"),
    createdAt: text("created_at").notNull(),
    editedAt: text("edited_at"),
    deletedAt: text("deleted_at"),
  },
  (t) => [index("cm_round_day").on(t.roundId, t.day)],
);

export const syncRuns = sqliteTable("sync_runs", {
  id: integer("id").primaryKey({ autoIncrement: true }),
  trigger: text("trigger", { enum: ["cron", "manual", "stale", "push", "finish"] }).notNull(),
  roundId: integer("round_id"),
  userId: integer("user_id"),
  startedAt: text("started_at").notNull(),
  finishedAt: text("finished_at"),
  status: text("status", { enum: ["running", "ok", "partial", "failed"] }).notNull().default("running"),
  requestCount: integer("request_count").notNull().default(0),
  errorCode: text("error_code"),
  errorMessage: text("error_message"),
});

export type User = typeof users.$inferSelect;
export type Round = typeof rounds.$inferSelect;
export type Participant = typeof roundParticipants.$inferSelect;
export type Snapshot = typeof progressSnapshots.$inferSelect;
export type DailyStat = typeof dailyStats.$inferSelect;
export type Highlight = typeof wereadHighlights.$inferSelect;
export type Thought = typeof wereadThoughts.$inferSelect;
export type Comment = typeof comments.$inferSelect;
export type SyncRun = typeof syncRuns.$inferSelect;
export type Connection = typeof wereadConnections.$inferSelect;
