import {
  HttpError,
  dateKeyShanghai,
  readJsonBody,
  requireAuth,
  sendEmpty,
  sendJson,
  shiftDateKey,
  asTrimmedString,
} from "../http.ts";
import type { RouteContext } from "../http.ts";
import { randomId } from "../crypto.ts";
import { withTransaction } from "../db.ts";

function ensureBookExists(ctx: RouteContext, bookId: string): void {
  const row = ctx.db.prepare("SELECT id FROM books WHERE id = ?").get(bookId);
  if (!row) throw new HttpError(404, "not_found", "未找到该书籍");
}

export async function handleUpdateShelf(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  ensureBookExists(ctx, bookId);
  const body = await readJsonBody(ctx.req);
  const inShelf = body.inShelf ? 1 : 0;
  const now = Date.now();

  ctx.db
    .prepare(
      `INSERT INTO user_books (user_id, book_id, in_shelf, updated_at)
       VALUES (?, ?, ?, ?)
       ON CONFLICT(user_id, book_id) DO UPDATE SET in_shelf = excluded.in_shelf`
    )
    .run(auth.user.id, bookId, inShelf, now);

  sendJson(ctx.res, 200, { bookId, inShelf: inShelf === 1 }, ctx.config);
}

export async function handleUpdateProgress(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  ensureBookExists(ctx, bookId);
  const body = await readJsonBody(ctx.req);
  const now = typeof body.updatedAt === "number" && Number.isFinite(body.updatedAt) && body.updatedAt > 0
    ? Math.floor(body.updatedAt)
    : Date.now();

  const existing = ctx.db
    .prepare("SELECT * FROM user_books WHERE user_id = ? AND book_id = ?")
    .get(auth.user.id, bookId) as
    | {
        in_shelf: number;
        current_chapter: number;
        current_char_offset: number;
        progress: number;
        weread_progress: number;
        weread_chapter_title: string | null;
        weread_sync_at: string | null;
        last_read_at: number;
      }
    | undefined;

  const currentChapter =
    typeof body.currentChapter === "number" ? Math.max(0, Math.floor(body.currentChapter)) : existing?.current_chapter ?? 0;
  const currentCharOffset =
    typeof body.currentCharOffset === "number"
      ? Math.max(0, Math.floor(body.currentCharOffset))
      : existing?.current_char_offset ?? 0;
  const progress =
    typeof body.progress === "number" ? Math.min(100, Math.max(0, body.progress)) : existing?.progress ?? 0;
  const wereadProgress =
    typeof body.wereadProgress === "number"
      ? Math.min(100, Math.max(0, body.wereadProgress))
      : existing?.weread_progress ?? 0;
  const wereadChapterTitle =
    body.wereadChapterTitle !== undefined
      ? asTrimmedString(body.wereadChapterTitle) || null
      : existing?.weread_chapter_title ?? null;
  const wereadSyncAt =
    body.wereadSyncAt !== undefined
      ? asTrimmedString(body.wereadSyncAt) || null
      : existing?.weread_sync_at ?? null;
  const inShelf = typeof body.inShelf === "boolean" ? (body.inShelf ? 1 : 0) : existing?.in_shelf ?? 1;

  ctx.db
    .prepare(
      `INSERT INTO user_books (
         user_id, book_id, in_shelf, current_chapter, current_char_offset,
         progress, weread_progress, weread_chapter_title, weread_sync_at, last_read_at, updated_at
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(user_id, book_id) DO UPDATE SET
         in_shelf = excluded.in_shelf,
         current_chapter = excluded.current_chapter,
         current_char_offset = excluded.current_char_offset,
         progress = excluded.progress,
         weread_progress = excluded.weread_progress,
         weread_chapter_title = excluded.weread_chapter_title,
         weread_sync_at = excluded.weread_sync_at,
         last_read_at = excluded.last_read_at,
         updated_at = excluded.updated_at
       WHERE excluded.updated_at >= user_books.updated_at`
    )
    .run(
      auth.user.id,
      bookId,
      inShelf,
      currentChapter,
      currentCharOffset,
      progress,
      wereadProgress,
      wereadChapterTitle,
      wereadSyncAt,
      now,
      now
    );

  sendJson(
    ctx.res,
    200,
    {
      bookId,
      inShelf: inShelf === 1,
      currentChapter,
      currentCharOffset,
      progress,
      wereadProgress,
      wereadChapterTitle,
      wereadSyncAt,
      lastReadAt: now,
    },
    ctx.config
  );
}

