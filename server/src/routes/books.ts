import fs from "node:fs";
import path from "node:path";
import {
  HttpError,
  readFormData,
  readJsonBody,
  requireAdmin,
  requireAuth,
  safeUnlink,
  sendEmpty,
  sendFileWithEtag,
  sendJson,
  asTrimmedString,
} from "../http.ts";
import type { RouteContext } from "../http.ts";
import { detectImageType, randomId, sha256Hex } from "../crypto.ts";
import { visiblePeers } from "./friends.ts";

const SUPPORTED_BOOK_FORMATS: Record<string, { ext: string; code: string; mime: string }> = {
  epub: { ext: "epub", code: "EPUB", mime: "application/epub+zip" },
  txt: { ext: "txt", code: "TXT", mime: "text/plain; charset=utf-8" },
  md: { ext: "md", code: "MD", mime: "text/markdown; charset=utf-8" },
  mkd: { ext: "md", code: "MD", mime: "text/markdown; charset=utf-8" },
  mdown: { ext: "md", code: "MD", mime: "text/markdown; charset=utf-8" },
  markdown: { ext: "md", code: "MD", mime: "text/markdown; charset=utf-8" },
  pdf: { ext: "pdf", code: "PDF", mime: "application/pdf" },
  mobi: { ext: "mobi", code: "MOBI", mime: "application/x-mobipocket-ebook" },
  prc: { ext: "mobi", code: "MOBI", mime: "application/x-mobipocket-ebook" },
  azw3: { ext: "azw3", code: "AZW3", mime: "application/vnd.amazon.ebook" },
  azw: { ext: "azw3", code: "AZW3", mime: "application/vnd.amazon.ebook" },
  kf8: { ext: "azw3", code: "AZW3", mime: "application/vnd.amazon.ebook" },
  docx: { ext: "docx", code: "DOCX", mime: "application/vnd.openxmlformats-officedocument.wordprocessingml.document" },
  fb2: { ext: "fb2", code: "FB2", mime: "application/x-fictionbook+xml" },
  html: { ext: "html", code: "HTML", mime: "application/octet-stream" },
  htm: { ext: "html", code: "HTML", mime: "application/octet-stream" },
  xhtml: { ext: "html", code: "HTML", mime: "application/octet-stream" },
  rtf: { ext: "rtf", code: "RTF", mime: "application/rtf" },
  cbz: { ext: "cbz", code: "CBZ", mime: "application/vnd.comicbook+zip" },
};

function resolveFormatSpec(fileNameOrFormat: string) {
  const clean = fileNameOrFormat.trim().toLowerCase();
  if (clean.endsWith(".fb2.zip")) return SUPPORTED_BOOK_FORMATS.fb2;
  const key = clean.includes(".") ? clean.slice(clean.lastIndexOf(".") + 1) : clean;
  return Object.hasOwn(SUPPORTED_BOOK_FORMATS, key) ? SUPPORTED_BOOK_FORMATS[key] : null;
}

interface BookRow {
  id: string;
  title: string;
  author: string;
  translator: string;
  publisher: string;
  words: string;
  category: string;
  kicker: string;
  intro: string;
  format: string;
  chapter_count: number;
  coread_featured: number;
  weread_book_id: string | null;
  file_name: string | null;
  file_size: number;
  file_sha256: string;
  cover_filename: string | null;
  uploaded_by: string | null;
  created_at: number;
  updated_at: number;
}

interface UserBookRow {
  personal_edition?: string | null;
  book_id: string;
  in_shelf: number;
  current_chapter: number;
  current_char_offset: number;
  progress: number;
  weread_progress: number;
  weread_chapter_title: string | null;
  weread_sync_at: string | null;
  last_read_at: number;
  updated_at: number;
}

function serializeBook(row: BookRow, ub: UserBookRow | undefined, coreadCount: number) {
  return {
    id: row.id,
    title: row.title,
    author: row.author,
    translator: row.translator,
    publisher: row.publisher,
    words: row.words,
    category: row.category,
    kicker: row.kicker,
    intro: row.intro,
    format: row.format,
    chapterCount: row.chapter_count,
    uploadedBy: row.uploaded_by,
    coreadFeatured: row.coread_featured !== 0,
    wereadBookId: ub?.personal_edition ?? row.weread_book_id,
    hasFile: Boolean(row.file_name),
    fileSize: row.file_size,
    fileSha256: row.file_sha256,
    fileUrl: row.file_name ? `/api/books/${row.id}/file` : null,
    coverUrl: row.cover_filename ? `/api/books/${row.id}/cover` : null,
    inShelf: ub ? ub.in_shelf !== 0 : false,
    currentChapter: ub?.current_chapter ?? 0,
    currentCharOffset: ub?.current_char_offset ?? 0,
    progress: ub?.progress ?? 0,
    wereadProgress: ub?.weread_progress ?? 0,
    wereadChapterTitle: ub?.weread_chapter_title ?? null,
    wereadSyncAt: ub?.weread_sync_at ?? null,
    lastReadAt: ub?.last_read_at ?? 0,
    progressUpdatedAt: ub?.updated_at ?? 0,
    coreadThoughtCount: coreadCount,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
  };
}

// Keep the public catalogue unchanged. A fresh install must recover this
// reader's own edition alongside their progress, even for a shared book.
const personalBooks = `SELECT u.*, m.weread_book_id AS personal_edition
  FROM user_books u LEFT JOIN reading_history_book_metadata m
  ON m.user_id=u.user_id AND m.book_id=u.book_id WHERE u.user_id=?`;