interface AnnotationRow {
  id: string;
  client_annotation_id: string | null;
  book_id: string;
  chapter_index: number;
  chapter_title: string;
  start_offset: number;
  end_offset: number;
  quote_text: string;
  note_text: string;
  style_key: string;
  color_key: string;
  source: string;
  created_at: number;
  updated_at: number;
}

function serializeAnnotation(r: AnnotationRow) {
  return {
    id: r.client_annotation_id || r.id,
    bookId: r.book_id,
    chapterIndex: r.chapter_index,
    chapterTitle: r.chapter_title,
    startOffset: r.start_offset,
    endOffset: r.end_offset,
    quoteText: r.quote_text,
    noteText: r.note_text,
    style: r.style_key,
    color: r.color_key,
    source: r.source,
    createdAt: r.created_at,
    updatedAt: r.updated_at,
  };
}

export async function handleListAnnotations(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  ensureBookExists(ctx, bookId);
  const rows = ctx.db
    .prepare(
      `SELECT * FROM annotations
       WHERE user_id = ? AND book_id = ?
       ORDER BY chapter_index ASC, start_offset ASC`
    )
    .all(auth.user.id, bookId) as unknown as AnnotationRow[];
  sendJson(ctx.res, 200, { annotations: rows.map(serializeAnnotation) }, ctx.config);
}

export async function handleUpsertAnnotations(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  ensureBookExists(ctx, bookId);
  const body = await readJsonBody(ctx.req, 4 * 1024 * 1024);

  const items = Array.isArray(body.annotations)
    ? (body.annotations as Record<string, unknown>[])
    : body.quoteText
      ? [body]
      : [];
  const replaceWeRead = body.replaceWeRead === true;
  const now = Date.now();

  withTransaction(ctx.db, () => {
    if (replaceWeRead) {
      ctx.db
        .prepare("DELETE FROM annotations WHERE user_id = ? AND book_id = ? AND source = 'WEREAD'")
        .run(auth.user.id, bookId);
    }

    const stmt = ctx.db.prepare(
      `INSERT INTO annotations (
         id, client_annotation_id, user_id, book_id, chapter_index, chapter_title, start_offset, end_offset,
         quote_text, note_text, style_key, color_key, source, created_at, updated_at
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(user_id,book_id,client_annotation_id) DO UPDATE SET
         chapter_index = excluded.chapter_index,
         chapter_title = excluded.chapter_title,
         start_offset = excluded.start_offset,
         end_offset = excluded.end_offset,
         quote_text = excluded.quote_text,
         note_text = excluded.note_text,
         style_key = excluded.style_key,
         color_key = excluded.color_key,
         source = excluded.source,
         updated_at = excluded.updated_at
       WHERE annotations.user_id = excluded.user_id AND excluded.updated_at >= annotations.updated_at`
    );

    for (const item of items) {
      const id = asTrimmedString(item.id) || randomId("ann");
      const chapterIndex = typeof item.chapterIndex === "number" ? Math.floor(item.chapterIndex) : 0;
      const chapterTitle = asTrimmedString(item.chapterTitle);
      const startOffset = typeof item.startOffset === "number" ? Math.floor(item.startOffset) : -1;
      const endOffset = typeof item.endOffset === "number" ? Math.floor(item.endOffset) : -1;
      const quoteText = asTrimmedString(item.quoteText);
      const noteText = asTrimmedString(item.noteText);
      const styleKey = asTrimmedString(item.style) || "wave";
      const colorKey = asTrimmedString(item.color) || "lamp";
      const source = (asTrimmedString(item.source) || "LOCAL").toUpperCase();
      const createdAt = typeof item.createdAt === "number" && item.createdAt > 0 ? Math.floor(item.createdAt) : now;
      const updatedAt = typeof item.updatedAt === "number" && item.updatedAt > 0
        ? Math.floor(item.updatedAt)
        : now;
      // A standalone imported thought has no source quotation. Only allow
      // this exact unanchored WeRead form, never invent a quote or anchor.
      if (!quoteText && !(source === "WEREAD" && noteText && chapterIndex < 0 && startOffset < 0 && endOffset < 0)) continue;
      if (source !== "LOCAL" && source !== "WEREAD") continue;

      stmt.run(
        randomId("ann_storage"),
        id,
        auth.user.id,
        bookId,
        chapterIndex,
        chapterTitle,
        startOffset,
        endOffset,
        quoteText,
        noteText,
        styleKey,
        colorKey,
        source,
        createdAt,
        updatedAt
      );
    }
  });

  const rows = ctx.db
    .prepare(
      `SELECT * FROM annotations
       WHERE user_id = ? AND book_id = ?
       ORDER BY chapter_index ASC, start_offset ASC`
    )
    .all(auth.user.id, bookId) as unknown as AnnotationRow[];

  sendJson(ctx.res, 200, { annotations: rows.map(serializeAnnotation) }, ctx.config);
}

export async function handleDeleteAnnotation(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  const annId = ctx.params.annId ?? "";
  ctx.db
    .prepare("DELETE FROM annotations WHERE client_annotation_id = ? AND book_id = ? AND user_id = ?")
    .run(annId, bookId, auth.user.id);
  sendEmpty(ctx.res, 204, ctx.config);
}

export async function handleListBookmarks(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  ensureBookExists(ctx, bookId);
  const rows = ctx.db
    .prepare(
      `SELECT id, book_id, chapter_index, chapter_title, char_offset, excerpt, created_at
       FROM bookmarks WHERE user_id = ? AND book_id = ? ORDER BY created_at DESC`
    )
    .all(auth.user.id, bookId) as unknown as {
      id: string;
      book_id: string;
      chapter_index: number;
      chapter_title: string;
      char_offset: number;
      excerpt: string;
      created_at: number;
    }[];

  sendJson(
    ctx.res,
    200,
    {
      bookmarks: rows.map((r) => ({
        id: r.id,
        bookId: r.book_id,
        chapterIndex: r.chapter_index,
        chapterTitle: r.chapter_title,
        charOffset: r.char_offset,
        excerpt: r.excerpt,
        createdAt: r.created_at,
      })),
    },
    ctx.config
  );
}

export async function handleCreateBookmark(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  ensureBookExists(ctx, bookId);
  const body = await readJsonBody(ctx.req);

  const id = asTrimmedString(body.id) || randomId("bm");
  const chapterIndex = typeof body.chapterIndex === "number" ? Math.max(0, Math.floor(body.chapterIndex)) : 0;
  const chapterTitle = asTrimmedString(body.chapterTitle);
  const charOffset = typeof body.charOffset === "number" ? Math.max(0, Math.floor(body.charOffset)) : 0;
  const excerpt = asTrimmedString(body.excerpt) || chapterTitle;
  const now = Date.now();

  ctx.db
    .prepare(
      `INSERT INTO bookmarks (id, user_id, book_id, chapter_index, chapter_title, char_offset, excerpt, created_at)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(id) DO UPDATE SET
         chapter_index = excluded.chapter_index,
         chapter_title = excluded.chapter_title,
         char_offset = excluded.char_offset,
         excerpt = excluded.excerpt
       WHERE bookmarks.user_id = excluded.user_id`
    )
    .run(id, auth.user.id, bookId, chapterIndex, chapterTitle, charOffset, excerpt.slice(0, 300), now);

  sendJson(
    ctx.res,
    201,
    { bookmark: { id, bookId, chapterIndex, chapterTitle, charOffset, excerpt, createdAt: now } },
    ctx.config
  );
}

export async function handleDeleteBookmark(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  const bmId = ctx.params.bmId ?? "";
  ctx.db
    .prepare("DELETE FROM bookmarks WHERE id = ? AND book_id = ? AND user_id = ?")
    .run(bmId, bookId, auth.user.id);
  sendEmpty(ctx.res, 204, ctx.config);
}

/**
 * 双源阅读时长分桶上报：
 * - readerDeltaSeconds 只累加 reader_seconds（本机活跃心跳）
 * - totalWeReadSeconds + wereadDailyMap 只更新 weread_seconds（微信读书同步）
 * 严格互不覆盖！
 */
function validDateKey(value: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value) || value.startsWith("0000")) return false;
  const parsed = new Date(value + "T00:00:00Z");
  return Number.isFinite(parsed.getTime()) && parsed.toISOString().slice(0,10) === value;
}