export async function handleListBooks(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const category = (ctx.url.searchParams.get("category") ?? "").trim();
  const q = (ctx.url.searchParams.get("q") ?? "").trim().toLowerCase();
  const coreadOnly = ctx.url.searchParams.get("coread") === "1";

  const rows = ctx.db
    .prepare("SELECT * FROM books ORDER BY updated_at DESC, created_at DESC")
    .all() as unknown as BookRow[];

  const ubRows = ctx.db
    .prepare(personalBooks)
    .all(auth.user.id) as unknown as UserBookRow[];
  const ubMap = new Map(ubRows.map((u) => [u.book_id, u]));

  const crCounts = ctx.db
    .prepare(visiblePeers + "SELECT book_id, COUNT(*) AS cnt FROM coread_annotations WHERE user_id NOT IN excluded GROUP BY book_id")
    .all(auth.user.id, auth.user.id) as unknown as { book_id: string; cnt: number }[];
  const crMap = new Map(crCounts.map((c) => [c.book_id, c.cnt]));

  const filtered = rows
    .filter((b) => {
      if (category && category !== "全部" && b.category !== category) return false;
      if (coreadOnly && b.coread_featured === 0) return false;
      if (q) {
        const hay = `${b.title} ${b.author} ${b.translator} ${b.publisher}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    })
    .map((b) => serializeBook(b, ubMap.get(b.id), crMap.get(b.id) ?? 0));

  sendJson(ctx.res, 200, { books: filtered }, ctx.config);
}

export async function handleGetBookDetail(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  const row = ctx.db.prepare("SELECT * FROM books WHERE id = ?").get(bookId) as BookRow | undefined;
  if (!row) throw new HttpError(404, "not_found", "未找到该书籍");

  const ub = ctx.db
    .prepare(personalBooks + " AND u.book_id=?")
    .get(auth.user.id, bookId) as UserBookRow | undefined;

  const crCountRow = ctx.db
    .prepare(visiblePeers + "SELECT COUNT(*) AS cnt FROM coread_annotations WHERE user_id NOT IN excluded AND book_id = ?")
    .get(auth.user.id, auth.user.id, bookId) as { cnt: number };

  const readers = ctx.db
    .prepare(visiblePeers +
      `SELECT u.id, u.display_name, u.avatar_filename, u.accent_lamp, ub.progress, ub.last_read_at
       FROM user_books ub
       JOIN users u ON u.id = ub.user_id
       WHERE u.id NOT IN excluded AND ub.book_id = ? AND (ub.progress > 0 OR ub.in_shelf != 0)
       ORDER BY ub.progress DESC, ub.last_read_at DESC`
    )
    .all(auth.user.id, auth.user.id, bookId) as unknown as {
      id: string;
      display_name: string;
      avatar_filename: string | null;
      accent_lamp: string;
      progress: number;
      last_read_at: number;
    }[];

  const chapterCounts = ctx.db
    .prepare(visiblePeers +
      `SELECT chapter_index, COUNT(*) AS cnt FROM (
         SELECT chapter_index FROM annotations WHERE user_id = ? AND book_id = ? AND chapter_index >= 0
         UNION ALL
         SELECT chapter_index FROM coread_annotations WHERE user_id NOT IN excluded AND book_id = ? AND chapter_index >= 0
       ) GROUP BY chapter_index`
    )
    .all(auth.user.id, auth.user.id, auth.user.id, bookId, bookId) as unknown as { chapter_index: number; cnt: number }[];

  sendJson(
    ctx.res,
    200,
    {
      book: serializeBook(row, ub, crCountRow.cnt),
      readers: readers.map((r) => ({
        id: r.id,
        displayName: r.display_name,
        initial: r.display_name.trim().slice(0, 1).toUpperCase(),
        avatarUrl: r.avatar_filename ? `/api/avatars/${r.avatar_filename}` : null,
        accentLamp: r.accent_lamp,
        progress: r.progress,
        isMe: r.id === auth.user.id,
        lastReadAt: r.last_read_at,
      })),
      chapterNoteCounts: Object.fromEntries(chapterCounts.map((c) => [String(c.chapter_index), c.cnt])),
    },
    ctx.config
  );
}

export async function handleCreateBook(ctx: RouteContext): Promise<void> {
  const auth = requireAdmin(ctx);
  const contentType = (ctx.req.headers["content-type"] ?? "").toLowerCase();

  let title = "";
  let author = "佚名";
  let translator = "";
  let publisher = "馆藏上传";
  let words = "—";
  let category = "文学";
  let kicker = "LIBRARY EDITION";
  let intro = "";
  let format = "EPUB";
  let chapterCount = 1;
  let coreadFeatured = 0;
  let wereadBookId: string | null = null;
  let fileName: string | null = null;
  let fileSize = 0;
  let fileSha256 = "";
  let coverFilename: string | null = null;

  const bookId = randomId("bk");

  if (contentType.includes("multipart/form-data")) {
    const form = await readFormData(ctx.req, ctx.config.maxBookBytes + ctx.config.maxAvatarBytes + 1024 * 1024);
    title = asTrimmedString(form.get("title"));
    author = asTrimmedString(form.get("author")) || "佚名";
    translator = asTrimmedString(form.get("translator"));
    publisher = asTrimmedString(form.get("publisher")) || "馆藏上传";
    words = asTrimmedString(form.get("words")) || "—";
    category = asTrimmedString(form.get("category")) || "文学";
    kicker = asTrimmedString(form.get("kicker")) || "LIBRARY EDITION";
    intro = asTrimmedString(form.get("intro"));
    format = (asTrimmedString(form.get("format")) || "EPUB").toUpperCase();
    chapterCount = Math.max(1, Number(form.get("chapterCount") ?? 1) || 1);
    const featRaw = asTrimmedString(form.get("coreadFeatured"));
    coreadFeatured = featRaw === "1" || featRaw === "true" ? 1 : 0;
    wereadBookId = asTrimmedString(form.get("wereadBookId")) || null;

    const bookEntry = form.get("file");
    if (bookEntry instanceof File && bookEntry.size > 0) {
      if (bookEntry.size > ctx.config.maxBookBytes) {
        throw new HttpError(413, "book_too_large", `电子书超过大小上限（${Math.round(ctx.config.maxBookBytes / 1024 / 1024)} MB）`);
      }
      // Only accept an explicit format for providers that supply no extension.
      const spec = bookEntry.name.includes(".")
        ? resolveFormatSpec(bookEntry.name)
        : resolveFormatSpec(asTrimmedString(form.get("format")));
      if (!spec) throw new HttpError(400, "unsupported_format", "暂不支持该电子书格式");
      const ext = spec.ext;
      format = spec.code;
      const buf = Buffer.from(await bookEntry.arrayBuffer());
      fileName = `${bookId}.${ext}`;
      fileSize = buf.length;
      fileSha256 = sha256Hex(buf);
      fs.writeFileSync(path.join(ctx.config.booksDir, fileName), buf);
    }

    const coverEntry = form.get("cover");
    if (coverEntry instanceof File && coverEntry.size > 0) {
      if (coverEntry.size > ctx.config.maxAvatarBytes) {
        throw new HttpError(413, "cover_too_large", "封面图片超过大小上限");
      }
      const cbuf = Buffer.from(await coverEntry.arrayBuffer());
      const detected = detectImageType(cbuf);
      if (!detected) {
        if (fileName) safeUnlink(ctx.config.booksDir, fileName);
        throw new HttpError(400, "invalid_cover", "封面仅支持 JPEG、PNG 或 WebP 格式");
      }
      coverFilename = `${bookId}_cover.${detected.ext}`;
      fs.writeFileSync(path.join(ctx.config.coversDir, coverFilename), cbuf);
    }
  } else {
    const body = await readJsonBody(ctx.req);
    title = asTrimmedString(body.title);
    author = asTrimmedString(body.author) || "佚名";
    translator = asTrimmedString(body.translator);
    publisher = asTrimmedString(body.publisher) || "馆藏上传";
    words = asTrimmedString(body.words) || "—";
    category = asTrimmedString(body.category) || "文学";
    kicker = asTrimmedString(body.kicker) || "LIBRARY EDITION";
    intro = asTrimmedString(body.intro);
    format = (asTrimmedString(body.format) || "EPUB").toUpperCase();
    chapterCount = Math.max(1, Number(body.chapterCount ?? 1) || 1);
    coreadFeatured = body.coreadFeatured ? 1 : 0;
    wereadBookId = asTrimmedString(body.wereadBookId) || null;
  }

  if (!title) {
    if (fileName) safeUnlink(ctx.config.booksDir, fileName);
    if (coverFilename) safeUnlink(ctx.config.coversDir, coverFilename);
    throw new HttpError(400, "missing_title", "请填写书名");
  }

  const now = Date.now();
  ctx.db
    .prepare(
      `INSERT INTO books (
         id, title, author, translator, publisher, words, category, kicker, intro,
         format, chapter_count, coread_featured, weread_book_id,
         file_name, file_size, file_sha256, cover_filename, uploaded_by, created_at, updated_at
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    )
    .run(
      bookId,
      title.slice(0, 120),
      author.slice(0, 120),
      translator.slice(0, 120),
      publisher.slice(0, 120),
      words.slice(0, 40),
      category.slice(0, 32),
      kicker.slice(0, 60),
      intro.slice(0, 4000),
      format,
      chapterCount,
      coreadFeatured,
      wereadBookId,
      fileName,
      fileSize,
      fileSha256,
      coverFilename,
      auth.user.id,
      now,
      now
    );

  // 自动加入上传者书架
  ctx.db
    .prepare(
      `INSERT INTO user_books (user_id, book_id, in_shelf, updated_at)
       VALUES (?, ?, 1, ?)
       ON CONFLICT(user_id, book_id) DO NOTHING`
    )
    .run(auth.user.id, bookId, now);

  const created = ctx.db.prepare("SELECT * FROM books WHERE id = ?").get(bookId) as BookRow;
  const ub = ctx.db
    .prepare(personalBooks + " AND u.book_id=?")
    .get(auth.user.id, bookId) as UserBookRow | undefined;

  sendJson(ctx.res, 201, { book: serializeBook(created, ub, 0) }, ctx.config);
}

export async function handleUpdateBook(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  const existing = ctx.db.prepare("SELECT * FROM books WHERE id = ?").get(bookId) as BookRow | undefined;
  if (!existing) throw new HttpError(404, "not_found", "未找到该书籍");
  if (auth.user.is_admin !== 2 && existing.uploaded_by !== auth.user.id) {
    throw new HttpError(403, "forbidden", "只能编辑自己上传的书");
  }

  const canCurate = auth.user.is_admin > 0;
  const contentType = (ctx.req.headers["content-type"] ?? "").toLowerCase();
  let title = existing.title;
  let author = existing.author;
  let translator = existing.translator;
  let publisher = existing.publisher;
  let words = existing.words;
  let category = existing.category;
  let intro = existing.intro;
  let coreadFeatured = existing.coread_featured;
  let wereadBookId = existing.weread_book_id;
  let coverFilename = existing.cover_filename;

  if (contentType.includes("multipart/form-data")) {
    const form = await readFormData(ctx.req, ctx.config.maxAvatarBytes + 1024 * 1024);
    if (!canCurate && (form.has("coreadFeatured") || form.has("wereadBookId"))) {
      throw new HttpError(403, "forbidden", "只有管理员可以修改共读精选和微信读书关联");
    }
    if (form.has("title")) title = asTrimmedString(form.get("title")) || title;
    if (form.has("author")) author = asTrimmedString(form.get("author")) || author;
    if (form.has("translator")) translator = asTrimmedString(form.get("translator"));
    if (form.has("publisher")) publisher = asTrimmedString(form.get("publisher"));
    if (form.has("words")) words = asTrimmedString(form.get("words")) || words;
    if (form.has("category")) category = asTrimmedString(form.get("category")) || category;
    if (form.has("intro")) intro = asTrimmedString(form.get("intro"));
    if (form.has("wereadBookId")) wereadBookId = asTrimmedString(form.get("wereadBookId")) || null;
    if (form.has("coreadFeatured")) {
      const f = asTrimmedString(form.get("coreadFeatured"));
      coreadFeatured = f === "1" || f === "true" ? 1 : 0;
    }
    const coverEntry = form.get("cover");
    if (coverEntry instanceof File && coverEntry.size > 0) {
      if (coverEntry.size > ctx.config.maxAvatarBytes) throw new HttpError(413, "cover_too_large", "封面文件过大");
      const cbuf = Buffer.from(await coverEntry.arrayBuffer());
      const detected = detectImageType(cbuf);
      if (!detected) throw new HttpError(400, "invalid_cover", "封面仅支持 JPEG、PNG 或 WebP 格式");
      const nextName = `${bookId}_${randomId("cov")}.${detected.ext}`;
      fs.writeFileSync(path.join(ctx.config.coversDir, nextName), cbuf);
      if (coverFilename && coverFilename !== nextName) safeUnlink(ctx.config.coversDir, coverFilename);
      coverFilename = nextName;
    }
  } else {
    const body = await readJsonBody(ctx.req);
    if (!canCurate && (body.coreadFeatured !== undefined || body.wereadBookId !== undefined)) {
      throw new HttpError(403, "forbidden", "只有管理员可以修改共读精选和微信读书关联");
    }
    if (body.title !== undefined) title = asTrimmedString(body.title) || title;
    if (body.author !== undefined) author = asTrimmedString(body.author) || author;
    if (body.translator !== undefined) translator = asTrimmedString(body.translator);
    if (body.publisher !== undefined) publisher = asTrimmedString(body.publisher);
    if (body.words !== undefined) words = asTrimmedString(body.words) || words;
    if (body.category !== undefined) category = asTrimmedString(body.category) || category;
    if (body.intro !== undefined) intro = asTrimmedString(body.intro);
    if (body.wereadBookId !== undefined) wereadBookId = asTrimmedString(body.wereadBookId) || null;
    if (typeof body.coreadFeatured === "boolean") coreadFeatured = body.coreadFeatured ? 1 : 0;
  }

  const now = Date.now();
  ctx.db
    .prepare(
      `UPDATE books
       SET title = ?, author = ?, translator = ?, publisher = ?, words = ?,
           category = ?, intro = ?, coread_featured = ?, weread_book_id = ?,
           cover_filename = ?, updated_at = ?
       WHERE id = ?`
    )
    .run(title, author, translator, publisher, words, category, intro, coreadFeatured, wereadBookId, coverFilename, now, bookId);

  const updated = ctx.db.prepare("SELECT * FROM books WHERE id = ?").get(bookId) as BookRow;
  const ub = ctx.db
    .prepare(personalBooks + " AND u.book_id=?")
    .get(auth.user.id, bookId) as UserBookRow | undefined;
  const crCnt = ctx.db
    .prepare(visiblePeers + "SELECT COUNT(*) AS cnt FROM coread_annotations WHERE user_id NOT IN excluded AND book_id = ?")
    .get(auth.user.id, auth.user.id, bookId) as { cnt: number };

  sendJson(ctx.res, 200, { book: serializeBook(updated, ub, crCnt.cnt) }, ctx.config);
}

export async function handleDeleteBook(ctx: RouteContext): Promise<void> {
  const auth = requireAdmin(ctx);
  const bookId = ctx.params.id ?? "";
  const existing = ctx.db.prepare("SELECT uploaded_by, file_name, cover_filename FROM books WHERE id = ?").get(bookId) as
    | { uploaded_by: string | null; file_name: string | null; cover_filename: string | null }
    | undefined;
  if (!existing) throw new HttpError(404, "not_found", "未找到该书籍");
  if (auth.user.is_admin !== 2 && existing.uploaded_by !== auth.user.id) {
    throw new HttpError(403, "forbidden", "管理员只能管理自己上传的书");
  }

  ctx.db.prepare("DELETE FROM books WHERE id = ?").run(bookId);
  safeUnlink(ctx.config.booksDir, existing.file_name);
  safeUnlink(ctx.config.coversDir, existing.cover_filename);
  sendEmpty(ctx.res, 204, ctx.config);
}

export async function handleDownloadBookFile(ctx: RouteContext): Promise<void> {
  requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  const row = ctx.db
    .prepare("SELECT title, format, file_name, file_sha256 FROM books WHERE id = ?")
    .get(bookId) as { title: string; format: string; file_name: string | null; file_sha256: string } | undefined;
  if (!row || !row.file_name) throw new HttpError(404, "not_found", "该书籍暂无可下载文件");

  const spec = resolveFormatSpec(row.file_name) ?? resolveFormatSpec(row.format) ?? SUPPORTED_BOOK_FORMATS.epub;
  const ext = spec.ext;
  const mime = spec.mime;
  const filePath = path.join(ctx.config.booksDir, path.basename(row.file_name));
  sendFileWithEtag(ctx, filePath, mime, {
    etag: row.file_sha256 ? `"${row.file_sha256}"` : undefined,
    cacheControl: "private, max-age=86400",
    downloadName: `${row.title}.${ext}`,
  });
}

export async function handleGetBookCover(ctx: RouteContext): Promise<void> {
  const bookId = ctx.params.id ?? "";
  const row = ctx.db.prepare("SELECT cover_filename FROM books WHERE id = ?").get(bookId) as
    | { cover_filename: string | null }
    | undefined;
  if (!row || !row.cover_filename) throw new HttpError(404, "not_found", "暂无封面");
  const lower = row.cover_filename.toLowerCase();
  const mime = lower.endsWith(".png")
    ? "image/png"
    : lower.endsWith(".webp")
      ? "image/webp"
      : "image/jpeg";
  sendFileWithEtag(ctx, path.join(ctx.config.coversDir, path.basename(row.cover_filename)), mime, {
    cacheControl: "public, max-age=86400",
  });
}