export async function handleRecordReadingStats(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const body = await readJsonBody(ctx.req);
  const bookId = asTrimmedString(body.bookId);
  if (!bookId) throw new HttpError(400, "missing_book_id", "缺少 bookId");
  ensureBookExists(ctx, bookId);

  const now = Date.now();
  const readerDelta =
    typeof body.readerDeltaSeconds === "number" && body.readerDeltaSeconds > 0
      ? Math.min(3600, Math.floor(body.readerDeltaSeconds))
      : 0;
  const readerDateKey = asTrimmedString(body.dateKey) || dateKeyShanghai(now);
  if (!validDateKey(readerDateKey)) throw new HttpError(400,"invalid_date","阅读日期无效");

  const totalWeRead =
    typeof body.totalWeReadSeconds === "number" && body.totalWeReadSeconds >= 0
      ? Math.floor(body.totalWeReadSeconds)
      : null;
  const wereadDailyRaw =
    body.wereadDailyMap && typeof body.wereadDailyMap === "object" && !Array.isArray(body.wereadDailyMap)
      ? (body.wereadDailyMap as Record<string, unknown>)
      : null;

  const edition = asTrimmedString(body.wereadBookId);
  const switching = body.switchEdition === true;
  if (switching && (!edition || !wereadDailyRaw)) {
    throw new HttpError(400, "invalid_edition", "缺少要切换的版本或记录");
  }
  withTransaction(ctx.db, () => {
    const operation=asTrimmedString(body.operationId);
    if(operation && readerDelta>0) {
      if(operation.length>100) throw new HttpError(400,"operation","记录标识过长");
      const receipt=ctx.db.prepare("INSERT OR IGNORE INTO reading_receipts VALUES(?,?,?)").run(auth.user.id,bookId,operation);
      if(!receipt.changes) return;
    }
    if (readerDelta > 0 || totalWeRead !== null || wereadDailyRaw !== null) {
      ctx.db.prepare(`INSERT INTO reading_history_book_metadata(user_id,book_id,title,author,weread_book_id)
        SELECT ?,id,title,author,weread_book_id FROM books WHERE id=?
        ON CONFLICT(user_id,book_id) DO UPDATE SET title=excluded.title,author=excluded.author,
          weread_book_id=COALESCE(reading_history_book_metadata.weread_book_id,excluded.weread_book_id)`).run(auth.user.id,bookId);
    }
    const affectedDates = new Set<string>();
    if (switching) {
      // Only the authenticated reader's import changes. Never edit the shared catalogue.
      const args = [auth.user.id, bookId] as const;
      const oldDays = ctx.db.prepare("SELECT date_key,weread_seconds FROM weread_book_daily WHERE user_id=? AND book_id=?")
        .all(...args) as unknown as { date_key: string; weread_seconds: number }[];
      const subtract = ctx.db.prepare(`UPDATE daily_reading_stats SET weread_seconds=MAX(0,weread_seconds-?)
        WHERE user_id=? AND date_key=?`);
      for (const row of oldDays) {
        subtract.run(row.weread_seconds, auth.user.id, row.date_key);
        affectedDates.add(row.date_key);
      }
      ctx.db.prepare("DELETE FROM weread_book_daily WHERE user_id=? AND book_id=?").run(...args);
      ctx.db.prepare("UPDATE book_reading_stats SET weread_seconds=0 WHERE user_id=? AND book_id=?").run(...args);
      ctx.db.prepare("UPDATE user_books SET weread_progress=0,weread_chapter_title=NULL,weread_sync_at=NULL WHERE user_id=? AND book_id=?").run(...args);
    }
    if (edition && (totalWeRead !== null || wereadDailyRaw !== null)) {
      ctx.db.prepare("UPDATE reading_history_book_metadata SET weread_book_id=? WHERE user_id=? AND book_id=?")
        .run(edition, auth.user.id, bookId);
    }
    if (readerDelta > 0) {
      ctx.db.prepare(`INSERT INTO reader_book_daily(user_id,book_id,date_key,reader_seconds,updated_at)
        VALUES(?,?,?,?,?) ON CONFLICT(user_id,book_id,date_key) DO UPDATE SET
          reader_seconds=reader_seconds+excluded.reader_seconds,updated_at=excluded.updated_at`)
        .run(auth.user.id,bookId,readerDateKey,readerDelta,now);
      ctx.db
        .prepare(
          `INSERT INTO daily_reading_stats (user_id, date_key, reader_seconds, weread_seconds, updated_at)
           VALUES (?, ?, ?, 0, ?)
           ON CONFLICT(user_id, date_key) DO UPDATE SET
             reader_seconds = reader_seconds + excluded.reader_seconds,
             updated_at = excluded.updated_at`
        )
        .run(auth.user.id, readerDateKey, readerDelta, now);

      ctx.db
        .prepare(
          `INSERT INTO book_reading_stats (user_id, book_id, reader_seconds, weread_seconds, updated_at)
           VALUES (?, ?, ?, 0, ?)
           ON CONFLICT(user_id, book_id) DO UPDATE SET
             reader_seconds = reader_seconds + excluded.reader_seconds,
             updated_at = excluded.updated_at`
        )
        .run(auth.user.id, bookId, readerDelta, now);
    }

    if (totalWeRead !== null) {
      ctx.db
        .prepare(
          `INSERT INTO book_reading_stats (user_id, book_id, reader_seconds, weread_seconds, updated_at)
           VALUES (?, ?, 0, ?, ?)
           ON CONFLICT(user_id, book_id) DO UPDATE SET
             weread_seconds = MAX(weread_seconds, excluded.weread_seconds),
             updated_at = excluded.updated_at`
        )
        .run(auth.user.id, bookId, totalWeRead, now);
    }

    if (wereadDailyRaw) {
      const upsertDailyBook = ctx.db.prepare(
        `INSERT INTO weread_book_daily (user_id, book_id, date_key, weread_seconds, updated_at)
         VALUES (?, ?, ?, ?, ?)
         ON CONFLICT(user_id, book_id, date_key) DO UPDATE SET
           weread_seconds = MAX(weread_seconds,excluded.weread_seconds),
           updated_at = excluded.updated_at`
      );
      for (const [dk, val] of Object.entries(wereadDailyRaw)) {
        if (!validDateKey(dk)) continue;
        const secs = typeof val === "number" && val >= 0 ? Math.floor(val) : -1;
        if (secs < 0) continue;
        affectedDates.add(dk);
        upsertDailyBook.run(auth.user.id, bookId, dk, secs, now);
      }

      if (affectedDates.size > 0) {
        const sumStmt = ctx.db.prepare(
          `SELECT COALESCE(SUM(seconds), 0) AS total FROM (
             SELECT book_id, MAX(weread_seconds) AS seconds FROM (
               SELECT book_id, weread_seconds FROM weread_book_daily WHERE user_id = ? AND date_key = ?
               UNION ALL
               SELECT book_id, weread_seconds FROM archived_weread_book_daily WHERE user_id = ? AND date_key = ?
             ) GROUP BY book_id
           )`
        );
        const upsertDaily = ctx.db.prepare(
          `INSERT INTO daily_reading_stats (user_id, date_key, reader_seconds, weread_seconds, updated_at)
           VALUES (?, ?, 0, ?, ?)
           ON CONFLICT(user_id, date_key) DO UPDATE SET
             weread_seconds = MAX(daily_reading_stats.weread_seconds, excluded.weread_seconds),
             updated_at = excluded.updated_at`
        );
        for (const dk of affectedDates) {
          const sumRow = sumStmt.get(auth.user.id, dk, auth.user.id, dk) as { total: number };
          upsertDaily.run(auth.user.id, dk, sumRow.total ?? 0, now);
        }
      }
    }
  });

  sendJson(ctx.res, 200, { ok: true }, ctx.config);
}

/** Only the requesting member's two counters for this exact book, never library/global totals. */
export function handleGetBookReadingStats(ctx: RouteContext): void {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  ensureBookExists(ctx, bookId);
  const row = ctx.db.prepare(`SELECT s.reader_seconds, s.weread_seconds, m.weread_book_id FROM book_reading_stats s
    LEFT JOIN reading_history_book_metadata m ON m.user_id=s.user_id AND m.book_id=s.book_id
    WHERE s.user_id = ? AND s.book_id = ?`).get(auth.user.id, bookId) as
      { reader_seconds: number; weread_seconds: number; weread_book_id: string | null } | undefined;
  sendJson(ctx.res, 200, {
    readerSeconds: Math.max(0, row?.reader_seconds ?? 0),
    wereadSeconds: Math.max(0, row?.weread_seconds ?? 0),
    wereadBookId: row?.weread_book_id || undefined,
  }, ctx.config);
}

export async function handleGetProfileStats(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const todayKey = ctx.url.searchParams.get("endDate") || dateKeyShanghai(Date.now());
  if (!validDateKey(todayKey)) throw new HttpError(400,"invalid_date","阅读日期无效");

  const dailyRows = ctx.db
    .prepare("SELECT date_key, reader_seconds, weread_seconds FROM daily_reading_stats WHERE user_id = ?")
    .all(auth.user.id) as unknown as { date_key: string; reader_seconds: number; weread_seconds: number }[];

  let localSeconds = 0;
  let todayLocalSeconds = 0;
  const combinedByDay = new Map<string, number>();

  for (const r of dailyRows) {
    const rSec = Math.max(0, r.reader_seconds);
    const wSec = Math.max(0, r.weread_seconds);
    localSeconds += rSec;
    combinedByDay.set(r.date_key, rSec + wSec);
    if (r.date_key === todayKey) todayLocalSeconds = rSec;
  }

  // Exact per-book counters for this authenticated account, including books moved off
  // the shelf. The client additionally knows its own hidden/locally changed membership.
  const bookTimes = ctx.db.prepare(`SELECT s.book_id, s.reader_seconds, s.weread_seconds, COALESCE(m.weread_book_id,b.weread_book_id) AS weread_book_id,
      CASE WHEN ub.in_shelf != 0 THEN 1 ELSE 0 END AS in_shelf
    FROM book_reading_stats s JOIN books b ON b.id = s.book_id
    LEFT JOIN reading_history_book_metadata m ON m.user_id=s.user_id AND m.book_id=s.book_id
    LEFT JOIN user_books ub ON ub.user_id = s.user_id AND ub.book_id = s.book_id
    WHERE s.user_id = ?`).all(auth.user.id) as unknown as {
      book_id: string; reader_seconds: number; weread_seconds: number; weread_book_id: string | null; in_shelf: number;
    }[];
  // If two shelf editions explicitly link to the same WeRead book, they refer
  // to overlapping cumulative reading records. Never merge by title or author.
  const importedSources = new Map<string, number>();
  for (const row of bookTimes) {
    if (!row.in_shelf) continue;
    const linked = row.weread_book_id?.trim();
    const source = linked ? `weread:${linked}` : `book:${row.book_id}`;
    importedSources.set(source, Math.max(importedSources.get(source) ?? 0, row.weread_seconds, 0));
  }
  const wereadSeconds = Array.from(importedSources.values()).reduce((sum, seconds) => sum + seconds, 0);

  const annRow = ctx.db
    .prepare(
      `SELECT COALESCE(SUM(CASE WHEN TRIM(quote_text) != '' THEN 1 ELSE 0 END), 0) AS total,
              COALESCE(SUM(CASE WHEN TRIM(note_text) != '' THEN 1 ELSE 0 END), 0) AS notes
       FROM annotations WHERE user_id = ?`
    )
    .get(auth.user.id) as { total: number; notes: number };

  const heatmapLevels: number[] = [];
  for (let i = 83; i >= 0; i--) {
    const dk = shiftDateKey(todayKey, -i);
    const sec = combinedByDay.get(dk) ?? 0;
    const lv = sec >= 3600 ? 4 : sec >= 1800 ? 3 : sec >= 600 ? 2 : sec > 0 ? 1 : 0;
    heatmapLevels.push(lv);
  }

  let streakDays = 0;
  let cursor = (combinedByDay.get(todayKey) ?? 0) > 0 ? todayKey : shiftDateKey(todayKey, -1);
  for (let step = 0; step < 365; step++) {
    if ((combinedByDay.get(cursor) ?? 0) > 0) {
      streakDays++;
      cursor = shiftDateKey(cursor, -1);
    } else {
      break;
    }
  }

  const firstDate = shiftDateKey(todayKey, -6);
  // The book lookup is independently scoped by authenticated user in every
  // arm, including archives. A deleted book may retain an actual title snapshot.
  const dailyBookTimes = (ctx.db.prepare(`
      WITH exact AS (
        SELECT book_id,date_key,SUM(reader_seconds) AS reader_seconds,MAX(weread_seconds) AS weread_seconds
        FROM (
          SELECT book_id,date_key,reader_seconds,0 AS weread_seconds FROM reader_book_daily
            WHERE user_id=? AND date_key BETWEEN ? AND ?
          UNION ALL SELECT book_id,date_key,0,weread_seconds FROM weread_book_daily
            WHERE user_id=? AND date_key BETWEEN ? AND ?
          UNION ALL SELECT book_id,date_key,0,weread_seconds FROM archived_weread_book_daily
            WHERE user_id=? AND date_key BETWEEN ? AND ?
        ) GROUP BY book_id,date_key
      )
      SELECT x.book_id,x.date_key,x.reader_seconds,x.weread_seconds,
        COALESCE(b.title,m.title) AS title,COALESCE(b.author,m.author) AS author,
        COALESCE(m.weread_book_id,b.weread_book_id) AS weread_book_id
      FROM exact x LEFT JOIN books b ON b.id=x.book_id
      LEFT JOIN reading_history_book_metadata m ON m.user_id=? AND m.book_id=x.book_id
      WHERE x.reader_seconds>0 OR x.weread_seconds>0 ORDER BY x.date_key,x.book_id
    `).all(auth.user.id,firstDate,todayKey,auth.user.id,firstDate,todayKey,
      auth.user.id,firstDate,todayKey,auth.user.id) as unknown as {
        book_id:string;date_key:string;reader_seconds:number;weread_seconds:number;
        title:string|null;author:string|null;weread_book_id:string|null;
      }[]).map(row => ({bookId:row.book_id,dateKey:row.date_key,
        readerSeconds:Math.max(0,row.reader_seconds),wereadSeconds:Math.max(0,row.weread_seconds),
        title:row.title,author:row.author,wereadBookId:row.weread_book_id}));
  const dailyTotals = [];
  for(let offset=-6;offset<=0;offset++) {
    const dateKey=shiftDateKey(todayKey,offset);
    const exact=dailyBookTimes.filter(row=>row.dateKey===dateKey);
    const knownReader=exact.reduce((sum,row)=>sum+row.readerSeconds,0);
    const rawImported=exact.reduce((sum,row)=>sum+row.wereadSeconds,0);
    const importedBySource=new Map<string,number>();
    for(const row of exact) {
      const linked=row.wereadBookId?.trim();
      const source=linked?`weread:${linked}`:`book:${row.bookId}`;
      importedBySource.set(source,Math.max(importedBySource.get(source)??0,row.wereadSeconds));
    }
    const knownImported=Array.from(importedBySource.values()).reduce((a,b)=>a+b,0);
    const legacy=dailyRows.find(row=>row.date_key===dateKey);
    const readerSeconds=Math.max(knownReader,legacy?.reader_seconds??0);
    // A previously recorded aggregate may be larger than actual surviving
    // book rows. Keep the unknown remainder; do not label duplicate linked
    // editions as unknown or distribute it among books.
    const unattributedWeReadSeconds=Math.max(0,(legacy?.weread_seconds??0)-rawImported);
    dailyTotals.push({dateKey,readerSeconds,wereadSeconds:knownImported+unattributedWeReadSeconds,
      unattributedReaderSeconds:readerSeconds-knownReader,unattributedWeReadSeconds});
  }

  sendJson(
    ctx.res,
    200,
    {
      stats: {
        localSeconds,
        wereadSeconds,
        todayLocalSeconds,
        streakDays,
        totalAnnotations: annRow.total ?? 0,
        totalNotes: annRow.notes ?? 0,
        totalUnderlines: annRow.total ?? 0,
        heatmapLevels,
        // Read-time map is additive to the existing API. No other user's records are returned.
        bookTimes: bookTimes.map(row => ({ bookId: row.book_id, readerSeconds: Math.max(0, row.reader_seconds),
          wereadSeconds: Math.max(0, row.weread_seconds), wereadBookId: row.weread_book_id || undefined })),
        heatmapHistory: "all-history",
        dailyTotals,
        dailyBookTimes,
      },
    },
    ctx.config
  );
}
